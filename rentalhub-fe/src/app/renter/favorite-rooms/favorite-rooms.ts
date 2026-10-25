import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { RouterLink } from '@angular/router';

import { ApiSuccess } from '../../models/auth.model';
import { PageData } from '../../models/paging.model';
import { RoomSearchResult } from '../../models/room.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { formatRoomArea, formatRoomPrice, roomStatusLabel } from '../../utils/display/room-display';
import { describeLoadError } from '../../utils/http/api-error';

const PAGE_SIZE = 9;

@Component({
  selector: 'app-favorite-rooms',
  imports: [RouterLink],
  templateUrl: './favorite-rooms.html',
  styleUrls: ['../room-search/room-search.css', './favorite-rooms.css']
})
export class FavoriteRoomsComponent implements OnInit {
  rooms: RoomSearchResult[] = [];
  totalElements = 0;
  totalPages = 0;
  page = 0;

  loading = true;
  errorMessage = '';

  readonly formatPrice = formatRoomPrice;
  readonly formatArea = formatRoomArea;
  readonly statusLabel = roomStatusLabel;

  private requestSeq = 0;
  private readonly pendingRemovalIds = new Set<number>();

  constructor(
    private http: HttpService,
    private toast: ToastService,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    this.loadFavorites();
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
