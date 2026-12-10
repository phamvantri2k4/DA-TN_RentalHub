import { Injectable, OnDestroy, inject, signal } from '@angular/core';
import { Subject, interval, takeUntil } from 'rxjs';

import { HttpService } from './http-service';

/**
 * Tổng số tin nhắn chưa đọc của người dùng hiện tại — dùng chung cho badge
 * mục "Tin nhắn" trên sidebar (và bất kỳ đâu cần số này).
 *
 * Chỉ một nơi gọi polling: service này tự polling 4s, mọi component đọc
 * signal `count()` nên badge đồng bộ và tự render lại (zoneless).
 */
@Injectable({ providedIn: 'root' })
export class ChatBadgeService implements OnDestroy {
  private readonly http = inject(HttpService);
  private readonly destroy$ = new Subject<void>();

  private readonly countSignal = signal(0);

  /** Số chưa đọc dưới dạng signal — template đọc `count()` sẽ tự cập nhật. */
  readonly count = this.countSignal.asReadonly();

  readonly pollIntervalMs = 4000;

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
    this.http.chatUnreadCount().subscribe({
      next: (res) => this.countSignal.set(res.data ?? 0),
      error: () => {
        // Polling lỗi tạm thời bỏ qua — lần sau sẽ thử lại.
      }
    });
  }

  /** Đặt số cục bộ (sau khi mark-read cục bộ trong trang chat). */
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
