import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { RouterLink } from '@angular/router';

import { ApiSuccess } from '../../models/auth.model';
import { Notification } from '../../models/notification.model';
import { PageData } from '../../models/paging.model';
import { AuthService } from '../../services/auth.service';
import { HttpService } from '../../services/http-service';
import { NotificationBadgeService } from '../../services/notification-badge.service';
import { formatDateTimeText, formatRelativeTime } from '../../utils/display/date-format';
import { describeLoadError } from '../../utils/http/api-error';

const PAGE_SIZE = 20;

/** Trang danh sách thông báo đầy đủ — đích của mục "Thông báo" trên sidebar. */
@Component({
  selector: 'app-notification-list',
  imports: [RouterLink],
  templateUrl: './notification-list.html',
  styleUrl: './notification-list.css'
})
export class NotificationListComponent implements OnInit {
  notifications: Notification[] = [];
  page = 0;
  totalPages = 0;
  unreadCount = 0;

  loading = true;
  errorMessage = '';
  markAllBusy = false;

  readonly relativeTime = formatRelativeTime;
  readonly fullTime = formatDateTimeText;

  constructor(
    private http: HttpService,
    private auth: AuthService,
    private badge: NotificationBadgeService,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    this.loadNotifications();
  }

  loadNotifications(): void {
    this.loading = true;
    this.errorMessage = '';
    this.cdr.markForCheck();

    this.http.notifications(this.page, PAGE_SIZE).subscribe({
      next: (res: ApiSuccess<PageData<Notification>>) => {
        this.notifications = res.data?.content ?? [];
        this.totalPages = res.data?.totalPages ?? 0;
        this.loading = false;
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.loading = false;
        this.errorMessage = describeLoadError(err, 'Không thể tải thông báo.');
        this.cdr.markForCheck();
      }
    });

    this.badge.refresh();
  }

  markRead(notification: Notification): void {
    if (notification.read) return;
    this.http.markNotificationRead(notification.id).subscribe({
      next: (res) => {
        if (res.data) {
          this.notifications = this.notifications.map((n) =>
            n.id === res.data!.id ? res.data! : n
          );
        }
        this.badge.refresh();
        this.cdr.markForCheck();
      },
      error: () => {
        // Giữ nguyên trạng thái — thử lại sau.
      }
    });
  }

  markAllRead(): void {
    if (this.markAllBusy) return;
    this.markAllBusy = true;
    this.cdr.markForCheck();

    this.http.markAllNotificationsRead().subscribe({
      next: () => {
        this.markAllBusy = false;
        this.notifications = this.notifications.map((n) => ({ ...n, read: true }));
        this.badge.set(0);
        this.cdr.markForCheck();
      },
      error: () => {
        this.markAllBusy = false;
        this.cdr.markForCheck();
      }
    });
  }

  nextPage(): void {
    if (this.page + 1 >= this.totalPages) return;
    this.page += 1;
    this.loadNotifications();
  }

  prevPage(): void {
    if (this.page === 0) return;
    this.page -= 1;
    this.loadNotifications();
  }

  trackNotification(_index: number, notification: Notification): number {
    return notification.id;
  }
}
