import { ChangeDetectorRef, Component, OnDestroy, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { OriginNavigationService } from '../../utils/navigation/origin-navigation.service';
import { CaptureOriginDirective } from '../../utils/navigation/capture-origin.directive';
import { Subject, forkJoin, takeUntil } from 'rxjs';

import { ApiError } from '../../models/auth.model';
import { Hostel } from '../../models/hostel.model';
import { CreateListingRequest, Listing } from '../../models/listing.model';
import { Room, RoomImage } from '../../models/room.model';
import { DropdownComponent, DropdownOption } from '../../components/dropdown/dropdown';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { formatDateTimeText } from '../../utils/display/date-format';
import { formatHostelAddress } from '../../utils/display/hostel-display';
import { listingStatusClass, listingStatusLabel } from '../../utils/display/listing-display';
import { formatRoomArea, formatRoomPrice, roomStatusLabel } from '../../utils/display/room-display';
import {
  emptyListingForm,
  ListingFormValue,
  validateListingForm
} from '../../utils/form/listing-form';
import { describeLoadError, sessionErrorMessage } from '../../utils/http/api-error';
import { parsePositiveId } from '../../utils/route/route-id';

const HOSTEL_OPTIONS_SIZE = 100;

@Component({
  selector: 'app-create-listing',
  imports: [FormsModule, RouterLink, DropdownComponent, CaptureOriginDirective],
  templateUrl: './create-listing.html',
  styleUrls: ['../create-room/create-room.css', '../shared/listing-status.css', './create-listing.css']
})
export class CreateListingComponent implements OnInit, OnDestroy {
  form: ListingFormValue = emptyListingForm();

  hostels: Hostel[] = [];
  hostelsLoading = true;
  hostelsError = '';

  hostelId: number | null = null;
  rooms: Room[] = [];
  roomsLoading = false;
  roomsError = '';
  roomId: number | null = null;
  room: Room | null = null;
  activeRoomIds = new Set<number>();
  images: RoomImage[] = [];
  imagesLoading = false;
  activeImageIndex = 0;
  noticeMessage = '';

  fieldErrors: Record<string, string> = {};
  errorMessage = '';
  saving = false;
  createdListing: Listing | null = null;

  formatPrice = formatRoomPrice;
  formatArea = formatRoomArea;
  readonly listingStatusText = listingStatusLabel;
  readonly listingStatusTone = listingStatusClass;
  readonly createdAtText = (value: string) => formatDateTimeText(value, 'Vừa xong');

  private readonly destroy$ = new Subject<void>();
  private hostelRequestSeq = 0;
  private roomRequestSeq = 0;
  private imageRequestSeq = 0;
  private initialHostelId: number | null = null;
  private initialRoomId: number | null = null;

  constructor(
    private route: ActivatedRoute,
    private router: Router,
    private http: HttpService,
    private toast: ToastService,
    private cdr: ChangeDetectorRef,
    private originNav: OriginNavigationService
  ) {}

  /** "Mở từ đâu → đóng quay về đó": back/huỷ về trang đã mở form (fallback: danh sách tin đăng). */
  get backLink(): string {
    return this.originNav.peekOrigin() ?? '/owner/listings';
  }

  ngOnInit(): void {
    const params = this.route.snapshot.queryParamMap;
    this.initialHostelId = parsePositiveId(params.get('hostelId'));
    this.initialRoomId = parsePositiveId(params.get('roomId'));
    this.loadHostels();
  }

  ngOnDestroy(): void {
    this.hostelRequestSeq++;
    this.roomRequestSeq++;
    this.imageRequestSeq++;
    this.destroy$.next();
    this.destroy$.complete();
  }

  get selectedHostel(): Hostel | null {
    return this.hostels.find((hostel) => hostel.id === this.hostelId) ?? null;
  }

  get hostelValue(): string {
    return this.hostelId !== null ? String(this.hostelId) : '';
  }

  get hostelOptions(): DropdownOption[] {
    return [
      { value: '', label: 'Chọn nhà trọ' },
      ...this.hostels.map((hostel) => ({ value: String(hostel.id), label: hostel.name }))
    ];
  }

  get roomValue(): string {
    return this.roomId !== null ? String(this.roomId) : '';
  }

  get roomOptions(): DropdownOption[] {
    return [
      { value: '', label: this.roomPlaceholder },
      ...this.rooms.map((room) => ({
        value: String(room.id),
        label: this.roomOptionLabel(room),
        disabled: !this.isRoomSelectable(room)
      }))
    ];
  }

  get address(): string {
    return this.selectedHostel
      ? formatHostelAddress(this.selectedHostel) || 'Chưa cập nhật địa chỉ'
      : 'Chưa cập nhật địa chỉ';
  }

  get coverImage(): string | null {
    return this.images[this.activeImageIndex]?.imageUrl ?? this.images[0]?.imageUrl ?? null;
  }

  get activeImagePosition(): string {
    return this.images.length > 1
      ? `${this.activeImageIndex + 1}/${this.images.length}`
      : '';
  }

  get previewTitle(): string {
    return this.form.title.trim() || 'Tiêu đề tin đăng';
  }

  get previewDescription(): string {
    return (
      this.form.description.trim() ||
      'Mô tả chi tiết về phòng, tiện ích và điều kiện thuê sẽ hiển thị ở đây.'
    );
  }

  get previewRoomStatus(): string {
    return this.room ? roomStatusLabel(this.room.status) : '';
  }

  get selectedRoomHasListing(): boolean {
    return this.roomId !== null && this.activeRoomIds.has(this.roomId);
  }

  get selectedRoomUnavailable(): boolean {
    return this.room !== null && this.room.status !== 'AVAILABLE';
  }

  get roomSelectable(): boolean {
    return this.room !== null && !this.selectedRoomHasListing && !this.selectedRoomUnavailable;
  }

  get availableRoomCount(): number {
    return this.rooms.filter((room) => this.isRoomSelectable(room)).length;
  }

  get postedRoomCount(): number {
    return this.rooms.filter((room) => this.activeRoomIds.has(room.id)).length;
  }

  get roomAvailabilityHint(): string {
    if (!this.hostelId || this.roomsLoading) return '';
    if (this.roomsError) return '';
    if (this.rooms.length === 0) return 'Nhà trọ này chưa có phòng để đăng tin.';

    const available = this.availableRoomCount;
    const posted = this.postedRoomCount;
    const parts = [`${available} phòng có thể đăng tin`];

    if (posted > 0) parts.push(`${posted} phòng đã có bài đăng`);

    const unavailable = this.rooms.length - available - posted;
    if (unavailable > 0) parts.push(`${unavailable} phòng không sẵn cho thuê`);

    return parts.join(' · ');
  }

  get roomPlaceholder(): string {
    if (!this.hostelId) return 'Chọn nhà trọ trước';
    if (this.roomsLoading) return 'Đang tải danh sách phòng...';
    if (this.roomsError) return 'Chưa tải được danh sách phòng';
    if (this.rooms.length === 0) return 'Nhà trọ chưa có phòng';
    return 'Chọn phòng';
  }

  get isSingleHostel(): boolean {
    return this.hostels.length === 1;
  }

  get createdRoomLink(): string {
    const listing = this.createdListing;
    return listing
      ? `/owner/hostels/${listing.hostelId}/rooms/${listing.roomId}`
      : '/owner/hostels';
  }

  get createdHostelLink(): string {
    const listing = this.createdListing;
    return listing ? `/owner/hostels/${listing.hostelId}` : '/owner/hostels';
  }

  isRoomSelectable(room: Room): boolean {
    return room.status === 'AVAILABLE' && !this.activeRoomIds.has(room.id);
  }

  roomOptionLabel(room: Room): string {
    if (this.activeRoomIds.has(room.id)) {
      return `${room.name} — Đã có bài đăng`;
    }

    if (room.status !== 'AVAILABLE') {
      return `${room.name} — ${roomStatusLabel(room.status)} (không thể đăng tin)`;
    }

    return `${room.name} — ${formatRoomPrice(room.price)}/tháng`;
  }

  formatDeposit(value: number): string {
    return value > 0 ? formatRoomPrice(value) : 'Không yêu cầu';
  }

  selectImage(index: number): void {
    if (index < 0 || index >= this.images.length || index === this.activeImageIndex) return;

    this.activeImageIndex = index;
    this.cdr.markForCheck();
  }

  clearFieldError(field: string): void {
    if (!this.fieldErrors[field]) return;

    const next = { ...this.fieldErrors };
    delete next[field];
    this.fieldErrors = next;
  }

  onHostelChange(hostelId: number | null): void {
    if (hostelId === this.hostelId) return;

    this.hostelId = hostelId;
    this.resetRoomSelection();

    if (hostelId === null) {
      this.hostelRequestSeq++;
      this.roomRequestSeq++;
      this.rooms = [];
      this.roomsLoading = false;
      this.roomsError = '';
      this.noticeMessage = '';
      this.updateQueryParams();
      this.cdr.markForCheck();
      return;
    }

    this.loadRooms(hostelId);
  }

  onHostelDropdownChange(value: string): void {
    this.onHostelChange(parsePositiveId(value));
  }

  onRoomDropdownChange(value: string): void {
    this.onRoomChange(parsePositiveId(value));
  }

  onRoomChange(roomId: number | null): void {
    if (roomId === this.roomId) return;

    this.resetRoomSelection();
    this.noticeMessage = '';
    this.errorMessage = '';

    if (roomId === null) {
      this.updateQueryParams();
      this.cdr.markForCheck();
      return;
    }

    const room = this.rooms.find((item) => item.id === roomId);

    if (!room) {
      this.noticeMessage = 'Không tìm thấy phòng đã chọn. Vui lòng chọn lại.';
    } else if (!this.isRoomSelectable(room)) {
      this.noticeMessage = this.activeRoomIds.has(room.id)
        ? `Phòng ${room.name} đã có bài đăng nên không thể chọn. Hãy chọn phòng khác.`
        : `Phòng ${room.name} đang ${roomStatusLabel(room.status).toLowerCase()} nên không thể đăng tin.`;
    } else {
      this.roomId = room.id;
      this.room = room;
      this.loadImages(room.id);
    }

    this.updateQueryParams();
    this.cdr.markForCheck();
  }

  retryHostels(): void {
    this.loadHostels();
  }

  retryRooms(): void {
    if (this.hostelId === null || this.roomsLoading) return;
    this.loadRooms(this.hostelId);
  }

  startAnother(): void {
    const hostelId = this.hostelId;

    this.createdListing = null;
    this.saving = false;
    this.errorMessage = '';
    this.fieldErrors = {};
    this.noticeMessage = '';
    this.resetRoomSelection();

    if (hostelId !== null) {
      this.loadRooms(hostelId);
    } else {
      this.loadHostels();
    }

    this.cdr.markForCheck();
  }

  submit(): void {
    const room = this.room;
    if (this.saving) return;

    this.errorMessage = '';
    this.fieldErrors = {};

    if (!room) {
      this.errorMessage = 'Vui lòng chọn nhà trọ và phòng trước khi đăng tin.';
      this.cdr.markForCheck();
      return;
    }

    if (this.activeRoomIds.has(room.id)) {
      this.errorMessage =
        'Phòng đã có bài đăng đang hoạt động. Hãy chọn phòng khác hoặc quản lý tin đăng hiện có.';
      this.cdr.markForCheck();
      return;
    }

    if (room.status !== 'AVAILABLE') {
      this.errorMessage =
        'Phòng không ở trạng thái sẵn cho thuê. Hãy mở lại phòng trước khi đăng tin.';
      this.cdr.markForCheck();
      return;
    }

    if (!this.validateForm()) {
      this.cdr.markForCheck();
      return;
    }

    this.saving = true;
    const payload: CreateListingRequest = {
      roomId: room.id,
      title: this.form.title.trim(),
      description: this.form.description.trim()
    };

    this.http
      .createListing(payload)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (res) => {
          this.saving = false;

          if (!res.data) {
            this.errorMessage = 'Máy chủ không trả về thông tin tin đăng. Vui lòng thử lại.';
            this.cdr.markForCheck();
            return;
          }

          this.createdListing = res.data;
          this.activeRoomIds = new Set([...this.activeRoomIds, room.id]);
          this.toast.show(res.message || 'Đăng tin thành công.');
          this.cdr.markForCheck();
        },
        error: (err: HttpErrorResponse) => {
          this.saving = false;
          this.handleSubmitError(err);
          this.cdr.markForCheck();
        }
      });
  }

  private validateForm(): boolean {
    this.fieldErrors = validateListingForm(this.form);
    return Object.keys(this.fieldErrors).length === 0;
  }

  private loadHostels(): void {
    const requestSeq = ++this.hostelRequestSeq;
    this.hostelsLoading = true;
    this.hostelsError = '';

    this.http
      .hostelList({ page: 0, size: HOSTEL_OPTIONS_SIZE })
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (res) => {
          if (requestSeq !== this.hostelRequestSeq) return;

          this.hostelsLoading = false;

          if (!res.data) {
            this.hostels = [];
            this.hostelsError = 'Máy chủ không trả về danh sách nhà trọ. Vui lòng thử lại.';
            this.cdr.markForCheck();
            return;
          }

          this.hostels = res.data.content ?? [];
          this.cdr.markForCheck();

          if (this.hostels.length === 0) {
            this.hostelId = null;
            this.rooms = [];
            this.activeRoomIds = new Set();
            this.noticeMessage = '';
            this.resetRoomSelection();
            this.updateQueryParams();
            return;
          }

          const initialHostelId = this.initialHostelId;
          const initialRoomId = this.initialRoomId;
          this.initialHostelId = null;
          this.initialRoomId = null;

          const preselectedHostel = initialHostelId !== null
            ? this.hostels.find((hostel) => hostel.id === initialHostelId) ?? null
            : null;

          if (initialHostelId !== null && !preselectedHostel) {
            this.noticeMessage =
              'Không tìm thấy nhà trọ của phòng cần đăng tin. Vui lòng chọn lại.';
            this.cdr.markForCheck();
            return;
          }

          if (preselectedHostel) {
            this.hostelId = preselectedHostel.id;
            this.loadRooms(preselectedHostel.id, initialRoomId);
            return;
          }

          const onlyHostel = this.isSingleHostel ? this.hostels[0] : null;
          if (onlyHostel) {
            this.hostelId = onlyHostel.id;
            this.loadRooms(onlyHostel.id);
          }
        },
        error: (err: HttpErrorResponse) => {
          if (requestSeq !== this.hostelRequestSeq) return;

          this.hostelsLoading = false;
          this.hostels = [];
          this.hostelsError = describeLoadError(
            err,
            'Không thể tải danh sách nhà trọ. Vui lòng thử lại.'
          );
          this.cdr.markForCheck();
        }
      });
  }

  private loadRooms(hostelId: number, preselectedRoomId: number | null = null): void {
    const requestSeq = ++this.roomRequestSeq;
    this.roomsLoading = true;
    this.roomsError = '';
    this.rooms = [];
    this.activeRoomIds = new Set();
    this.noticeMessage = '';
    this.resetRoomSelection();
    this.updateQueryParams();

    forkJoin({
      rooms: this.http.hostelRooms(hostelId),
      activeRoomIds: this.http.activeListingRoomIds(hostelId)
    })
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: ({ rooms, activeRoomIds }) => {
          if (requestSeq !== this.roomRequestSeq) return;

          this.roomsLoading = false;
          this.rooms = rooms.data ?? [];
          this.activeRoomIds = new Set(activeRoomIds.data ?? []);

          if (preselectedRoomId !== null) {
            this.selectPreselectedRoom(preselectedRoomId);
          }

          this.cdr.markForCheck();
        },
        error: (err: HttpErrorResponse) => {
          if (requestSeq !== this.roomRequestSeq) return;

          this.roomsLoading = false;
          this.rooms = [];
          this.activeRoomIds = new Set();
          this.roomsError = describeLoadError(
            err,
            'Không thể tải danh sách phòng. Vui lòng thử lại.'
          );
          this.cdr.markForCheck();
        }
      });

    this.cdr.markForCheck();
  }

  private selectPreselectedRoom(roomId: number): void {
    const room = this.rooms.find((item) => item.id === roomId);

    if (!room) {
      this.noticeMessage = 'Phòng cần đăng tin không còn tồn tại. Vui lòng chọn phòng khác.';
      return;
    }

    if (!this.isRoomSelectable(room)) {
      this.noticeMessage = this.activeRoomIds.has(room.id)
        ? `Phòng ${room.name} đã có bài đăng nên không thể chọn. Hãy chọn phòng khác hoặc quản lý tin đăng hiện có.`
        : `Phòng ${room.name} đang ${roomStatusLabel(room.status).toLowerCase()} nên không thể đăng tin.`;
      return;
    }

    this.roomId = room.id;
    this.room = room;
    this.loadImages(room.id);
    this.updateQueryParams();
  }

  private loadImages(roomId: number): void {
    const requestSeq = ++this.imageRequestSeq;
    this.images = [];
    this.imagesLoading = true;
    this.activeImageIndex = 0;

    this.http
      .roomImages(roomId)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (res) => {
          if (requestSeq !== this.imageRequestSeq) return;
          this.images = res.data ?? [];
          this.activeImageIndex = 0;
          this.imagesLoading = false;
          this.cdr.markForCheck();
        },
        error: () => {
          if (requestSeq !== this.imageRequestSeq) return;
          // Ảnh xem trước là thông tin bổ sung; vẫn cho phép đăng tin khi tải ảnh thất bại.
          this.images = [];
          this.activeImageIndex = 0;
          this.imagesLoading = false;
          this.cdr.markForCheck();
        }
      });
  }

  private resetRoomSelection(): void {
    this.imageRequestSeq++;
    this.roomId = null;
    this.room = null;
    this.images = [];
    this.imagesLoading = false;
    this.activeImageIndex = 0;
    this.form = emptyListingForm();
    this.fieldErrors = {};
    this.errorMessage = '';
  }

  private updateQueryParams(): void {
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: {
        hostelId: this.hostelId,
        roomId: this.roomId
      },
      replaceUrl: true
    });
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
      case 'POST_ALREADY_EXISTS':
        if (this.roomId !== null) {
          this.activeRoomIds = new Set([...this.activeRoomIds, this.roomId]);
        }
        this.errorMessage =
          body?.message ?? 'Phòng đã có tin đăng đang hoạt động. Vui lòng quản lý tin đăng hiện có.';
        break;
      case 'POST_ROOM_NOT_AVAILABLE':
        this.errorMessage =
          body?.message ??
          'Phòng không ở trạng thái sẵn cho thuê nên chưa thể đăng tin.';
        break;
      case 'ROOM_NOT_FOUND':
        this.errorMessage = body?.message ?? 'Không tìm thấy phòng để đăng tin.';
        break;
      case 'AUTH_FORBIDDEN':
        this.errorMessage = body?.message ?? 'Bạn không có quyền đăng tin cho phòng này.';
        break;
      default:
        this.errorMessage =
          sessionErrorMessage(body) ??
          body?.message ??
          'Có lỗi xảy ra, vui lòng thử lại.';
    }
  }

  get createdListingLink(): string {
    return this.createdListing ? `/owner/listings/${this.createdListing.id}` : '/owner/listings/create';
  }
}
