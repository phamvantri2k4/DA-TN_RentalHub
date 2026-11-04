import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute, RouterLink } from '@angular/router';

import { ApiError } from '../../models/auth.model';
import { InvoiceDetail, InvoiceStatus } from '../../models/invoice.model';
import { HttpService } from '../../services/http-service';
import { formatDateTimeText } from '../../utils/display/date-format';
import { formatRoomPrice } from '../../utils/display/room-display';
import { describeLoadError } from '../../utils/http/api-error';
import { parsePositiveId } from '../../utils/route/route-id';

@Component({
  selector: 'app-invoice-detail',
  imports: [RouterLink],
  templateUrl: './invoice-detail.html',
  styleUrl: './invoice-detail.css'
})
export class InvoiceDetailComponent implements OnInit {
  invoice: InvoiceDetail | null = null;
  loading = true;
  errorMessage = '';
  errorCode = '';

  readonly formatDateTime = formatDateTimeText;

  private requestSeq = 0;

  constructor(
    private route: ActivatedRoute,
    private http: HttpService,
    private cdr: ChangeDetectorRef
  ) {}

  /** Tiền có thể null (hóa đơn chờ điện nước chưa chốt tổng). */
  price(value: number | null): string {
    return value === null || value === undefined ? '—' : formatRoomPrice(value);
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

  statusLabel(status: InvoiceStatus): string {
    switch (status) {
      case 'PENDING_UTILITY':
        return 'Chờ điện nước';
      case 'UNPAID':
        return 'Chưa thanh toán';
      case 'PAID':
        return 'Đã thanh toán';
      case 'OVERDUE':
        return 'Quá hạn';
      case 'CANCELLED':
        return 'Đã huỷ';
      default:
        return status;
    }
  }

  emailStatusLabel(status: string): string {
    switch (status) {
      case 'SENT':
        return 'Đã gửi email';
      case 'SENDING':
        return 'Đang gửi email';
      case 'FAILED':
        return 'Gửi email thất bại';
      case 'PENDING':
        return 'Chờ gửi email';
      case 'SKIPPED':
        return 'Bỏ qua email';
      default:
        return 'Chưa gửi email';
    }
  }

  retry(): void {
    const invoiceId = this.invoice?.id ?? parsePositiveId(this.route.snapshot.paramMap.get('invoiceId'));
    if (invoiceId === null) return;
    this.loadInvoice(invoiceId);
  }

  private loadInvoice(invoiceId: number): void {
    const requestSeq = ++this.requestSeq;
    this.loading = true;
    this.errorMessage = '';
    this.errorCode = '';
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
