import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiSuccess } from '../../models/auth.model';
import { PostFeedItem } from '../../models/listing.model';
import { PageData } from '../../models/paging.model';
import { RoomSearchResult } from '../../models/room.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { FavoriteRoomsComponent } from './favorite-rooms';

describe('FavoriteRoomsComponent', () => {
  const room: RoomSearchResult = {
    id: 9,
    hostelId: 5,
    hostelName: 'Nhà trọ An',
    hostelAddress: '1 Lê Lợi',
    hostelWard: 'Phường Bến Nghé',
    hostelProvince: 'TP. Hồ Chí Minh',
    ownerId: 7,
    name: 'Phòng 101',
    description: 'Phòng thoáng mát, gần trung tâm',
    price: 2000000,
    deposit: 1000000,
    area: 18.5,
    status: 'AVAILABLE',
    createdAt: '2026-10-20T10:15:00',
    updatedAt: null
  };

  const secondRoom: RoomSearchResult = {
    ...room,
    id: 10,
    name: 'Phòng 102'
  };

  const feedItem: PostFeedItem = {
    id: 30,
    roomId: room.id,
    hostelId: room.hostelId,
    hostelName: room.hostelName,
    hostelAddress: room.hostelAddress,
    hostelWard: room.hostelWard,
    hostelProvince: room.hostelProvince,
    roomName: room.name,
    price: room.price,
    deposit: room.deposit,
    area: room.area,
    title: 'Phòng 101 giá tốt',
    description: 'Phòng thoáng mát, gần trung tâm',
    coverImageUrl: 'https://example.com/phong-101.jpg',
    createdAt: '2026-10-20T10:15:00',
    updatedAt: null
  };

  let favoriteRooms: ReturnType<typeof vi.fn>;
  let removeFavoriteRoom: ReturnType<typeof vi.fn>;
  let postFeed: ReturnType<typeof vi.fn>;
  let toastShow: ReturnType<typeof vi.fn>;

  function page(
    content: RoomSearchResult[],
    pageIndex = 0,
    totalPages = 1,
    totalElements = content.length
  ): ApiSuccess<PageData<RoomSearchResult>> {
    return {
      status: 200,
      code: 'SUCCESS',
      message: 'OK',
      data: {
        content,
        page: pageIndex,
        size: 9,
        totalElements,
        totalPages
      }
    };
  }

  function feed(content: PostFeedItem[]): ApiSuccess<PageData<PostFeedItem>> {
    return {
      status: 200,
      code: 'SUCCESS',
      message: 'OK',
      data: {
        content,
        page: 0,
        size: 50,
        totalElements: content.length,
        totalPages: content.length > 0 ? 1 : 0
      }
    };
  }

  function createComponent(): ComponentFixture<FavoriteRoomsComponent> {
    const fixture = TestBed.createComponent(FavoriteRoomsComponent);
    fixture.detectChanges();
    return fixture;
  }

  beforeEach(() => {
    favoriteRooms = vi.fn(() => of(page([room])));
    removeFavoriteRoom = vi.fn(() => of({ status: 200, code: 'SUCCESS', message: 'OK', data: null }));
    postFeed = vi.fn(() => of(feed([feedItem])));
    toastShow = vi.fn();
    TestBed.configureTestingModule({
      imports: [FavoriteRoomsComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        { provide: HttpService, useValue: { favoriteRooms, removeFavoriteRoom, postFeed } },
        { provide: ToastService, useValue: { show: toastShow } }
      ]
    });
  });

  afterEach(() => {
    TestBed.resetTestingModule();
  });

  it('loads the first page and renders favorite room cards', () => {
    const fixture = createComponent();

    expect(favoriteRooms).toHaveBeenCalledWith(0, 9);
    expect(fixture.nativeElement.querySelectorAll('.room-card').length).toBe(1);
    expect(fixture.nativeElement.textContent).toContain('Phòng 101');
    expect(fixture.nativeElement.textContent).toContain('Nhà trọ An');
    expect(fixture.nativeElement.textContent).toContain('1 Lê Lợi, Phường Bến Nghé, TP. Hồ Chí Minh');
  });

  it('enriches saved rooms with feed covers and listing titles', () => {
    const fixture = createComponent();

    expect(postFeed).toHaveBeenCalledWith({ page: 0, size: 50 });
    expect(fixture.nativeElement.textContent).toContain('Phòng 101 giá tốt');
    expect(
      (fixture.nativeElement.querySelector('.room-name') as HTMLElement | null)?.textContent?.trim()
    ).toBe('Phòng 101');
    expect(
      fixture.nativeElement.querySelector('.room-cover')?.getAttribute('src')
    ).toBe('https://example.com/phong-101.jpg');
  });

  it('falls back to a placeholder when the feed has no cover for a saved room', () => {
    postFeed.mockReturnValue(of(feed([])));

    const fixture = createComponent();

    expect(fixture.nativeElement.querySelector('.room-cover')).toBeNull();
    expect(fixture.nativeElement.querySelector('.room-media-empty')).toBeTruthy();
    expect(fixture.nativeElement.textContent).toContain('Phòng 101');
  });

  it('opens the saved room detail dialog', () => {
    const fixture = createComponent();

    (fixture.nativeElement.querySelector('.detail-btn') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.detail-dialog')).toBeTruthy();
    expect(fixture.nativeElement.textContent).toContain('Phòng thoáng mát, gần trung tâm');
    const facts = fixture.nativeElement.querySelector('.detail-facts') as HTMLElement;
    expect(facts.textContent).toContain('Phòng');
    expect(facts.textContent).toContain('Phòng 101');
  });

  it('renders the empty state with a link to room search', () => {
    favoriteRooms.mockReturnValue(of(page([])));

    const fixture = createComponent();

    expect(fixture.nativeElement.textContent).toContain('Chưa có phòng yêu thích');
    expect(fixture.nativeElement.querySelector('a[href="/"]')).toBeTruthy();
  });

  it('renders a retry state when loading favorites fails', () => {
    favoriteRooms.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 500, error: { message: 'Máy chủ gặp sự cố.' } }))
    );

    const fixture = createComponent();

    expect(fixture.nativeElement.textContent).toContain('Không thể tải phòng yêu thích');
    expect(fixture.nativeElement.textContent).toContain('Máy chủ gặp sự cố.');
  });

  it('removes a favorite room from the current page', () => {
    favoriteRooms.mockReturnValue(of(page([room, secondRoom], 0, 1, 2)));

    const fixture = createComponent();
    const component = fixture.componentInstance;
    const removeButton = fixture.nativeElement.querySelector('.favorite-remove-btn') as HTMLButtonElement;

    removeButton.click();
    fixture.detectChanges();

    expect(removeFavoriteRoom).toHaveBeenCalledWith(room.id);
    expect(component.rooms.map((item) => item.id)).toEqual([secondRoom.id]);
    expect(component.totalElements).toBe(1);
    expect(toastShow).toHaveBeenCalledWith('Đã bỏ phòng Phòng 101 khỏi danh sách yêu thích.');
  });

  it('returns to the previous page after removing the last room on a page', () => {
    favoriteRooms.mockImplementation((pageIndex: number) =>
      pageIndex === 0
        ? of(page([secondRoom], 0, 2, 10))
        : of(page([room], 1, 2, 10))
    );

    const fixture = createComponent();
    const component = fixture.componentInstance;
    component.nextPage();
    fixture.detectChanges();

    const removeButton = fixture.nativeElement.querySelector('.favorite-remove-btn') as HTMLButtonElement;
    removeButton.click();
    fixture.detectChanges();

    expect(component.page).toBe(0);
    expect(favoriteRooms).toHaveBeenLastCalledWith(0, 9);
  });

  it('keeps the room when removing a favorite fails', () => {
    removeFavoriteRoom.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 500, error: { message: 'Không xoá được.' } }))
    );

    const fixture = createComponent();
    const component = fixture.componentInstance;
    const removeButton = fixture.nativeElement.querySelector('.favorite-remove-btn') as HTMLButtonElement;

    removeButton.click();
    fixture.detectChanges();

    expect(component.rooms).toEqual([room]);
    expect(toastShow).toHaveBeenCalledWith('Không xoá được.');
  });

  it('requests the next page', () => {
    favoriteRooms.mockReturnValue(of(page([room], 0, 2, 10)));

    const fixture = createComponent();
    const component = fixture.componentInstance;
    component.nextPage();
    fixture.detectChanges();

    expect(favoriteRooms).toHaveBeenLastCalledWith(1, 9);
  });
});
