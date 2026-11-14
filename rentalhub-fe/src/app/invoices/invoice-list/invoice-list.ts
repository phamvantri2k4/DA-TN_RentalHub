import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { RouterLink } from '@angular/router';

import { PageData } from '../../models/paging.model';
import { Invoice, InvoiceDebtSummary, InvoiceStatus } from '../../models/invoice.model';
import { DropdownComponent } from '../../components/dropdown/dropdown';
import { AuthService } from '../../services/auth.service';
import { HttpService } from '../../services/http-service';
import { formatDateText } from '../../utils/display/date-format';
import {
  INVOICE_STATUS_FILTER_OPTIONS,
  invoiceOverdueDays,
  invoiceStatusLabel
} from '../../utils/display/invoice-display';
import { formatRoomPrice } from '../../utils/display/room-display';
import { describeLoadError } from '../../utils/http/api-error';

const PAGE_SIZE = 12;

/** Một group hóa đơn theo phòng — dùng cho bố cục "phòng → hóa đơn". */
interface InvoiceRoomGroup {
  roomId: number;
  roomName: string;
  hostelName: string;
  invoices: Invoice[];
}

/** Một group theo nhà trọ chứa nhiều phòng bên trong. */
interface InvoiceHostelGroup {
  hostelId: number;
  hostelName: string;
  rooms: InvoiceRoomGroup[];
}

@Component({
  selector: 'app-invoice-list',
  imports: [RouterLink, DropdownComponent],
  styleUrls: ['../invoice-shared.css', './invoice-list.css'],
  templateUrl: './invoice-list.html'
})
export class InvoiceListComponent implements OnInit {
  invoices: Invoice[] = [];
  totalElements = 0;
  totalPages = 0;
  page = 0;

  debts: InvoiceDebtSummary[] = [];

  loading = true;
  errorMessage = '';
  statusFilter: InvoiceStatus | '' = '';
  isOwner = false;

  readonly statusOptions = INVOICE_STATUS_FILTER_OPTIONS;
  readonly statusLabel = invoiceStatusLabel;
  readonly dateText = formatDateText;
  readonly formatPrice = formatRoomPrice;
  readonly overdueDays = invoiceOverdueDays;

  /** Hóa đơn group theo phòng — mỗi group là một card với các dòng hóa đơn bên trong. */
  get roomGroups(): InvoiceRoomGroup[] {
    const map = new Map<number, InvoiceRoomGroup>();

    for (const invoice of this.invoices) {
      let group = map.get(invoice.roomId);
      if (!group) {
        group = {
          roomId: invoice.roomId,
          roomName: invoice.roomName,
          hostelName: invoice.hostelName,
          invoices: []
        };
        map.set(invoice.roomId, group);
      }
      group.invoices.push(invoice);
    }

    // Sắp xếp group theo kỳ mới nhất; invoices trong group sắp xếp kỳ mới nhất trước.
    const groups = [...map.values()];
    for (const group of groups) {
      group.invoices.sort((a, b) =>
        b.periodYear - a.periodYear || b.periodMonth - a.periodMonth
      );
    }
    groups.sort((a, b) => {
      const lastA = a.invoices[0];
      const lastB = b.invoices[0];
      return (lastB?.periodYear ?? 0) - (lastA?.periodYear ?? 0)
        || (lastB?.periodMonth ?? 0) - (lastA?.periodMonth ?? 0);
    });

    return groups;
  }

  /**
   * Hóa đơn group 2 cấp: Trọ → Phòng → Hóa đơn.
   * Mỗi hostelGroup chứa các roomGroup; mỗi roomGroup chứa các invoice rows.
   */
  get hostelGroups(): InvoiceHostelGroup[] {
    // Build room groups first
    const roomMap = new Map<number, InvoiceRoomGroup>();
    for (const invoice of this.invoices) {
      let room = roomMap.get(invoice.roomId);
      if (!room) {
        room = {
          roomId: invoice.roomId,
          roomName: invoice.roomName,
          hostelName: invoice.hostelName,
          invoices: []
        };
        roomMap.set(invoice.roomId, room);
      }
      room.invoices.push(invoice);
    }
    // Sort invoices within each room
    for (const room of roomMap.values()) {
      room.invoices.sort((a, b) =>
        b.periodYear - a.periodYear || b.periodMonth - a.periodMonth
      );
    }

    // Group rooms by hostel (use hostelId via invoice)
    const hostelMap = new Map<number, InvoiceHostelGroup>();
    for (const invoice of this.invoices) {
      const hostelId = invoice.hostelId;
      if (!hostelMap.has(hostelId)) {
        hostelMap.set(hostelId, {
          hostelId,
          hostelName: invoice.hostelName,
          rooms: []
        });
      }
    }
    // Assign rooms to hostels (preserve insertion order per hostel)
    const assignedRooms = new Set<number>();
    for (const invoice of this.invoices) {
      if (!assignedRooms.has(invoice.roomId)) {
        assignedRooms.add(invoice.roomId);
        const hostelGroup = hostelMap.get(invoice.hostelId)!;
        const room = roomMap.get(invoice.roomId);
        if (room) hostelGroup.rooms.push(room);
      }
    }

    // Sort rooms within each hostel by newest invoice
    for (const hostel of hostelMap.values()) {
      hostel.rooms.sort((a, b) => {
        const ia = a.invoices[0];
        const ib = b.invoices[0];
        return (ib?.periodYear ?? 0) - (ia?.periodYear ?? 0)
          || (ib?.periodMonth ?? 0) - (ia?.periodMonth ?? 0);
      });
    }

    return [...hostelMap.values()];
  }

  /** Tổng tiền chưa PAID trong một hostelGroup — hiển thị ở header trọ. */
  hostelUnpaidTotal(hostel: InvoiceHostelGroup): number | null {
    let total = 0;
    for (const room of hostel.rooms) {
      for (const inv of room.invoices) {
        if (inv.status === 'UNPAID' || inv.status === 'OVERDUE') {
          total += inv.totalAmount ?? 0;
        }
      }
    }
    return total > 0 ? total : null;
  }

  /** Tổng tiền chưa PAID trong một group — hiển thị ở header room card. */
  groupUnpaidTotal(group: InvoiceRoomGroup): number | null {
    const unpaid = group.invoices.filter(
      (invoice) => invoice.status === 'UNPAID' || invoice.status === 'OVERDUE'
    );
    if (unpaid.length === 0) return null;
    return unpaid.reduce((sum, invoice) => sum + (invoice.totalAmount ?? 0), 0);
  }

  private requestSeq = 0;

  constructor(
    private http: HttpService,
    private auth: AuthService,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    this.isOwner = this.auth.getSession()?.user.role === 'OWNER';
    this.loadInvoices();
    if (this.isOwner) {
      this.loadDebts();
    }
  }

  /** Tổng nợ của tất cả phòng đang có hóa đơn quá hạn. */
  get debtTotalText(): string {
    return this.formatPrice(this.debts.reduce((sum, debt) => sum + debt.totalDue, 0));
  }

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
    this.loadInvoices();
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

  private loadDebts(): void {
    this.http.invoiceDebts().subscribe({
      next: (res) => {
        this.debts = res.data ?? [];
        this.cdr.markForCheck();
      },
      error: () => {
        // Lỗi tải công nợ không chặn danh sách hóa đơn chính.
        this.debts = [];
        this.cdr.markForCheck();
      }
    });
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
