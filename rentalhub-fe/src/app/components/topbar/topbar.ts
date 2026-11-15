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
import { RouterLink, RouterLinkActive } from '@angular/router';
import { Subject } from 'rxjs';

import { AvatarComponent } from '../avatar/avatar';
import { UserMenuComponent } from '../user-menu/user-menu';
import { UserProfile } from '../../models/auth.model';
import { Notification } from '../../models/notification.model';
import { RentalRequest } from '../../models/rental-request.model';
import { HttpService } from '../../services/http-service';
import { ChatBadgeService } from '../../services/chat-badge.service';
import { NotificationBadgeService } from '../../services/notification-badge.service';
import { RentalRequestBadgeService } from '../../services/rental-request-badge.service';
import { formatRelativeTime } from '../../utils/display/date-format';
import { roleLabelOf } from '../../utils/display/user-display';

/** Số thông báo hiển thị trong panel. */
const NOTIFICATION_PANEL_SIZE = 5;

export interface TopbarNavItem {
  label: string;
  route: string;
  exact?: boolean;
  badge?: number;
}

@Component({
  selector: 'app-topbar',
  imports: [AvatarComponent, RouterLink, RouterLinkActive, UserMenuComponent],
  templateUrl: './topbar.html',
  styleUrl: './topbar.css'
})
export class TopbarComponent implements OnChanges, OnDestroy {
  @Input() user: UserProfile | null = null;

  @Output() sidebarToggle = new EventEmitter<void>();

  userMenuOpen = false;
  notificationOpen = false;
  mobileNavOpen = false;

  pendingRequests: RentalRequest[] = [];
  notificationLoading = false;
  notificationError = '';

  /* ---------- Thông báo ứng dụng (Feature 17) ---------- */
  appNotifications: Notification[] = [];
  appLoading = false;
  appError = '';

  /** Số chưa đọc lấy từ service dùng chung với sidebar — một nguồn duy nhất. */
  get appUnreadCount(): number {
    return this.badge.count();
  }

  /** Số yêu cầu thuê đang chờ xử lý (chủ trọ) — dùng chung với sidebar. */
  get rentalUnreadCount(): number {
    return this.rentalBadge.count();
  }

  /** Số tin nhắn chưa đọc */
  get chatUnreadCount(): number {
    return this.chatBadge.count();
  }

  readonly relativeTime = formatRelativeTime;

  private destroy$ = new Subject<void>();

  constructor(
    private http: HttpService,
    private cdr: ChangeDetectorRef,
    readonly badge: NotificationBadgeService,
    readonly rentalBadge: RentalRequestBadgeService,
    readonly chatBadge: ChatBadgeService
  ) {}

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

  /** Tổng mục cần chú ý: yêu cầu thuê đang chờ xử lý + thông báo ứng dụng chưa đọc. */
  get totalNotificationCount(): number {
    return this.rentalUnreadCount + this.appUnreadCount;
  }

  get navItems(): TopbarNavItem[] {
    if (!this.user) {
      return [
        { label: 'Trang chủ', route: '/', exact: true },
        { label: 'Bản đồ', route: '/ai-search' },
        { label: 'Giới thiệu', route: '/#features' }
      ];
    }

    if (this.user.role === 'OWNER') {
      return [
        { label: 'Tổng quan', route: '/dashboard', exact: true },
        { label: 'Nhà trọ của tôi', route: '/owner/hostels' },
        { label: 'Tin đăng', route: '/owner/listings' },
        { label: 'Yêu cầu thuê', route: '/rental-requests', badge: this.rentalUnreadCount },
        { label: 'Hóa đơn', route: '/invoices' }
      ];
    }

    if (this.user.role === 'ADMIN') {
      return [
        { label: 'Tổng quan', route: '/dashboard', exact: true },
        { label: 'Quản lý người dùng', route: '/admin/users' },
        { label: 'Hóa đơn', route: '/invoices' }
      ];
    }

    // Default: RENTER
    return [
      { label: 'Trang chủ', route: '/', exact: true },
      { label: 'Tìm phòng AI', route: '/ai-search' },
      { label: 'Yêu cầu thuê', route: '/rental-requests', badge: this.rentalUnreadCount },
      { label: 'Hóa đơn', route: '/invoices' },
      { label: 'Tin đã lưu', route: '/rooms/favorites' }
    ];
  }

  get brandRoute(): string {
    if (this.user?.role === 'ADMIN' || this.user?.role === 'OWNER') {
      return '/dashboard';
    }
    return '/';
  }

  toggleMobileNav(): void {
    this.mobileNavOpen = !this.mobileNavOpen;
    if (this.mobileNavOpen) {
      this.userMenuOpen = false;
      this.notificationOpen = false;
    }
  }

  closeMobileNav(): void {
    this.mobileNavOpen = false;
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (!changes['user']) return;

    this.pendingRequests = [];
    this.notificationError = '';

    if (this.user && (this.user.role === 'RENTER' || this.user.role === 'OWNER')) {
      this.loadNotifications();
    }

    if (this.user) {
      this.loadAppNotifications();
      this.badge.startPolling();
      this.badge.refresh();
      this.rentalBadge.startPolling();
      this.rentalBadge.refresh();
      this.chatBadge.startPolling();
      this.chatBadge.refresh();
    } else {
      this.badge.reset();
      this.badge.stopPolling();
      this.rentalBadge.reset();
      this.rentalBadge.stopPolling();
      this.chatBadge.reset();
      this.chatBadge.stopPolling();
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
      this.mobileNavOpen = false;
    }
  }

  closeUserMenu(): void {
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

    this.badge.refresh();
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
        this.badge.refresh();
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
        this.badge.set(0);
        this.cdr.markForCheck();
      },
      error: () => {
        // Bỏ qua — lần polling sau thử lại.
      }
    });
  }

  /** Đọc hết yêu cầu thuê — badge về 0; danh sách yêu cầu đang chờ vẫn còn. */
  markAllRentalRequestsRead(): void {
    this.rentalBadge.markAllRead();
  }

  toggleNotifications(): void {
    this.notificationOpen = !this.notificationOpen;
    if (this.notificationOpen) {
      this.userMenuOpen = false;
      this.mobileNavOpen = false;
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
    if (!target?.closest('.topbar-mobile-menu') && !target?.closest('.mobile-nav-toggle')) {
      this.closeMobileNav();
    }
  }

  @HostListener('document:keydown.escape')
  onEscape(): void {
    this.closeUserMenu();
    this.closeNotifications();
    this.closeMobileNav();
  }
}
