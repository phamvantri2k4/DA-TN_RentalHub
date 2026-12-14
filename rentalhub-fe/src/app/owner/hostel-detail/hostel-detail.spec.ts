import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { Observable, of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiSuccess } from '../../models/auth.model';
import { Hostel } from '../../models/hostel.model';
import { PageData } from '../../models/paging.model';
import { RentalRequest } from '../../models/rental-request.model';
import { HostelRoomSearchQuery, Room } from '../../models/room.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { LIVE_SEARCH_DEBOUNCE_MS } from '../../utils/search/live-search';
import { OwnerHostelDetailComponent } from './hostel-detail';

describe('OwnerHostelDetailComponent room search', () => {
  const hostel: Hostel = {
    id: 5,
    ownerId: 1,
    name: 'Nhà trọ An',
    address: '1 Lê Lợi',
    ward: 'Phường Bến Nghé',
    province: 'TP. Hồ Chí Minh',
    latitude: null,
    longitude: null,
    description: null,
    status: 'ACTIVE',
    createdAt: '2026-10-20T10:15:00',
    updatedAt: null,
    roomCount: 1
  };

  const room: Room = {
    id: 9,
    hostelId: 5,
    hostelName: 'Nhà trọ An',
    name: 'Phòng 101',
    description: 'Phòng thoáng mát',
    price: 2000000,
    deposit: 1000000,
    area: 18.5,
    status: 'AVAILABLE',
    createdAt: '2026-10-20T10:15:00',
    updatedAt: null
  };

  let searchHostelRooms: ReturnType<typeof vi.fn>;
  let hostelDetail: ReturnType<typeof vi.fn>;
  let rentalRequests: ReturnType<typeof vi.fn>;

  function success<T>(data: T): ApiSuccess<T> {
    return { status: 200, code: 'SUCCESS', message: 'OK', data };
  }

  function requestsPage(content: RentalRequest[]): ApiSuccess<PageData<RentalRequest>> {
    return success({
      content,
      page: 0,
      size: 100,
      totalElements: content.length,
      totalPages: 1
    });
  }

  function page(
    content: Room[],
    pageIndex = 0,
    totalPages = 1,
    totalElements = content.length
  ): ApiSuccess<PageData<Room>> {
    return success({
      content,
      page: pageIndex,
      size: 12,
      totalElements,
      totalPages
    });
  }

  function createComponent(): ComponentFixture<OwnerHostelDetailComponent> {
    TestBed.configureTestingModule({
      imports: [OwnerHostelDetailComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: { paramMap: of(convertToParamMap({ hostelId: '5' })) }
        },
        { provide: HttpService, useValue: { hostelDetail, searchHostelRooms, rentalRequests } },
        { provide: ToastService, useValue: { show: vi.fn(), dismiss: vi.fn() } }
      ]
    });

    const fixture = TestBed.createComponent(OwnerHostelDetailComponent);
    fixture.detectChanges();
    return fixture;
  }

  beforeEach(() => {
    // Bản đồ tự tra toạ độ từ địa chỉ khi thiếu lat/lon; chặn gọi mạng thật.
    vi.stubGlobal('fetch', vi.fn(async () => ({ ok: false, status: 503, json: async () => ({}) })));
    hostelDetail = vi.fn(() => of(success(hostel)));
    searchHostelRooms = vi.fn((_hostelId: number, query: HostelRoomSearchQuery) =>
      of(page([room], query.page, 1))
    );
    rentalRequests = vi.fn(() => of(requestsPage([])));
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    TestBed.resetTestingModule();
  });

  it('loads the first room page with the default query', () => {
    const fixture = createComponent();

    expect(searchHostelRooms).toHaveBeenCalledWith(5, {
      keyword: '',
      status: '',
      sort: 'newest',
      page: 0,
      size: 12
    });
    expect(fixture.nativeElement.querySelectorAll('.room-card').length).toBe(1);
    expect(
      fixture.nativeElement.querySelector('.room-card').getAttribute('data-status')
    ).toBe('AVAILABLE');
    expect(fixture.nativeElement.textContent).toContain('Phòng 101');
    expect(fixture.nativeElement.textContent).toContain('1 phòng');

    const resetButton = fixture.nativeElement.querySelector(
      '.rooms-search-reset'
    ) as HTMLButtonElement;
    expect(resetButton).toBeTruthy();
    expect(resetButton.disabled).toBe(false);
  });

  it('shows a read-only map for the hostel area when coordinates exist', () => {
    hostelDetail = vi.fn(() => of(success({
      ...hostel,
      latitude: 10.7769,
      longitude: 106.7009
    })));
    const fixture = createComponent();

    expect(fixture.nativeElement.querySelector('app-hostel-minimap')).not.toBeNull();
    const link = fixture.nativeElement.querySelector('.minimap-directions') as HTMLAnchorElement | null;
    expect(link?.href).toContain('10.7769,106.7009');
    expect(link?.textContent).toContain('Mở Google Maps');
  });

  it('reloads from the first page when the keyword is submitted', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;
    component.roomPage = 2;
    component.roomKeyword = ' 101 ';

    component.onRoomSearchSubmit();

    expect(searchHostelRooms).toHaveBeenLastCalledWith(
      5,
      expect.objectContaining({ keyword: ' 101 ', page: 0 })
    );
  });

  it('searches automatically after the keyword stops changing', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;
    vi.useFakeTimers();

    try {
      component.roomPage = 2;
      component.roomKeyword = '105';
      component.onRoomKeywordInput();

      expect(searchHostelRooms).toHaveBeenCalledTimes(1);

      vi.advanceTimersByTime(LIVE_SEARCH_DEBOUNCE_MS - 1);
      expect(searchHostelRooms).toHaveBeenCalledTimes(1);

      vi.advanceTimersByTime(1);
      expect(searchHostelRooms).toHaveBeenCalledTimes(2);
      expect(searchHostelRooms).toHaveBeenLastCalledWith(
        5,
        expect.objectContaining({ keyword: '105', page: 0 })
      );
    } finally {
      vi.useRealTimers();
    }
  });

  it('cancels a scheduled live search when submitted immediately', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;
    vi.useFakeTimers();

    try {
      component.roomKeyword = '105';
      component.onRoomKeywordInput();
      component.onRoomSearchSubmit();

      expect(searchHostelRooms).toHaveBeenCalledTimes(2);

      vi.advanceTimersByTime(400);
      expect(searchHostelRooms).toHaveBeenCalledTimes(2);
    } finally {
      vi.useRealTimers();
    }
  });

  it('reloads from the first page when the status changes', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;
    component.roomPage = 2;

    component.onRoomStatusChange('AVAILABLE');

    expect(component.roomStatus).toBe('AVAILABLE');
    expect(searchHostelRooms).toHaveBeenLastCalledWith(
      5,
      expect.objectContaining({ status: 'AVAILABLE', page: 0 })
    );
  });

  it('ignores an unknown status value', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;

    component.onRoomStatusChange('NOT_A_STATUS');

    expect(component.roomStatus).toBe('');
    expect(searchHostelRooms).toHaveBeenLastCalledWith(
      5,
      expect.objectContaining({ status: '', page: 0 })
    );
  });

  it('reloads from the first page when the sort changes', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;
    component.roomPage = 2;

    component.onRoomSortChange('price-asc');

    expect(component.roomSort).toBe('price-asc');
    expect(searchHostelRooms).toHaveBeenLastCalledWith(
      5,
      expect.objectContaining({ sort: 'price-asc', page: 0 })
    );
  });

  it('clears keyword and status when filters are reset', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;
    component.roomKeyword = '101';
    component.roomStatus = 'RENTED';
    component.roomSort = 'area-desc';
    component.roomPage = 1;

    component.resetRoomFilters();

    expect(component.roomKeyword).toBe('');
    expect(component.roomStatus).toBe('');
    expect(component.roomSort).toBe('area-desc');
    expect(searchHostelRooms).toHaveBeenLastCalledWith(
      5,
      expect.objectContaining({ keyword: '', status: '', sort: 'area-desc', page: 0 })
    );
  });

  it('appends the next room page when the list is scrolled near the end', () => {
    const roomPage2: Room = { ...room, id: 10, name: 'Phòng 102' };
    searchHostelRooms.mockImplementation((_hostelId: number, query: HostelRoomSearchQuery) =>
      of(page(query.page === 0 ? [room] : [roomPage2], query.page, 2, 2))
    );
    const fixture = createComponent();
    const component = fixture.componentInstance;
    const list = fixture.nativeElement.querySelector('.rooms-list') as HTMLElement;
    Object.defineProperty(list, 'scrollHeight', { value: 1000, configurable: true });
    Object.defineProperty(list, 'clientHeight', { value: 400, configurable: true });
    Object.defineProperty(list, 'scrollTop', { value: 450, configurable: true });

    expect(component.hasMoreRooms).toBe(true);
    list.dispatchEvent(new Event('scroll'));
    fixture.detectChanges();

    expect(searchHostelRooms).toHaveBeenLastCalledWith(
      5,
      expect.objectContaining({ page: 1, size: 12 })
    );
    expect(component.rooms.map((item) => item.id)).toEqual([9, 10]);
    expect(fixture.nativeElement.querySelectorAll('.room-card').length).toBe(2);
    expect(fixture.nativeElement.textContent).toContain('2 phòng');
    expect(component.hasMoreRooms).toBe(false);

    const callsAfterEnd = searchHostelRooms.mock.calls.length;
    component.loadMoreRooms();
    expect(searchHostelRooms).toHaveBeenCalledTimes(callsAfterEnd);
  });

  it('shows a loading-more indicator while appending rooms', () => {
    const secondPage = {
      emit: null as ((value: ApiSuccess<PageData<Room>>) => void) | null
    };
    searchHostelRooms.mockImplementation((_hostelId: number, query: HostelRoomSearchQuery) => {
      if (query.page === 0) return of(page([room], 0, 2, 2));
      return new Observable<ApiSuccess<PageData<Room>>>((subscriber) => {
        secondPage.emit = (value) => {
          subscriber.next(value);
          subscriber.complete();
        };
      });
    });
    const fixture = createComponent();
    const component = fixture.componentInstance;

    component.loadMoreRooms();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Đang tải thêm phòng...');

    secondPage.emit?.(page([{ ...room, id: 10, name: 'Phòng 102' }], 1, 2, 2));
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).not.toContain('Đang tải thêm phòng...');
    expect(component.rooms.length).toBe(2);
  });

  it('flushes a pending keyword search from the first page before loading more', () => {
    searchHostelRooms.mockImplementation((_hostelId: number, query: HostelRoomSearchQuery) =>
      of(page([room], query.page, 3, 3))
    );
    const fixture = createComponent();
    const component = fixture.componentInstance;
    component.loadMoreRooms();
    fixture.detectChanges();

    vi.useFakeTimers();
    try {
      component.roomKeyword = '105';
      component.onRoomKeywordInput();
      component.loadMoreRooms();

      expect(searchHostelRooms).toHaveBeenLastCalledWith(
        5,
        expect.objectContaining({ keyword: '105', page: 0 })
      );

      const callsAfterFlush = searchHostelRooms.mock.calls.length;
      vi.advanceTimersByTime(LIVE_SEARCH_DEBOUNCE_MS + 10);
      expect(searchHostelRooms).toHaveBeenCalledTimes(callsAfterFlush);
    } finally {
      vi.useRealTimers();
    }
  });

  it('shows a filtered empty state with a reset action', () => {
    searchHostelRooms.mockReturnValue(of(page([])));
    const fixture = createComponent();
    const component = fixture.componentInstance;
    component.roomKeyword = 'không tồn tại';

    component.onRoomSearchSubmit();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Không tìm thấy phòng phù hợp');
    expect(fixture.nativeElement.querySelector('.rooms-empty-reset')).toBeTruthy();
  });

  it('shows the plain empty state when the hostel has no rooms and no filters', () => {
    searchHostelRooms.mockReturnValue(of(page([])));

    const fixture = createComponent();

    expect(fixture.nativeElement.textContent).toContain('Chưa có phòng nào');
    expect(fixture.nativeElement.querySelector('.rooms-empty-reset')).toBeFalsy();
  });

  it('shows a retry state when loading rooms fails', () => {
    searchHostelRooms.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 500,
            error: { message: 'Máy chủ gặp sự cố.' }
          })
      )
    );

    const fixture = createComponent();

    expect(fixture.nativeElement.textContent).toContain('Máy chủ gặp sự cố.');
    expect(fixture.nativeElement.querySelector('.rooms-state-error .btn-outline')).toBeTruthy();
  });

  it('shows the pending-request badge on rooms that have unread requests', () => {
    rentalRequests.mockReturnValue(
      of(
        requestsPage([
          {
            id: 11,
            roomId: 9,
            roomName: 'Phòng 101',
            hostelName: 'Nhà trọ An',
            hostelId: 5,
            renterId: 3,
            renterName: 'Nguyễn Văn An',
            requestType: 'RENT',
            status: 'PENDING',
            roomStatus: 'AVAILABLE',
            roomPrice: 2000000,
            roomDeposit: 1000000,
            note: null,
            sentAt: '2026-10-31T09:00:00',
            updatedAt: null
          }
        ])
      )
    );

    const fixture = createComponent();

    expect(rentalRequests).toHaveBeenCalledWith(0, 100, 'PENDING', null);
    const badge = fixture.nativeElement.querySelector('.room-request-badge') as HTMLElement;
    expect(badge).toBeTruthy();
    expect(badge.textContent).toContain('1 yêu cầu chờ');
  });

  it('hides the pending-request badge when no requests are pending', () => {
    const fixture = createComponent();

    expect(fixture.nativeElement.querySelector('.room-request-badge')).toBeNull();
  });
});
