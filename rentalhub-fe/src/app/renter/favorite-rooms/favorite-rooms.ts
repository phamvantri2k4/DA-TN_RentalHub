import { ChangeDetectorRef, Component, HostListener, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { RouterLink } from '@angular/router';

import { ApiSuccess } from '../../models/auth.model';
import { PostFeedItem } from '../../models/listing.model';
import { PageData } from '../../models/paging.model';
import { RoomSearchResult } from '../../models/room.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { formatRoomArea, formatRoomPrice, roomStatusLabel } from '../../utils/display/room-display';
import { describeLoadError } from '../../utils/http/api-error';

const PAGE_SIZE = 9;
const FEED_IMAGE_PAGE_SIZE = 50;

@Component({
  selector: 'app-favorite-rooms',
  imports: [RouterLink],
  templateUrl: './favorite-rooms.html',
  styleUrl: './favorite-rooms.css'
})
export class FavoriteRoomsComponent implements OnInit {
  rooms: RoomSearchResult[] = [];
  totalElements = 0;
  totalPages = 0;
  page = 0;

  loading = true;
  errorMessage = '';

  feedByRoomId = new Map<number, PostFeedItem>();
  detailRoom: RoomSearchResult | null = null;
  detailImageFailed = false;

  readonly formatPrice = formatRoomPrice;
  readonly formatArea = formatRoomArea;
  readonly statusLabel = roomStatusLabel;

  private requestSeq = 0;
  private readonly pendingRemovalIds = new Set<number>();
  private readonly failedImageRoomIds = new Set<number>();

  constructor(
    private http: HttpService,
    private toast: ToastService,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    this.loadFavorites();
    this.loadFeed();
  }

  get pageLabel(): string {
    return `Trang ${this.page + 1} / ${Math.max(this.totalPages, 1)}`;
  }

  get resultRangeLabel(): string {
    if (this.totalElements === 0) return 'Chưa có phòng nào được lưu';
    const start = this.page * PAGE_SIZE + 1;
    const end = Math.min((this.page + 1) * PAGE_SIZE, this.totalElements);
    return `Hiển thị ${start}–${end} trong ${this.totalElements} phòng đã lưu`;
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

  depositLabel(room: RoomSearchResult): string {
    return room.deposit > 0 ? `Cọc ${this.formatPrice(room.deposit)}` : 'Không cọc';
  }

  openDetail(room: RoomSearchResult): void {
    this.detailRoom = room;
    this.detailImageFailed = false;
    this.cdr.markForCheck();
  }

  closeDetail(): void {
    this.detailRoom = null;
    this.cdr.markForCheck();
  }

  isRemoving(roomId: number): boolean {
    return this.pendingRemovalIds.has(roomId);
  }

  removeFavorite(room: RoomSearchResult): void {
    if (this.pendingRemovalIds.has(room.id)) return;

    this.pendingRemovalIds.add(room.id);
    this.cdr.markForCheck();

    this.http.removeFavoriteRoom(room.id).subscribe({
      next: () => {
        this.pendingRemovalIds.delete(room.id);
        this.toast.show(`Đã bỏ phòng ${room.name} khỏi danh sách yêu thích.`);

        if (this.rooms.length === 1 && this.page > 0) {
          this.page -= 1;
          this.loadFavorites();
          return;
        }

        this.rooms = this.rooms.filter((item) => item.id !== room.id);
        this.totalElements = Math.max(0, this.totalElements - 1);
        this.totalPages = Math.ceil(this.totalElements / PAGE_SIZE);
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.pendingRemovalIds.delete(room.id);
        this.toast.show(describeLoadError(err, 'Không thể bỏ phòng khỏi danh sách yêu thích. Vui lòng thử lại.'));
        this.cdr.markForCheck();
      }
    });
  }

  retry(): void {
    this.loadFavorites();
    this.loadFeed();
  }

  previousPage(): void {
    if (!this.canGoPrevious) return;
    this.page -= 1;
    this.loadFavorites();
  }

  nextPage(): void {
    if (!this.canGoNext) return;
    this.page += 1;
    this.loadFavorites();
  }

  @HostListener('document:keydown.escape')
  onEscape(): void {
    if (this.detailRoom) {
      this.closeDetail();
    }
  }

  /** Ảnh bìa nằm trong feed tin đăng; ghép theo roomId để thẻ yêu thích có ảnh thật. */
  private loadFeed(): void {
    this.http.postFeed({ page: 0, size: FEED_IMAGE_PAGE_SIZE }).subscribe({
      next: (res: ApiSuccess<PageData<PostFeedItem>>) => {
        const items = res.data?.content ?? [];
        this.feedByRoomId = new Map(items.map((item) => [item.roomId, item]));
        this.cdr.markForCheck();
      },
      error: () => {
        // Trang yêu thích vẫn dùng được khi feed ảnh bìa tạm thời lỗi.
        this.cdr.markForCheck();
      }
    });
  }

  private loadFavorites(): void {
    const requestSeq = ++this.requestSeq;
    this.loading = true;
    this.errorMessage = '';
    this.cdr.markForCheck();

    this.http.favoriteRooms(this.page, PAGE_SIZE).subscribe({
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
        this.errorMessage = describeLoadError(err, 'Không thể tải danh sách phòng yêu thích. Vui lòng thử lại.');
        this.cdr.markForCheck();
      }
    });
  }
}
