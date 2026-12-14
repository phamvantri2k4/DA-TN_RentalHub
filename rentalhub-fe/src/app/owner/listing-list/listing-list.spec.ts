import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { Subject, of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiSuccess } from '../../models/auth.model';
import { RoomListingManagement } from '../../models/listing.model';
import { PageData } from '../../models/paging.model';
import { HttpService } from '../../services/http-service';
import { OwnerListingListComponent } from './listing-list';

describe('OwnerListingListComponent', () => {
  const roomWithListing: RoomListingManagement = {
    roomId: 9,
    roomName: 'Phòng 101',
    roomStatus: 'AVAILABLE',
    price: 2000000,
    deposit: 1000000,
    area: 18.5,
    hostelId: 5,
    hostelName: 'Nhà trọ An',
    listing: {
      id: 31,
      title: 'Phòng 101 giá tốt',
      status: 'PUBLISHED',
      coverImageUrl: null,
      updatedAt: '2026-10-20T10:15:00'
    }
  };

  const roomWithoutListing: RoomListingManagement = {
    roomId: 10,
    roomName: 'Phòng 102',
    roomStatus: 'AVAILABLE',
    price: 2500000,
    deposit: 1250000,
    area: 22,
    hostelId: 5,
    hostelName: 'Nhà trọ An',
    listing: null
  };

  const rentedRoomWithoutListing: RoomListingManagement = {
    roomId: 11,
    roomName: 'Phòng 201',
    roomStatus: 'RENTED',
    price: 3000000,
    deposit: 1500000,
    area: 25,
    hostelId: 6,
    hostelName: 'Nhà trọ Bình',
    listing: null
  };

  let listingManagement: ReturnType<typeof vi.fn>;

  function page(
    content: RoomListingManagement[],
    pageNumber = 0,
    totalPages = 1,
    totalElements = content.length
  ): ApiSuccess<PageData<RoomListingManagement>> {
    return {
      status: 200,
      code: 'SUCCESS',
      message: 'OK',
      data: {
        content,
        page: pageNumber,
        size: 10,
        totalElements,
        totalPages
      }
    };
  }

  function createComponent(): ComponentFixture<OwnerListingListComponent> {
    const fixture = TestBed.createComponent(OwnerListingListComponent);
    fixture.detectChanges();
    return fixture;
  }

  beforeEach(() => {
    listingManagement = vi.fn(() => of(page([roomWithListing, roomWithoutListing, rentedRoomWithoutListing])));
    TestBed.configureTestingModule({
      imports: [OwnerListingListComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        { provide: HttpService, useValue: { listingManagement } }
      ]
    });
  });

  afterEach(() => {
    vi.useRealTimers();
    TestBed.resetTestingModule();
  });

  it('renders rooms grouped by hostel with room and listing statuses', () => {
    const fixture = createComponent();

    expect(listingManagement).toHaveBeenCalledWith({ page: 0, size: 10, keyword: '', status: '' });
    expect(fixture.nativeElement.querySelectorAll('.listing-group').length).toBe(2);
    expect(fixture.nativeElement.querySelectorAll('.room-row').length).toBe(3);
    expect(fixture.nativeElement.textContent).toContain('Nhà trọ An');
    expect(fixture.nativeElement.textContent).toContain('Nhà trọ Bình');
    expect(fixture.nativeElement.textContent).toContain('Phòng 101');
    expect(fixture.nativeElement.textContent).toContain('Phòng 101 giá tốt');
    expect(fixture.nativeElement.textContent).toContain('Đang hiển thị');
    expect(fixture.nativeElement.textContent).toContain('Trống');
  });

  it('offers a create-listing action only for available rooms without a listing', () => {
    const fixture = createComponent();

    const rows = fixture.nativeElement.querySelectorAll('.room-row');
    const createActions = Array.from(
      fixture.nativeElement.querySelectorAll('.room-action.is-primary') as NodeListOf<HTMLElement>
    ).filter((action) => action.textContent?.includes('Đăng tin'));

    expect(createActions.length).toBe(1);
    expect(createActions[0].getAttribute('href')).toBe('/owner/listings/create?hostelId=5&roomId=10');
    expect(rows[1].textContent).toContain('Chưa đăng tin');
    expect(rows[1].textContent).toContain('Đăng tin');
    expect(rows[2].textContent).toContain('Phòng đang thuê');
  });

  it('appends the next page when the list is scrolled to the end', () => {
    listingManagement
      .mockReturnValueOnce(of(page([roomWithListing], 0, 2, 2)))
      .mockReturnValueOnce(of(page([roomWithoutListing], 1, 2, 2)));

    const fixture = createComponent();
    expect(fixture.componentInstance.rooms.length).toBe(1);
    expect(fixture.componentInstance.hasMore).toBe(true);

    fixture.componentInstance.loadMore();
    fixture.detectChanges();

    expect(listingManagement).toHaveBeenLastCalledWith({ page: 1, size: 10, keyword: '', status: '' });
    expect(fixture.componentInstance.rooms.length).toBe(2);
    expect(fixture.componentInstance.hasMore).toBe(false);
    expect(fixture.nativeElement.querySelectorAll('.room-row').length).toBe(2);
  });

  it('does not request another page when all items are already loaded', () => {
    const fixture = createComponent();

    fixture.componentInstance.loadMore();

    expect(listingManagement).toHaveBeenCalledTimes(1);
  });

  it('renders the empty state when the owner has no rooms', () => {
    listingManagement.mockReturnValue(of(page([])));

    const fixture = createComponent();

    expect(fixture.nativeElement.textContent).toContain('Bạn chưa có phòng nào');
    expect(fixture.nativeElement.textContent).toContain('Quản lý nhà trọ');
  });

  it('reloads from the first page with the selected listing status', () => {
    const fixture = createComponent();
    listingManagement.mockReturnValue(of(page([])));

    fixture.componentInstance.onStatusFilterChange('NONE');
    fixture.detectChanges();

    expect(listingManagement).toHaveBeenLastCalledWith({ page: 0, size: 10, keyword: '', status: 'NONE' });
    expect(fixture.nativeElement.textContent).toContain('Không có phòng ở trạng thái này');
  });

  it('renders a retry state when the list request fails', () => {
    listingManagement.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 500,
            error: { message: 'Máy chủ gặp sự cố.' }
          })
      )
    );

    const fixture = createComponent();

    expect(listingManagement).toHaveBeenCalledTimes(1);
    expect(fixture.nativeElement.textContent).toContain('Máy chủ gặp sự cố.');
  });

  it('debounces keyword changes and reloads from the first page', () => {
    vi.useFakeTimers();
    const fixture = createComponent();

    fixture.componentInstance.onKeywordChange('101');
    vi.advanceTimersByTime(320);
    fixture.detectChanges();

    expect(listingManagement).toHaveBeenLastCalledWith({ page: 0, size: 10, keyword: '101', status: '' });
    expect(listingManagement).toHaveBeenCalledTimes(2);
  });

  it('ignores a stale search response that arrives after a newer request', () => {
    vi.useFakeTimers();
    const first = new Subject<ApiSuccess<PageData<RoomListingManagement>>>();
    const second = new Subject<ApiSuccess<PageData<RoomListingManagement>>>();
    listingManagement.mockReturnValueOnce(first).mockReturnValueOnce(second);
    const fixture = createComponent();

    fixture.componentInstance.onKeywordChange('101');
    vi.advanceTimersByTime(320);
    second.next(page([]));
    first.next(page([roomWithListing]));
    fixture.detectChanges();

    expect(fixture.componentInstance.rooms.length).toBe(0);
    expect(fixture.nativeElement.textContent).toContain('Không tìm thấy phòng phù hợp');
  });
});
