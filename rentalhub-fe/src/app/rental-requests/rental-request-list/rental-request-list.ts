import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { ApiSuccess, UserProfile } from '../../models/auth.model';
import { PageData } from '../../models/paging.model';
import { RentalContract, RentalContractStatus } from '../../models/rental-contract.model';
import {
  RentalRequest,
  RentalRequestDecision,
  RentalRequestStatus,
  RentalRequestType,
  RentalRequestTypeSummary
} from '../../models/rental-request.model';
import { AuthService } from '../../services/auth.service';
import { HttpService } from '../../services/http-service';
import { RentalRequestBadgeService } from '../../services/rental-request-badge.service';
import { ToastService } from '../../services/toast.service';
import { contractStatusClass, contractStatusLabel } from '../../utils/display/contract-display';
import { formatDateText, formatDateTimeText } from '../../utils/display/date-format';
import {
  RENTAL_REQUEST_STATUS_FILTER_OPTIONS,
  rentalRequestStatusClass,
  rentalRequestStatusLabel,
  rentalRequestTypeLabel
} from '../../utils/display/rental-request-display';
import { formatRoomPrice } from '../../utils/display/room-display';
import { describeLoadError } from '../../utils/http/api-error';

const PAGE_SIZE = 9;

@Component({
  selector: 'app-rental-request-list',
  imports: [RouterLink, FormsModule],
  styleUrls: ['../../renter/room-search/room-search.css', './rental-request-list.css'],
  templateUrl: './rental-request-list.html'
})
export class RentalRequestListComponent implements OnInit {
  requests: RentalRequest[] = [];
  totalElements = 0;
  totalPages = 0;
  page = 0;

  loading = false;
  errorMessage = '';
  statusFilter: RentalRequestStatus | '' = '';
  /** Lọc theo loại yêu cầu: RENT / MOVE_OUT; '' là tất cả. */
  typeFilter: RentalRequestType | '' = '';
  /** Số yêu cầu theo từng loại trong phạm vi đang xem, hiển thị trên tab loại. */
  typeSummary: RentalRequestTypeSummary = { total: 0, rent: 0, moveOut: 0 };
  role: UserProfile['role'] = 'RENTER';

  updatingRequestId: number | null = null;
  updatingDecision: RentalRequestDecision | null = null;
  confirmingRequestId: number | null = null;
  cancellingRequestId: number | null = null;
  actionErrorRequestId: number | null = null;
  actionErrorMessage = '';

  showContractDocument = false;
  loadingContract = false;
  selectedContract: RentalContract | null = null;
  contractDocumentError = '';
  /** Request vừa được xác nhận thuê — tự mở tài liệu hợp đồng sau khi tải xong danh sách. */
  autoOpenContractRequestId: number | null = null;

  showEditContractDialog = false;
  savingContract = false;
  editContractError = '';

  /** Trạng thái hợp đồng đang được đổi (để khoá nút khi gọi API). */
  updatingContractStatus = false;
  contractStatusError = '';

  editStartDateInput = '';
  editEndDateInput = '';
  editMonthlyPriceInput: number | '' = '';
  editDepositInput: number | '' = '';
  editPaymentDueDayInput: number | '' = '';
  editTermsInput = '';

  readonly statusOptions = RENTAL_REQUEST_STATUS_FILTER_OPTIONS;
  readonly typeOptions: ReadonlyArray<{ value: RentalRequestType | ''; label: string }> = [
    { value: '', label: 'Tất cả' },
    { value: 'RENT', label: rentalRequestTypeLabel('RENT') },
    { value: 'MOVE_OUT', label: rentalRequestTypeLabel('MOVE_OUT') }
  ];
  readonly statusLabel = rentalRequestStatusLabel;
  readonly statusClass = rentalRequestStatusClass;
  readonly typeLabel = rentalRequestTypeLabel;
  readonly sentAtText = formatDateTimeText;
  readonly contractDateText = formatDateText;
  readonly formatPrice = formatRoomPrice;
  readonly contractStatusLabel = contractStatusLabel;
  readonly contractStatusClass = contractStatusClass;

  private requestSeq = 0;

  constructor(
    private http: HttpService,
    private auth: AuthService,
    private toast: ToastService,
    private cdr: ChangeDetectorRef,
    readonly rentalBadge: RentalRequestBadgeService
  ) {}

  ngOnInit(): void {
    this.role = this.auth.getSession()?.user.role ?? 'RENTER';
    // Cả owner và renter đều mở thẳng danh sách yêu cầu phẳng — không còn
    // bước duyệt trọ → phòng của owner hay phòng đang thuê của renter.
    this.loadRequests();
    // Mở trang không xóa badge: chỉ yêu cầu không còn PENDING mới giảm số.
    this.rentalBadge.refresh();
  }

  get isOwnerView(): boolean {
    return this.role === 'OWNER';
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

  selectStatus(status: RentalRequestStatus | ''): void {
    if (this.statusFilter === status) return;

    this.statusFilter = status;
    this.page = 0;
    this.loadRequests();
  }

  selectType(type: RentalRequestType | ''): void {
    if (this.typeFilter === type) return;

    this.typeFilter = type;
    this.page = 0;
    this.loadRequests();
  }

  /** Số lượng hiển thị trên từng tab loại yêu cầu. */
  typeCount(type: RentalRequestType | ''): number {
    switch (type) {
      case 'RENT':
        return this.typeSummary.rent;
      case 'MOVE_OUT':
        return this.typeSummary.moveOut;
      default:
        return this.typeSummary.total;
    }
  }

  retry(): void {
    this.loadRequests();
  }

  previousPage(): void {
    if (!this.canGoPrevious) return;
    this.page -= 1;
    this.loadRequests();
  }

  nextPage(): void {
    if (!this.canGoNext) return;
    this.page += 1;
    this.loadRequests();
  }

  private replaceInList(updated: RentalRequest): void {
    this.requests = this.requests.map((item) => (item.id === updated.id ? updated : item));
  }

  loadRequests(): void {
    const requestSeq = ++this.requestSeq;
    this.loading = true;
    this.errorMessage = '';
    this.cdr.markForCheck();

    this.loadTypeSummary();
    this.http
      .rentalRequests(this.page, PAGE_SIZE, this.statusFilter, null, this.typeFilter)
      .subscribe({
      next: (res: ApiSuccess<PageData<RentalRequest>>) => {
        if (requestSeq !== this.requestSeq) return;

        this.loading = false;
        this.requests = res.data?.content ?? [];
        this.totalElements = res.data?.totalElements ?? 0;
        this.totalPages = res.data?.totalPages ?? 0;
        this.page = res.data?.page ?? this.page;
        if (this.autoOpenContractRequestId !== null) {
          this.autoOpenContractAfterConfirm(this.autoOpenContractRequestId);
        }
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        if (requestSeq !== this.requestSeq) return;

        this.loading = false;
        this.requests = [];
        this.totalElements = 0;
        this.totalPages = 0;
        this.errorMessage = describeLoadError(
          err,
          'Không thể tải danh sách yêu cầu thuê. Vui lòng thử lại.'
        );
        this.cdr.markForCheck();
      }
    });
  }

  /** Tải số yêu cầu theo từng loại cho tab phân loại (theo trạng thái đang lọc). */
  private loadTypeSummary(): void {
    this.http.rentalRequestTypeSummary(this.statusFilter, null).subscribe({
      next: (res) => {
        this.typeSummary = res.data ?? { total: 0, rent: 0, moveOut: 0 };
        this.cdr.markForCheck();
      },
      error: () => {
        // Badge tab loại là phụ; không chặn danh sách chính.
      }
    });
  }

  decide(request: RentalRequest, decision: RentalRequestDecision): void {
    if (
      !this.isOwnerView ||
      request.status !== 'PENDING' ||
      this.updatingRequestId !== null ||
      this.confirmingRequestId !== null
    ) {
      return;
    }

    this.updatingRequestId = request.id;
    this.updatingDecision = decision;
    this.actionErrorRequestId = null;
    this.actionErrorMessage = '';
    this.cdr.markForCheck();

    this.http.updateRentalRequestStatus(request.id, decision).subscribe({
      next: (res) => {
        this.updatingRequestId = null;
        this.updatingDecision = null;

        const updated = res.data;
        if (!updated) {
          this.actionErrorRequestId = request.id;
          this.actionErrorMessage =
            'Máy chủ không trả về yêu cầu đã cập nhật. Vui lòng tải lại danh sách.';
          this.cdr.markForCheck();
          return;
        }

        this.replaceInList(updated);
        this.rentalBadge.refresh();
        this.toast.show(
          res.message ||
            (decision === 'ACCEPTED'
              ? 'Đã chấp nhận yêu cầu thuê.'
              : 'Đã từ chối yêu cầu thuê.')
        );
        if (decision === 'ACCEPTED' && updated.requestType === 'RENT') {
          // Giao dịch thuê được xác nhận: hợp đồng tự sinh từ mẫu, mở luôn để xem.
          this.autoOpenContractRequestId = updated.id;
        }
        this.loadRequests();
      },
      error: (err: HttpErrorResponse) => {
        this.updatingRequestId = null;
        this.updatingDecision = null;
        this.actionErrorRequestId = request.id;
        this.actionErrorMessage = describeLoadError(
          err,
          'Không thể xử lý yêu cầu thuê. Vui lòng thử lại.'
        );
        this.cdr.markForCheck();
      }
    });
  }

  cancelRequest(request: RentalRequest): void {
    if (
      this.isOwnerView ||
      request.status !== 'PENDING' ||
      this.cancellingRequestId !== null ||
      this.updatingRequestId !== null ||
      this.confirmingRequestId !== null
    ) {
      return;
    }

    this.cancellingRequestId = request.id;
    this.actionErrorRequestId = null;
    this.actionErrorMessage = '';
    this.cdr.markForCheck();

    this.http.cancelRentalRequest(request.id).subscribe({
      next: (res) => {
        this.cancellingRequestId = null;

        const updated = res.data;
        if (!updated) {
          this.actionErrorRequestId = request.id;
          this.actionErrorMessage =
            'Máy chủ không trả về yêu cầu đã cập nhật. Vui lòng tải lại danh sách.';
          this.cdr.markForCheck();
          return;
        }

        this.replaceInList(updated);
        this.toast.show(res.message || 'Đã huỷ yêu cầu thuê phòng.');
        this.loadRequests();
      },
      error: (err: HttpErrorResponse) => {
        this.cancellingRequestId = null;
        this.actionErrorRequestId = request.id;
        this.actionErrorMessage = describeLoadError(
          err,
          'Không thể huỷ yêu cầu thuê. Vui lòng thử lại.'
        );
        this.cdr.markForCheck();
      }
    });
  }

  confirmRental(request: RentalRequest): void {
    if (
      !this.isOwnerView ||
      request.status !== 'ACCEPTED' ||
      request.requestType !== 'RENT' ||
      request.roomStatus !== 'AVAILABLE' ||
      this.confirmingRequestId !== null ||
      this.updatingRequestId !== null
    ) {
      return;
    }

    this.confirmingRequestId = request.id;
    this.actionErrorRequestId = null;
    this.actionErrorMessage = '';
    this.cdr.markForCheck();

    this.http.confirmRentalRequest(request.id).subscribe({
      next: (res) => {
        this.confirmingRequestId = null;

        const updated = res.data;
        if (!updated) {
          this.actionErrorRequestId = request.id;
          this.actionErrorMessage =
            'Máy chủ không trả về yêu cầu đã cập nhật. Vui lòng tải lại danh sách.';
          this.cdr.markForCheck();
          return;
        }

        this.replaceInList(updated);
        this.rentalBadge.refresh();
        this.toast.show(res.message || 'Đã xác nhận thuê phòng và ẩn tin đăng.');
        if (updated.requestType === 'RENT' && updated.roomStatus === 'RENTED') {
          // Giao dịch thuê được xác nhận: hợp đồng tự sinh từ mẫu, mở luôn để xem.
          this.autoOpenContractRequestId = updated.id;
        }
        this.loadRequests();
      },
      error: (err: HttpErrorResponse) => {
        this.confirmingRequestId = null;
        this.actionErrorRequestId = request.id;
        this.actionErrorMessage = describeLoadError(
          err,
          'Không thể xác nhận thuê phòng. Vui lòng thử lại.'
        );
        this.cdr.markForCheck();
      }
    });
  }

  /** Mở tài liệu hợp đồng: chưa có thì máy chủ tự sinh từ mẫu chuẩn (ensure). */
  openContract(request: RentalRequest): void {
    if (this.loadingContract) return;

    this.showContractDocument = true;
    this.loadingContract = true;
    this.selectedContract = null;
    this.contractDocumentError = '';
    this.cdr.markForCheck();

    this.http.contractByRentalRequest(request.id).subscribe({
      next: (res) => {
        this.loadingContract = false;
        this.selectedContract = res.data ?? null;
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.loadingContract = false;
        this.contractDocumentError = describeLoadError(
          err,
          'Không tải được hợp đồng. Vui lòng thử lại.'
        );
        this.cdr.markForCheck();
      }
    });
  }

  /** Sau khi xác nhận thuê, tự động mở tài liệu hợp đồng vừa được sinh từ mẫu chuẩn. */
  private autoOpenContractAfterConfirm(requestId: number): void {
    const request = this.requests.find((item) => item.id === requestId);
    if (!request) return;

    this.autoOpenContractRequestId = null;
    this.openContract(request);
  }

  closeContract(): void {
    this.showContractDocument = false;
    this.loadingContract = false;
    this.selectedContract = null;
    this.contractDocumentError = '';
    this.contractStatusError = '';
  }

  get canEditSelectedContract(): boolean {
    return this.isOwnerView && this.selectedContract?.status === 'DRAFT';
  }

  /** Mở dialog chỉnh sửa hợp đồng nháp, điền sẵn dữ liệu hiện có. */
  openEditContractDialog(): void {
    const contract = this.selectedContract;
    if (!this.canEditSelectedContract || !contract) return;

    this.editStartDateInput = contract.startDate ? contract.startDate.slice(0, 10) : '';
    this.editEndDateInput = contract.endDate ? contract.endDate.slice(0, 10) : '';
    this.editMonthlyPriceInput = contract.monthlyPrice;
    this.editDepositInput = contract.deposit;
    this.editPaymentDueDayInput = contract.paymentDueDay ?? '';
    this.editTermsInput = contract.terms ?? '';
    this.editContractError = '';
    this.showEditContractDialog = true;
    this.cdr.markForCheck();
  }

  closeEditContractDialog(): void {
    if (this.savingContract) return;
    this.showEditContractDialog = false;
    this.editContractError = '';
  }

  validateEditContractForm(): string {
    if (!this.editStartDateInput) {
      return 'Vui lòng chọn ngày bắt đầu.';
    }
    if (
      this.editEndDateInput &&
      new Date(this.editEndDateInput) < new Date(this.editStartDateInput)
    ) {
      return 'Ngày kết thúc phải sau ngày bắt đầu.';
    }
    if (this.editMonthlyPriceInput === '' || Number(this.editMonthlyPriceInput) < 0) {
      return 'Giá thuê hàng tháng phải lớn hơn hoặc bằng 0.';
    }
    if (this.editDepositInput === '' || Number(this.editDepositInput) < 0) {
      return 'Tiền cọc phải lớn hơn hoặc bằng 0.';
    }
    if (
      this.editPaymentDueDayInput !== '' &&
      this.editPaymentDueDayInput !== null &&
      this.editPaymentDueDayInput !== undefined &&
      (Number(this.editPaymentDueDayInput) < 1 ||
        Number(this.editPaymentDueDayInput) > 31)
    ) {
      return 'Ngày thanh toán phải từ 1 đến 31.';
    }
    if (this.editTermsInput.length > 10000) {
      return 'Điều khoản hợp đồng tối đa 10000 ký tự.';
    }
    return '';
  }

  submitEditContract(): void {
    const contract = this.selectedContract;
    if (!contract || this.savingContract) return;

    const validationError = this.validateEditContractForm();
    if (validationError) {
      this.editContractError = validationError;
      this.cdr.markForCheck();
      return;
    }

    this.savingContract = true;
    this.editContractError = '';
    this.cdr.markForCheck();

    this.http
      .updateContract(contract.id, {
        startDate: new Date(this.editStartDateInput).toISOString(),
        endDate: this.editEndDateInput ? new Date(this.editEndDateInput).toISOString() : null,
        monthlyPrice: Number(this.editMonthlyPriceInput),
        deposit: Number(this.editDepositInput),
        paymentDueDay:
          this.editPaymentDueDayInput === '' ? null : Number(this.editPaymentDueDayInput),
        terms: this.editTermsInput.trim() || null
      })
      .subscribe({
        next: (res) => {
          this.savingContract = false;
          this.showEditContractDialog = false;
          if (res.data) {
            this.selectedContract = res.data;
          }
          this.toast.show(res.message || 'Đã cập nhật hợp đồng thuê.');
          this.cdr.markForCheck();
        },
        error: (err: HttpErrorResponse) => {
          this.savingContract = false;
          this.editContractError = describeLoadError(
            err,
            'Không thể cập nhật hợp đồng. Vui lòng thử lại.'
          );
          this.cdr.markForCheck();
        }
      });
  }

  printContract(): void {
    window.print();
  }

  /**
   * Các trạng thái tiếp theo owner được chọn theo đúng rule transition của DB.
   * Hợp đồng tự kích hoạt ACTIVE khi chấp nhận thuê (không có bước ký/kích
   * hoạt thủ công), nên DRAFT/PENDING_SIGNATURE chỉ cho huỷ — dùng để thu hồi
   * hợp đồng đã tạo nhầm; ACTIVE cho hoàn tất/chấm dứt.
   */
  get availableContractStatusActions(): RentalContractStatus[] {
    const status = this.selectedContract?.status;
    if (!this.isOwnerView || !status) return [];

    switch (status) {
      case 'DRAFT':
      case 'PENDING_SIGNATURE':
        return ['CANCELLED'];
      case 'ACTIVE':
        return ['COMPLETED', 'TERMINATED'];
      default:
        return [];
    }
  }

  /**
   * Owner đổi trạng thái hợp đồng. Backend tự kiểm tra điều kiện trước khi ghi
   * (đủ chữ ký, phòng còn trống, yêu cầu RENT đã chấp nhận) và trigger DB
   * đồng bộ trạng thái phòng/bài đăng sau khi hợp đồng chuyển sang ACTIVE.
   */
  updateContractStatus(nextStatus: RentalContractStatus): void {
    const contract = this.selectedContract;
    if (!contract || this.updatingContractStatus) return;

    this.updatingContractStatus = true;
    this.contractStatusError = '';
    this.cdr.markForCheck();

    this.http.updateContractStatus(contract.id, nextStatus).subscribe({
      next: (res) => {
        this.updatingContractStatus = false;
        if (res.data) {
          this.selectedContract = res.data;
        }
        this.toast.show(res.message || 'Cập nhật trạng thái hợp đồng thành công.');
        // Huỷ/hoàn tất/chấm dứt có thể trả phòng và đăng lại tin — tải lại danh sách
        // để trạng thái phòng hiển thị đúng.
        this.loadRequests();
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.updatingContractStatus = false;
        this.contractStatusError = describeLoadError(
          err,
          'Không thể cập nhật trạng thái hợp đồng. Vui lòng thử lại.'
        );
        this.cdr.markForCheck();
      }
    });
  }

  resetContractStatusError(): void {
    this.contractStatusError = '';
  }

  /** Nhãn hành động đổi trạng thái hiển thị trên nút. */
  contractStatusActionLabel(next: RentalContractStatus): string {
    switch (next) {
      case 'PENDING_SIGNATURE':
        return 'Chờ ký';
      case 'ACTIVE':
        return 'Kích hoạt';
      case 'COMPLETED':
        return 'Hoàn tất';
      case 'CANCELLED':
        return 'Huỷ hợp đồng';
      case 'TERMINATED':
        return 'Chấm dứt';
      default:
        return next;
    }
  }

  /** Tách điều khoản hợp đồng thành từng dòng để hiển thị trong tài liệu. */
  getContractTerms(terms: string | null | undefined): string[] {
    if (!terms) return [];
    return terms
      .split('\n')
      .map((line) => line.trim())
      .filter((line) => line.length > 0);
  }

  /** Dòng "Điều X." hoặc tiêu đề mục được in đậm như văn bản giấy. */
  isTermHeading(term: string): boolean {
    return /^(Điều\s+\d+\.)/.test(term);
  }

  private contractDatePart(iso: string, part: 'day' | 'month' | 'year'): string {
    const date = iso ? new Date(iso) : null;
    if (!date || Number.isNaN(date.getTime())) return '....';
    const pad = (value: number): string => value.toString().padStart(2, '0');
    if (part === 'day') return pad(date.getDate());
    if (part === 'month') return pad(date.getMonth() + 1);
    return date.getFullYear().toString();
  }

  readonly contractDay = (iso: string): string => this.contractDatePart(iso, 'day');
  readonly contractMonth = (iso: string): string => this.contractDatePart(iso, 'month');
  readonly contractYear = (iso: string): string => this.contractDatePart(iso, 'year');
}
