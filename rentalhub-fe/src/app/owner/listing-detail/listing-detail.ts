import { ChangeDetectorRef, Component, OnDestroy, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Subject, takeUntil } from 'rxjs';

import { ApiError } from '../../models/auth.model';
import { ListingDetail } from '../../models/listing.model';
import { HttpService } from '../../services/http-service';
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

@Component({
  selector: 'app-listing-detail',
  imports: [RouterLink],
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
    private http: HttpService,
    private cdr: ChangeDetectorRef,
  ) {}

  ngOnInit(): void {
    this.route.paramMap.pipe(takeUntil(this.destroy$)).subscribe((params) => {
      const listingId = parsePositiveId(params.get('listingId'));

      this.listingId = listingId;
      this.listing = null;
      this.activeImageIndex = 0;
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
    const listing = this.listing;
    return listing
      ? `/owner/hostels/${listing.hostelId}/rooms/${listing.roomId}`
      : '/owner/listings';
  }

  get backLabel(): string {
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
}
