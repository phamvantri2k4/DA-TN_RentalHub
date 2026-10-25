import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { provideRouter } from '@angular/router';
import { Subject, of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiSuccess } from '../../models/auth.model';
import { PageData } from '../../models/paging.model';
import { RoomSearchQuery, RoomSearchResult } from '../../models/room.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { LIVE_SEARCH_DEBOUNCE_MS } from '../../utils/search/live-search';
import { RoomSearchComponent } from './room-search';

describe('RoomSearchComponent', () => {
  const room: RoomSearchResult = {
    id: 9,
    hostelId: 5,
    hostelName: 'Nhà trọ An',
    hostelAddress: '1 Lê Lợi',
    hostelWard: 'Phường Bến Nghé',
    hostelProvince: 'TP. Hồ Chí Minh',
    name: 'Phòng 101',
    description: 'Phòng thoáng mát, gần trung tâm',
    price: 2000000,
    deposit: 1000000,
    area: 18.5,
    status: 'AVAILABLE',
    createdAt: '2026-10-20T10:15:00',
    updatedAt: null
  };

  let searchRooms: ReturnType<typeof vi.fn>;
  let favoriteRoomIds: ReturnType<typeof vi.fn>;
  let addFavoriteRoom: ReturnType<typeof vi.fn>;
  let removeFavoriteRoom: ReturnType<typeof vi.fn>;
  let toastShow: ReturnType<typeof vi.fn>;

  function page(
    content: RoomSearchResult[],
    pageIndex = 0,
    totalPages = 1
  ): ApiSuccess<PageData<RoomSearchResult>> {
    return {
      status: 200,
      code: 'SUCCESS',
      message: 'OK',
      data: {
        content,
        page: pageIndex,
        size: 9,
        totalElements: content.length,
        totalPages
      }
    };
  }

  function createComponent(): ComponentFixture<RoomSearchComponent> {
    const fixture = TestBed.createComponent(RoomSearchComponent);
    fixture.detectChanges();
    return fixture;
  }

  beforeEach(() => {
    searchRooms = vi.fn(() => of(page([room])));
    favoriteRoomIds = vi.fn(() => of({ status: 200, code: 'SUCCESS', message: 'OK', data: [] }));
    addFavoriteRoom = vi.fn(() => of({ status: 200, code: 'SUCCESS', message: 'OK', data: null }));
    removeFavoriteRoom = vi.fn(() => of({ status: 200, code: 'SUCCESS', message: 'OK', data: null }));
    toastShow = vi.fn();
    TestBed.configureTestingModule({
      imports: [RoomSearchComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        { provide: HttpService, useValue: { searchRooms, favoriteRoomIds, addFavoriteRoom, removeFavoriteRoom } },
        { provide: ToastService, useValue: { show: toastShow } }
      ]
    });
  });

  afterEach(() => {
    TestBed.resetTestingModule();
  });

  it('loads the first page and renders room cards', () => {
    const fixture = createComponent();

    expect(searchRooms).toHaveBeenCalledWith({
      keyword: '',
      province: '',
      minPrice: null,
      maxPrice: null,
      minArea: null,
      maxArea: null,
      sort: 'newest',
      page: 0,
      size: 9
    });
    expect(fixture.nativeElement.querySelectorAll('.room-card').length).toBe(1);
    expect(fixture.nativeElement.textContent).toContain('Phòng 101');
    expect(fixture.nativeElement.textContent).toContain('Nhà trọ An');
    expect(fixture.nativeElement.textContent).toContain('1 Lê Lợi, Phường Bến Nghé, TP. Hồ Chí Minh');

    const resetButton = fixture.nativeElement.querySelector('.search-reset') as HTMLButtonElement;
    expect(resetButton).toBeTruthy();
    expect(resetButton.disabled).toBe(false);
  });

  it('clears filters and reloads the first page when the reset button is clicked', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;
    component.keyword = '101';
    component.province = 'Hà Nội';
    component.minPrice = 1000000;
    component.maxPrice = 3000000;
    component.minArea = 15;
    component.maxArea = 25;
    component.sort = 'price-asc';
    component.page = 2;
    fixture.detectChanges();

    const resetButton = fixture.nativeElement.querySelector('.search-reset') as HTMLButtonElement;
    resetButton.click();
    fixture.detectChanges();

    expect(component.keyword).toBe('');
    expect(component.province).toBe('');
    expect(component.minPrice).toBeNull();
    expect(component.maxPrice).toBeNull();
    expect(component.minArea).toBeNull();
    expect(component.maxArea).toBeNull();
    expect(component.sort).toBe('price-asc');
    expect(searchRooms).toHaveBeenLastCalledWith({
      keyword: '',
      province: '',
      minPrice: null,
      maxPrice: null,
      minArea: null,
      maxArea: null,
      sort: 'price-asc',
      page: 0,
      size: 9
    });
  });

  it('renders the empty state when no room matches', () => {
    searchRooms.mockReturnValue(of(page([])));

    const fixture = createComponent();

    expect(fixture.nativeElement.textContent).toContain('Không tìm thấy phòng phù hợp');
  });

  it('renders a retry state when the search request fails', () => {
    searchRooms.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 500,
            error: { message: 'Máy chủ gặp sự cố.' }
          })
      )
    );

    const fixture = createComponent();

    expect(fixture.nativeElement.textContent).toContain('Không thể tìm phòng');
    expect(fixture.nativeElement.textContent).toContain('Máy chủ gặp sự cố.');
  });

  it('submits the selected filters from the first page', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;
    component.keyword = ' 101 ';
    component.province = ' Hồ Chí Minh ';
    component.minPrice = 1000000;
    component.maxPrice = 3000000;
    component.minArea = 15;
    component.maxArea = 25;

    component.onSubmit();
    fixture.detectChanges();

    expect(searchRooms).toHaveBeenLastCalledWith({
      keyword: ' 101 ',
      province: ' Hồ Chí Minh ',
      minPrice: 1000000,
      maxPrice: 3000000,
      minArea: 15,
      maxArea: 25,
      sort: 'newest',
      page: 0,
      size: 9
    });
  });

  it('searches automatically after the user stops typing', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;
    vi.useFakeTimers();

    try {
      component.keyword = '101';
      component.onFiltersInput();

      expect(searchRooms).toHaveBeenCalledTimes(1);

      vi.advanceTimersByTime(LIVE_SEARCH_DEBOUNCE_MS - 1);
      expect(searchRooms).toHaveBeenCalledTimes(1);

      vi.advanceTimersByTime(1);
      expect(searchRooms).toHaveBeenCalledTimes(2);
      expect(searchRooms).toHaveBeenLastCalledWith(
        expect.objectContaining({ keyword: '101', page: 0 })
      );
    } finally {
      vi.useRealTimers();
    }
  });

  it('debounces rapid typing into a single search', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;
    vi.useFakeTimers();

    try {
      component.keyword = '1';
      component.onFiltersInput();
      vi.advanceTimersByTime(200);

      component.keyword = '101';
      component.onFiltersInput();
      vi.advanceTimersByTime(200);

      expect(searchRooms).toHaveBeenCalledTimes(1);

      vi.advanceTimersByTime(150);
      expect(searchRooms).toHaveBeenCalledTimes(2);
      expect(searchRooms).toHaveBeenLastCalledWith(
        expect.objectContaining({ keyword: '101', page: 0 })
      );
    } finally {
      vi.useRealTimers();
    }
  });

  it('cancels a scheduled live search when the form is submitted', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;
    vi.useFakeTimers();

    try {
      component.keyword = '101';
      component.onFiltersInput();
      component.onSubmit();

      expect(searchRooms).toHaveBeenCalledTimes(2);

      vi.advanceTimersByTime(400);
      expect(searchRooms).toHaveBeenCalledTimes(2);
    } finally {
      vi.useRealTimers();
    }
  });

  it('rejects a price range whose minimum is above the maximum', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;
    component.minPrice = 5000000;
    component.maxPrice = 1000000;

    component.onSubmit();
    fixture.detectChanges();

    expect(component.formError).toBe('Giá tối thiểu không được lớn hơn giá tối đa.');
    expect(searchRooms).toHaveBeenCalledTimes(1);
  });

  it('does not reload when the area range is invalid and the sort changes', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;
    component.minArea = 40;
    component.maxArea = 20;

    component.onSortChange('area-desc');
    fixture.detectChanges();

    expect(component.formError).toBe('Diện tích tối thiểu không được lớn hơn diện tích tối đa.');
    expect(searchRooms).toHaveBeenCalledTimes(1);
  });

  it('reloads from the first page when the sort changes', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;

    component.onSortChange('price-asc');
    fixture.detectChanges();

    expect(searchRooms).toHaveBeenLastCalledWith(expect.objectContaining({ sort: 'price-asc', page: 0 }));
  });

  it('requests the next page', () => {
    searchRooms.mockReturnValue(of(page([room], 0, 2)));
    const fixture = createComponent();
    const component = fixture.componentInstance;

    component.nextPage();
    fixture.detectChanges();

    expect(searchRooms).toHaveBeenLastCalledWith(expect.objectContaining({ page: 1 }));
  });

  it('flushes a pending keyword search from the first page before paging', () => {
    searchRooms.mockImplementation((query: RoomSearchQuery) =>
      of(page([room], query.page, 3))
    );
    const fixture = createComponent();
    const component = fixture.componentInstance;
    component.nextPage();
    fixture.detectChanges();

    vi.useFakeTimers();
    try {
      component.keyword = '101';
      component.onFiltersInput();
      component.nextPage();

      expect(searchRooms).toHaveBeenLastCalledWith(
        expect.objectContaining({ keyword: '101', page: 0 })
      );

      const callsAfterFlush = searchRooms.mock.calls.length;
      vi.advanceTimersByTime(LIVE_SEARCH_DEBOUNCE_MS + 10);
      expect(searchRooms).toHaveBeenCalledTimes(callsAfterFlush);
    } finally {
      vi.useRealTimers();
    }
  });

  it('marks rooms returned by the favorite ids endpoint', () => {
    favoriteRoomIds.mockReturnValue(
      of({ status: 200, code: 'SUCCESS', message: 'OK', data: [room.id] })
    );

    const fixture = createComponent();
    const button = fixture.nativeElement.querySelector('.favorite-btn') as HTMLButtonElement;

    expect(button).toBeTruthy();
    expect(button.classList.contains('is-favorite')).toBe(true);
    expect(button.getAttribute('aria-pressed')).toBe('true');
  });

  it('adds a room to favorites and updates the heart state', () => {
    const fixture = createComponent();
    const button = fixture.nativeElement.querySelector('.favorite-btn') as HTMLButtonElement;

    expect(button.classList.contains('is-favorite')).toBe(false);

    button.click();
    fixture.detectChanges();

    expect(addFavoriteRoom).toHaveBeenCalledWith(room.id);
    expect(button.classList.contains('is-favorite')).toBe(true);
    expect(button.getAttribute('aria-pressed')).toBe('true');
    expect(toastShow).toHaveBeenCalledWith('Đã thêm phòng vào danh sách yêu thích.');
  });

  it('removes a favorited room and updates the heart state', () => {
    favoriteRoomIds.mockReturnValue(
      of({ status: 200, code: 'SUCCESS', message: 'OK', data: [room.id] })
    );

    const fixture = createComponent();
    const button = fixture.nativeElement.querySelector('.favorite-btn') as HTMLButtonElement;

    expect(button.classList.contains('is-favorite')).toBe(true);

    button.click();
    fixture.detectChanges();

    expect(removeFavoriteRoom).toHaveBeenCalledWith(room.id);
    expect(button.classList.contains('is-favorite')).toBe(false);
    expect(button.getAttribute('aria-pressed')).toBe('false');
    expect(toastShow).toHaveBeenCalledWith('Đã bỏ phòng khỏi danh sách yêu thích.');
  });

  it('ignores repeated favorite clicks while the request is pending', () => {
    const pending = new Subject<ApiSuccess<void>>();
    addFavoriteRoom.mockReturnValue(pending.asObservable());

    const fixture = createComponent();
    const button = fixture.nativeElement.querySelector('.favorite-btn') as HTMLButtonElement;

    button.click();
    fixture.detectChanges();
    expect(button.disabled).toBe(true);

    button.click();
    expect(addFavoriteRoom).toHaveBeenCalledTimes(1);

    pending.next({ status: 200, code: 'SUCCESS', message: 'OK' });
    pending.complete();
    fixture.detectChanges();

    expect(button.disabled).toBe(false);
    expect(button.classList.contains('is-favorite')).toBe(true);
  });

  it('keeps the heart state when saving a favorite fails', () => {
    addFavoriteRoom.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 500, error: { message: 'Không lưu được.' } }))
    );

    const fixture = createComponent();
    const button = fixture.nativeElement.querySelector('.favorite-btn') as HTMLButtonElement;

    button.click();
    fixture.detectChanges();

    expect(button.classList.contains('is-favorite')).toBe(false);
    expect(toastShow).toHaveBeenCalledWith('Không lưu được.');
  });
});
