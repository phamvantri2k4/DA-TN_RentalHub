import { ChangeDetectorRef, Component, HostListener, OnDestroy, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Subject, takeUntil } from 'rxjs';

import { ApiError } from '../../models/auth.model';
import { ListingDetail, ListingVisibilityStatus } from '../../models/listing.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { formatDateText, formatDateTimeText } from '../../utils/display/date-format';
import { formatHostelAddress } from '../../utils/display/hostel-display';
import { listingStatusClass, listingStatusLabel } from '../../utils/display/listing-display';
import {
  formatRoomArea,
  formatRoomPrice,
  roomStatusClass,
  roomStatusLabel,
} from '../../utils/display/room-display';
import { describeLoadError } from '../../utils/http/api-error';
import { parsePositiveId } from '../../utils/route/route-id';
import { OriginNavigationService } from '../../utils/navigation/origin-navigation.service';
import { CaptureOriginDirective } from '../../utils/navigation/capture-origin.directive';

@Component({
  selector: 'app-listing-detail',
  imports: [RouterLink, CaptureOriginDirective],
  styleUrls: [
    '../room-detail/room-detail-card-shared.css',
    '../shared/listing-status.css',
    './listing-detail.css',
  ],
  templateUrl: './listing-detail.html',
})
export class ListingDetailComponent implements OnInit, OnDestroy {
  listing: ListingDetail | null = null;
  listingId: number | null = null;

  loading = true;
  errorMessage = '';
  activeImageIndex = 0;
  showDeleteDialog = false;
  deleting = false;
  deleteErrorMessage = '';
  updatingStatus = false;
  statusErrorMessage = '';

  formatPrice = formatRoomPrice;
  formatArea = formatRoomArea;

  readonly listingStatusText = listingStatusLabel;
  readonly listingStatusTone = listingStatusClass;
  readonly roomStatusText = roomStatusLabel;
  readonly roomStatusTone = roomStatusClass;
  readonly createdAtText = formatDateTimeText;
  readonly updatedAtText = formatDateTimeText;
  readonly createdDateText = formatDateText;

  private errorCode = '';
  private readonly destroy$ = new Subject<void>();
  private requestSeq = 0;

  constructor(
    private route: ActivatedRoute,
    private router: Router,
    private http: HttpService,
    private toast: ToastService,
    private cdr: ChangeDetectorRef,
    private originNav: OriginNavigationService,
  ) {}

  ngOnInit(): void {
    this.route.paramMap.pipe(takeUntil(this.destroy$)).subscribe((params) => {
      const listingId = parsePositiveId(params.get('listingId'));

      this.listingId = listingId;
      this.listing = null;
      this.activeImageIndex = 0;
      this.showDeleteDialog = false;
      this.deleting = false;
      this.deleteErrorMessage = '';
      this.updatingStatus = false;
      this.statusErrorMessage = '';
      this.errorCode = '';

      if (listingId === null) {
        this.requestSeq++;
        this.loading = false;
        this.errorMessage = 'Mã tin đăng không hợp lệ.';
        this.errorCode = 'INVALID_ROUTE';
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

  retry(): void {
    if (this.listingId === null || this.loading) return;
    this.loadListing(this.listingId);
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
        return 'Không có quyền xem tin đăng';
      default:
        return 'Không thể xem tin đăng';
    }
  }

  get backLink(): string {
    // "Mở từ đâu → đóng quay về đó": nguồn được ghi nhận khi bấm nút xem tin.
    return this.originNav.peekOrigin() ?? this.fallbackBackLink;
  }

  private get fallbackBackLink(): string {
    const listing = this.listing;
    return listing
      ? `/owner/hostels/${listing.hostelId}/rooms/${listing.roomId}`
      : '/owner/listings';
  }

  get backLabel(): string {
    if (this.backLink !== this.fallbackBackLink) return 'Quay lại trang trước';
    return this.listing ? 'Về chi tiết phòng' : 'Về danh sách tin đăng';
  }

  get address(): string {
    const listing = this.listing;
    return listing
      ? formatHostelAddress({
          address: listing.hostelAddress,
          ward: listing.hostelWard,
          province: listing.hostelProvince,
        })
      : '';
  }

  get activeImage(): string {
    const images = this.listing?.images;
    return images?.[this.activeImageIndex]?.imageUrl ?? '';
  }

  get imageCount(): number {
    return this.listing?.images?.length ?? 0;
  }

  get activeImagePosition(): string {
    return this.imageCount > 0 ? `${this.activeImageIndex + 1}/${this.imageCount}` : '';
  }

  get statusToggleTarget(): ListingVisibilityStatus | null {
    switch (this.listing?.status) {
      case 'PUBLISHED':
        return 'HIDDEN';
      case 'HIDDEN':
        return 'PUBLISHED';
      default:
        return null;
    }
  }

  get statusToggleLabel(): string {
    return this.statusToggleTarget === 'HIDDEN' ? 'Ẩn tin' : 'Hiển thị tin';
  }

  get statusToggleTitle(): string {
    return this.statusToggleTarget === 'HIDDEN'
      ? 'Ẩn tin đăng khỏi người thuê'
      : 'Hiển thị lại tin đăng với người thuê';
  }

  selectImage(index: number): void {
    if (index < 0 || index >= this.imageCount || index === this.activeImageIndex) return;

    this.activeImageIndex = index;
    this.cdr.markForCheck();
  }

  private loadListing(listingId: number): void {
    const requestSeq = ++this.requestSeq;
    this.loading = true;
    this.errorMessage = '';
    this.errorCode = '';
    this.listing = null;
    this.activeImageIndex = 0;

    this.http.listingDetail(listingId).subscribe({
      next: (res) => {
        if (requestSeq !== this.requestSeq) return;

        this.loading = false;

        if (!res.data) {
          this.errorMessage = 'Máy chủ không trả về thông tin tin đăng. Vui lòng thử lại.';
          this.cdr.markForCheck();
          return;
        }

        this.listing = res.data;
        this.cdr.markForCheck();
      },
      error: (error: HttpErrorResponse) => {
        if (requestSeq !== this.requestSeq) return;

        this.loading = false;
        this.listing = null;
        this.errorMessage = this.describeListingError(error);
        this.cdr.markForCheck();
      },
    });
  }

  private describeListingError(error: HttpErrorResponse): string {
    const body = error.error as ApiError | undefined;
    this.errorCode = body?.errorCode ?? '';

    switch (body?.errorCode) {
      case 'POST_NOT_FOUND':
        return body?.message ?? 'Tin đăng không còn tồn tại. Vui lòng quay lại trang phòng.';
      case 'AUTH_FORBIDDEN':
        return body?.message ?? 'Bạn không có quyền xem tin đăng này.';
      default:
        return describeLoadError(error, 'Không thể tải thông tin tin đăng. Vui lòng thử lại.');
    }
  }

  @HostListener('document:keydown.escape')
  handleEscape(): void {
    this.closeDeleteDialog();
  }

  openDeleteDialog(): void {
    if (this.deleting || !this.listing) return;
    this.deleteErrorMessage = '';
    this.toast.dismiss();
    this.showDeleteDialog = true;
  }

  closeDeleteDialog(): void {
    if (this.deleting) return;
    this.showDeleteDialog = false;
  }

  deleteListing(): void {
    const listing = this.listing;
    if (!listing || this.deleting) return;

    this.deleting = true;
    this.deleteErrorMessage = '';

    this.http.deleteListing(listing.id).subscribe({
      next: (res) => {
        this.deleting = false;
        this.showDeleteDialog = false;
        this.toast.show(res.message || 'Xoá tin đăng thành công.');
        void this.router.navigate([
          '/owner/hostels',
          listing.hostelId,
          'rooms',
          listing.roomId,
        ]);
      },
      error: (error: HttpErrorResponse) => {
        this.deleting = false;
        this.deleteErrorMessage = this.describeDeleteError(error);
        this.cdr.markForCheck();
      },
    });
  }

  private describeDeleteError(error: HttpErrorResponse): string {
    const body = error.error as ApiError | undefined;

    switch (body?.errorCode) {
      case 'POST_NOT_FOUND':
        return body?.message ?? 'Tin đăng không còn tồn tại. Vui lòng tải lại danh sách tin đăng.';
      case 'AUTH_FORBIDDEN':
        return body?.message ?? 'Bạn không có quyền xoá tin đăng này.';
      case 'POST_DELETE_CONFLICT':
        return body?.message ?? 'Không thể xoá tin đăng đang có dữ liệu liên quan.';
      default:
        return body?.message ?? 'Không thể xoá tin đăng. Vui lòng thử lại.';
    }
  }

  toggleListingStatus(): void {
    const listing = this.listing;
    const target = this.statusToggleTarget;
    if (!listing || !target || this.updatingStatus || this.deleting) return;

    const requestSeq = this.requestSeq;
    this.updatingStatus = true;
    this.statusErrorMessage = '';

    this.http.updateListingStatus(listing.id, { status: target }).subscribe({
      next: (res) => {
        if (requestSeq !== this.requestSeq) return;

        this.updatingStatus = false;

        if (!res.data) {
          this.statusErrorMessage = 'Máy chủ không trả về trạng thái mới. Vui lòng thử lại.';
          this.cdr.markForCheck();
          return;
        }

        this.listing = {
          ...listing,
          status: res.data.status,
          updatedAt: res.data.updatedAt,
        };
        this.toast.show(
          res.message || (target === 'HIDDEN' ? 'Đã ẩn tin đăng.' : 'Đã hiển thị tin đăng.'),
        );
        this.cdr.markForCheck();
      },
      error: (error: HttpErrorResponse) => {
        if (requestSeq !== this.requestSeq) return;

        this.updatingStatus = false;
        this.statusErrorMessage = this.describeStatusError(error, target);
        this.cdr.markForCheck();
      },
    });
  }

  private describeStatusError(
    error: HttpErrorResponse,
    target: ListingVisibilityStatus,
  ): string {
    const body = error.error as ApiError | undefined;

    switch (body?.errorCode) {
      case 'POST_NOT_FOUND':
        return body?.message ?? 'Tin đăng không còn tồn tại. Vui lòng tải lại danh sách tin đăng.';
      case 'AUTH_FORBIDDEN':
        return body?.message ?? 'Bạn không có quyền thay đổi trạng thái tin đăng này.';
      case 'POST_STATUS_UPDATE_CONFLICT':
        return (
          body?.message ??
          (target === 'HIDDEN'
            ? 'Chỉ có thể ẩn tin đăng đang hiển thị.'
            : 'Chỉ có thể hiển thị lại tin đăng đang ẩn.')
        );
      case 'POST_ROOM_NOT_AVAILABLE':
        return body?.message ?? 'Phòng không ở trạng thái sẵn cho thuê nên chưa thể đăng tin.';
      case 'POST_ALREADY_EXISTS':
        return (
          body?.message ??
          'Phòng đã có tin đăng đang hoạt động. Vui lòng quản lý tin đăng hiện có.'
        );
      case 'VALIDATION_FAILED':
        return body?.message ?? 'Trạng thái tin đăng không hợp lệ.';
      default:
        return body?.message ?? 'Không thể cập nhật trạng thái tin đăng. Vui lòng thử lại.';
    }
  }
}
