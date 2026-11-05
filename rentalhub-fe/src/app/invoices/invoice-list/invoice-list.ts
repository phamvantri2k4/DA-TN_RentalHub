import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { RouterLink } from '@angular/router';

import { PageData } from '../../models/paging.model';
import { Invoice, InvoiceDebtSummary, InvoiceStatus } from '../../models/invoice.model';
import { DropdownComponent } from '../../components/dropdown/dropdown';
import { AuthService } from '../../services/auth.service';
import { HttpService } from '../../services/http-service';
import { formatDateTimeText } from '../../utils/display/date-format';
import {
  INVOICE_STATUS_FILTER_OPTIONS,
  invoiceOverdueDays,
  invoiceStatusLabel
} from '../../utils/display/invoice-display';
import { formatRoomPrice } from '../../utils/display/room-display';
import { describeLoadError } from '../../utils/http/api-error';

const PAGE_SIZE = 12;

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
  readonly dateText = formatDateTimeText;
  readonly formatPrice = formatRoomPrice;
  readonly overdueDays = invoiceOverdueDays;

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
