import { ChangeDetectorRef, Component } from '@angular/core';
import { RouterLink } from '@angular/router';

import { ListingStatus, RoomListingManagement } from '../../models/listing.model';
import { HttpService } from '../../services/http-service';
import { formatDateTimeText } from '../../utils/display/date-format';
import { listingStatusClass, listingStatusLabel } from '../../utils/display/listing-display';
import { formatRoomArea, formatRoomPrice, roomStatusClass, roomStatusLabel } from '../../utils/display/room-display';
import { OwnerCollectionListBase } from '../shared/owner-collection-list-base';
import { OwnerCollectionShellComponent } from '../shared/owner-collection-shell/owner-collection-shell';
import { CaptureOriginDirective } from '../../utils/navigation/capture-origin.directive';

const PAGE_SIZE = 10;

const FILTER_STATUSES: ReadonlyArray<ListingStatus> = [
  'PUBLISHED',
  'PENDING_REVIEW',
  'RENTED',
  'DRAFT',
  'HIDDEN',
  'REJECTED',
  'ARCHIVED'
];

export interface ListingRoomGroup {
  hostelId: number;
  hostelName: string;
  rooms: RoomListingManagement[];
}

@Component({
  selector: 'app-owner-listing-list',
  imports: [OwnerCollectionShellComponent, RouterLink, CaptureOriginDirective],
  styleUrls: ['../shared/listing-status.css', './listing-list.css'],
  templateUrl: './listing-list.html'
})
export class OwnerListingListComponent extends OwnerCollectionListBase<RoomListingManagement> {
  readonly listingStatusText = listingStatusLabel;
  readonly listingStatusTone = listingStatusClass;
  readonly roomStatusText = roomStatusLabel;
  readonly roomStatusTone = roomStatusClass;
  readonly roomPriceText = formatRoomPrice;
  readonly roomAreaText = formatRoomArea;
  readonly updatedAtText = formatDateTimeText;
  readonly statusFilterOptions: ReadonlyArray<{ value: string; label: string }> = [
    { value: '', label: 'Tất cả trạng thái tin' },
    ...FILTER_STATUSES.map((status) => ({ value: status, label: listingStatusLabel(status) })),
    { value: 'NONE', label: 'Chưa có tin hoạt động' }
  ];

  statusFilter = '';

  constructor(
    private http: HttpService,
    cdr: ChangeDetectorRef
  ) {
    super(cdr, {
      pageSize: PAGE_SIZE,
      emptyDataMessage: 'Máy chủ không trả về danh sách phòng.',
      loadErrorMessage: 'Không thể tải danh sách phòng và tin đăng. Vui lòng thử lại.'
    });
  }

  get rooms(): RoomListingManagement[] {
    return this.items;
  }

  /** Gom phòng theo nhà trọ; BE đã sắp xếp nhà trọ mới nhất trước nên chỉ cần gom tuần tự. */
  get groups(): ListingRoomGroup[] {
    const groups: ListingRoomGroup[] = [];

    for (const room of this.items) {
      const current = groups[groups.length - 1];
      if (current && current.hostelId === room.hostelId) {
        current.rooms.push(room);
        continue;
      }

      groups.push({
        hostelId: room.hostelId,
        hostelName: room.hostelName,
        rooms: [room]
      });
    }

    return groups;
  }

  onStatusFilterChange(value: string): void {
    this.statusFilter = value;
    this.page = 0;
    this.loadItems();
  }

  hideBrokenImage(event: Event): void {
    (event.target as HTMLImageElement).hidden = true;
  }

  canCreateListing(room: RoomListingManagement): boolean {
    return !room.listing && room.roomStatus === 'AVAILABLE';
  }

  roomInitial(roomName: string): string {
    return roomName.trim().charAt(0).toUpperCase() || 'P';
  }

  protected fetchPage(keyword: string) {
    return this.http.listingManagement({
      page: this.page,
      size: this.pageSize,
      keyword,
      status: this.statusFilter
    });
  }
}
