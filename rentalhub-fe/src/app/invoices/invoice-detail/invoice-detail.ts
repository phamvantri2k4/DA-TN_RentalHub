import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute, RouterLink } from '@angular/router';

import { ApiError } from '../../models/auth.model';
import { InvoiceDetail, InvoiceStatus } from '../../models/invoice.model';
import { AuthService } from '../../services/auth.service';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { formatDateTimeText } from '../../utils/display/date-format';
import { invoiceEmailStatusLabel, invoiceOverdueDays, invoiceStatusLabel } from '../../utils/display/invoice-display';
import { formatRoomPrice } from '../../utils/display/room-display';
import { describeLoadError } from '../../utils/http/api-error';
import { parsePositiveId } from '../../utils/route/route-id';

@Component({
  selector: 'app-invoice-detail',
  imports: [RouterLink],
  templateUrl: './invoice-detail.html',
  styleUrls: ['../invoice-shared.css', './invoice-detail.css']
})
export class InvoiceDetailComponent implements OnInit {
  invoice: InvoiceDetail | null = null;
  loading = true;
  errorMessage = '';
  errorCode = '';

  isOwner = false;
  actionInProgress = false;
  actionErrorMessage = '';

  readonly formatDateTime = formatDateTimeText;
  readonly statusLabel = invoiceStatusLabel;
  readonly emailStatusLabel = invoiceEmailStatusLabel;
  readonly overdueDays = invoiceOverdueDays;

  private requestSeq = 0;

  constructor(
    private route: ActivatedRoute,
    private http: HttpService,
    private auth: AuthService,
    private toast: ToastService,
    private cdr: ChangeDetectorRef
  ) {
    this.isOwner = this.auth.getSession()?.user?.role === 'OWNER';
  }

  /** Tiền có thể null (hóa đơn chờ điện nước chưa chốt tổng). */
  price(value: number | null): string {
    return value === null || value === undefined ? '—' : formatRoomPrice(value);
  }

  /** Chủ trọ đánh dấu đã thanh toán khi hóa đơn chưa thanh toán hoặc quá hạn. */
  canMarkPaid(): boolean {
    const status = this.invoice?.status;
    return this.isOwner && (status === 'UNPAID' || status === 'OVERDUE');
  }

  /** Chủ trọ huỷ hóa đơn chưa thanh toán (kể cả đang chờ điện nước). */
  canCancel(): boolean {
    const status = this.invoice?.status;
    return this.isOwner
      && (status === 'PENDING_UTILITY' || status === 'UNPAID' || status === 'OVERDUE');
  }

  ngOnInit(): void {
    const invoiceId = parsePositiveId(this.route.snapshot.paramMap.get('invoiceId'));
    if (invoiceId === null) {
      this.loading = false;
      this.errorMessage = 'Mã hóa đơn không hợp lệ.';
      this.errorCode = 'INVALID_ROUTE';
      this.cdr.markForCheck();
      return;
    }
    this.loadInvoice(invoiceId);
  }

  retry(): void {
    const invoiceId = this.invoice?.id ?? parsePositiveId(this.route.snapshot.paramMap.get('invoiceId'));
    if (invoiceId === null) return;
    this.loadInvoice(invoiceId);
  }

  markPaid(): void {
    const invoiceId = this.invoice?.id;
    if (invoiceId === undefined || this.actionInProgress) return;
    this.runAction(this.http.markInvoicePaid(invoiceId));
  }

  cancel(): void {
    const invoiceId = this.invoice?.id;
    if (invoiceId === undefined || this.actionInProgress) return;
    this.runAction(this.http.cancelInvoice(invoiceId));
  }

  /** Chạy thao tác đổi trạng thái rồi cập nhật lại hóa đơn theo phản hồi. */
  private runAction(request: ReturnType<HttpService['markInvoicePaid']>): void {
    this.actionInProgress = true;
    this.actionErrorMessage = '';
    this.cdr.markForCheck();

    const requestSeq = this.requestSeq;
    request.subscribe({
      next: (res) => {
        if (requestSeq !== this.requestSeq) return;
        this.actionInProgress = false;
        if (res.data) {
          this.invoice = res.data;
        }
        this.toast.show(res.message || 'Đã cập nhật hóa đơn.');
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        if (requestSeq !== this.requestSeq) return;
        this.actionInProgress = false;
        this.actionErrorMessage = describeLoadError(
          err,
          'Không cập nhật được hóa đơn. Vui lòng thử lại.'
        );
        this.cdr.markForCheck();
      }
    });
  }

  private loadInvoice(invoiceId: number): void {
    const requestSeq = ++this.requestSeq;
    this.loading = true;
    this.errorMessage = '';
    this.errorCode = '';
    this.actionErrorMessage = '';
    this.cdr.markForCheck();

    this.http.invoiceDetail(invoiceId).subscribe({
      next: (res) => {
        if (requestSeq !== this.requestSeq) return;
        this.loading = false;
        this.invoice = res.data ?? null;
        if (!this.invoice) {
          this.errorMessage = 'Không tìm thấy hóa đơn.';
          this.errorCode = 'INVOICE_NOT_FOUND';
        }
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        if (requestSeq !== this.requestSeq) return;
        this.loading = false;
        this.invoice = null;
        const body = err.error as ApiError | undefined;
        this.errorCode = body?.errorCode ?? '';
        this.errorMessage = describeLoadError(err, 'Không thể tải hóa đơn. Vui lòng thử lại.');
        this.cdr.markForCheck();
      }
    });
  }
}
