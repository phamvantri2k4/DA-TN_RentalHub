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

export interface UnifiedNotification {
  id: string;
  sourceType: 'RENTAL' | 'SYSTEM';
  title: string;
  subtitle: string;
  timestamp: number;
  read: boolean;
  statusLabel?: string;
  route?: string;
  appItem?: Notification;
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

  /** Số yêu cầu trả trọ đang chờ duyệt (người thuê) — badge mục Phòng thuê. */
  get rentalMoveOutCount(): number {
    return this.rentalBadge.moveOutCount();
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
    return Math.max(0, this.rentalUnreadCount + this.appUnreadCount - this.duplicateUnreadCount);
  }

  /** Thông báo hệ thống trùng với yêu cầu đang chờ (đã có mục riêng ở tab Yêu cầu). */
  private get duplicateUnreadCount(): number {
    if (this.pendingRequests.length === 0 || this.appNotifications.length === 0) {
      return 0;
    }
    const pendingIds = new Set(this.pendingRequests.map((request) => request.id));
    return this.appNotifications.filter(
      (notification) =>
        !notification.read &&
        notification.relatedType?.toUpperCase() === 'RENTAL_REQUEST' &&
        notification.relatedId != null &&
        pendingIds.has(notification.relatedId)
    ).length;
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
        { label: 'Quản lý trọ', route: '/owner/hostels' },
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
      { label: 'Phòng thuê', route: '/my-rooms', badge: this.rentalMoveOutCount },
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

  activeTab: 'ALL' | 'RENTAL' | 'SYSTEM' = 'ALL';

  /** Danh sách thông báo hợp nhất, luôn sắp xếp MỚI NHẤT LÊN ĐẦU. */
  get unifiedNotifications(): UnifiedNotification[] {
    const list: UnifiedNotification[] = [];

    for (const r of this.pendingRequests) {
      const isMoveOut = r.requestType === 'MOVE_OUT';
      const isViewing = r.requestType === 'VIEWING';
      list.push({
        id: `req-${r.id}`,
        sourceType: 'RENTAL',
        title: `${isMoveOut ? 'Yêu cầu trả trọ' : isViewing ? 'Yêu cầu xem phòng' : 'Yêu cầu thuê'}: ${r.roomName}`,
        subtitle: `${r.hostelName} · ${this.relativeTime(r.sentAt)}`,
        timestamp: r.sentAt ? new Date(r.sentAt).getTime() : 0,
        read: false,
        statusLabel: isMoveOut ? 'Chờ duyệt trả trọ' : 'Chờ xử lý',
        route: isMoveOut && this.user?.role === 'RENTER' ? '/my-rooms' : '/rental-requests'
      });
    }

    for (const n of this.appNotifications) {
      // Yêu cầu đang chờ đã có mục riêng; bỏ thông báo hệ thống trùng để không hiện hai lần.
      if (
        n.relatedType?.toUpperCase() === 'RENTAL_REQUEST' &&
        n.relatedId != null &&
        this.pendingRequests.some((request) => request.id === n.relatedId)
      ) {
        continue;
      }
      list.push({
        id: `app-${n.id}`,
        sourceType: n.relatedType?.toUpperCase() === 'RENTAL_REQUEST' ? 'RENTAL' : 'SYSTEM',
        title: n.message,
        subtitle: this.relativeTime(n.createdAt),
        timestamp: n.createdAt ? new Date(n.createdAt).getTime() : 0,
        read: n.read,
        appItem: n
      });
    }

    // Luôn sắp xếp MỚI NHẤT LÊN ĐẦU theo thời gian
    list.sort((a, b) => b.timestamp - a.timestamp);

    if (this.activeTab === 'RENTAL') {
      return list.filter((i) => i.sourceType === 'RENTAL');
    }
    if (this.activeTab === 'SYSTEM') {
      return list.filter((i) => i.sourceType === 'SYSTEM');
    }
    return list;
  }

  getNotificationRoute(item: UnifiedNotification): string[] | null {
    if (item.route) return [item.route];
    if (item.appItem?.relatedType && item.appItem?.relatedId) {
      const type = item.appItem.relatedType.toUpperCase();
      const id = item.appItem.relatedId;
      if (type === 'POST') return ['/posts', String(id)];
      if (type === 'RENTAL_REQUEST') {
        const appType = item.appItem.type.toUpperCase();
        if (
          this.user?.role === 'RENTER' &&
          (appType === 'MOVE_OUT_ACCEPTED' || appType === 'MOVE_OUT_REJECTED')
        ) {
          return ['/my-rooms'];
        }
        return ['/rental-requests'];
      }
      if (type === 'INVOICE') return ['/invoices'];
    }
    return null;
  }

  onNotificationClick(item: UnifiedNotification): void {
    if (item.sourceType === 'SYSTEM' && item.appItem) {
      this.markAppNotificationRead(item.appItem);
    }
    this.closeNotifications();
  }

  /** Đọc hết thông báo hệ thống; số yêu cầu đang chờ vẫn giữ nguyên đến khi được xử lý. */
  markAllRead(): void {
    if (this.appUnreadCount > 0) {
      this.markAllAppNotificationsRead();
    }
  }

  reloadAllNotifications(): void {
    this.loadNotifications();
    this.loadAppNotifications();
  }

  toggleNotifications(): void {
    this.notificationOpen = !this.notificationOpen;
    if (this.notificationOpen) {
      this.userMenuOpen = false;
      this.mobileNavOpen = false;
      this.loadNotifications();
      this.loadAppNotifications();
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
