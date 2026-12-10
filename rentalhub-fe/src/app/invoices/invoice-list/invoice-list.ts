import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { RouterLink } from '@angular/router';

import { PageData } from '../../models/paging.model';
import {
  Invoice,
  InvoicePeriodOverview,
  InvoicePeriodRoom,
  InvoicePeriodRoomStatus,
  InvoiceStatus
} from '../../models/invoice.model';
import { DropdownComponent } from '../../components/dropdown/dropdown';
import { AuthService } from '../../services/auth.service';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { formatDateText } from '../../utils/display/date-format';
import {
  INVOICE_STATUS_FILTER_OPTIONS,
  invoiceOverdueDays,
  invoiceStatusLabel
} from '../../utils/display/invoice-display';
import { formatRoomPrice } from '../../utils/display/room-display';
import { describeLoadError } from '../../utils/http/api-error';
import { CaptureOriginDirective } from '../../utils/navigation/capture-origin.directive';
import { InvoiceCreateDialogComponent } from '../../components/invoice-create-dialog/invoice-create-dialog';

const PAGE_SIZE = 12;

/** Một nhà trọ trong bảng thu tiền: chứa các phòng kèm trạng thái của kỳ. */
interface CollectHostelGroup {
  hostelId: number;
  hostelName: string;
  rooms: InvoicePeriodRoom[];
  collectedRooms: number;
  outstandingTotal: number;
}

/** Thứ tự ưu tiên hiển thị: quá hạn lên đầu, đã thu xuống cuối. */
const STATUS_ORDER: Record<string, number> = {
  OVERDUE: 0,
  UNPAID: 1,
  NOT_CREATED: 2,
  PENDING_UTILITY: 3,
  CANCELLED: 4,
  PAID: 5
};

@Component({
  selector: 'app-invoice-list',
  imports: [RouterLink, DropdownComponent, CaptureOriginDirective, InvoiceCreateDialogComponent],
  styleUrls: ['../invoice-shared.css', './invoice-list.css'],
  templateUrl: './invoice-list.html'
})
export class InvoiceListComponent implements OnInit {
  invoices: Invoice[] = [];
  totalElements = 0;
  totalPages = 0;
  page = 0;

  /** Bảng thu tiền tháng của chủ trọ. */
  overview: InvoicePeriodOverview | null = null;
  overviewLoading = false;
  overviewError = '';
  payingRoomId: number | null = null;

  /** Phòng đang mở hộp thoại tạo hóa đơn (mở đè trên trang này, không điều hướng). */
  createInvoiceRoom: InvoicePeriodRoom | null = null;

  loading = true;
  errorMessage = '';
  statusFilter: InvoiceStatus | '' = '';
  isOwner = false;

  month: number;
  year: number;

  readonly statusOptions = INVOICE_STATUS_FILTER_OPTIONS;
  readonly statusLabel = invoiceStatusLabel;
  readonly dateText = formatDateText;
  readonly formatPrice = formatRoomPrice;
  readonly overdueDays = invoiceOverdueDays;

  private requestSeq = 0;
  private overviewSeq = 0;

  constructor(
    private http: HttpService,
    private auth: AuthService,
    private toast: ToastService,
    private cdr: ChangeDetectorRef
  ) {
    const today = new Date();
    this.month = today.getMonth() + 1;
    this.year = today.getFullYear();
  }

  ngOnInit(): void {
    this.isOwner = this.auth.getSession()?.user.role === 'OWNER';
    if (this.isOwner) {
      this.loadOverview();
    } else {
      this.loadInvoices();
    }
  }

  /* ==================== Bảng thu tiền theo tháng (OWNER) ==================== */

  get monthLabel(): string {
    return `Tháng ${this.month}/${this.year}`;
  }

  get isCurrentMonth(): boolean {
    const today = new Date();
    return this.month === today.getMonth() + 1 && this.year === today.getFullYear();
  }

  get canGoPreviousMonth(): boolean {
    return !this.overviewLoading;
  }

  /** Không cho xem tháng tương lai — chưa có dữ liệu gì để nhìn. */
  get canGoNextMonth(): boolean {
    return !this.overviewLoading && !this.isCurrentMonth;
  }

  previousMonth(): void {
    if (!this.canGoPreviousMonth) return;
    if (this.month === 1) {
      this.month = 12;
      this.year -= 1;
    } else {
      this.month -= 1;
    }
    this.loadOverview();
  }

  nextMonth(): void {
    if (!this.canGoNextMonth) return;
    if (this.month === 12) {
      this.month = 1;
      this.year += 1;
    } else {
      this.month += 1;
    }
    this.loadOverview();
  }

  goCurrentMonth(): void {
    if (this.isCurrentMonth) return;
    const today = new Date();
    this.month = today.getMonth() + 1;
    this.year = today.getFullYear();
    this.loadOverview();
  }

  /** Nhà trọ group từ bảng thu tiền; phòng quá hạn lên đầu, đã thu xuống cuối. */
  get overviewHostels(): CollectHostelGroup[] {
    if (!this.overview) return [];

    const map = new Map<number, CollectHostelGroup>();
    for (const room of this.overview.rooms) {
      let group = map.get(room.hostelId);
      if (!group) {
        group = {
          hostelId: room.hostelId,
          hostelName: room.hostelName,
          rooms: [],
          collectedRooms: 0,
          outstandingTotal: 0
        };
        map.set(room.hostelId, group);
      }
      group.rooms.push(room);
      if (room.status === 'PAID') {
        group.collectedRooms += 1;
      } else if (room.status === 'UNPAID' || room.status === 'OVERDUE') {
        const total = room.totalAmount ?? 0;
        group.outstandingTotal += total - (room.paidAmount ?? 0);
      }
    }

    const groups = [...map.values()];
    for (const group of groups) {
      group.rooms.sort(
        (a, b) =>
          (STATUS_ORDER[a.status] ?? 9) - (STATUS_ORDER[b.status] ?? 9) ||
          a.roomName.localeCompare(b.roomName, 'vi')
      );
    }
    groups.sort((a, b) =>
      a.hostelName.localeCompare(b.hostelName, 'vi')
    );
    return groups;
  }

  /** Nhãn trạng thái của một phòng trong bảng thu tiền. */
  periodStatusLabel(status: InvoicePeriodRoomStatus): string {
    switch (status) {
      case 'PAID': return 'Đã thu';
      case 'UNPAID': return 'Chưa thu';
      case 'OVERDUE': return 'Quá hạn';
      case 'PENDING_UTILITY': return 'Chờ chốt điện nước';
      case 'CANCELLED': return 'Đã hủy';
      case 'NOT_CREATED': return 'Chưa lập hóa đơn';
      default: return status;
    }
  }

  /** Chủ trọ đánh dấu phòng đã thu đủ tiền của kỳ. */
  markPaid(room: InvoicePeriodRoom): void {
    if (room.invoiceId == null || this.payingRoomId != null) return;
    this.payingRoomId = room.roomId;
    this.http.markInvoicePaid(room.invoiceId).subscribe({
      next: (res) => {
        this.payingRoomId = null;
        this.toast.show(res.message || `Đã thu tiền ${room.roomName}.`);
        this.loadOverview();
      },
      error: (err: HttpErrorResponse) => {
        this.payingRoomId = null;
        this.toast.show(
          describeLoadError(err, 'Không thể ghi nhận đã thu tiền. Vui lòng thử lại.')
        );
        this.cdr.markForCheck();
      }
    });
  }

  private loadOverview(): void {
    const requestSeq = ++this.overviewSeq;
    this.overviewLoading = true;
    this.overviewError = '';
    this.cdr.markForCheck();

    this.http.invoiceOverview(this.month, this.year).subscribe({
      next: (res) => {
        if (requestSeq !== this.overviewSeq) return;
        this.overviewLoading = false;
        this.overview = res.data ?? null;
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        if (requestSeq !== this.overviewSeq) return;
        this.overviewLoading = false;
        this.overview = null;
        this.overviewError = describeLoadError(
          err,
          'Không thể tải bảng thu tiền. Vui lòng thử lại.'
        );
        this.cdr.markForCheck();
      }
    });
  }

  /* ==================== Hộp thoại tạo hóa đơn (mở đè trên trang này) ==================== */

  /** "Mở từ đâu → đóng quay về đó": dialog mở đè trên trang Hóa đơn, đóng về đúng đây. */
  openCreateInvoice(room: InvoicePeriodRoom): void {
    this.createInvoiceRoom = room;
    this.cdr.markForCheck();
  }

  closeCreateInvoice(): void {
    this.createInvoiceRoom = null;
    this.cdr.markForCheck();
  }

  /** Tạo/xác nhận hóa đơn thành công: refresh bảng thu tiền của kỳ hiện tại. */
  onInvoiceCreatedFromDialog(result: { invoiceId: number | null }): void {
    this.createInvoiceRoom = null;
    this.loadOverview();
    this.cdr.markForCheck();
  }

  /* ==================== Danh sách hóa đơn (RENTER) ==================== */

  get pageLabel(): string {
    return `Trang ${this.page + 1} / ${Math.max(this.totalPages, 1)}`;
  }

  get canGoPrevious(): boolean {
    return this.page > 0 && !this.loading;
  }

  get canGoNext(): boolean {
    return this.page + 1 < this.totalPages && !this.loading;
  }

  /** Tiền có thể null (hóa đơn chờ điện nước chưa chốt tổng). */
  price(value: number | null): string {
    return value === null || value === undefined ? '—' : this.formatPrice(value);
  }

  selectStatus(status: InvoiceStatus | ''): void {
    if (this.statusFilter === status) return;

    this.statusFilter = status;
    this.page = 0;
    this.loadInvoices();
  }

  retry(): void {
    if (this.isOwner) {
      this.loadOverview();
    } else {
      this.loadInvoices();
    }
  }

  previousPage(): void {
    if (!this.canGoPrevious) return;
    this.page -= 1;
    this.loadInvoices();
  }

  nextPage(): void {
    if (!this.canGoNext) return;
    this.page += 1;
    this.loadInvoices();
  }

  private loadInvoices(): void {
    const requestSeq = ++this.requestSeq;
    this.loading = true;
    this.errorMessage = '';
    this.cdr.markForCheck();

    this.http
      .invoiceList({ page: this.page, size: PAGE_SIZE, status: this.statusFilter || null })
      .subscribe({
        next: (res) => {
          if (requestSeq !== this.requestSeq) return;

          this.loading = false;
          const data: PageData<Invoice> | undefined = res.data;
          this.invoices = data?.content ?? [];
          this.totalElements = data?.totalElements ?? 0;
          this.totalPages = data?.totalPages ?? 0;
          this.page = data?.page ?? this.page;
          this.cdr.markForCheck();
        },
        error: (err: HttpErrorResponse) => {
          if (requestSeq !== this.requestSeq) return;

          this.loading = false;
          this.invoices = [];
          this.totalElements = 0;
          this.totalPages = 0;
          this.errorMessage = describeLoadError(
            err,
            'Không thể tải danh sách hóa đơn. Vui lòng thử lại.'
          );
          this.cdr.markForCheck();
        }
      });
  }
}
