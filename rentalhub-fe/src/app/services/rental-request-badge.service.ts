import { Injectable, OnDestroy, inject, signal } from '@angular/core';
import { Subject, interval, takeUntil } from 'rxjs';

import { HttpService } from './http-service';

/**
 * Số yêu cầu thuê CHƯA ĐỌC của người dùng hiện tại (chủ trọ) — dùng chung cho
 * badge trên topbar (chuông) và sidebar (mục Yêu cầu).
 *
 * Service tự polling 6s; đọc signal `count()` để badge đồng bộ và tự render lại
 * (zoneless). Đọc xong thì `markAllRead()` đưa số về 0.
 */
@Injectable({ providedIn: 'root' })
export class RentalRequestBadgeService implements OnDestroy {
  private readonly http = inject(HttpService);
  private readonly destroy$ = new Subject<void>();

  private readonly countSignal = signal(0);

  /** Số chưa đọc dưới dạng signal — template đọc `count()` sẽ tự cập nhật. */
  readonly count = this.countSignal.asReadonly();

  readonly pollIntervalMs = 6000;

  /** Bắt đầu polling khi user đã đăng nhập; gọi lại khi user thay đổi. */
  startPolling(): void {
    this.stopPolling();
    interval(this.pollIntervalMs)
      .pipe(takeUntil(this.destroy$))
      .subscribe(() => this.refresh());
  }

  stopPolling(): void {
    this.destroy$.next();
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

  /** Đánh dấu tất cả yêu cầu đã đọc và cập nhật badge về số còn lại ngay. */
  markAllRead(): void {
    this.http.markAllRentalRequestsRead().subscribe({
      next: (res) => this.countSignal.set(res.data ?? 0),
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
    this.destroy$.next();
    this.destroy$.complete();
  }
}
