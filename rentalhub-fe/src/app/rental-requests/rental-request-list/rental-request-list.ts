import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { RouterLink } from '@angular/router';

import { ApiSuccess, UserProfile } from '../../models/auth.model';
import { PageData } from '../../models/paging.model';
import {
  RentalRequest,
  RentalRequestDecision,
  RentalRequestStatus
} from '../../models/rental-request.model';
import { AuthService } from '../../services/auth.service';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { formatDateTimeText } from '../../utils/display/date-format';
import {
  RENTAL_REQUEST_STATUS_FILTER_OPTIONS,
  rentalRequestStatusClass,
  rentalRequestStatusLabel,
  rentalRequestTypeLabel
} from '../../utils/display/rental-request-display';
import { describeLoadError } from '../../utils/http/api-error';

const PAGE_SIZE = 9;

@Component({
  selector: 'app-rental-request-list',
  imports: [RouterLink],
  styleUrls: ['../../renter/room-search/room-search.css', './rental-request-list.css'],
  templateUrl: './rental-request-list.html'
})
export class RentalRequestListComponent implements OnInit {
  requests: RentalRequest[] = [];
  totalElements = 0;
  totalPages = 0;
  page = 0;

  loading = true;
  errorMessage = '';
  statusFilter: RentalRequestStatus | '' = '';
  role: UserProfile['role'] = 'RENTER';
  updatingRequestId: number | null = null;
  updatingDecision: RentalRequestDecision | null = null;
  confirmingRequestId: number | null = null;
  cancellingRequestId: number | null = null;
  actionErrorRequestId: number | null = null;
  actionErrorMessage = '';

  readonly statusOptions = RENTAL_REQUEST_STATUS_FILTER_OPTIONS;
  readonly statusLabel = rentalRequestStatusLabel;
  readonly statusClass = rentalRequestStatusClass;
  readonly typeLabel = rentalRequestTypeLabel;
  readonly sentAtText = formatDateTimeText;

  private requestSeq = 0;

  constructor(
    private http: HttpService,
    private auth: AuthService,
    private toast: ToastService,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    this.role = this.auth.getSession()?.user.role ?? 'RENTER';
    this.loadRequests();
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

  private loadRequests(): void {
    const requestSeq = ++this.requestSeq;
    this.loading = true;
    this.errorMessage = '';
    this.cdr.markForCheck();

    this.http.rentalRequests(this.page, PAGE_SIZE, this.statusFilter).subscribe({
      next: (res: ApiSuccess<PageData<RentalRequest>>) => {
        if (requestSeq !== this.requestSeq) return;

        this.loading = false;
        this.requests = res.data?.content ?? [];
        this.totalElements = res.data?.totalElements ?? 0;
        this.totalPages = res.data?.totalPages ?? 0;
        this.page = res.data?.page ?? this.page;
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

        this.requests = this.requests.map((item) => (item.id === updated.id ? updated : item));
        this.toast.show(
          res.message ||
            (decision === 'ACCEPTED'
              ? 'Đã chấp nhận yêu cầu thuê.'
              : 'Đã từ chối yêu cầu thuê.')
        );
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

        this.requests = this.requests.map((item) => (item.id === updated.id ? updated : item));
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
      request.requestType !== 'VIEWING' ||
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

        this.requests = this.requests.map((item) => (item.id === updated.id ? updated : item));
        this.toast.show(res.message || 'Đã xác nhận thuê phòng và ẩn tin đăng.');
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
}
