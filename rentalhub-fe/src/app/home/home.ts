import { ChangeDetectorRef, Component, DestroyRef, HostListener, OnDestroy, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';

import { DropdownOption } from '../components/dropdown/dropdown';
import { ApiSuccess, UserProfile } from '../models/auth.model';
import { PostFeedItem } from '../models/listing.model';
import { PageData } from '../models/paging.model';
import { ContractReviewEligibility, OwnerReviewSummary, Review } from '../models/review.model';
import { RentalRequestType } from '../models/rental-request.model';
import { RoomSearchQuery, RoomSearchResult, RoomSearchSort, RoomStatus } from '../models/room.model';
import { UserProfileDetail } from '../models/user.model';
import { AuthService } from '../services/auth.service';
import { HttpService } from '../services/http-service';
import { ToastService } from '../services/toast.service';
import { formatDate } from '../utils/display/date-format';
import {
  ROOM_SEARCH_SORT_OPTIONS,
  formatRoomArea,
  formatRoomPrice
} from '../utils/display/room-display';
import { describeLoadError } from '../utils/http/api-error';
import { createDebouncedSearch } from '../utils/search/live-search';

const PAGE_SIZE = 9;
const FEED_IMAGE_PAGE_SIZE = 50;

@Component({
  selector: 'app-home',
  imports: [FormsModule],
  templateUrl: './home.html',
  styleUrl: './home.css'
})
export class HomeComponent implements OnInit, OnDestroy {
  user: UserProfile | null = null;

  rooms: RoomSearchResult[] = [];
  totalElements = 0;
  totalPages = 0;
  page = 0;

  keyword = '';
  province = '';
  priceRange = '';
  minPrice: number | null = null;
  maxPrice: number | null = null;
  minArea: number | null = null;
  maxArea: number | null = null;
  sort: RoomSearchSort = 'newest';
  filtersOpen = false;

  favoriteRoomIds = new Set<number>();
  private readonly pendingFavoriteRoomIds = new Set<number>();
  private readonly failedImageRoomIds = new Set<number>();

  loading = true;
  errorMessage = '';
  formError = '';

  feedByRoomId = new Map<number, PostFeedItem>();

  ownerSummaries = new Map<number, OwnerReviewSummary>();
  reviewables: ContractReviewEligibility[] = [];
  reviewablesLoading = false;
  myReviews: Review[] = [];
  myReviewsLoading = false;
  reviewTarget: ContractReviewEligibility | null = null;
  reviewRating = 5;
  reviewComment = '';
  reviewEditingId: number | null = null;
  reviewSaving = false;
  reviewError = '';
  detailOwnerReviews: Review[] = [];
  detailOwnerReviewsPage = 0;
  detailOwnerReviewsTotalPages = 0;
  detailOwnerReviewsLoading = false;
  detailOwnerReviewsOpen = false;

  detailRoom: RoomSearchResult | null = null;
  /** Ảnh phòng của tin đăng đang xem, theo thứ tự hiển thị. */
  detailImages: string[] = [];
  detailImageIndex = 0;
  detailImagesLoading = false;
  private detailImagesSeq = 0;
  requestRoom: RoomSearchResult | null = null;
  requestType: RentalRequestType = 'RENT';
  requestNote = '';
  requestError = '';
  requestSubmitting = false;
  renterProfile: UserProfileDetail | null = null;
  renterProfileLoading = false;
  renterProfileError = '';

  readonly priceOptions: DropdownOption[] = [
    { value: '', label: 'Tất cả mức giá' },
    { value: '0-2000000', label: 'Dưới 2 triệu' },
    { value: '2000000-3500000', label: '2 - 3,5 triệu' },
    { value: '3500000-5000000', label: '3,5 - 5 triệu' },
    { value: '5000000-10000000', label: '5 - 10 triệu' },
    { value: '10000000-', label: 'Trên 10 triệu' }
  ];

  readonly sortOptions: DropdownOption[] = [...ROOM_SEARCH_SORT_OPTIONS];

  readonly formatPrice = formatRoomPrice;
  readonly formatArea = formatRoomArea;
  readonly formatDate = formatDate;

  private requestSeq = 0;
  private renterProfileSeq = 0;
  private readonly liveSearch = createDebouncedSearch(() => {
    this.page = 0;
    this.loadRooms();
  });

  constructor(
    private http: HttpService,
    private auth: AuthService,
    private toast: ToastService,
    private route: ActivatedRoute,
    private router: Router,
    private cdr: ChangeDetectorRef,
    private destroyRef: DestroyRef
  ) {}

  ngOnInit(): void {
    if (!this.loadSession()) return;

    this.keyword = (this.route.snapshot.queryParamMap.get('keyword') ?? '').trim();
    this.loadRooms();
    this.loadFavoriteRoomIds();
    this.loadFeed();
    if (this.isRenter) {
      this.loadReviewables();
      this.loadMyReviews();
    }

    this.route.queryParamMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((params) => {
      const keyword = (params.get('keyword') ?? '').trim();
      if (keyword === this.keyword) return;

      this.liveSearch.cancel();
      this.keyword = keyword;
      this.page = 0;
      this.loadRooms();
    });
  }

  ngOnDestroy(): void {
    this.liveSearch.cancel();
    this.renterProfileSeq += 1;
  }

  get isRenter(): boolean {
    return this.user?.role === 'RENTER';
  }

  get hasFilters(): boolean {
    return !!(
      this.keyword.trim() ||
      this.province.trim() ||
      this.priceRange ||
      this.minPrice != null ||
      this.maxPrice != null ||
      this.minArea != null ||
      this.maxArea != null
    );
  }

  get activeFilterCount(): number {
    let count = 0;
    if (this.keyword.trim()) count++;
    if (this.province.trim()) count++;
    if (this.priceRange || this.minPrice != null || this.maxPrice != null) count++;
    if (this.minArea != null || this.maxArea != null) count++;
    return count;
  }

  get activePriceLabel(): string {
    if (this.priceRange) {
      const match = this.priceOptions.find((o) => o.value === this.priceRange);
      if (match && match.label) return match.label;
    }
    if (this.minPrice != null && this.maxPrice != null) {
      return `${this.formatPrice(this.minPrice)} – ${this.formatPrice(this.maxPrice)}`;
    }
    if (this.minPrice != null) return `Từ ${this.formatPrice(this.minPrice)}`;
    if (this.maxPrice != null) return `Đến ${this.formatPrice(this.maxPrice)}`;
    return '';
  }

  get activeAreaLabel(): string {
    if (this.minArea != null && this.maxArea != null) {
      return `${this.minArea} – ${this.maxArea} m²`;
    }
    if (this.minArea != null) return `Từ ${this.minArea} m²`;
    if (this.maxArea != null) return `Đến ${this.maxArea} m²`;
    return '';
  }

  clearKeyword(): void {
    this.liveSearch.cancel();
    this.keyword = '';
    this.page = 0;
    this.loadRooms();
  }

  clearProvince(): void {
    this.liveSearch.cancel();
    this.province = '';
    this.page = 0;
    this.loadRooms();
  }

  clearPrice(): void {
    this.onPriceChange('');
  }

  clearArea(): void {
    this.liveSearch.cancel();
    this.minArea = null;
    this.maxArea = null;
    this.page = 0;
    this.loadRooms();
  }

  setQuickArea(min: number | null, max: number | null): void {
    this.liveSearch.cancel();
    if (this.minArea === min && this.maxArea === max) {
      this.minArea = null;
      this.maxArea = null;
    } else {
      this.minArea = min;
      this.maxArea = max;
    }
    this.page = 0;
    this.loadRooms();
  }

  isQuickAreaActive(min: number | null, max: number | null): boolean {
    return this.minArea === min && this.maxArea === max;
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

  get resultRangeLabel(): string {
    if (this.totalElements === 0) return 'Chưa có phòng phù hợp';
    const start = this.page * PAGE_SIZE + 1;
    const end = Math.min((this.page + 1) * PAGE_SIZE, this.totalElements);
    return `Hiển thị ${start}–${end} trong ${this.totalElements} phòng`;
  }

  addressOf(room: RoomSearchResult): string {
    return [room.hostelAddress, room.hostelWard, room.hostelProvince].filter(Boolean).join(', ');
  }

  titleFor(room: RoomSearchResult): string {
    return this.feedByRoomId.get(room.id)?.title?.trim() || room.name;
  }

  descriptionFor(room: RoomSearchResult): string {
    return (
      room.description?.trim() ||
      this.feedByRoomId.get(room.id)?.description?.trim() ||
      'Chưa có mô tả cho phòng này.'
    );
  }

  coverFor(room: RoomSearchResult): string {
    return this.feedByRoomId.get(room.id)?.coverImageUrl ?? '';
  }

  hasCover(room: RoomSearchResult): boolean {
    return !!this.coverFor(room) && !this.failedImageRoomIds.has(room.id);
  }

  onImageError(roomId: number): void {
    this.failedImageRoomIds.add(roomId);
    this.cdr.markForCheck();
  }

  isAvailable(room: RoomSearchResult): boolean {
    return room.status === 'AVAILABLE';
  }

  statusText(status: RoomStatus): string {
    switch (status) {
      case 'AVAILABLE':
        return 'Đang còn trống';
      case 'RENTED':
        return 'Đã có người thuê';
      case 'UNAVAILABLE':
        return 'Tạm ngừng cho thuê';
      default:
        return status;
    }
  }

  depositLabel(room: RoomSearchResult): string {
    return room.deposit > 0 ? `Cọc ${this.formatPrice(room.deposit)}` : 'Không cọc';
  }

  isFavorite(roomId: number): boolean {
    return this.favoriteRoomIds.has(roomId);
  }

  isFavoritePending(roomId: number): boolean {
    return this.pendingFavoriteRoomIds.has(roomId);
  }

  toggleFavorite(room: RoomSearchResult): void {
    if (this.pendingFavoriteRoomIds.has(room.id)) return;

    const removing = this.favoriteRoomIds.has(room.id);
    this.pendingFavoriteRoomIds.add(room.id);
    this.cdr.markForCheck();

    const request = removing
      ? this.http.removeFavoriteRoom(room.id)
      : this.http.addFavoriteRoom(room.id);

    request.subscribe({
      next: () => {
        this.pendingFavoriteRoomIds.delete(room.id);
        if (removing) {
          this.favoriteRoomIds.delete(room.id);
        } else {
          this.favoriteRoomIds.add(room.id);
        }
        this.toast.show(removing
          ? 'Đã bỏ phòng khỏi danh sách yêu thích.'
          : 'Đã thêm phòng vào danh sách yêu thích.');
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.pendingFavoriteRoomIds.delete(room.id);
        this.toast.show(describeLoadError(err, 'Không thể cập nhật phòng yêu thích. Vui lòng thử lại.'));
        this.cdr.markForCheck();
      }
    });
  }

  onFiltersInput(): void {
    this.liveSearch.schedule();
  }

  onSubmit(): void {
    this.liveSearch.cancel();
    if (!this.validateFilters()) return;

    this.filtersOpen = false;
    this.page = 0;
    this.loadRooms();
  }

  onPriceChange(value: string): void {
    this.liveSearch.cancel();
    this.priceRange = this.priceOptions.some((option) => option.value === value) ? value : '';

    const [min, max] = this.priceRange.split('-');
    this.minPrice = min ? Number(min) : null;
    this.maxPrice = max ? Number(max) : null;

    this.page = 0;
    this.loadRooms();
  }

  onSortChange(value: string): void {
    this.liveSearch.cancel();
    if (!this.validateFilters()) return;

    this.sort = this.sortOptions.some((option) => option.value === value)
      ? (value as RoomSearchSort)
      : 'newest';
    this.page = 0;
    this.loadRooms();
  }

  toggleFilters(): void {
    this.filtersOpen = !this.filtersOpen;
  }

  resetFilters(): void {
    this.liveSearch.cancel();
    this.keyword = '';
    this.province = '';
    this.priceRange = '';
    this.minPrice = null;
    this.maxPrice = null;
    this.minArea = null;
    this.maxArea = null;
    this.formError = '';
    this.page = 0;
    this.loadRooms();
  }

  retry(): void {
    if (this.flushPendingSearch()) return;
    this.loadRooms();
    this.loadFeed();
  }

  previousPage(): void {
    if (this.flushPendingSearch()) return;
    if (!this.canGoPrevious || !this.validateFilters()) return;
    this.page -= 1;
    this.loadRooms();
  }

  nextPage(): void {
    if (this.flushPendingSearch()) return;
    if (!this.canGoNext || !this.validateFilters()) return;
    this.page += 1;
    this.loadRooms();
  }

  openDetail(room: RoomSearchResult): void {
    this.detailRoom = room;
    this.detailImages = [];
    this.detailImageIndex = 0;
    this.closeOwnerReviews();
    this.loadDetailImages(room);
    this.cdr.markForCheck();
  }

  closeDetail(): void {
    this.detailImagesSeq += 1;
    this.detailRoom = null;
    this.detailImages = [];
    this.detailImageIndex = 0;
    this.detailImagesLoading = false;
    this.cdr.markForCheck();
  }

  /** Ảnh đang hiển thị trong thư viện; rỗng nghĩa là chưa có ảnh phòng. */
  activeDetailImage(): string {
    return this.detailImages[this.detailImageIndex] ?? '';
  }

  selectDetailImage(index: number): void {
    if (index < 0 || index >= this.detailImages.length) return;
    this.detailImageIndex = index;
    this.cdr.markForCheck();
  }

  nextDetailImage(): void {
    if (this.detailImages.length === 0) return;
    this.selectDetailImage((this.detailImageIndex + 1) % this.detailImages.length);
  }

  prevDetailImage(): void {
    if (this.detailImages.length === 0) return;
    this.selectDetailImage(
      (this.detailImageIndex - 1 + this.detailImages.length) % this.detailImages.length
    );
  }

  onDetailImageError(): void {
    const broken = this.detailImages[this.detailImageIndex];
    this.detailImages = this.detailImages.filter((url) => url !== broken);
    if (this.detailImageIndex >= this.detailImages.length) {
      this.detailImageIndex = Math.max(0, this.detailImages.length - 1);
    }
    this.cdr.markForCheck();
  }

  /**
   * Tải toàn bộ ảnh phòng của tin đăng theo phòng đang mở. Nếu phòng chưa có
   * tin đăng/ảnh thì dùng ảnh bìa từ feed để không hiển thị khung trống.
   */
  private loadDetailImages(room: RoomSearchResult): void {
    const feedItem = this.feedByRoomId.get(room.id);
    const seq = ++this.detailImagesSeq;
    const cover = feedItem?.coverImageUrl?.trim() ?? '';
    if (!feedItem) {
      this.detailImages = cover ? [cover] : [];
      this.detailImagesLoading = false;
      return;
    }

    this.detailImagesLoading = true;
    this.http.postView(feedItem.id).subscribe({
      next: (res) => {
        if (seq !== this.detailImagesSeq) return;
        const urls = (res.data?.images ?? [])
          .map((image) => image.imageUrl?.trim())
          .filter((url): url is string => !!url);
        this.detailImages = urls.length ? urls : (cover ? [cover] : []);
        this.detailImageIndex = 0;
        this.detailImagesLoading = false;
        this.cdr.markForCheck();
      },
      error: () => {
        if (seq !== this.detailImagesSeq) return;
        this.detailImages = cover ? [cover] : [];
        this.detailImageIndex = 0;
        this.detailImagesLoading = false;
        this.cdr.markForCheck();
      }
    });
  }

  /** Mở hội thoại chat cho tin đăng của phòng trong dialog chi tiết (chỉ người thuê). */
  openChat(room: RoomSearchResult): void {
    if (!this.isRenter) return;
    const feedItem = this.feedByRoomId.get(room.id);
    if (!feedItem) return;
    this.detailRoom = null;
    this.router.navigate(['/chat'], { queryParams: { postId: feedItem.id } });
  }

  /** Phòng có tin đăng active (đã tải về trong feed) thì mới cho nhắn tin. */
  hasPostForRoom(room: RoomSearchResult): boolean {
    return this.feedByRoomId.has(room.id);
  }

  openRequestDialog(room: RoomSearchResult): void {
    if (!this.isRenter || !this.isAvailable(room)) return;

    this.detailRoom = null;
    this.requestRoom = room;
    this.requestType = 'RENT';
    this.requestNote = '';
    this.requestError = '';
    this.requestSubmitting = false;
    this.renterProfile = null;
    this.renterProfileLoading = false;
    this.renterProfileError = '';
    this.loadRenterProfile();
    this.cdr.markForCheck();
  }

  closeRequestDialog(): void {
    if (this.requestSubmitting) return;

    this.renterProfileSeq += 1;
    this.requestRoom = null;
    this.requestError = '';
    this.renterProfile = null;
    this.renterProfileLoading = false;
    this.renterProfileError = '';
    this.cdr.markForCheck();
  }

  retryRenterProfile(): void {
    this.loadRenterProfile();
  }

  private loadRenterProfile(): void {
    const profileSeq = ++this.renterProfileSeq;
    this.renterProfileLoading = true;
    this.renterProfileError = '';
    this.renterProfile = null;
    this.cdr.markForCheck();

    this.http.myProfile().subscribe({
      next: (res) => {
        if (profileSeq !== this.renterProfileSeq) return;

        this.renterProfileLoading = false;
        this.renterProfile = res.data ?? null;
        if (!this.renterProfile) {
          this.renterProfileError = 'Không thể tải thông tin người thuê. Vui lòng thử lại.';
        }
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        if (profileSeq !== this.renterProfileSeq) return;

        this.renterProfileLoading = false;
        this.renterProfileError = describeLoadError(
          err,
          'Không thể tải thông tin người thuê. Vui lòng thử lại.'
        );
        this.cdr.markForCheck();
      }
    });
  }

  submitRentalRequest(): void {
    if (!this.requestRoom || this.requestSubmitting) return;

    const room = this.requestRoom;
    const requestType = this.requestType;
    this.requestSubmitting = true;
    this.requestError = '';
    this.cdr.markForCheck();

    this.http.createRentalRequest({
      roomId: room.id,
      requestType,
      note: this.requestNote.trim() || null
    }).subscribe({
      next: () => {
        this.requestSubmitting = false;
        this.renterProfileSeq += 1;
        this.requestRoom = null;
        this.detailRoom = null;
        this.requestNote = '';
        this.toast.show(requestType === 'VIEWING'
          ? 'Đã gửi yêu cầu xem phòng.'
          : 'Đã gửi yêu cầu thuê phòng.');
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.requestSubmitting = false;
        this.requestError = describeLoadError(err, 'Không thể gửi yêu cầu. Vui lòng thử lại.');
        this.cdr.markForCheck();
      }
    });
  }

  @HostListener('document:keydown.escape')
  onEscape(): void {
    if (this.reviewTarget) {
      this.closeReviewForm();
      return;
    }
    if (this.detailOwnerReviewsOpen) {
      this.closeOwnerReviews();
      return;
    }
    if (this.requestRoom) {
      this.closeRequestDialog();
      return;
    }
    if (this.detailRoom) {
      this.closeDetail();
    }
  }

  private flushPendingSearch(): boolean {
    if (!this.liveSearch.isPending()) return false;
    this.liveSearch.flush();
    return true;
  }

  private validateFilters(): boolean {
    if (this.minArea != null && this.maxArea != null && this.minArea > this.maxArea) {
      this.requestSeq += 1;
      this.loading = false;
      this.formError = 'Diện tích tối thiểu không được lớn hơn diện tích tối đa.';
      this.cdr.markForCheck();
      return false;
    }
    return true;
  }

  private loadSession(): boolean {
    const session = this.auth.getSession();

    if (!session) {
      void this.router.navigate(['/auth/login']);
      return false;
    }

    this.user = session.user;
    return true;
  }

  private loadFavoriteRoomIds(): void {
    this.http.favoriteRoomIds().subscribe({
      next: (res: ApiSuccess<number[]>) => {
        this.favoriteRoomIds = new Set(res.data ?? []);
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.toast.show(describeLoadError(err, 'Không thể tải trạng thái phòng yêu thích.'));
        this.cdr.markForCheck();
      }
    });
  }

  /** Ảnh bìa nằm trong feed tin đăng; ghép theo roomId để card tìm kiếm có ảnh thật. */
  private loadFeed(): void {
    this.http.postFeed({ page: 0, size: FEED_IMAGE_PAGE_SIZE }).subscribe({
      next: (res: ApiSuccess<PageData<PostFeedItem>>) => {
        const items = res.data?.content ?? [];
        this.feedByRoomId = new Map(items.map((item) => [item.roomId, item]));
        this.cdr.markForCheck();
      },
      error: () => {
        // Danh sách phòng vẫn dùng được khi feed ảnh bìa tạm thời lỗi.
        this.cdr.markForCheck();
      }
    });
  }

  private loadRooms(): void {
    if (!this.validateFilters()) return;

    this.formError = '';
    const requestSeq = ++this.requestSeq;
    this.loading = true;
    this.errorMessage = '';
    this.cdr.markForCheck();

    const query: RoomSearchQuery = {
      keyword: this.keyword,
      province: this.province,
      minPrice: this.minPrice,
      maxPrice: this.maxPrice,
      minArea: this.minArea,
      maxArea: this.maxArea,
      sort: this.sort,
      page: this.page,
      size: PAGE_SIZE
    };

    this.http.searchRooms(query).subscribe({
      next: (res: ApiSuccess<PageData<RoomSearchResult>>) => {
        if (requestSeq !== this.requestSeq) return;

        this.loading = false;
        this.rooms = res.data?.content ?? [];
        this.totalElements = res.data?.totalElements ?? 0;
        this.totalPages = res.data?.totalPages ?? 0;
        this.page = res.data?.page ?? this.page;
        this.loadOwnerSummaries();
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        if (requestSeq !== this.requestSeq) return;

        this.loading = false;
        this.rooms = [];
        this.totalElements = 0;
        this.totalPages = 0;
        this.errorMessage = describeLoadError(err, 'Không thể tải danh sách phòng. Vui lòng thử lại.');
        this.cdr.markForCheck();
      }
    });
  }
  /* ================= Đánh giá uy tín chủ trọ ================= */

  ownerSummaryOf(room: RoomSearchResult): OwnerReviewSummary | null {
    return this.ownerSummaries.get(room.ownerId) ?? null;
  }

  filledStars(averageRating: number): number {
    return Math.max(1, Math.min(5, Math.round(averageRating)));
  }

  starsText(rating: number): string {
    return '★'.repeat(rating) + '☆'.repeat(5 - rating);
  }

  private loadOwnerSummaries(): void {
    const ownerIds = [...new Set(this.rooms.map((room) => room.ownerId))]
      .filter((ownerId) => !this.ownerSummaries.has(ownerId));

    ownerIds.forEach((ownerId) => {
      this.http.ownerReviewSummary(ownerId).subscribe({
        next: (res) => {
          if (res.data) {
            this.ownerSummaries.set(ownerId, res.data);
          }
          this.cdr.markForCheck();
        },
        error: () => {
          this.cdr.markForCheck();
        }
      });
    });
  }

  private loadReviewables(): void {
    this.reviewablesLoading = true;
    this.cdr.markForCheck();

    this.http.reviewableContracts().subscribe({
      next: (res) => {
        this.reviewablesLoading = false;
        this.reviewables = res.data ?? [];
        this.cdr.markForCheck();
      },
      error: () => {
        this.reviewablesLoading = false;
        this.cdr.markForCheck();
      }
    });
  }

  private loadMyReviews(): void {
    this.myReviewsLoading = true;
    this.cdr.markForCheck();

    this.http.myReviews(0, 20).subscribe({
      next: (res) => {
        this.myReviewsLoading = false;
        this.myReviews = res.data?.content ?? [];
        this.cdr.markForCheck();
      },
      error: () => {
        this.myReviewsLoading = false;
        this.cdr.markForCheck();
      }
    });
  }

  submitReview(): void {
    if (!this.reviewTarget || this.reviewSaving) return;

    if (this.reviewRating < 1) {
      this.reviewError = 'Vui lòng chọn số sao đánh giá.';
      this.cdr.markForCheck();
      return;
    }
    if (!this.reviewComment.trim()) {
      this.reviewError = 'Vui lòng nhập nội dung đánh giá.';
      this.cdr.markForCheck();
      return;
    }

    this.reviewSaving = true;
    this.reviewError = '';
    this.cdr.markForCheck();

    const editingId = this.reviewEditingId;
    const request = editingId
      ? this.http.updateReview(editingId, {
          rating: this.reviewRating,
          comment: this.reviewComment.trim()
        })
      : this.http.createReview({
          rentalContractId: this.reviewTarget.contractId,
          rating: this.reviewRating,
          comment: this.reviewComment.trim()
        });

    request.subscribe({
      next: () => {
        this.reviewSaving = false;
        this.toast.show(editingId
          ? 'Đã cập nhật đánh giá của bạn.'
          : 'Cảm ơn bạn đã đánh giá trải nghiệm thuê phòng!');
        this.reviewTarget = null;
        this.reviewEditingId = null;
        this.reviewComment = '';
        this.ownerSummaries.clear();
        this.loadOwnerSummaries();
        this.loadReviewables();
        this.loadMyReviews();
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.reviewSaving = false;
        this.reviewError = describeLoadError(err, 'Không thể gửi đánh giá. Vui lòng thử lại.');
        this.cdr.markForCheck();
      }
    });
  }

  loadOwnerReviews(next: boolean): void {
    const ownerId = this.detailRoom?.ownerId;
    if (!ownerId || this.detailOwnerReviewsLoading) return;

    const page = next ? this.detailOwnerReviewsPage + 1 : 0;
    this.detailOwnerReviewsLoading = true;
    this.detailOwnerReviewsOpen = true;
    this.cdr.markForCheck();

    this.http.ownerReviews(ownerId, page, 5).subscribe({
      next: (res) => {
        this.detailOwnerReviewsLoading = false;
        const content = res.data?.content ?? [];
        this.detailOwnerReviews = next
          ? [...this.detailOwnerReviews, ...content]
          : content;
        this.detailOwnerReviewsPage = res.data?.page ?? page;
        this.detailOwnerReviewsTotalPages = res.data?.totalPages ?? 0;
        this.cdr.markForCheck();
      },
      error: () => {
        this.detailOwnerReviewsLoading = false;
        this.cdr.markForCheck();
      }
    });
  }

  closeOwnerReviews(): void {
    this.detailOwnerReviewsOpen = false;
    this.detailOwnerReviews = [];
    this.detailOwnerReviewsPage = 0;
    this.detailOwnerReviewsTotalPages = 0;
    this.cdr.markForCheck();
  }

  openReviewForm(target: ContractReviewEligibility): void {
    const existing = this.myReviews.find(
      (review) => review.rentalContractId === target.contractId
    );

    this.reviewTarget = target;
    this.reviewEditingId = existing?.id ?? target.existingReviewId;
    this.reviewRating = existing?.rating ?? 5;
    this.reviewComment = existing?.comment ?? '';
    this.reviewError = '';
    this.cdr.markForCheck();
  }

  startEditReview(review: Review): void {
    this.reviewTarget = {
      contractId: review.rentalContractId,
      eligible: true,
      roomName: review.roomName ?? 'Phòng đã thuê',
      hostelName: '',
      ownerId: review.ownerId,
      ownerName: '',
      startDate: '',
      endDate: null,
      endedAt: null,
      monthsRented: 0,
      minMonthsRequired: 3,
      alreadyReviewed: true,
      existingReviewId: review.id,
      reasons: []
    };
    this.reviewEditingId = review.id;
    this.reviewRating = review.rating;
    this.reviewComment = review.comment;
    this.reviewError = '';
    this.cdr.markForCheck();
  }

  closeReviewForm(): void {
    if (this.reviewSaving) return;
    this.reviewTarget = null;
    this.reviewEditingId = null;
    this.reviewError = '';
    this.cdr.markForCheck();
  }

}
