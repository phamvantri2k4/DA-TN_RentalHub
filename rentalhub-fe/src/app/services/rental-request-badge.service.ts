import { Injectable, OnDestroy, inject, signal } from '@angular/core';
import { Subscription, interval } from 'rxjs';

import { HttpService } from './http-service';

/**
 * Số yêu cầu PENDING hiện tại của người dùng — dùng chung cho badge trên topbar
 * (chuông) và sidebar (mục Yêu cầu / Phòng thuê).
 *
 * Service tự polling 6s; đọc signal `count()` (tổng) hoặc `moveOutCount()`
 * (yêu cầu trả trọ) để badge đồng bộ và tự render lại (zoneless). Số này chỉ
 * giảm khi yêu cầu được xử lý, không giảm khi mở trang.
 */
@Injectable({ providedIn: 'root' })
export class RentalRequestBadgeService implements OnDestroy {
  private readonly http = inject(HttpService);
  private polling?: Subscription;

  private readonly countSignal = signal(0);
  private readonly moveOutCountSignal = signal(0);

  /** Tổng số yêu cầu đang chờ xử lý — template đọc `count()` sẽ tự cập nhật. */
  readonly count = this.countSignal.asReadonly();

  /** Số yêu cầu trả trọ đang chờ duyệt — badge riêng cho mục "Phòng thuê". */
  readonly moveOutCount = this.moveOutCountSignal.asReadonly();

  readonly pollIntervalMs = 6000;

  /** Bắt đầu polling khi user đã đăng nhập; gọi lại khi user thay đổi. */
  startPolling(): void {
    this.stopPolling();
    this.refresh();
    this.polling = interval(this.pollIntervalMs).subscribe(() => { if (!document.hidden) this.refresh(); });
  }

  stopPolling(): void {
    this.polling?.unsubscribe();
    this.polling = undefined;
  }

  /** Gọi API pending-summary ngay lập tức (không đợi poll kế tiếp). */
  refresh(): void {
    this.http.rentalRequestPendingSummary().subscribe({
      next: (res) => {
        this.countSignal.set(res.data?.total ?? 0);
        this.moveOutCountSignal.set(res.data?.moveOut ?? 0);
      },
      error: () => {
        // Polling lỗi tạm thời bỏ qua — lần sau sẽ thử lại.
      }
    });
  }

  /** Đánh dấu đã đọc cho hộp thông báo; badge pending vẫn được lấy lại từ API. */
  markAllRead(): void {
    this.http.markAllRentalRequestsRead().subscribe({
      next: () => this.refresh(),
      error: () => {
        // Bỏ qua — lần polling sau thử lại.
      }
    });
  }

  /** Đặt số chưa đọc cục bộ. */
  set(count: number): void {
    this.countSignal.set(count);
  }

  reset(): void {
    this.countSignal.set(0);
    this.moveOutCountSignal.set(0);
  }

  ngOnDestroy(): void {
    this.stopPolling();
  }
}
