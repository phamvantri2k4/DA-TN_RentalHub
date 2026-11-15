import { Injectable, OnDestroy, inject, signal } from '@angular/core';
import { Subscription, interval } from 'rxjs';

import { HttpService } from './http-service';

/**
 * Số yêu cầu thuê PENDING cần xử lý của người dùng hiện tại — dùng chung cho
 * badge trên topbar (chuông) và sidebar (mục Yêu cầu).
 *
 * Service tự polling 6s; đọc signal `count()` để badge đồng bộ và tự render lại
 * (zoneless). Số này chỉ giảm khi yêu cầu được xử lý, không giảm khi mở trang.
 */
@Injectable({ providedIn: 'root' })
export class RentalRequestBadgeService implements OnDestroy {
  private readonly http = inject(HttpService);
  private polling?: Subscription;

  private readonly countSignal = signal(0);

  /** Số chưa đọc dưới dạng signal — template đọc `count()` sẽ tự cập nhật. */
  readonly count = this.countSignal.asReadonly();

  readonly pollIntervalMs = 6000;

  /** Bắt đầu polling khi user đã đăng nhập; gọi lại khi user thay đổi. */
  startPolling(): void {
    this.stopPolling();
    this.refresh();
    this.polling = interval(this.pollIntervalMs).subscribe(() => this.refresh());
  }

  stopPolling(): void {
    this.polling?.unsubscribe();
    this.polling = undefined;
  }

  /** Gọi API unread-count ngay lập tức (không đợi poll kế tiếp). */
  refresh(): void {
    this.http.rentalRequestUnreadCount().subscribe({
      next: (res) => this.countSignal.set(res.data ?? 0),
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
  }

  ngOnDestroy(): void {
    this.stopPolling();
  }
}
