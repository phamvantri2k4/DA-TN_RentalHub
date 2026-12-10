import { ChangeDetectorRef, Component, HostListener, OnDestroy, OnInit, inject, input, output } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { Subject, switchMap, takeUntil } from 'rxjs';

import { ApiError, ApiSuccess } from '../../models/auth.model';
import {
  CreateInvoiceRequest,
  Invoice,
  InvoiceContext,
} from '../../models/invoice.model';
import { CalculateUtilityBillRequest, UtilityBill } from '../../models/room.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { describeLoadError } from '../../utils/http/api-error';
import { formatRoomPrice } from '../../utils/display/room-display';

/** Form tạo hóa đơn trong dialog. */
interface InvoiceCreateForm {
  periodMonth: number;
  periodYear: number;
  note: string;
}

/** Form nhập điện nước tùy chọn trong dialog. */
interface InvoiceUtilityForm {
  previousElectricityIndex: string;
  currentElectricityIndex: string;
  electricityUnitPrice: string;
  waterUnitPrice: string;
}

/**
 * Hộp thoại tạo hóa đơn tháng — dùng chung.
 *
 * "Mở từ đâu → đóng quay về đó": dialog mở đè trên trang gọi nó
 * (Trang Hóa đơn, Chi tiết phòng...) và đóng/X/Hủy chỉ phát sự kiện
 * `closed` — trang gọi tự quyết định điều hướng, không nhảy trang.
 */
@Component({
  selector: 'app-invoice-create-dialog',
  standalone: true,
  imports: [FormsModule],
  templateUrl: './invoice-create-dialog.html',
  styleUrl: './invoice-create-dialog.css'
})
export class InvoiceCreateDialogComponent implements OnInit, OnDestroy {
  readonly roomId = input.required<number>();
  readonly roomName = input<string>('');
  readonly defaultMonth = input<number>(new Date().getMonth() + 1);
  readonly defaultYear = input<number>(new Date().getFullYear());

  /** Dialog đóng (X/Hủy/Escape) — trang gọi quyết định quay về đâu. */
  readonly closed = output<void>();
  /** Đã tạo/xác nhận hóa đơn thành công — trang gọi refresh dữ liệu. */
  readonly created = output<{ invoiceId: number | null }>();

  private readonly http = inject(HttpService);
  private readonly toast = inject(ToastService);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly destroy$ = new Subject<void>();

  readonly price = formatRoomPrice;

  form: InvoiceCreateForm = {
    periodMonth: new Date().getMonth() + 1,
    periodYear: new Date().getFullYear(),
    note: ''
  };

  context: InvoiceContext | null = null;
  contextLoading = false;
  contextError = '';
  creating = false;
  confirmingNoCharge = false;
  fieldErrors: string[] = [];

  utilityEnabled = false;
  utilityForm: InvoiceUtilityForm = {
    previousElectricityIndex: '',
    currentElectricityIndex: '',
    electricityUnitPrice: '',
    waterUnitPrice: ''
  };
  utilityLastIndex: number | null = null;
  utilityTenantCount = 0;
  utilityContextLoading = false;
  utilityPreviewing = false;
  utilityPreview: UtilityBill | null = null;

  private requestSeq = 0;
  private utilitySeq = 0;

  ngOnInit(): void {
    // Đọc input() phải chờ ngOnInit (không đọc trong constructor/initializer).
    this.form = {
      periodMonth: this.defaultMonth(),
      periodYear: this.defaultYear(),
      note: ''
    };
    this.loadUtilityContext();
    this.loadContext();
  }

  @HostListener('document:keydown.escape')
  handleEscape(): void {
    this.close();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  close(): void {
    if (this.creating || this.confirmingNoCharge) return;
    this.closed.emit();
  }

  /** Người dùng đổi tháng/năm → tải lại dữ liệu kỳ mới. */
  reloadContext(): void {
    this.fieldErrors = [];
    this.loadContext();
  }

  private loadContext(): void {
    const month = Number(this.form.periodMonth);
    const year = Number(this.form.periodYear);
    if (!Number.isInteger(month) || month < 1 || month > 12
      || !Number.isInteger(year) || year < 2000 || year > 2999) {
      this.context = null;
      this.fieldErrors = ['Kỳ thanh toán phải có tháng từ 1 đến 12 và năm hợp lệ.'];
      this.cdr.markForCheck();
      return;
    }

    this.contextLoading = true;
    this.contextError = '';
    this.context = null;
    this.cdr.markForCheck();

    const requestSeq = ++this.requestSeq;
    this.http.invoiceContext(this.roomId(), month, year)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (res) => {
          if (requestSeq !== this.requestSeq) return;
          this.contextLoading = false;
          this.context = res.data ?? null;
          this.cdr.markForCheck();
        },
        error: (err: HttpErrorResponse) => {
          if (requestSeq !== this.requestSeq) return;
          this.contextLoading = false;
          this.contextError = this.describeInvoiceError(
            err,
            'Không thể tải thông tin tạo hóa đơn. Vui lòng thử lại.'
          );
          this.cdr.markForCheck();
        }
      });
  }

  private loadUtilityContext(): void {
    this.utilityContextLoading = true;
    const requestSeq = ++this.utilitySeq;
    this.http.utilityBillContext(this.roomId())
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (res) => {
          if (requestSeq !== this.utilitySeq) return;
          const context = res.data;
          this.utilityTenantCount = context?.currentTenantCount ?? 0;
          this.utilityLastIndex = context?.lastElectricityIndex ?? null;
          this.utilityContextLoading = false;
          this.cdr.markForCheck();
        },
        error: () => {
          if (requestSeq !== this.utilitySeq) return;
          // Không tải được gợi ý thì vẫn cho nhập tay.
          this.utilityTenantCount = 0;
          this.utilityLastIndex = null;
          this.utilityContextLoading = false;
          this.cdr.markForCheck();
        }
      });
  }

  /** Khởi tạo hóa đơn của kỳ đang xem. */
  create(): void {
    const context = this.context;
    if (!context || this.creating || context.existingInvoiceId) return;

    if (this.isZeroTotalUnconfirmed()) {
      this.fieldErrors = [
        'Bản ghi điện nước của kỳ này tổng 0 nhưng chưa xác nhận. '
        + 'Vui lòng xác nhận kỳ không phát sinh điện nước trước.'
      ];
      this.cdr.markForCheck();
      return;
    }

    this.fieldErrors = [];

    // Kỳ chưa có điện nước mà chủ trọ có nhập chỉ số → lưu điện nước rồi tạo bill.
    if (!context.utilityCalculated && this.hasUtilityInput()) {
      const utilityPayload = this.buildUtilityPayload();
      if (utilityPayload === null) {
        this.cdr.markForCheck();
        return;
      }

      this.creating = true;
      this.cdr.markForCheck();
      const requestSeq = this.requestSeq;

      this.http.calculateUtilityBill(this.roomId(), utilityPayload)
        .pipe(switchMap(() => this.http.createInvoice(this.roomId(), this.buildPayload())))
        .pipe(takeUntil(this.destroy$))
        .subscribe({
          next: (res) => this.onCreated(requestSeq, res),
          error: (err: HttpErrorResponse) => {
            this.onCreateError(requestSeq, err);
            // Điện nước có thể đã lưu: nạp lại ngữ cảnh để lần sau chỉ cần tạo hóa đơn.
            this.loadContext();
          }
        });
      return;
    }

    this.creating = true;
    this.cdr.markForCheck();
    const requestSeq = this.requestSeq;
    this.http.createInvoice(this.roomId(), this.buildPayload())
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (res) => this.onCreated(requestSeq, res),
        error: (err: HttpErrorResponse) => this.onCreateError(requestSeq, err)
      });
  }

  private buildPayload(): CreateInvoiceRequest {
    return {
      periodMonth: Number(this.form.periodMonth),
      periodYear: Number(this.form.periodYear),
      note: this.form.note?.trim() ? this.form.note.trim() : null
    };
  }

  private onCreated(requestSeq: number, res: ApiSuccess<Invoice>): void {
    if (requestSeq !== this.requestSeq) return;
    this.creating = false;
    this.toast.show(res.message || 'Đã tạo hóa đơn.');
    this.cdr.markForCheck();
    this.created.emit({ invoiceId: res.data?.id ?? null });
  }

  private onCreateError(requestSeq: number, err: HttpErrorResponse): void {
    if (requestSeq !== this.requestSeq) return;
    this.creating = false;
    const message = this.describeInvoiceError(err, 'Không tạo được hóa đơn. Vui lòng thử lại.');
    this.fieldErrors = [message];
    this.cdr.markForCheck();
  }

  /** Chuẩn hóa giá trị ô nhập có thể là string/number/null (do input number). */
  private rawText(value: string | number | null | undefined): string {
    return value === null || value === undefined ? '' : String(value).trim();
  }

  /** Có bất kỳ ô điện nước nào được nhập → chủ trọ muốn chốt điện nước ngay. */
  private hasUtilityInput(): boolean {
    const form = this.utilityForm;
    return this.rawText(form.previousElectricityIndex) !== ''
      || this.rawText(form.currentElectricityIndex) !== ''
      || this.rawText(form.electricityUnitPrice) !== ''
      || this.rawText(form.waterUnitPrice) !== '';
  }

  /** Validate phần nhập điện nước; lỗi gắn vào fieldErrors. */
  private buildUtilityPayload(): CalculateUtilityBillRequest | null {
    const errors: string[] = [];
    const month = Number(this.form.periodMonth);
    const year = Number(this.form.periodYear);
    const currentRaw = this.rawText(this.utilityForm.currentElectricityIndex);
    const electricityRaw = this.rawText(this.utilityForm.electricityUnitPrice);
    const waterRaw = this.rawText(this.utilityForm.waterUnitPrice);
    const previousRaw = this.rawText(this.utilityForm.previousElectricityIndex);

    if (!Number.isInteger(month) || month < 1 || month > 12) {
      errors.push('Tháng của kỳ thanh toán phải từ 1 đến 12.');
    }
    if (!Number.isInteger(year) || year < 2000 || year > 2999) {
      errors.push('Năm của kỳ thanh toán không hợp lệ.');
    }

    const currentIndex = Number(currentRaw);
    if (currentRaw === '') {
      errors.push('Vui lòng nhập chỉ số điện tháng này.');
    } else if (!Number.isFinite(currentIndex) || currentIndex < 0) {
      errors.push('Vui lòng nhập chỉ số điện tháng này (lớn hơn hoặc bằng 0).');
    }

    const electricityPrice = Number(electricityRaw);
    if (electricityRaw === '') {
      errors.push('Vui lòng nhập đơn giá điện.');
    } else if (!Number.isFinite(electricityPrice) || electricityPrice < 0) {
      errors.push('Vui lòng nhập đơn giá điện hợp lệ.');
    }

    const waterPrice = Number(waterRaw);
    if (waterRaw === '') {
      errors.push('Vui lòng nhập đơn giá nước.');
    } else if (!Number.isFinite(waterPrice) || waterPrice < 0) {
      errors.push('Vui lòng nhập đơn giá nước hợp lệ.');
    }

    let previousIndex: number | null = null;
    if (previousRaw !== '') {
      previousIndex = Number(previousRaw);
      if (!Number.isFinite(previousIndex) || previousIndex < 0) {
        errors.push('Chỉ số điện tháng trước phải là số lớn hơn hoặc bằng 0.');
      }
    } else if (this.utilityLastIndex === null) {
      errors.push('Đây là lần tính đầu tiên của phòng. Vui lòng nhập chỉ số điện tháng trước.');
    }

    if (errors.length > 0) {
      this.fieldErrors = errors;
      return null;
    }

    const previous = previousIndex ?? this.utilityLastIndex ?? 0;
    if (currentIndex < previous) {
      this.fieldErrors = ['Chỉ số điện cuối kỳ không được nhỏ hơn chỉ số đầu kỳ.'];
      return null;
    }

    return {
      periodMonth: month,
      periodYear: year,
      previousElectricityIndex: previousIndex,
      currentElectricityIndex: currentIndex,
      electricityUnitPrice: electricityPrice,
      waterUnitPrice: waterPrice
    };
  }

  /** Tính thử điện nước ngay trong dialog. */
  previewUtility(): void {
    if (this.utilityPreviewing) return;

    const payload = this.buildUtilityPayload();
    if (payload === null) {
      this.utilityPreview = null;
      this.cdr.markForCheck();
      return;
    }

    this.fieldErrors = [];
    this.utilityPreviewing = true;
    this.cdr.markForCheck();

    const requestSeq = this.utilitySeq;
    this.http.previewUtilityBill(this.roomId(), payload)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (res) => {
          if (requestSeq !== this.utilitySeq) return;
          this.utilityPreviewing = false;
          this.utilityPreview = res.data ?? null;
          this.cdr.markForCheck();
        },
        error: (err: HttpErrorResponse) => {
          if (requestSeq !== this.utilitySeq) return;
          this.utilityPreviewing = false;
          this.utilityPreview = null;
          this.fieldErrors = [
            describeLoadError(err, 'Không tính được điện nước. Vui lòng thử lại.')
          ];
          this.cdr.markForCheck();
        }
      });
  }

  /** Bật/tắt phần nhập điện nước trong dialog. */
  toggleUtility(): void {
    this.utilityEnabled = !this.utilityEnabled;
    if (!this.utilityEnabled) {
      this.resetUtilityInput();
    }
    this.fieldErrors = [];
    this.cdr.markForCheck();
  }

  private resetUtilityInput(): void {
    this.utilityForm = {
      previousElectricityIndex: '',
      currentElectricityIndex: '',
      electricityUnitPrice: '',
      waterUnitPrice: ''
    };
    this.utilityPreview = null;
    this.utilityPreviewing = false;
  }

  /** Tiền điện hiển thị: số đã chốt của kỳ, hoặc kết quả xem trước. */
  electricityDisplay(): number | null {
    if (this.context?.utilityCalculated) {
      return this.context.electricityAmount;
    }
    return this.utilityPreview?.electricityAmount ?? null;
  }

  /** Tiền nước hiển thị: số đã chốt của kỳ, hoặc kết quả xem trước. */
  waterDisplay(): number | null {
    if (this.context?.utilityCalculated) {
      return this.context.waterAmount;
    }
    return this.utilityPreview?.waterAmount ?? null;
  }

  /** Tổng cộng hiển thị: số đã chốt của kỳ, hoặc tổng dự kiến xem trước. */
  totalDisplay(): number | null {
    if (this.context?.utilityCalculated) {
      return this.context.totalAmount;
    }
    if (!this.context || !this.utilityPreview) return null;
    return Number(this.context.rentAmount)
      + Number(this.utilityPreview.electricityAmount)
      + Number(this.utilityPreview.waterAmount);
  }

  /** Chuỗi giá an toàn với giá trị null (hóa đơn chờ chưa chốt). */
  priceText(value: number | null): string {
    return value === null || value === undefined ? '—' : formatRoomPrice(value);
  }

  totalText(): string {
    const total = this.totalDisplay();
    return total === null ? 'Chưa xác định' : formatRoomPrice(total);
  }

  /** Xác nhận kỳ không phát sinh điện nước; hóa đơn chờ (nếu có) sẽ phát hành. */
  confirmNoCharge(): void {
    if (this.confirmingNoCharge) return;

    this.confirmingNoCharge = true;
    this.fieldErrors = [];
    this.cdr.markForCheck();

    const requestSeq = this.requestSeq;
    const payload = {
      periodMonth: Number(this.form.periodMonth),
      periodYear: Number(this.form.periodYear),
      note: this.form.note?.trim() ? this.form.note.trim() : null
    };

    this.http.confirmNoCharge(this.roomId(), payload)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (res) => {
          if (requestSeq !== this.requestSeq) return;
          this.confirmingNoCharge = false;
          this.toast.show(res.message || 'Đã xác nhận kỳ không phát sinh điện nước.');
          const invoiceId = res.data?.invoiceId;
          if (invoiceId) {
            this.created.emit({ invoiceId });
          } else {
            this.loadContext();
          }
        },
        error: (err: HttpErrorResponse) => {
          if (requestSeq !== this.requestSeq) return;
          this.confirmingNoCharge = false;
          this.fieldErrors = [
            this.describeInvoiceError(
              err,
              'Không xác nhận được kỳ không phát sinh điện nước. Vui lòng thử lại.'
            )
          ];
          this.cdr.markForCheck();
        }
      });
  }

  /** Bản ghi điện nước tổng 0 nhưng chưa xác nhận → cần xác nhận trước khi tạo. */
  isZeroTotalUnconfirmed(): boolean {
    const context = this.context;
    if (!context || !context.utilityCalculated
      || context.electricityAmount === null || context.waterAmount === null) {
      return false;
    }
    const totalUtility = Number(context.electricityAmount) + Number(context.waterAmount);
    return totalUtility === 0 && !context.noChargeConfirmed;
  }

  /** Kỳ đã có hóa đơn → hiển thị nút mở chi tiết thay vì tạo mới. */
  hasExistingInvoice(): boolean {
    return this.context?.existingInvoiceId != null;
  }

  /** Kỳ đã có hóa đơn → mở chi tiết (trang gọi quyết định điều hướng). */
  openExisting(): void {
    const invoiceId = this.context?.existingInvoiceId;
    if (invoiceId == null) return;
    this.created.emit({ invoiceId });
  }

  /** Kỳ chưa có bản ghi điện nước → cho phép xác nhận không phát sinh. */
  canConfirmNoCharge(): boolean {
    const context = this.context;
    if (!context || context.existingInvoiceId) return false;
    return !context.utilityCalculated;
  }

  private describeInvoiceError(error: HttpErrorResponse, fallback: string): string {
    const body = error.error as ApiError | undefined;
    switch (body?.errorCode) {
      case 'INVOICE_PERIOD_EXISTS':
        return body?.message ?? 'Kỳ này đã có hóa đơn.';
      case 'INVOICE_NO_CONTRACT_FOR_PERIOD':
        return body?.message ?? 'Phòng chưa có hợp đồng phù hợp với kỳ đã chọn.';
      case 'INVOICE_CONTRACT_CONFLICT':
        return body?.message ?? 'Phòng có nhiều hợp đồng phù hợp với kỳ đã chọn.';
      case 'INVOICE_PENDING_UTILITY':
        return body?.message ?? 'Hóa đơn đang chờ điện nước.';
      case 'UTILITY_BILL_NO_CHARGE_CONFIRMATION_REQUIRED':
        return body?.message ?? 'Kỳ này tổng 0 nhưng chưa xác nhận không phát sinh.';
      case 'UTILITY_BILL_PERIOD_EXISTS':
        return body?.message ?? 'Kỳ này đã có bản ghi điện nước.';
      case 'UTILITY_BILL_NO_ACTIVE_TENANT':
        return body?.message ?? 'Phòng chưa có người thuê đang ở.';
      default:
        return describeLoadError(error, fallback);
    }
  }
}
