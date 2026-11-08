import {
  ChangeDetectorRef,
  Component,
  EventEmitter,
  HostListener,
  Input,
  OnDestroy,
  OnChanges,
  Output,
  SimpleChanges
} from '@angular/core';
import { RouterLink } from '@angular/router';
import { Subject, interval, takeUntil } from 'rxjs';

import { AvatarComponent } from '../avatar/avatar';
import { UserMenuComponent } from '../user-menu/user-menu';
import { UserProfile } from '../../models/auth.model';
import { Notification } from '../../models/notification.model';
import { RentalRequest } from '../../models/rental-request.model';
import { HttpService } from '../../services/http-service';
import { formatRelativeTime } from '../../utils/display/date-format';
import { roleLabelOf } from '../../utils/display/user-display';

/** Chu kỳ polling số thông báo chưa đọc — badge cập nhật liền không cần reload. */
const NOTIFICATION_POLL_MS = 6000;
/** Số thông báo hiển thị trong panel. */
const NOTIFICATION_PANEL_SIZE = 5;

@Component({
  selector: 'app-topbar',
  imports: [AvatarComponent, RouterLink, UserMenuComponent],
  templateUrl: './topbar.html',
  styleUrl: './topbar.css'
})
export class TopbarComponent implements OnChanges, OnDestroy {
  @Input() user: UserProfile | null = null;

  @Output() sidebarToggle = new EventEmitter<void>();

  userMenuOpen = false;
  notificationOpen = false;

  pendingRequests: RentalRequest[] = [];
  pendingCount = 0;
  notificationLoading = false;
  notificationError = '';

  /* ---------- Thông báo ứng dụng (Feature 17) ---------- */
  appNotifications: Notification[] = [];
  appUnreadCount = 0;
  appLoading = false;
  appError = '';

  readonly relativeTime = formatRelativeTime;

  private destroy$ = new Subject<void>();

  constructor(
    private http: HttpService,
    private cdr: ChangeDetectorRef
  ) {
    // Polling số thông báo chưa đọc: badge trên bell cập nhật liền, không cần reload page.
    interval(NOTIFICATION_POLL_MS)
      .pipe(takeUntil(this.destroy$))
      .subscribe(() => this.pollUnreadCount());
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  get roleLabel(): string {
    return this.user ? roleLabelOf(this.user.role) : '';
  }

  get notificationTitle(): string {
    return this.user?.role === 'OWNER' ? 'Yêu cầu gửi đến bạn' : 'Yêu cầu bạn đã gửi';
  }

  /** Tổng số mục chưa đọc trên badge: yêu cầu thuê PENDING + thông báo ứng dụng. */
  get totalNotificationCount(): number {
    return this.pendingCount + this.appUnreadCount;
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (!changes['user']) return;

    this.pendingRequests = [];
    this.pendingCount = 0;
    this.notificationError = '';

    if (this.user && (this.user.role === 'RENTER' || this.user.role === 'OWNER')) {
      this.loadNotifications();
    }

    if (this.user) {
      this.loadAppNotifications();
    }
  }

  loadNotifications(): void {
    if (!this.user || (this.user.role !== 'RENTER' && this.user.role !== 'OWNER')) return;

    this.notificationLoading = true;
    this.notificationError = '';
    this.cdr.markForCheck();

    this.http.rentalRequests(0, 3, 'PENDING').subscribe({
      next: (res) => {
        this.notificationLoading = false;
        this.pendingRequests = res.data?.content ?? [];
        this.pendingCount = res.data?.totalElements ?? 0;
        this.cdr.markForCheck();
      },
      error: () => {
        this.notificationLoading = false;
        this.notificationError = 'Không thể tải thông báo. Vui lòng thử lại.';
        this.cdr.markForCheck();
      }
    });
  }

  toggleUserMenu(): void {
    this.userMenuOpen = !this.userMenuOpen;
    if (this.userMenuOpen) {
      this.notificationOpen = false;
    }
  }  closeUserMenu(): void {
    this.userMenuOpen = false;
  }

  /* ---------- Thông báo ứng dụng (Feature 17) ---------- */

  /** Tải danh sách thông báo + số chưa đọc; gọi khi mở panel và lúc khởi tạo user. */
  loadAppNotifications(): void {
    if (!this.user) return;

    this.appLoading = true;
    this.appError = '';
    this.cdr.markForCheck();

    this.http.notifications(0, NOTIFICATION_PANEL_SIZE).subscribe({
      next: (res) => {
        this.appLoading = false;
        this.appNotifications = res.data?.content ?? [];
        this.cdr.markForCheck();
      },
      error: () => {
        this.appLoading = false;
        this.appError = 'Không thể tải thông báo.';
        this.cdr.markForCheck();
      }
    });

    this.refreshUnreadCount();
  }

  /** Polling nhẹ: chỉ gọi unread-count — badge cập nhật không reload page. */
  private pollUnreadCount(): void {
    if (!this.user) return;
    this.refreshUnreadCount();
  }

  private refreshUnreadCount(): void {
    this.http.notificationUnreadCount().subscribe({
      next: (res) => {
        this.appUnreadCount = res.data ?? 0;
        this.cdr.markForCheck();
      },
      error: () => {
        // Polling lỗi tạm thời bỏ qua — lần sau sẽ thử lại.
      }
    });
  }

  markAppNotificationRead(notification: Notification): void {
    if (notification.read) return;
    this.http.markNotificationRead(notification.id).subscribe({
      next: (res) => {
        if (res.data) {
          this.appNotifications = this.appNotifications.map((n) =>
            n.id === res.data!.id ? res.data! : n
          );
        }
        this.refreshUnreadCount();
        this.cdr.markForCheck();
      },
      error: () => {
        // Giữ nguyên trạng thái — lần polling sau thử lại.
      }
    });
  }

  markAllAppNotificationsRead(): void {
    this.http.markAllNotificationsRead().subscribe({
      next: () => {
        this.appNotifications = this.appNotifications.map((n) => ({ ...n, read: true }));
        this.appUnreadCount = 0;
        this.cdr.markForCheck();
      },
      error: () => {
        // Bỏ qua — lần polling sau thử lại.
      }
    });
  }

  toggleNotifications(): void {
    this.notificationOpen = !this.notificationOpen;
    if (this.notificationOpen) {
      this.userMenuOpen = false;
      this.loadNotifications();
    }
  }

  closeNotifications(): void {
    this.notificationOpen = false;
  }

  @HostListener('document:click', ['$event'])
  onDocumentClick(event: MouseEvent): void {
    const target = event.target as Element | null;
    if (!target?.closest('.topbar-user')) {
      this.closeUserMenu();
    }
    if (!target?.closest('.topbar-notifications')) {
      this.closeNotifications();
    }
  }

  @HostListener('document:keydown.escape')
  onEscape(): void {
    this.closeUserMenu();
    this.closeNotifications();
  }
}
