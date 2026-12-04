import { ChangeDetectorRef, Component, OnDestroy, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';

import { ApiError } from '../../models/auth.model';
import {
  InvoiceDetail,
  InvoicePaymentMethod,
  InvoicePaymentRecord,
  InvoiceStatus,
  PaymentQr
} from '../../models/invoice.model';
import { AuthService } from '../../services/auth.service';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { OriginNavigationService } from '../../utils/navigation/origin-navigation.service';
import { formatDateText, formatDateTimeText } from '../../utils/display/date-format';
import { invoiceEmailStatusLabel, invoiceOverdueDays, invoiceStatusLabel, paymentMethodLabel, paymentRecordStatusLabel, PAYMENT_METHOD_OPTIONS } from '../../utils/display/invoice-display';
import { formatRoomPrice } from '../../utils/display/room-display';
import { describeLoadError } from '../../utils/http/api-error';
import { parsePositiveId } from '../../utils/route/route-id';

@Component({
  selector: 'app-invoice-detail',
  imports: [RouterLink, FormsModule],
  templateUrl: './invoice-detail.html',
  styleUrls: ['../invoice-shared.css', './invoice-detail.css']
})
export class InvoiceDetailComponent implements OnInit, OnDestroy {
  invoice: InvoiceDetail | null = null;
  loading = true;
  errorMessage = '';
  errorCode = '';

  isOwner = false;
  actionInProgress = false;
  actionErrorMessage = '';

  readonly formatDateTime = formatDateTimeText;
  readonly dateText = formatDateText;
  readonly statusLabel = invoiceStatusLabel;
  readonly emailStatusLabel = invoiceEmailStatusLabel;
  readonly overdueDays = invoiceOverdueDays;
  readonly paymentMethodOptions = PAYMENT_METHOD_OPTIONS;

  /** Form ghi nhận thanh toán (chỉ chủ trọ, hóa đơn UNPAID/OVERDUE). */
  showPaymentForm = false;
  paymentAmountText = '';
  paymentMethod: InvoicePaymentMethod = 'CASH';
  paymentDateText = '';
  paymentNote = '';
  paymentReferenceText = '';
  paymentFormError = '';
  paymentHistory: InvoicePaymentRecord[] = [];

  private requestSeq = 0;

  constructor(
    private route: ActivatedRoute,
    private http: HttpService,
    private auth: AuthService,
    private toast: ToastService,
    private cdr: ChangeDetectorRef,
    private originNav: OriginNavigationService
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

  /** Form ghi nhận thanh toán mở được khi hóa đơn chưa đủ tiền hoặc quá hạn. */
  canRecordPayment(): boolean {
    return this.canMarkPaid();
  }

  /** Số tiền còn nợ hiển thị trong form. */
  get remainingAmount(): number {
    return this.invoice?.remainingAmount ?? this.invoice?.totalAmount ?? 0;
  }

  /** QR thanh toán (VietQR) — chủ trọ hoặc người thuê đều xem được khi còn nợ. */
  paymentQr: PaymentQr | null = null;
  qrLoading = false;
  qrError = '';

  /** Trạng thái chờ xác nhận sau khi QR hiển thị: waiting → success. */
  qrAwaiting = false;
  qrSucceeded = false;
  private qrPollTimer: ReturnType<typeof setTimeout> | null = null;
  private static readonly QR_POLL_INTERVAL_MS = 5000;

  /** Có thể thanh toán bằng QR khi hóa đơn chưa đủ tiền / quá hạn. */
  canPayByQr(): boolean {
    const status = this.invoice?.status;
    return status === 'UNPAID' || status === 'OVERDUE';
  }

  /** Tải (hoặc làm mới) mã QR thanh toán của hóa đơn. */
  loadPaymentQr(): void {
    const invoiceId = this.invoice?.id;
    if (invoiceId === undefined || this.qrLoading) return;
    this.qrLoading = true;
    this.qrError = '';
    this.cdr.markForCheck();

    this.http.invoicePaymentQr(invoiceId).subscribe({
      next: (res) => {
        this.qrLoading = false;
        this.paymentQr = res.data ?? null;
        if (this.paymentQr) {
          this.startQrPolling(invoiceId);
        }
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.qrLoading = false;
        this.qrError = describeLoadError(
          err,
          'Không tải được mã QR thanh toán. Vui lòng thử lại.'
        );
        this.cdr.markForCheck();
      }
    });
  }

  /**
   * Khi QR đang hiển thị, tự hỏi lại trạng thái hóa đơn mỗi 5s: SePay
   * (poll backend) ghi nhận tiền vào là bill PAID → hiện dấu tích xanh.
   */
  private startQrPolling(invoiceId: number): void {
    this.stopQrPolling();
    this.qrAwaiting = true;
    this.qrSucceeded = false;
    const tick = (): void => {
      this.qrPollTimer = setTimeout(() => {
        this.http.invoiceDetail(invoiceId).subscribe({
          next: (res) => {
            if (res.data?.status === 'PAID') {
              this.qrAwaiting = false;
              this.qrSucceeded = true;
              this.invoice = res.data;
              this.loadPaymentHistory(invoiceId);
              this.cdr.markForCheck();
              return;
            }
            tick();
          },
          error: () => tick() // lỗi mạng tạm thời: vẫn tiếp tục chờ
        });
      }, InvoiceDetailComponent.QR_POLL_INTERVAL_MS);
    };
    tick();
  }

  private stopQrPolling(): void {
    if (this.qrPollTimer !== null) {
      clearTimeout(this.qrPollTimer);
      this.qrPollTimer = null;
    }
  }

  ngOnDestroy(): void {
    this.stopQrPolling();
  }

  get maxRemainingText(): string {
    return this.price(this.remainingAmount);
  }

  togglePaymentForm(): void {
    this.showPaymentForm = !this.showPaymentForm;
    this.paymentFormError = '';
    if (this.showPaymentForm && !this.paymentAmountText) {
      this.paymentAmountText = String(this.remainingAmount || '');
    }
    if (this.showPaymentForm && !this.paymentDateText) {
      this.paymentDateText = new Date().toISOString().slice(0, 10);
    }
    this.cdr.markForCheck();
  }

  selectPaymentMethod(value: string): void {
    this.paymentMethod = value as InvoicePaymentMethod;
  }

  /** Ghi nhận thanh toán: validate số tiền rồi gọi API. */
  submitPayment(): void {
    if (!this.invoice || this.actionInProgress) return;
    const invoiceId = this.invoice.id;

    const amount = Number(this.paymentAmountText);
    if (!Number.isFinite(amount) || amount <= 0) {
      this.paymentFormError = 'Vui lòng nhập số tiền hợp lệ lớn hơn 0.';
      this.cdr.markForCheck();
      return;
    }
    if (amount > this.remainingAmount + 0.001) {
      this.paymentFormError =
        `Số tiền vượt quá số tiền còn nợ (${this.maxRemainingText}).`;
      this.cdr.markForCheck();
      return;
    }
    if (this.paymentNote.length > 500) {
      this.paymentFormError = 'Ghi chú tối đa 500 ký tự.';
      this.cdr.markForCheck();
      return;
    }
    if (this.paymentReferenceText.length > 191) {
      this.paymentFormError = 'Mã tham chiếu giao dịch tối đa 191 ký tự.';
      this.cdr.markForCheck();
      return;
    }

    this.actionInProgress = true;
    this.paymentFormError = '';
    this.cdr.markForCheck();

    this.http
      .recordPayment(invoiceId, {
        amount,
        paymentMethod: this.paymentMethod,
        transactionDate: this.paymentDateText || null,
        note: this.paymentNote.trim() || null,
        transactionReference: this.paymentReferenceText.trim() || null
      })
      .subscribe({
        next: (res) => {
          this.actionInProgress = false;
          this.toast.show(res.message || 'Đã ghi nhận thanh toán.');
          this.resetPaymentForm();
          this.loadInvoice(invoiceId);
        },
        error: (err: HttpErrorResponse) => {
          this.actionInProgress = false;
          this.paymentFormError = describeLoadError(
            err,
            'Không ghi nhận được thanh toán. Vui lòng thử lại.'
          );
          this.cdr.markForCheck();
        }
      });
  }

  private resetPaymentForm(): void {
    this.showPaymentForm = false;
    this.paymentAmountText = '';
    this.paymentMethod = 'CASH';
    this.paymentDateText = '';
    this.paymentNote = '';
    this.paymentReferenceText = '';
    this.paymentFormError = '';
  }

  readonly paymentMethodLabel = paymentMethodLabel;
  readonly paymentStatusLabel = paymentRecordStatusLabel;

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

  /**
   * "Mở từ đâu → đóng quay về đó": trang nguồn được ghi nhận bởi directive
   * `appCaptureOrigin` trên link/nút mở chi tiết hóa đơn. Không có nguồn hợp lệ
   * (truy cập trực tiếp URL) thì fallback về danh sách hóa đơn.
   */
  get backLink(): string {
    return this.originNav.peekOrigin() ?? '/invoices';
  }

  get backLabel(): string {
    return this.backLink === '/invoices' ? 'Về danh sách hóa đơn' : 'Quay lại trang trước';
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
          this.cdr.markForCheck();
          return;
        }
        this.loadPaymentHistory(invoiceId);
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        if (requestSeq !== this.requestSeq) return;
        this.loading = false;
        this.invoice = null;
        this.paymentHistory = [];
        const body = err.error as ApiError | undefined;
        this.errorCode = body?.errorCode ?? '';
        this.errorMessage = describeLoadError(err, 'Không thể tải hóa đơn. Vui lòng thử lại.');
        this.cdr.markForCheck();
      }
    });
  }

  /** Lịch sử thanh toán hiển thị dưới phần thanh toán của chi tiết hóa đơn. */
  private loadPaymentHistory(invoiceId: number): void {
    this.http.invoicePaymentHistory(invoiceId).subscribe({
      next: (res) => {
        this.paymentHistory = res.data?.payments ?? [];
        this.cdr.markForCheck();
      },
      error: () => {
        // Lịch sử tải lỗi không chặn trang; chỉ là danh sách bổ sung.
        this.paymentHistory = [];
        this.cdr.markForCheck();
      }
    });
  }
}
