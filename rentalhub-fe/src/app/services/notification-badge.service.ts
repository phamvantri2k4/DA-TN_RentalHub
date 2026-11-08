import { Injectable, OnDestroy, inject } from '@angular/core';
import { BehaviorSubject, Subject, interval, takeUntil } from 'rxjs';

import { HttpService } from './http-service';

/**
 * Số thông báo chưa đọc của người dùng hiện tại — dùng chung cho badge trên
 * topbar (chuông) và sidebar (mục Thông báo).
 *
 * Chỉ một nơi gọi polling unread-count: service này tự polling 6s, mọi
 * component subscribe `count$` nên badge đồng bộ nhau, không gọi API trùng.
 */
@Injectable({ providedIn: 'root' })
export class NotificationBadgeService implements OnDestroy {
  private readonly http = inject(HttpService);
  private readonly destroy$ = new Subject<void>();

  private readonly countSubject = new BehaviorSubject<number>(0);

  /** Stream số chưa đọc — component subscribe để badge cập nhật liền. */
  readonly count$ = this.countSubject.asObservable();

  readonly pollIntervalMs = 6000;

  get current(): number {
    return this.countSubject.value;
  }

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
    this.http.notificationUnreadCount().subscribe({
      next: (res) => this.countSubject.next(res.data ?? 0),
      error: () => {
        // Polling lỗi tạm thời bỏ qua — lần sau sẽ thử lại.
      }
    });
  }

  /** Đặt số chưa đọc cục bộ (sau khi mark-read/mark-all trong panel). */
  set(count: number): void {
    this.countSubject.next(count);
  }

  reset(): void {
    this.countSubject.next(0);
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }
}
