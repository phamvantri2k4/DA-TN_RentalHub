import { ChangeDetectionStrategy, Component, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { RouterLink } from '@angular/router';
import { Subject, interval, takeUntil } from 'rxjs';

import { UserProfile } from '../models/auth.model';
import { DashboardStats, OwnerStats } from '../models/stats.model';
import { AuthService } from '../services/auth.service';
import { HttpService } from '../services/http-service';
import { describeLoadError } from '../utils/http/api-error';

const PRICE_FORMATTER = new Intl.NumberFormat('vi-VN');
/** Dashboard tự làm mới số liệu — badge/notice không cần reload trang. */
const REFRESH_INTERVAL_MS = 10000;

interface StatCard {
  label: string;
  value: string;
  hint: string;
  route?: string;
  tone: 'teal' | 'blue' | 'amber' | 'red' | 'green' | 'slate';
}

/** Đường dẫn SVG (nhiều subpath trong một thuộc tính d) cho thẻ số liệu và thao tác nhanh. */
const DASH_ICONS = {
  users:
    'M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2M9 3a4 4 0 1 0 0 8 4 4 0 0 0 0-8M22 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75',
  hostel: 'M3 21h18M5 21V7l8-4v18M19 21V11l-6-4M9 9h.01M9 13h.01M9 17h.01',
  listings: 'M8 6h13M8 12h13M8 18h13M3 6h.01M3 12h.01M3 18h.01',
  contract:
    'M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8ZM14 2v6h6M9 13h6M9 17h6',
  collected: 'm3 17 6-6 4 4 8-8M21 7v6h-6',
  debt: 'M12 9v4M12 17h.01M10.3 3.9 1.8 18a2 2 0 0 0 1.7 3h17a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0Z',
  requests:
    'M22 12h-6l-2 3h-4l-2-3H2M5.45 5.11 2 12v6a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-6l-3.45-6.89A2 2 0 0 0 16.76 4H7.24a2 2 0 0 0-1.79 1.11Z',
  invoice:
    'M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8ZM14 2v6h6M9 13h6M9 17h6',
  metric: 'M3 3v18h18M7 15v3M12 10v8M17 6v12'
} as const;


/**
 * Dashboard tổng quan: ADMIN xem thống kê toàn hệ thống, OWNER xem thống kê
 * của riêng mình. Số liệu tự làm mới định kỳ mà không cần tải lại trang.
 */
@Component({
  selector: 'app-dashboard',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink],
  templateUrl: './dashboard.html',
  styleUrl: './dashboard.css'
})
export class DashboardComponent implements OnInit, OnDestroy {
  private readonly http = inject(HttpService);
  private readonly auth = inject(AuthService);
  private readonly destroy$ = new Subject<void>();

  readonly role: UserProfile['role'] = this.auth.getSession()?.user?.role ?? 'RENTER';
  readonly isAdmin = this.role === 'ADMIN';
  readonly userName: string = this.auth.getSession()?.user?.fullName?.trim() || 'bạn';

  readonly adminStats = signal<DashboardStats | null>(null);
  readonly ownerStats = signal<OwnerStats | null>(null);
  readonly loading = signal(true);
  readonly errorMessage = signal('');
  readonly lastUpdated = signal<Date | null>(null);

  readonly cards = computed<StatCard[]>(() =>
    this.isAdmin ? this.buildAdminCards() : this.buildOwnerCards()
  );

  ngOnInit(): void {
    this.loadStats();
    interval(REFRESH_INTERVAL_MS)
      .pipe(takeUntil(this.destroy$))
      .subscribe(() => this.loadStats());
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  loadStats(): void {
    if (this.isAdmin) {
      this.http.adminStats().subscribe({
        next: (res) => {
          this.adminStats.set(res.data ?? null);
          this.loading.set(false);
          this.errorMessage.set('');
          this.lastUpdated.set(new Date());
        },
        error: (err: HttpErrorResponse) => {
          this.loading.set(false);
          this.errorMessage.set(describeLoadError(err, 'Không thể tải thống kê.'));
        }
      });
    } else {
      this.http.ownerStats().subscribe({
        next: (res) => {
          this.ownerStats.set(res.data ?? null);
          this.loading.set(false);
          this.errorMessage.set('');
          this.lastUpdated.set(new Date());
        },
        error: (err: HttpErrorResponse) => {
          this.loading.set(false);
          this.errorMessage.set(describeLoadError(err, 'Không thể tải thống kê.'));
        }
      });
    }
  }

  money(value: number | null | undefined): string {
    if (value === null || value === undefined) return '0 đ';
    return `${PRICE_FORMATTER.format(value)} đ`;
  }

  readonly roleLabel = this.isAdmin ? 'Quản trị viên' : 'Chủ trọ';

  /** Liên kết thao tác nhanh theo vai trò — chỉ trỏ tới các route đã tồn tại. */
  readonly quickLinks: ReadonlyArray<{ label: string; hint: string; route: string; icon: string }> =
    this.isAdmin
      ? [
          { label: 'Quản lý người dùng', hint: 'Duyệt và khoá tài khoản', route: '/admin/users', icon: DASH_ICONS.users },
          { label: 'Hóa đơn toàn hệ thống', hint: 'Theo dõi thanh toán', route: '/invoices', icon: DASH_ICONS.invoice }
        ]
      : [
          { label: 'Nhà trọ của tôi', hint: 'Phòng và nhà trọ đang quản lý', route: '/owner/hostels', icon: DASH_ICONS.hostel },
          { label: 'Tin đăng', hint: 'Đăng và chỉnh sửa tin cho thuê', route: '/owner/listings', icon: DASH_ICONS.listings },
          { label: 'Yêu cầu thuê', hint: 'Duyệt yêu cầu đang chờ', route: '/rental-requests', icon: DASH_ICONS.requests },
          { label: 'Hóa đơn', hint: 'Thu tiền phòng và tiện ích', route: '/invoices', icon: DASH_ICONS.invoice }
        ];

  /** Biểu tượng riêng cho từng thẻ số liệu (khớp theo nhãn hiển thị). */
  iconFor(label: string): string {
    switch (label) {
      case 'Người dùng':
        return DASH_ICONS.users;
      case 'Phòng':
      case 'Nhà trọ':
        return DASH_ICONS.hostel;
      case 'Tin đăng':
        return DASH_ICONS.listings;
      case 'Hợp đồng':
      case 'Hợp đồng hiệu lực':
        return DASH_ICONS.contract;
      case 'Đã thu':
        return DASH_ICONS.collected;
      case 'Công nợ':
        return DASH_ICONS.debt;
      case 'Yêu cầu chờ xử lý':
        return DASH_ICONS.requests;
      default:
        return DASH_ICONS.metric;
    }
  }

  private buildAdminCards(): StatCard[] {
    const stats = this.adminStats();
    if (!stats) return [];

    return [
      {
        label: 'Người dùng',
        value: String(stats.users.total),
        hint: `${stats.users.renters} người thuê · ${stats.users.owners} chủ trọ · ${stats.users.locked} bị khóa`,
        route: '/admin/users',
        tone: 'teal'
      },
      {
        label: 'Phòng',
        value: String(stats.rooms.total),
        hint: `${stats.rooms.available} trống · ${stats.rooms.rented} đã thuê · ${stats.rooms.unavailable} ngừng cho thuê`,
        tone: 'blue'
      },
      {
        label: 'Tin đăng',
        value: String(stats.listings.total),
        hint: `${stats.listings.published} đang hiển thị · ${stats.listings.pendingReview} chờ duyệt · ${stats.listings.hidden} bị ẩn`,
        tone: 'green'
      },
      {
        label: 'Hợp đồng',
        value: String(stats.contracts.total),
        hint: `${stats.contracts.active} đang hiệu lực · ${stats.contracts.completed} hoàn tất · ${stats.contracts.terminated} chấm dứt`,
        tone: 'slate'
      },
      {
        label: 'Đã thu',
        value: this.money(stats.payments.collectedAmount),
        hint: `${stats.payments.paidInvoices} hóa đơn đã trả · ${stats.payments.unpaidInvoices} chưa trả`,
        route: '/invoices',
        tone: 'green'
      },
      {
        label: 'Công nợ',
        value: this.money(stats.payments.outstandingAmount),
        hint: `${stats.payments.overdueInvoices} hóa đơn quá hạn · ${stats.payments.pendingInvoices} chờ chỉ số`,
        route: '/invoices',
        tone: 'amber'
      }
    ];
  }

  private buildOwnerCards(): StatCard[] {
    const stats = this.ownerStats();
    if (!stats) return [];

    return [
      {
        label: 'Nhà trọ',
        value: String(stats.hostels),
        hint: `${stats.rooms} phòng · ${stats.availableRooms} trống · ${stats.rentedRooms} đã thuê`,
        route: '/owner/hostels',
        tone: 'teal'
      },
      {
        label: 'Tin đăng',
        value: String(stats.publishedListings + stats.unpublishedListings),
        hint: `${stats.publishedListings} đang hiển thị · ${stats.unpublishedListings} chưa hiển thị`,
        route: '/owner/listings',
        tone: 'green'
      },
      {
        label: 'Yêu cầu chờ xử lý',
        value: String(stats.pendingRentalRequests),
        hint: 'Yêu cầu thuê / trả phòng đang đợi bạn duyệt',
        route: '/rental-requests',
        tone: 'amber'
      },
      {
        label: 'Hợp đồng hiệu lực',
        value: String(stats.activeContracts),
        hint: 'Số phòng đang có người thuê theo hợp đồng',
        tone: 'blue'
      },
      {
        label: 'Đã thu',
        value: this.money(stats.collectedPayments),
        hint: 'Tổng tiền phòng + tiện ích đã nhận thành công',
        route: '/invoices',
        tone: 'green'
      },
      {
        label: 'Công nợ',
        value: this.money(stats.outstandingInvoices),
        hint: 'Hóa đơn chưa thanh toán và quá hạn cần đòi',
        route: '/invoices',
        tone: 'red'
      }
    ];
  }
}
