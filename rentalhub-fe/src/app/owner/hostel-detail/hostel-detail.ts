import { ChangeDetectorRef, Component, OnDestroy, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Subject, takeUntil } from 'rxjs';

import { DropdownComponent, DropdownOption } from '../../components/dropdown/dropdown';
import { HostelMiniMapComponent } from '../../components/hostel-minimap/hostel-minimap';
import { ApiError } from '../../models/auth.model';
import { Hostel } from '../../models/hostel.model';
import { HostelRoomSearchQuery, Room, RoomSearchSort, RoomStatus } from '../../models/room.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { CaptureOriginDirective } from '../../utils/navigation/capture-origin.directive';
import { OriginNavigationService } from '../../utils/navigation/origin-navigation.service';
import { formatDate, formatDateTime } from '../../utils/display/date-format';
import {
  formatHostelAddress,
  hostelStatusClass,
  hostelStatusLabel
} from '../../utils/display/hostel-display';
import {
  ROOM_SEARCH_SORT_OPTIONS,
  ROOM_STATUS_FILTER_OPTIONS,
  formatRoomArea,
  formatRoomPrice,
  roomStatusClass,
  roomStatusLabel
} from '../../utils/display/room-display';
import { describeLoadError } from '../../utils/http/api-error';
import { createDebouncedSearch } from '../../utils/search/live-search';

@Component({
  selector: 'app-owner-hostel-detail',
  imports: [RouterLink, HostelMiniMapComponent, DropdownComponent, FormsModule, CaptureOriginDirective],
  templateUrl: './hostel-detail.html',
  styleUrl: './hostel-detail.css'
})
export class OwnerHostelDetailComponent implements OnInit, OnDestroy {
  hostel: Hostel | null = null;
  hostelId: number | null = null;

  loading = true;
  errorMessage = '';
  togglingStatus = false;

  rooms: Room[] = [];
  roomsLoading = true;
  roomsLoadingMore = false;
  roomsError = '';

  /** Số yêu cầu PENDING theo roomId — hiện badge cho chủ trọ biết phòng nào đang được yêu cầu. */
  pendingByRoom = new Map<number, number>();

  roomKeyword = '';
  roomStatus: RoomStatus | '' = '';
  roomSort: RoomSearchSort = 'newest';
  roomPage = 0;
  roomTotalElements = 0;
  roomTotalPages = 0;

  readonly roomPageSize = 12;

  readonly roomStatusOptions: DropdownOption[] = [...ROOM_STATUS_FILTER_OPTIONS];
  readonly roomSortOptions: DropdownOption[] = [...ROOM_SEARCH_SORT_OPTIONS];

  private readonly destroy$ = new Subject<void>();
  private requestSeq = 0;
  private roomsRequestSeq = 0;
  private readonly liveRoomSearch = createDebouncedSearch(() => {
    this.roomPage = 0;
    this.loadRooms();
  });

  constructor(
    private route: ActivatedRoute,
    private http: HttpService,
    private toast: ToastService,
    private cdr: ChangeDetectorRef,
    private originNav: OriginNavigationService
  ) {}

  /**
   * "Mở từ đâu → đóng quay về đó": nguồn được ghi nhận khi bấm vào nhà trọ
   * (từ danh sách nhà trọ, danh sách tin đăng, chi tiết phòng...).
   */
  get backLink(): string {
    return this.originNav.peekOrigin() ?? '/owner/hostels';
  }

  get backLabel(): string {
    return this.backLink === '/owner/hostels' ? 'Quay lại danh sách nhà trọ' : 'Quay lại trang trước';
  }

  ngOnInit(): void {
    this.route.paramMap.pipe(takeUntil(this.destroy$)).subscribe((params) => {
      this.liveRoomSearch.cancel();
      const rawId = params.get('hostelId');
      const parsedId = Number(rawId);

      if (!rawId || !Number.isInteger(parsedId) || parsedId <= 0) {
        this.requestSeq++;
        this.roomsRequestSeq++;
        this.hostelId = null;
        this.hostel = null;
        this.rooms = [];
        this.pendingByRoom = new Map<number, number>();
        this.roomTotalElements = 0;
        this.roomTotalPages = 0;
        this.loading = false;
        this.roomsLoading = false;
        this.roomsLoadingMore = false;
        this.roomsError = '';
        this.errorMessage = 'Mã nhà trọ không hợp lệ.';
        this.cdr.markForCheck();
        return;
      }

      this.hostelId = parsedId;
      this.rooms = [];
      this.roomKeyword = '';
      this.roomStatus = '';
      this.roomSort = 'newest';
      this.roomPage = 0;
      this.roomTotalElements = 0;
      this.roomTotalPages = 0;
      this.roomsLoadingMore = false;
      this.loadHostel();
      this.loadRooms();
      this.loadPendingCounts();
    });
  }

  retry(): void {
    this.loadHostel();
    this.retryRooms();
  }

  retryRooms(): void {
    if (this.flushPendingRoomSearch()) return;
    this.loadRooms();
  }

  get hasRoomFilters(): boolean {
    return !!(this.roomKeyword.trim() || this.roomStatus);
  }

  get hasMoreRooms(): boolean {
    return this.roomPage + 1 < this.roomTotalPages;
  }

  /** Cuộn gần cuối danh sách phòng → nạp tiếp trang kế tiếp. */
  onRoomsScroll(event: Event): void {
    const element = event.target as HTMLElement | null;
    if (!element || this.roomsLoading || this.roomsLoadingMore) return;

    const remaining = element.scrollHeight - element.scrollTop - element.clientHeight;
    if (remaining <= 160) {
      this.loadMoreRooms();
    }
  }

  onRoomKeywordInput(): void {
    this.liveRoomSearch.schedule();
  }

  onRoomSearchSubmit(): void {
    this.liveRoomSearch.cancel();
    this.roomPage = 0;
    this.loadRooms();
  }

  onRoomStatusChange(value: string): void {
    this.liveRoomSearch.cancel();
    this.roomStatus = this.roomStatusOptions.some((option) => option.value === value)
      ? (value as RoomStatus | '')
      : '';
    this.roomPage = 0;
    this.loadRooms();
  }

  onRoomSortChange(value: string): void {
    this.liveRoomSearch.cancel();
    this.roomSort = this.roomSortOptions.some((option) => option.value === value)
      ? (value as RoomSearchSort)
      : 'newest';
    this.roomPage = 0;
    this.loadRooms();
  }

  resetRoomFilters(): void {
    this.liveRoomSearch.cancel();
    this.roomKeyword = '';
    this.roomStatus = '';
    this.roomPage = 0;
    this.loadRooms();
  }

  /** Nạp thêm phòng khi cuộn gần cuối danh sách (không dùng phân trang). */
  loadMoreRooms(): void {
    if (this.hostelId === null) return;
    if (this.flushPendingRoomSearch()) return;
    if (this.roomsLoading || this.roomsLoadingMore || !this.hasMoreRooms) return;

    const nextPage = this.roomPage + 1;
    const requestSeq = ++this.roomsRequestSeq;
    this.roomsLoadingMore = true;
    this.cdr.markForCheck();

    this.http
      .searchHostelRooms(this.hostelId, {
        keyword: this.roomKeyword,
        status: this.roomStatus,
        sort: this.roomSort,
        page: nextPage,
        size: this.roomPageSize
      })
      .subscribe({
        next: (res) => {
          if (requestSeq !== this.roomsRequestSeq) return;

          this.roomsLoadingMore = false;
          if (!res.data) {
            this.cdr.markForCheck();
            return;
          }

          const existingIds = new Set(this.rooms.map((item) => item.id));
          const nextRooms = (res.data.content ?? []).filter((item) => !existingIds.has(item.id));
          this.rooms = [...this.rooms, ...nextRooms];
          this.roomTotalElements = res.data.totalElements ?? this.roomTotalElements;
          this.roomTotalPages = res.data.totalPages ?? this.roomTotalPages;
          this.roomPage = res.data.page ?? nextPage;
          this.cdr.markForCheck();
        },
        error: () => {
          if (requestSeq !== this.roomsRequestSeq) return;

          // Giữ nguyên trang hiện tại để lần cuộn sau thử lại, không xoá phòng đã tải.
          this.roomsLoadingMore = false;
          this.cdr.markForCheck();
        }
      });
  }

  /** Phải áp dụng từ khoá mới từ trang 1 thay vì huỷ mất lần tìm đang chờ. */
  private flushPendingRoomSearch(): boolean {
    if (!this.liveRoomSearch.isPending()) return false;
    this.liveRoomSearch.flush();
    return true;
  }

  ngOnDestroy(): void {
    this.liveRoomSearch.cancel();
    this.destroy$.next();
    this.destroy$.complete();
  }

  statusLabel(status: Hostel['status']): string {
    return hostelStatusLabel(status);
  }

  statusClass(status: Hostel['status']): string {
    return hostelStatusClass(status);
  }

  roomPrice(room: Room): string {
    return formatRoomPrice(room.price);
  }

  roomDeposit(room: Room): string {
    return formatRoomPrice(room.deposit);
  }

  roomArea(room: Room): string {
    return formatRoomArea(room.area);
  }

  roomStatusText(status: Room['status']): string {
    return roomStatusLabel(status);
  }

  roomStatusTone(status: Room['status']): string {
    return roomStatusClass(status);
  }

  roomUpdatedAt(room: Room): string {
    return formatDateTime(room.updatedAt) || formatDate(room.createdAt) || 'Chưa cập nhật';
  }

  fullAddress(hostel: Hostel): string {
    return formatHostelAddress(hostel);
  }

  createdAt(hostel: Hostel): string {
    return formatDate(hostel.createdAt) || 'Chưa cập nhật';
  }

  updatedAt(hostel: Hostel): string {
    return formatDateTime(hostel.updatedAt) || 'Chưa cập nhật';
  }

  hasCoordinates(hostel: Hostel): boolean {
    return hostel.latitude !== null && hostel.longitude !== null;
  }

  description(hostel: Hostel): string {
    return hostel.description?.trim() || 'Chưa có mô tả cho nhà trọ này.';
  }

  get canToggleStatus(): boolean {
    if (!this.hostel) return false;
    return this.hostel.status === 'ACTIVE' || this.hostel.status === 'INACTIVE';
  }

  toggleStatus(): void {
    const hostel = this.hostel;
    if (!hostel || this.togglingStatus || !this.canToggleStatus) return;

    const targetStatus: Hostel['status'] = hostel.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE';
    this.togglingStatus = true;
    this.errorMessage = '';

    this.http.updateHostelStatus(hostel.id, { status: targetStatus }).subscribe({
      next: (res) => {
        this.togglingStatus = false;
        if (!res.data) {
          this.errorMessage = 'Máy chủ không trả về trạng thái mới. Vui lòng thử lại.';
          this.cdr.markForCheck();
          return;
        }
        this.hostel = res.data;
        this.toast.show(res.message ?? (targetStatus === 'ACTIVE'
          ? 'Đã kích hoạt nhà trọ thành công.'
          : 'Đã tạm ngừng nhà trọ thành công.'));
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.togglingStatus = false;
        this.errorMessage = this.describeStatusError(err);
        this.toast.show(this.errorMessage);
        this.cdr.markForCheck();
      }
    });
  }

  private describeStatusError(error: HttpErrorResponse): string {
    const body = error.error as ApiError | undefined;
    switch (body?.errorCode) {
      case 'AUTH_FORBIDDEN':
        return body?.message ?? 'Bạn không có quyền thay đổi trạng thái nhà trọ này.';
      case 'HOSTEL_NOT_FOUND':
        return body?.message ?? 'Nhà trọ không còn tồn tại. Vui lòng tải lại trang.';
      default:
        return body?.message ?? 'Không thể thay đổi trạng thái nhà trọ. Vui lòng thử lại.';
    }
  }

  private loadHostel(): void {
    if (this.hostelId === null) return;

    const requestSeq = ++this.requestSeq;
    this.loading = true;
    this.errorMessage = '';

    this.http.hostelDetail(this.hostelId).subscribe({
      next: (res) => {
        if (requestSeq !== this.requestSeq) return;

        this.loading = false;

        if (!res.data) {
          this.hostel = null;
          this.errorMessage = 'Máy chủ không trả về thông tin nhà trọ.';
          this.cdr.markForCheck();
          return;
        }

        this.hostel = res.data;
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        if (requestSeq !== this.requestSeq) return;

        this.loading = false;
        this.hostel = null;
        this.errorMessage = describeLoadError(
          err,
          'Không thể tải thông tin nhà trọ. Vui lòng thử lại.'
        );
        this.cdr.markForCheck();
      }
    });
  }

  /** Đếm yêu cầu PENDING của từng phòng trong trọ (badge chủ trọ). */
  private loadPendingCounts(): void {
    this.http.rentalRequests(0, 100, 'PENDING', null).subscribe({
      next: (res) => {
        const counts = new Map<number, number>();
        for (const request of res.data?.content ?? []) {
          counts.set(request.roomId, (counts.get(request.roomId) ?? 0) + 1);
        }
        this.pendingByRoom = counts;
        this.cdr.markForCheck();
      },
      error: () => {
        // Badge phụ trợ — không chặn danh sách phòng.
      }
    });
  }

  private loadRooms(): void {
    if (this.hostelId === null) return;

    const requestSeq = ++this.roomsRequestSeq;
    this.roomsLoading = true;
    this.roomsLoadingMore = false;
    this.roomsError = '';
    this.cdr.markForCheck();

    const query: HostelRoomSearchQuery = {
      keyword: this.roomKeyword,
      status: this.roomStatus,
      sort: this.roomSort,
      page: this.roomPage,
      size: this.roomPageSize
    };

    this.http.searchHostelRooms(this.hostelId, query).subscribe({
      next: (res) => {
        if (requestSeq !== this.roomsRequestSeq) return;

        this.roomsLoading = false;
        this.rooms = res.data?.content ?? [];
        this.roomTotalElements = res.data?.totalElements ?? 0;
        this.roomTotalPages = res.data?.totalPages ?? 0;
        this.roomPage = res.data?.page ?? this.roomPage;
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        if (requestSeq !== this.roomsRequestSeq) return;

        this.roomsLoading = false;
        this.rooms = [];
        this.roomTotalElements = 0;
        this.roomTotalPages = 0;
        this.roomsError = describeLoadError(
          err,
          'Không thể tải danh sách phòng. Vui lòng thử lại.'
        );
        this.cdr.markForCheck();
      }
    });
  }
}
