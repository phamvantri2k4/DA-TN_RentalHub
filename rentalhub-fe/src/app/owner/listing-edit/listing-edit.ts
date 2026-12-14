import { ChangeDetectorRef, Component, OnDestroy, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Subject, takeUntil } from 'rxjs';

import { ApiError } from '../../models/auth.model';
import { ListingDetail, UpdateListingRequest } from '../../models/listing.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { listingStatusClass, listingStatusLabel } from '../../utils/display/listing-display';
import { emptyListingForm, ListingFormValue, validateListingForm } from '../../utils/form/listing-form';
import { describeLoadError, sessionErrorMessage } from '../../utils/http/api-error';
import { parsePositiveId } from '../../utils/route/route-id';
import { OriginNavigationService } from '../../utils/navigation/origin-navigation.service';
import { RoomImageGalleryComponent } from '../room-detail/room-image-gallery/room-image-gallery';

@Component({
  selector: 'app-listing-edit',
  imports: [FormsModule, RouterLink, RoomImageGalleryComponent],
  templateUrl: './listing-edit.html',
  styleUrls: ['../create-room/create-room.css', '../shared/listing-status.css', './listing-edit.css']
})
export class ListingEditComponent implements OnInit, OnDestroy {
  listing: ListingDetail | null = null;
  listingId: number | null = null;
  form: ListingFormValue = emptyListingForm();

  loading = true;
  loadError = '';

  fieldErrors: Record<string, string> = {};
  errorMessage = '';
  saving = false;

  readonly listingStatusText = listingStatusLabel;
  readonly listingStatusTone = listingStatusClass;

  private errorCode = '';
  private readonly destroy$ = new Subject<void>();
  private requestSeq = 0;

  constructor(
    private route: ActivatedRoute,
    private router: Router,
    private http: HttpService,
    private toast: ToastService,
    private cdr: ChangeDetectorRef,
    private originNav: OriginNavigationService
  ) {}

  ngOnInit(): void {
    this.route.paramMap.pipe(takeUntil(this.destroy$)).subscribe((params) => {
      const listingId = parsePositiveId(params.get('listingId'));

      this.listingId = listingId;
      this.listing = null;
      this.form = emptyListingForm();
      this.loadError = '';
      this.errorCode = '';
      this.fieldErrors = {};
      this.errorMessage = '';

      if (listingId === null) {
        this.requestSeq++;
        this.loading = false;
        this.errorCode = 'INVALID_ROUTE';
        this.loadError = 'Mã tin đăng không hợp lệ.';
        this.cdr.markForCheck();
        return;
      }

      this.loadListing(listingId);
    });
  }

  ngOnDestroy(): void {
    this.requestSeq++;
    this.destroy$.next();
    this.destroy$.complete();
  }

  get backLink(): string {
    // "Mở từ đâu → đóng quay về đó": nguồn được ghi nhận khi bấm nút sửa tin.
    return this.originNav.peekOrigin() ?? this.fallbackBackLink;
  }

  private get fallbackBackLink(): string {
    return this.listing && this.listingId !== null
      ? `/owner/listings/${this.listingId}`
      : '/owner/listings';
  }

  get backLabel(): string {
    if (this.backLink !== this.fallbackBackLink) return 'Quay lại trang trước';
    return this.listing ? 'Về chi tiết tin đăng' : 'Về danh sách tin đăng';
  }

  get canRetry(): boolean {
    return (
      this.listingId !== null &&
      this.errorCode !== 'POST_NOT_FOUND' &&
      this.errorCode !== 'AUTH_FORBIDDEN' &&
      this.errorCode !== 'INVALID_ROUTE'
    );
  }

  get errorTitle(): string {
    switch (this.errorCode) {
      case 'POST_NOT_FOUND':
        return 'Không tìm thấy tin đăng';
      case 'AUTH_FORBIDDEN':
        return 'Không có quyền chỉnh sửa tin đăng';
      case 'INVALID_ROUTE':
        return 'Đường dẫn không hợp lệ';
      default:
        return 'Không thể tải tin đăng';
    }
  }

  clearFieldError(field: string): void {
    if (!this.fieldErrors[field]) return;

    const next = { ...this.fieldErrors };
    delete next[field];
    this.fieldErrors = next;
  }

  retry(): void {
    if (this.listingId === null || this.loading) return;
    this.loadListing(this.listingId);
  }

  submit(): void {
    const listing = this.listing;
    const listingId = this.listingId;
    if (this.saving || !listing || listingId === null) return;

    this.errorMessage = '';
    this.fieldErrors = {};

    if (!this.validateForm()) {
      this.cdr.markForCheck();
      return;
    }

    this.saving = true;
    const payload: UpdateListingRequest = {
      title: this.form.title.trim(),
      description: this.form.description.trim()
    };

    this.http
      .updateListing(listingId, payload)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (res) => {
          this.saving = false;

          if (!res.data) {
            this.errorMessage = 'Máy chủ không trả về thông tin tin đăng. Vui lòng thử lại.';
            this.cdr.markForCheck();
            return;
          }

          this.toast.show(res.message || 'Đã cập nhật tin đăng, tin sẽ được duyệt lại trước khi hiển thị công khai.');
          void this.router.navigate(['/owner/listings', listingId]);
        },
        error: (err: HttpErrorResponse) => {
          this.saving = false;
          this.handleSubmitError(err);
          this.cdr.markForCheck();
        }
      });
  }

  private loadListing(listingId: number): void {
    const requestSeq = ++this.requestSeq;
    this.loading = true;
    this.loadError = '';
    this.errorCode = '';
    this.listing = null;

    this.http
      .listingDetail(listingId)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (res) => {
          if (requestSeq !== this.requestSeq) return;

          this.loading = false;

          if (!res.data) {
            this.loadError = 'Máy chủ không trả về thông tin tin đăng. Vui lòng thử lại.';
            this.cdr.markForCheck();
            return;
          }

          this.listing = res.data;
          this.form = {
            title: res.data.title,
            description: res.data.description
          };
          this.cdr.markForCheck();
        },
        error: (err: HttpErrorResponse) => {
          if (requestSeq !== this.requestSeq) return;

          this.loading = false;
          this.listing = null;
          this.loadError = this.describeListingError(err);
          this.cdr.markForCheck();
        }
      });
  }

  private validateForm(): boolean {
    this.fieldErrors = validateListingForm(this.form);
    return Object.keys(this.fieldErrors).length === 0;
  }

  private describeListingError(error: HttpErrorResponse): string {
    const body = error.error as ApiError | undefined;
    this.errorCode = body?.errorCode ?? '';

    switch (body?.errorCode) {
      case 'POST_NOT_FOUND':
        return body?.message ?? 'Tin đăng không còn tồn tại. Vui lòng quay lại danh sách tin đăng.';
      case 'AUTH_FORBIDDEN':
        return body?.message ?? 'Bạn không có quyền chỉnh sửa tin đăng này.';
      default:
        return describeLoadError(error, 'Không thể tải thông tin tin đăng. Vui lòng thử lại.');
    }
  }

  private handleSubmitError(error: HttpErrorResponse): void {
    if ((error.name as string) === 'TimeoutError') {
      this.errorMessage = 'Máy chủ không phản hồi. Vui lòng kiểm tra kết nối và thử lại.';
      return;
    }

    const body = error.error as ApiError | undefined;

    switch (body?.errorCode) {
      case 'VALIDATION_FAILED':
        for (const detail of body?.details ?? []) {
          this.fieldErrors[detail.field] = detail.message;
        }
        if (!body?.details?.length) {
          this.errorMessage = body?.message ?? 'Dữ liệu tin đăng không hợp lệ.';
        }
        break;
      case 'POST_NOT_FOUND':
        this.errorMessage = body?.message ?? 'Tin đăng không còn tồn tại.';
        break;
      case 'AUTH_FORBIDDEN':
        this.errorMessage = body?.message ?? 'Bạn không có quyền cập nhật tin đăng này.';
        break;
      default:
        this.errorMessage =
          sessionErrorMessage(body) ?? body?.message ?? 'Có lỗi xảy ra, vui lòng thử lại.';
    }
  }
}
