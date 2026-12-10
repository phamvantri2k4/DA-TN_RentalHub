import { Injectable, OnDestroy, inject, signal } from '@angular/core';
import { Subject, interval, takeUntil } from 'rxjs';

import { HttpService } from './http-service';

/**
 * Số thông báo chưa đọc của người dùng hiện tại — dùng chung cho badge trên
 * topbar (chuông) và sidebar (mục Thông báo).
 *
 * Chỉ một nơi gọi polling unread-count: service này tự polling 6s, mọi
 * component đọc signal `count()` nên badge đồng bộ và tự render lại (zoneless).
 */
@Injectable({ providedIn: 'root' })
export class NotificationBadgeService implements OnDestroy {
  private readonly http = inject(HttpService);
  private readonly destroy$ = new Subject<void>();

  private readonly countSignal = signal(0);

  /** Số chưa đọc dưới dạng signal — template đọc `count()` sẽ tự cập nhật. */
  readonly count = this.countSignal.asReadonly();

  readonly pollIntervalMs = 6000;

  /** Giữ API cũ cho code đang dùng `badge.current`. */
  get current(): number {
    return this.countSignal();
  }

  /** Bắt đầu polling khi user đã đăng nhập; gọi lại khi user thay đổi. */
  startPolling(): void {
    this.stopPolling();
    interval(this.pollIntervalMs)
      .pipe(takeUntil(this.destroy$))
      .subscribe(() => { if (!document.hidden) this.refresh(); });
  }

  stopPolling(): void {
    this.destroy$.next();
  }

  /** Gọi API unread-count ngay lập tức (không đợi poll kế tiếp). */
  refresh(): void {
    this.http.notificationUnreadCount().subscribe({
      next: (res) => this.countSignal.set(res.data ?? 0),
      error: () => {
        // Polling lỗi tạm thời bỏ qua — lần sau sẽ thử lại.
      }
    });
  }

  /** Đặt số chưa đọc cục bộ (sau khi mark-read/mark-all trong panel). */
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
