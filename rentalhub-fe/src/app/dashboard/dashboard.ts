import { ChangeDetectionStrategy, Component, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { RouterLink } from '@angular/router';
import { Subject, interval, takeUntil } from 'rxjs';

import { UserProfile } from '../models/auth.model';
import { DashboardStats, OwnerStats, ReportStats } from '../models/stats.model';
import { AuthService } from '../services/auth.service';
import { HttpService } from '../services/http-service';
import { ToastService } from '../services/toast.service';
import { describeLoadError } from '../utils/http/api-error';
import { CaptureOriginDirective } from '../utils/navigation/capture-origin.directive';

const PRICE_FORMATTER = new Intl.NumberFormat('vi-VN');
/** Dashboard tự làm mới số liệu — badge/notice không cần reload trang. */
const REFRESH_INTERVAL_MS = 10000;

/** Các kỳ báo cáo dựng sẵn trên thanh lọc. */
export type PeriodPreset = 'TODAY' | 'LAST_7_DAYS' | 'THIS_MONTH' | 'LAST_MONTH' | 'THIS_QUARTER' | 'THIS_YEAR' | 'CUSTOM';

interface PeriodOption {
  key: PeriodPreset;
  label: string;
}

export const PERIOD_OPTIONS: ReadonlyArray<PeriodOption> = [
  { key: 'TODAY', label: 'Hôm nay' },
  { key: 'LAST_7_DAYS', label: '7 ngày' },
  { key: 'THIS_MONTH', label: 'Tháng này' },
  { key: 'LAST_MONTH', label: 'Tháng trước' },
  { key: 'THIS_QUARTER', label: 'Quý này' },
  { key: 'THIS_YEAR', label: 'Năm nay' }
];

/** Ngày dạng yyyy-MM-dd theo giờ địa phương (không lệch múi giờ). */
function toIsoDate(date: Date): string {
  const year = date.getFullYear();
  const month = `${date.getMonth() + 1}`.padStart(2, '0');
  const day = `${date.getDate()}`.padStart(2, '0');
  return `${year}-${month}-${day}`;
}

function formatIsoDate(iso: string): string {
  const [year, month, day] = iso.split('-');
  return day && month && year ? `${day}/${month}/${year}` : iso;
}

interface StatCard {
  label: string;
  value: string;
  hint: string;
  route?: string;
  tone: 'teal' | 'blue' | 'amber' | 'red' | 'green' | 'slate';
}

export interface AdminTool {
  label: string;
  hint: string;
  route?: string;
  queryParams?: Record<string, string>;
  action?: () => void;
  icon: string;
  isAction?: boolean;
}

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
  metric: 'M3 3v18h18M7 15v3M12 10v8M17 6v12',
  userAdd:
    'M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2M9 3a4 4 0 1 0 0 8 4 4 0 0 0 0-8M19 8v6M22 11h-6',
  lock:
    'M19 11H5a2 2 0 0 0-2 2v7a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7a2 2 0 0 0-2-2ZM7 11V7a5 5 0 0 1 10 0v4',
  check: 'M20 6 9 17l-5-5',
  eyeOff:
    'M9.88 9.88a3 3 0 1 0 4.24 4.24M10.73 5.08A10.43 10.43 0 0 1 12 5c7 0 10 7 10 7a13.16 13.16 0 0 1-1.67 2.68M6.61 6.61A13.526 13.526 0 0 0 2 12s3 7 10 7a9.74 9.74 0 0 0 5.39-1.61M2 2l20 20',
  sync:
    'M21 12a9 9 0 0 0-9-9 9.75 9.75 0 0 0-6.74 2.74L3 8M3 3v5h5M3 12a9 9 0 0 0 9 9 9.75 9.75 0 0 0 6.74-2.74L21 16M21 21v-5h-5',
  bell:
    'M18 8a6 6 0 0 0-12 0c0 7-3 9-3 9h18s-3-2-3-9M13.73 21a2 2 0 0 1-3.46 0'
} as const;

/**
 * Dashboard chuyên biệt phân hóa theo vai trò:
 * - Admin: Thống kê người dùng (chủ trọ, người thuê, tài khoản mới tháng này), kiểm duyệt tin, số liệu sàn.
 * - Chủ trọ: Thống kê dòng tiền (đã thu, công nợ), tổng số nhà trọ, tổng phòng, phòng trống/đã thuê, bài đăng, yêu cầu thuê.
 * 100% SỐ LIỆU ĐƯỢC LẤY TỪ HỆ THỐNG THẬT QUA API.
 */
@Component({
  selector: 'app-dashboard',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, CaptureOriginDirective],
  templateUrl: './dashboard.html',
  styleUrl: './dashboard.css'
})
export class DashboardComponent implements OnInit, OnDestroy {
  private readonly http = inject(HttpService);
  private readonly auth = inject(AuthService);
  private readonly toast = inject(ToastService);
  private readonly destroy$ = new Subject<void>();

  readonly reindexingAi = signal(false);

  readonly role: UserProfile['role'] = this.auth.getSession()?.user?.role ?? 'RENTER';
  readonly isAdmin = this.role === 'ADMIN';
  readonly userName: string = this.auth.getSession()?.user?.fullName?.trim() || 'bạn';

  readonly adminStats = signal<DashboardStats | null>(null);
  readonly ownerStats = signal<OwnerStats | null>(null);
  readonly loading = signal(true);
  readonly errorMessage = signal('');
  readonly lastUpdated = signal<Date | null>(null);

  /* ==================== KỲ BÁO CÁO (THÁNG / KHOẢNG NGÀY) ==================== */
  readonly periodOptions = PERIOD_OPTIONS;
  readonly periodPreset = signal<PeriodPreset>('THIS_MONTH');
  readonly periodFrom = signal<string>('');
  readonly periodTo = signal<string>('');
  readonly report = computed<ReportStats | null>(() =>
    (this.isAdmin ? this.adminStats()?.report : this.ownerStats()?.report) ?? null
  );

  /** Số liệu kỳ báo cáo; nếu API chưa trả về thì lùi về số luỹ kế. */
  readonly reportCollectedRaw = computed(
    () => this.report()?.collectedAmount ?? (this.isAdmin ? this.adminStats()?.payments?.collectedAmount : this.ownerStats()?.collectedPayments) ?? 0
  );
  readonly reportInvoicedRaw = computed(() => this.report()?.invoicedAmount ?? 0);
  readonly reportCollected = computed(() => this.money(this.reportCollectedRaw()));
  readonly reportInvoiced = computed(() => this.money(this.reportInvoicedRaw()));

  readonly reportNewContracts = computed(() => this.report()?.newContracts ?? 0);
  readonly reportNewRequests = computed(() => this.report()?.newRentalRequests ?? 0);
  readonly reportNewUsers = computed(() => this.report()?.newUsers ?? 0);
  readonly reportPreviousNewUsers = computed(() => this.report()?.previousNewUsers ?? 0);
  readonly reportUsersDelta = computed(() =>
    this.deltaPercent(this.reportNewUsers(), this.reportPreviousNewUsers())
  );

  /** Nhãn kỳ đang xem, ví dụ "01/11/2026 – 18/11/2026". */
  readonly periodLabel = computed(() => {
    const report = this.report();
    if (!report) return '';
    return `${formatIsoDate(report.period.from)} – ${formatIsoDate(report.period.to)}`;
  });

  /** Tỷ lệ thu trong kỳ = đã thu / phát sinh. */
  readonly reportCollectionRate = computed(() => {
    const collected = Number(this.reportCollectedRaw());
    const invoiced = Number(this.reportInvoicedRaw());
    if (invoiced <= 0) return collected > 0 ? 100 : 0;
    return Math.min(100, Math.round((collected / invoiced) * 100));
  });

  readonly reportCollectedDelta = computed(() =>
    this.deltaPercent(Number(this.reportCollectedRaw()), Number(this.report()?.previousCollectedAmount ?? 0))
  );
  readonly reportInvoicedDelta = computed(() =>
    this.deltaPercent(Number(this.reportInvoicedRaw()), Number(this.report()?.previousInvoicedAmount ?? 0))
  );
  readonly reportContractsDelta = computed(() =>
    this.deltaPercent(this.reportNewContracts(), Number(this.report()?.previousNewContracts ?? 0))
  );
  readonly reportRequestsDelta = computed(() =>
    this.deltaPercent(this.reportNewRequests(), Number(this.report()?.previousNewRentalRequests ?? 0))
  );

  /** Biểu đồ 12 tháng: chiều cao cột tính theo giá trị lớn nhất. */
  readonly monthlyChart = computed(() => {
    const points = this.report()?.monthlyRevenue ?? [];
    const max = points.reduce(
      (acc, point) => Math.max(acc, Number(point.collected), Number(point.invoiced)),
      0
    );
    return points.map((point) => ({
      month: point.month,
      label: `T${Number(point.month.slice(5, 7))}`,
      year: point.month.slice(0, 4),
      collected: Number(point.collected),
      invoiced: Number(point.invoiced),
      collectedLabel: this.money(Number(point.collected)),
      invoicedLabel: this.money(Number(point.invoiced)),
      collectedHeight: max > 0 ? Math.max(2, Math.round((Number(point.collected) / max) * 100)) : 0,
      invoicedHeight: max > 0 ? Math.max(2, Math.round((Number(point.invoiced) / max) * 100)) : 0
    }));
  });

  /** Chu vi vòng tròn donut SVG (r = 54 => C = 2 * PI * 54 = 339.292) */
  readonly donutCircumference = 339.292;

  /* ==================== OWNER COMPUTED METRICS (100% REAL) ==================== */
  readonly ownerCollectedRaw = computed(
    () => this.ownerStats()?.report?.collectedAmount ?? this.ownerStats()?.collectedPayments ?? 0
  );
  readonly ownerOutstandingRaw = computed(
    () => this.ownerStats()?.report?.outstandingAmount ?? this.ownerStats()?.outstandingInvoices ?? 0
  );
  readonly ownerCollected = computed(() => this.money(this.ownerCollectedRaw()));
  readonly ownerOutstanding = computed(() => this.money(this.ownerOutstandingRaw()));

  readonly ownerPendingRequests = computed(() => this.ownerStats()?.pendingRentalRequests ?? 0);
  readonly ownerActiveContracts = computed(() => this.ownerStats()?.activeContracts ?? 0);
  readonly ownerAvailableRooms = computed(() => this.ownerStats()?.availableRooms ?? 0);
  readonly ownerRentedRooms = computed(() => this.ownerStats()?.rentedRooms ?? 0);
  readonly ownerTotalRooms = computed(() => this.ownerStats()?.rooms ?? 0);
  readonly ownerHostels = computed(() => this.ownerStats()?.hostels ?? 0);
  readonly ownerPublishedListings = computed(() => this.ownerStats()?.publishedListings ?? 0);
  readonly ownerUnpublishedListings = computed(() => this.ownerStats()?.unpublishedListings ?? 0);
  readonly ownerTotalListings = computed(
    () => (this.ownerStats()?.publishedListings ?? 0) + (this.ownerStats()?.unpublishedListings ?? 0)
  );

  readonly ownerOccupancyPercent = computed(() => {
    const total = this.ownerTotalRooms();
    const rented = this.ownerRentedRooms();
    if (!total) return 0;
    return Math.min(100, Math.round((rented / total) * 100));
  });

  readonly ownerAvailablePercent = computed(() => {
    const total = this.ownerTotalRooms();
    const avail = this.ownerAvailableRooms();
    if (!total) return 0;
    return Math.min(100, Math.round((avail / total) * 100));
  });

  readonly ownerDonutOffset = computed(() => {
    const pct = this.ownerOccupancyPercent();
    return this.donutCircumference - (pct / 100) * this.donutCircumference;
  });

  readonly ownerCollectionRatePercent = computed(() => {
    const collected = Number(this.ownerCollectedRaw());
    const debt = Number(this.ownerOutstandingRaw());
    const total = collected + debt;
    if (total <= 0) return 100;
    return Math.min(100, Math.round((collected / total) * 100));
  });

  /* ==================== ADMIN COMPUTED METRICS (100% REAL) ==================== */
  readonly adminTotalUsers = computed(() => this.adminStats()?.users?.total ?? 0);
  readonly adminRenters = computed(() => this.adminStats()?.users?.renters ?? 0);
  readonly adminOwners = computed(() => this.adminStats()?.users?.owners ?? 0);
  readonly adminLockedUsers = computed(() => this.adminStats()?.users?.locked ?? 0);
  readonly adminActiveUsers = computed(() => this.adminStats()?.users?.active ?? 0);
  readonly adminAdmins = computed(() => this.adminStats()?.users?.admins ?? 0);
  readonly adminNewUsersThisMonth = computed(() => this.adminStats()?.users?.newThisMonth ?? 0);

  readonly adminRenterRatio = computed(() => {
    const total = this.adminTotalUsers();
    const renters = this.adminRenters();
    if (!total) return 0;
    return Math.min(100, Math.round((renters / total) * 100));
  });

  readonly adminOwnerRatio = computed(() => {
    const total = this.adminTotalUsers();
    const owners = this.adminOwners();
    if (!total) return 0;
    return Math.min(100, Math.round((owners / total) * 100));
  });

  readonly adminUserDonutOffset = computed(() => {
    const pct = this.adminRenterRatio();
    return this.donutCircumference - (pct / 100) * this.donutCircumference;
  });

  readonly adminPublishedListings = computed(() => this.adminStats()?.listings?.published ?? 0);
  readonly adminHiddenListings = computed(
    () => (this.adminStats()?.listings?.hidden ?? 0) + (this.adminStats()?.listings?.rejected ?? 0)
  );
  readonly adminTotalListings = computed(() => this.adminStats()?.listings?.total ?? 0);
  readonly adminPublishedListingRate = computed(() => {
    const total = this.adminTotalListings();
    const pub = this.adminPublishedListings();
    if (!total) return 100;
    return Math.min(100, Math.round((pub / total) * 100));
  });

  readonly adminActiveUserRate = computed(() => {
    const total = this.adminTotalUsers();
    const active = this.adminActiveUsers();
    if (!total) return 100;
    return Math.min(100, Math.round((active / total) * 100));
  });

  readonly adminTotalRooms = computed(() => this.adminStats()?.rooms?.total ?? 0);
  readonly adminRentedRooms = computed(() => this.adminStats()?.rooms?.rented ?? 0);
  readonly adminAvailableRooms = computed(() => this.adminStats()?.rooms?.available ?? 0);
  readonly adminRoomOccupancyRatio = computed(() => {
    const total = this.adminTotalRooms();
    const rented = this.adminRentedRooms();
    if (!total) return 0;
    return Math.min(100, Math.round((rented / total) * 100));
  });

  readonly adminActiveContracts = computed(() => this.adminStats()?.contracts?.active ?? 0);
  readonly adminTotalContracts = computed(() => this.adminStats()?.contracts?.total ?? 0);

  readonly adminCollectedRaw = computed(
    () => this.adminStats()?.report?.collectedAmount ?? this.adminStats()?.payments?.collectedAmount ?? 0
  );
  readonly adminOutstandingRaw = computed(
    () => this.adminStats()?.report?.outstandingAmount ?? this.adminStats()?.payments?.outstandingAmount ?? 0
  );
  readonly adminCollected = computed(() => this.money(this.adminCollectedRaw()));
  readonly adminOutstanding = computed(() => this.money(this.adminOutstandingRaw()));

  readonly adminPaidInvoices = computed(
    () => this.adminStats()?.report?.paidInvoices ?? this.adminStats()?.payments?.paidInvoices ?? 0
  );
  readonly adminUnpaidInvoices = computed(
    () => this.adminStats()?.report?.unpaidInvoices ?? this.adminStats()?.payments?.unpaidInvoices ?? 0
  );
  readonly adminOverdueInvoices = computed(
    () => this.adminStats()?.report?.overdueInvoices ?? this.adminStats()?.payments?.overdueInvoices ?? 0
  );
  readonly adminPendingInvoices = computed(() => this.adminStats()?.payments?.pendingInvoices ?? 0);

  readonly adminPaymentSuccessRate = computed(() => {
    const paid = this.adminPaidInvoices();
    const unpaid = this.adminUnpaidInvoices();
    const overdue = this.adminOverdueInvoices();
    const total = paid + unpaid + overdue;
    if (total <= 0) return 100;
    return Math.min(100, Math.round((paid / total) * 100));
  });

  /* ==================== FALLBACK CARDS ==================== */
  readonly cards = computed<StatCard[]>(() =>
    this.isAdmin ? this.buildAdminCards() : this.buildOwnerCards()
  );

  ngOnInit(): void {
    this.applyPreset('THIS_MONTH', false);
    this.loadStats();
    interval(REFRESH_INTERVAL_MS)
      .pipe(takeUntil(this.destroy$))
      .subscribe(() => { if (!document.hidden) this.loadStats(); });
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  /** Chọn nhanh một kỳ báo cáo dựng sẵn. */
  selectPeriod(preset: PeriodPreset): void {
    if (preset === 'CUSTOM') {
      this.periodPreset.set('CUSTOM');
      return;
    }
    this.applyPreset(preset, true);
  }

  onPeriodFromChange(value: string): void {
    this.periodFrom.set(value);
    this.periodPreset.set('CUSTOM');
    this.reloadIfRangeValid();
  }

  onPeriodToChange(value: string): void {
    this.periodTo.set(value);
    this.periodPreset.set('CUSTOM');
    this.reloadIfRangeValid();
  }

  private reloadIfRangeValid(): void {
    const from = this.periodFrom();
    const to = this.periodTo();
    if (!from || !to || from > to) return;
    this.loadStats();
  }

  private applyPreset(preset: PeriodPreset, reload: boolean): void {
    const range = this.buildRange(preset);
    this.periodPreset.set(preset);
    this.periodFrom.set(range.from);
    this.periodTo.set(range.to);
    if (reload) this.loadStats();
  }

  private buildRange(preset: PeriodPreset): { from: string; to: string } {
    const today = new Date();
    const todayIso = toIsoDate(today);

    switch (preset) {
      case 'TODAY':
        return { from: todayIso, to: todayIso };
      case 'LAST_7_DAYS': {
        const start = new Date(today);
        start.setDate(start.getDate() - 6);
        return { from: toIsoDate(start), to: todayIso };
      }
      case 'LAST_MONTH': {
        const start = new Date(today.getFullYear(), today.getMonth() - 1, 1);
        const end = new Date(today.getFullYear(), today.getMonth(), 0);
        return { from: toIsoDate(start), to: toIsoDate(end) };
      }
      case 'THIS_QUARTER': {
        const quarterStartMonth = Math.floor(today.getMonth() / 3) * 3;
        const start = new Date(today.getFullYear(), quarterStartMonth, 1);
        return { from: toIsoDate(start), to: todayIso };
      }
      case 'THIS_YEAR': {
        const start = new Date(today.getFullYear(), 0, 1);
        return { from: toIsoDate(start), to: todayIso };
      }
      case 'THIS_MONTH':
      default: {
        const start = new Date(today.getFullYear(), today.getMonth(), 1);
        return { from: toIsoDate(start), to: todayIso };
      }
    }
  }

  private deltaPercent(current: number, previous: number): number {
    if (previous <= 0) return current > 0 ? 100 : 0;
    return Math.round(((current - previous) / previous) * 100);
  }

  loadStats(): void {
    const from = this.periodFrom() || undefined;
    const to = this.periodTo() || undefined;
    if (this.isAdmin) {
      this.http.adminStats(from, to).subscribe({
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
      this.http.ownerStats(from, to).subscribe({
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

  reindexAi(): void {
    if (this.reindexingAi()) return;
    this.reindexingAi.set(true);
    this.http.reindexAiSearch().subscribe({
      next: (res) => {
        this.reindexingAi.set(false);
        const count = res.data ?? 0;
        this.toast.show(`Đã đồng bộ hoá thành công ${count} tài liệu vào chỉ mục AI!`);
      },
      error: () => {
        this.reindexingAi.set(false);
        this.toast.show('Không thể đồng bộ chỉ mục AI. Vui lòng thử lại sau.');
      }
    });
  }

  readonly adminTools: ReadonlyArray<AdminTool> = [
    {
      label: 'Tạo tài khoản người dùng',
      hint: 'Mở biểu mẫu thêm tài khoản mới ngay',
      route: '/admin/users',
      queryParams: { action: 'new' },
      icon: DASH_ICONS.userAdd
    },
    {
      label: 'Xử lý tài khoản bị khóa',
      hint: 'Xem xét và mở khóa tài khoản vi phạm',
      route: '/admin/users',
      queryParams: { status: 'LOCKED' },
      icon: DASH_ICONS.lock
    },
    {
      label: 'Duyệt tin đăng chờ',
      hint: 'Phê duyệt hoặc từ chối tin đăng mới từ chủ trọ',
      route: '/admin/posts',
      queryParams: { status: 'PENDING_REVIEW' },
      icon: DASH_ICONS.check
    },
    {
      label: 'Rà soát bài đăng bị ẩn',
      hint: 'Kiểm tra các tin vi phạm đang bị ẩn',
      route: '/admin/posts',
      queryParams: { status: 'HIDDEN' },
      icon: DASH_ICONS.eyeOff
    },
    {
      label: 'Đồng bộ chỉ mục AI Search',
      hint: 'Tái lập cơ sở dữ liệu cho chatbot AI',
      isAction: true,
      action: () => this.reindexAi(),
      icon: DASH_ICONS.sync
    },
    {
      label: 'Trung tâm thông báo',
      hint: 'Theo dõi thông báo và cảnh báo toàn sàn',
      route: '/notifications',
      icon: DASH_ICONS.bell
    }
  ];

  readonly ownerQuickLinks: ReadonlyArray<{ label: string; hint: string; route: string; icon: string }> = [
    { label: 'Quản lý trọ', hint: 'Quản lý phòng và nhà trọ cho thuê', route: '/owner/hostels', icon: DASH_ICONS.hostel },
    { label: 'Đăng tin cho thuê', hint: 'Đăng và chỉnh sửa tin phòng trọ', route: '/owner/listings', icon: DASH_ICONS.listings },
    { label: 'Duyệt yêu cầu thuê', hint: 'Xem các yêu cầu đang chờ bạn xử lý', route: '/rental-requests', icon: DASH_ICONS.requests },
    { label: 'Hóa đơn & Tiền phòng', hint: 'Thu tiền phòng và phí tiện ích định kỳ', route: '/invoices', icon: DASH_ICONS.invoice }
  ];

  get quickLinks(): ReadonlyArray<{ label: string; hint: string; route: string; icon: string }> {
    return this.ownerQuickLinks;
  }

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
        route: '/admin/posts',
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
        route: '/invoices',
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
