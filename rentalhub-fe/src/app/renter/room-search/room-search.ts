import { ChangeDetectorRef, Component, OnDestroy, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';

import { DropdownComponent, DropdownOption } from '../../components/dropdown/dropdown';
import { ApiSuccess } from '../../models/auth.model';
import { PageData } from '../../models/paging.model';
import { RoomSearchQuery, RoomSearchResult, RoomSearchSort } from '../../models/room.model';
import { HttpService } from '../../services/http-service';
import {
  ROOM_SEARCH_SORT_OPTIONS,
  formatRoomArea,
  formatRoomPrice,
  roomStatusLabel
} from '../../utils/display/room-display';
import { describeLoadError } from '../../utils/http/api-error';
import { createDebouncedSearch } from '../../utils/search/live-search';

const PAGE_SIZE = 9;

@Component({
  selector: 'app-room-search',
  imports: [DropdownComponent, FormsModule],
  templateUrl: './room-search.html',
  styleUrl: './room-search.css'
})
export class RoomSearchComponent implements OnInit, OnDestroy {
  keyword = '';
  province = '';
  minPrice: number | null = null;
  maxPrice: number | null = null;
  minArea: number | null = null;
  maxArea: number | null = null;
  sort: RoomSearchSort = 'newest';

  rooms: RoomSearchResult[] = [];
  totalElements = 0;
  totalPages = 0;
  page = 0;

  loading = true;
  errorMessage = '';
  formError = '';

  readonly sortOptions: DropdownOption[] = [...ROOM_SEARCH_SORT_OPTIONS];

  readonly formatPrice = formatRoomPrice;
  readonly formatArea = formatRoomArea;
  readonly statusLabel = roomStatusLabel;

  private requestSeq = 0;
  private readonly liveSearch = createDebouncedSearch(() => {
    this.page = 0;
    this.loadRooms();
  });

  constructor(
    private http: HttpService,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    this.loadRooms();
  }

  ngOnDestroy(): void {
    this.liveSearch.cancel();
  }

  get hasFilters(): boolean {
    return !!(
      this.keyword.trim() ||
      this.province.trim() ||
      this.minPrice != null ||
      this.maxPrice != null ||
      this.minArea != null ||
      this.maxArea != null
    );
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

  addressOf(room: RoomSearchResult): string {
    return [room.hostelAddress, room.hostelWard, room.hostelProvince].filter(Boolean).join(', ');
  }

  onFiltersInput(): void {
    this.liveSearch.schedule();
  }

  onSubmit(): void {
    this.liveSearch.cancel();
    if (!this.validateFilters()) return;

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

  resetFilters(): void {
    this.liveSearch.cancel();
    this.keyword = '';
    this.province = '';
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

  /** Pager/retry phải áp dụng từ khoá mới từ trang 1 thay vì huỷ mất lần tìm đang chờ. */
  private flushPendingSearch(): boolean {
    if (!this.liveSearch.isPending()) return false;
    this.liveSearch.flush();
    return true;
  }

  private validateRanges(): string {
    if (this.minPrice != null && this.maxPrice != null && this.minPrice > this.maxPrice) {
      return 'Giá tối thiểu không được lớn hơn giá tối đa.';
    }
    if (this.minArea != null && this.maxArea != null && this.minArea > this.maxArea) {
      return 'Diện tích tối thiểu không được lớn hơn diện tích tối đa.';
    }
    return '';
  }

  private validateFilters(): boolean {
    const validationMessage = this.validateRanges();
    if (!validationMessage) return true;

    this.requestSeq += 1;
    this.loading = false;
    this.formError = validationMessage;
    this.cdr.markForCheck();
    return false;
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
}
