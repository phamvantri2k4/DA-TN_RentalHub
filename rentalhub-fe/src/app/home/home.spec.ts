import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { provideRouter } from '@angular/router';
import { Subject, of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiSuccess, LoginData } from '../models/auth.model';
import { PostFeedItem } from '../models/listing.model';
import { PageData } from '../models/paging.model';
import { RentalRequest } from '../models/rental-request.model';
import { RoomSearchResult } from '../models/room.model';
import { UserProfileDetail } from '../models/user.model';
import { AuthService } from '../services/auth.service';
import { HttpService } from '../services/http-service';
import { ToastService } from '../services/toast.service';
import { HomeComponent } from './home';

describe('HomeComponent', () => {
  const session: LoginData = {
    accessToken: 'access-token',
    refreshToken: 'refresh-token',
    tokenType: 'Bearer',
    expiresIn: 3600,
    refreshExpiresIn: 86400,
    user: {
      accountId: 1,
      userId: 1,
      username: 'renter',
      email: 'renter@example.com',
      fullName: 'Nguyễn Văn An',
      role: 'RENTER',
      avatarUrl: null
    }
  };

  const room: RoomSearchResult = {
    id: 9,
    hostelId: 5,
    hostelName: 'Nhà trọ An',
    hostelAddress: '1 Lê Lợi',
    hostelWard: 'Phường Bến Nghé',
    hostelProvince: 'TP. Hồ Chí Minh',
    hostelLatitude: 10.7769,
    hostelLongitude: 106.7009,
    ownerId: 7,
    name: 'Phòng 101',
    description: 'Phòng thoáng mát, gần trung tâm',
    price: 2000000,
    deposit: 1000000,
    area: 18.5,
    status: 'AVAILABLE',
    createdAt: new Date(Date.now() - 86_400_000).toISOString(),
    updatedAt: null
  };

  const post: PostFeedItem = {
    id: 31,
    roomId: 9,
    hostelId: 5,
    hostelName: 'Nhà trọ An',
    hostelAddress: '1 Lê Lợi',
    hostelWard: 'Phường Bến Nghé',
    hostelProvince: 'TP. Hồ Chí Minh',
    roomName: 'Phòng 101',
    price: 2000000,
    deposit: 1000000,
    area: 18.5,
    title: 'Phòng 101 giá tốt',
    description: 'Mô tả từ tin đăng',
    coverImageUrl: 'https://example.com/1.jpg',
    createdAt: '2026-10-20T10:15:00',
    updatedAt: null
  };

  const rentalRequest: RentalRequest = {
    id: 1,
    roomId: 9,
    roomName: 'Phòng 101',
    hostelName: 'Nhà trọ An',
    hostelId: 5,
    renterId: 1,
    renterName: 'Nguyễn Văn An',
    requestType: 'RENT',
    status: 'PENDING',
    roomStatus: 'AVAILABLE',
    roomPrice: 3500000,
    roomDeposit: 7000000,
    note: null,
    sentAt: '2026-10-30T10:15:00',
    updatedAt: null
  };

  const renterProfile: UserProfileDetail = {
    accountId: 1,
    userId: 1,
    username: 'renter',
    role: 'RENTER',
    status: 'ACTIVE',
    fullName: 'Nguyễn Văn An',
    email: 'renter@example.com',
    phone: '0901234567',
    address: '1 Lê Lợi, TP. Hồ Chí Minh',
    avatarUrl: null,
    createdAt: '2026-01-01T00:00:00',
    updatedAt: null,
    emailVerifiedAt: null
  };

  let searchRooms: ReturnType<typeof vi.fn>;
  let postFeed: ReturnType<typeof vi.fn>;
  let postView: ReturnType<typeof vi.fn>;
  let favoriteRoomIds: ReturnType<typeof vi.fn>;
  let addFavoriteRoom: ReturnType<typeof vi.fn>;
  let removeFavoriteRoom: ReturnType<typeof vi.fn>;
  let createRentalRequest: ReturnType<typeof vi.fn>;
  let myProfile: ReturnType<typeof vi.fn>;
  let getSession: ReturnType<typeof vi.fn>;
  let toastShow: ReturnType<typeof vi.fn>;
  let ownerReviewSummary: ReturnType<typeof vi.fn>;
  let roomReviewSummary: ReturnType<typeof vi.fn>;

  function ok<T>(data: T): ApiSuccess<T> {
    return { status: 200, code: 'SUCCESS', message: 'OK', data };
  }

  function page<T>(
    content: T[],
    pageIndex = 0,
    totalPages = 1,
    totalElements = content.length
  ): ApiSuccess<PageData<T>> {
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

  function createComponent(): ComponentFixture<HomeComponent> {
    const fixture = TestBed.createComponent(HomeComponent);
    fixture.detectChanges();
    return fixture;
  }

  function query<T extends Element>(fixture: ComponentFixture<HomeComponent>, selector: string): T {
    return fixture.nativeElement.querySelector(selector) as T;
  }

  beforeEach(() => {
    searchRooms = vi.fn(() => of(page([room])));
    postFeed = vi.fn(() => of(page([post])));
    postView = vi.fn(() => of(ok(post)));
    favoriteRoomIds = vi.fn(() => of(ok<number[]>([])));
    addFavoriteRoom = vi.fn(() => of(ok<void>(undefined)));
    removeFavoriteRoom = vi.fn(() => of(ok<void>(undefined)));
    createRentalRequest = vi.fn(() => of(ok(rentalRequest)));
    myProfile = vi.fn(() => of(ok(renterProfile)));
    getSession = vi.fn(() => session);
    toastShow = vi.fn();
    ownerReviewSummary = vi.fn(() => of(ok({
      ownerId: 7,
      totalReviews: 12,
      averageRating: 4.5,
      fiveStars: 8,
      fourStars: 3,
      threeStars: 1,
      twoStars: 0,
      oneStars: 0
    })));
    roomReviewSummary = vi.fn(() => of(ok({
      roomId: 9,
      totalReviews: 0,
      averageRating: null,
      ratingDistribution: { oneStar: 0, twoStars: 0, threeStars: 0, fourStars: 0, fiveStars: 0 },
      sentimentDistribution: { positive: 0, neutral: 0, negative: 0, mixed: 0 },
      aspectStatistics: [],
      reviews: [],
      summary: null,
      positiveAspects: [],
      negativeAspects: [],
      status: 'READY',
      lastSummarizedAt: null
    })));

    TestBed.configureTestingModule({
      imports: [HomeComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        {
          provide: HttpService,
          useValue: {
            searchRooms,
            postFeed,
            postView,
            favoriteRoomIds,
            ownerReviewSummary,
            roomReviewSummary,
            addFavoriteRoom,
            removeFavoriteRoom,
            createRentalRequest,
            myProfile
          }
        },
        { provide: AuthService, useValue: { getSession } },
        { provide: ToastService, useValue: { show: toastShow } }
      ]
    });
  });

  afterEach(() => {
    TestBed.resetTestingModule();
  });

  it('loads the room page and enriches cover images from the published feed', () => {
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
    expect(postFeed).toHaveBeenCalledWith({ page: 0, size: 50 });
    expect(fixture.nativeElement.querySelectorAll('.room-card').length).toBe(1);

    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('Phòng 101 giá tốt');
    expect(query<HTMLElement>(fixture, '.room-name').textContent?.trim()).toBe('Phòng 101');
    expect(text).toContain('2.000.000 đ');
    expect(text).toContain('1 Lê Lợi, Phường Bến Nghé, TP. Hồ Chí Minh');
    expect(text).toContain('18,5 m²');
    expect(text).toContain('Cọc 1.000.000 đ');
    expect(text).not.toContain('Hiển thị 1–1 trong 1 phòng');
    expect(text).not.toContain('Tìm thấy');

    const image = query<HTMLImageElement>(fixture, '.room-media img');
    expect(image).toBeTruthy();
    expect(image.getAttribute('src')).toBe('https://example.com/1.jpg');
  });

  it('shows every room photo in the detail dialog gallery', () => {
    postView.mockReturnValue(of(ok({
      ...post,
      images: [
        { id: 1, roomId: 9, imageUrl: 'https://example.com/1.jpg', sortOrder: 0, createdAt: '' },
        { id: 2, roomId: 9, imageUrl: 'https://example.com/2.jpg', sortOrder: 1, createdAt: '' }
      ]
    })));
    const fixture = createComponent();
    const component = fixture.componentInstance;

    component.openDetail(room);
    fixture.detectChanges();

    expect(postView).toHaveBeenCalledWith(post.id);
    expect(component.detailImages).toEqual([
      'https://example.com/1.jpg',
      'https://example.com/2.jpg'
    ]);
    expect(component.activeDetailImage()).toBe('https://example.com/1.jpg');

    component.nextDetailImage();
    fixture.detectChanges();
    expect(component.activeDetailImage()).toBe('https://example.com/2.jpg');
    expect(fixture.nativeElement.querySelectorAll('.detail-thumb').length).toBe(2);
  });

  it('falls back to the feed cover when a room has no photo list', () => {
    postView.mockReturnValue(of(ok({ ...post, images: [] })));
    const fixture = createComponent();
    const component = fixture.componentInstance;

    component.openDetail(room);
    fixture.detectChanges();

    expect(component.detailImages).toEqual(['https://example.com/1.jpg']);
    expect(fixture.nativeElement.querySelector('.detail-thumbs')).toBeNull();
  });

  it('shows the AI comment summary in the room detail dialog', () => {
    roomReviewSummary.mockReturnValue(of(ok({
      roomId: 9, totalReviews: 8, averageRating: 4.1,
      ratingDistribution: { oneStar: 0, twoStars: 1, threeStars: 1, fourStars: 3, fiveStars: 3 },
      sentimentDistribution: { positive: 6, neutral: 1, negative: 1, mixed: 0 },
      aspectStatistics: [],
      reviews: [
        { id: 101, rating: 5, comment: 'Phòng sạch sẽ, thoáng mát.', createdAt: '2026-12-01T10:00:00' },
        { id: 102, rating: 3, comment: 'Hơi ồn vào buổi tối.', createdAt: '2026-11-20T10:00:00' }
      ],
      summary: 'Người thuê thường khen phòng sạch và chủ trọ hỗ trợ nhanh.',
      positiveAspects: ['Vệ sinh'], negativeAspects: ['Điện nước'],
      status: 'READY', lastSummarizedAt: null
    })));
    const fixture = createComponent();
    const component = fixture.componentInstance;

    component.openDetail(room);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('AI tổng hợp đánh giá phòng');
    expect(fixture.nativeElement.textContent).toContain('Người thuê thường khen phòng sạch và chủ trọ hỗ trợ nhanh.');
    expect(fixture.nativeElement.textContent).not.toContain('Bản xem trước · dữ liệu demo');
    expect(roomReviewSummary).toHaveBeenCalledWith(room.id);

    expect(fixture.nativeElement.textContent).toContain('Đánh giá chi tiết');
    expect(fixture.nativeElement.querySelector('.detail-room-review-card')).not.toBeNull();
    expect(fixture.nativeElement.querySelectorAll('.detail-room-review-item').length).toBe(2);
    const reviewList = query<HTMLElement>(fixture, '.detail-room-review-list');
    expect(reviewList.getAttribute('tabindex')).toBe('0');
    expect(reviewList.textContent).toContain('Phòng sạch sẽ, thoáng mát.');
    expect(reviewList.textContent).toContain('Hơi ồn vào buổi tối.');
  });

  it('shows the hostel area map in the room detail when coordinates exist', () => {
    const fixture = createComponent();
    fixture.componentInstance.openDetail(room);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Khu vực nhà trọ');
    expect(fixture.nativeElement.querySelector('.detail-location app-hostel-minimap')).not.toBeNull();
  });

  it('hides result counts and opens filters in a floating panel without moving results', () => {
    const fixture = createComponent();

    expect(fixture.nativeElement.querySelector('.listing-head')).toBeNull();
    expect(fixture.nativeElement.querySelector('.filter-panel')).toBeNull();
    const card = query<HTMLElement>(fixture, '.results-card');
    const scrollArea = query<HTMLElement>(fixture, '.results-scroll');

    expect(scrollArea.contains(query<HTMLElement>(fixture, '.room-grid'))).toBe(true);

    query<HTMLButtonElement>(fixture, '.filter-toggle').click();
    fixture.detectChanges();
    const filterPanel = query<HTMLElement>(fixture, '.filter-panel');

    expect(card.contains(filterPanel)).toBe(false);
    expect(filterPanel.querySelector('.sort-control')).toBeTruthy();
    expect(filterPanel.textContent).toContain('Tất cả mức giá');
    expect(filterPanel.textContent).toContain('Tất cả m²');
    expect(filterPanel.textContent).toContain('Dưới 2 triệu');
    expect(filterPanel.textContent).toContain('> 50 m²');
  });

  it('toggles the mobile filter panel and closes it after applying filters', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;

    query<HTMLButtonElement>(fixture, '.filter-toggle').click();
    fixture.detectChanges();

    expect(component.filtersOpen).toBe(true);
    expect(query<HTMLElement>(fixture, '.filter-panel').classList.contains('is-open')).toBe(true);
    expect(query<HTMLElement>(fixture, '.listing-layout').classList.contains('filters-open')).toBe(true);

    component.onSubmit();
    fixture.detectChanges();

    expect(component.filtersOpen).toBe(false);
    expect(fixture.nativeElement.querySelector('.filter-panel')).toBeNull();
  });

  it('renders a friendly empty state when no room matches', () => {
    searchRooms.mockReturnValue(of(page([], 0, 0, 0)));

    const fixture = createComponent();

    expect(fixture.nativeElement.textContent).toContain('Không tìm thấy phòng phù hợp');
    expect(fixture.nativeElement.querySelectorAll('.room-card').length).toBe(0);
  });

  it('renders a retry state when the room request fails and reloads on retry', () => {
    searchRooms.mockReturnValueOnce(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 500,
            error: { message: 'Máy chủ gặp sự cố.' }
          })
      )
    );

    const fixture = createComponent();

    expect(fixture.nativeElement.textContent).toContain('Không thể tải danh sách phòng');
    expect(fixture.nativeElement.textContent).toContain('Máy chủ gặp sự cố.');

    const retryButton = query<HTMLButtonElement>(fixture, '.state-card .state-btn');
    retryButton.click();
    fixture.detectChanges();

    expect(searchRooms).toHaveBeenCalledTimes(2);
    expect(fixture.nativeElement.querySelectorAll('.room-card').length).toBe(1);
  });

  it('applies keyword, price and sort filters through the existing search API', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;

    component.keyword = 'studio';
    component.onSubmit();
    fixture.detectChanges();

    expect(searchRooms).toHaveBeenLastCalledWith(
      expect.objectContaining({ keyword: 'studio', page: 0 })
    );

    component.onPriceChange('2000000-3500000');
    fixture.detectChanges();

    expect(searchRooms).toHaveBeenLastCalledWith(
      expect.objectContaining({ minPrice: 2000000, maxPrice: 3500000, page: 0 })
    );

    component.onSortChange('price-asc');
    fixture.detectChanges();

    expect(searchRooms).toHaveBeenLastCalledWith(
      expect.objectContaining({ sort: 'price-asc', page: 0 })
    );

    component.resetFilters();
    fixture.detectChanges();

    expect(searchRooms).toHaveBeenLastCalledWith(
      expect.objectContaining({
        keyword: '',
        minPrice: null,
        maxPrice: null,
        minArea: null,
        maxArea: null,
        page: 0
      })
    );
  });

  it('validates the advanced area range before searching', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;

    component.minArea = 30;
    component.maxArea = 20;
    component.onSubmit();
    fixture.detectChanges();

    expect(searchRooms).toHaveBeenCalledTimes(1);
    expect(fixture.nativeElement.textContent).toContain(
      'Diện tích tối thiểu không được lớn hơn diện tích tối đa.'
    );
  });

  it('keeps the existing favorite toggle behavior', () => {
    const fixture = createComponent();

    const favoriteButton = query<HTMLButtonElement>(fixture, '.favorite-btn');
    favoriteButton.click();
    fixture.detectChanges();

    expect(addFavoriteRoom).toHaveBeenCalledWith(9);
    expect(query<HTMLButtonElement>(fixture, '.favorite-btn').classList.contains('is-favorite')).toBe(true);

    query<HTMLButtonElement>(fixture, '.favorite-btn').click();
    fixture.detectChanges();

    expect(removeFavoriteRoom).toHaveBeenCalledWith(9);
    expect(query<HTMLButtonElement>(fixture, '.favorite-btn').classList.contains('is-favorite')).toBe(false);
  });

  it('loads the initial favorite state from the API', () => {
    favoriteRoomIds.mockReturnValue(of(ok<number[]>([9])));

    const fixture = createComponent();

    expect(query<HTMLButtonElement>(fixture, '.favorite-btn').classList.contains('is-favorite')).toBe(true);
  });

  it('opens the room detail and submits a rental request', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;

    query<HTMLButtonElement>(fixture, '.detail-btn').click();
    fixture.detectChanges();

    expect(query<HTMLElement>(fixture, '.detail-dialog')).toBeTruthy();
    expect(fixture.nativeElement.textContent).toContain('Phòng thoáng mát, gần trung tâm');
    const facts = query<HTMLElement>(fixture, '.detail-facts');
    expect(facts.textContent).toContain('Phòng');
    expect(facts.textContent).toContain('Phòng 101');

    query<HTMLButtonElement>(fixture, '.detail-request-btn').click();
    fixture.detectChanges();

    expect(query<HTMLElement>(fixture, '.request-dialog')).toBeTruthy();

    component.requestNote = 'Muốn xem phòng cuối tuần';
    component.submitRentalRequest();
    fixture.detectChanges();

    expect(createRentalRequest).toHaveBeenCalledWith({
      roomId: 9,
      requestType: 'RENT',
      note: 'Muốn xem phòng cuối tuần'
    });
    expect(toastShow).toHaveBeenCalledWith('Đã gửi yêu cầu thuê phòng.');
    expect(query<HTMLElement>(fixture, '.request-dialog')).toBeFalsy();
  });

  it('shows the signed-in renter profile as read-only in the request dialog', () => {
    const fixture = createComponent();

    query<HTMLButtonElement>(fixture, '.detail-btn').click();
    fixture.detectChanges();
    query<HTMLButtonElement>(fixture, '.detail-request-btn').click();
    fixture.detectChanges();

    expect(myProfile).toHaveBeenCalledTimes(1);
    const info = query<HTMLElement>(fixture, '.renter-info');
    expect(info.textContent).toContain('Thông tin người thuê');
    expect(info.textContent).toContain('Chỉ xem');
    expect(info.textContent).toContain('Nguyễn Văn An');
    expect(info.textContent).toContain('0901234567');
    expect(info.textContent).toContain('renter@example.com');
    expect(info.textContent).toContain('1 Lê Lợi, TP. Hồ Chí Minh');
    expect(info.querySelector('input, select, textarea')).toBeNull();
  });

  it('shows a loading state while the renter profile is fetched', () => {
    const pending = new Subject<ApiSuccess<UserProfileDetail>>();
    myProfile.mockReturnValue(pending.asObservable());

    const fixture = createComponent();
    query<HTMLButtonElement>(fixture, '.detail-btn').click();
    fixture.detectChanges();
    query<HTMLButtonElement>(fixture, '.detail-request-btn').click();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Đang tải thông tin người thuê...');

    pending.next(ok(renterProfile));
    pending.complete();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Nguyễn Văn An');
  });

  it('retries loading the renter profile after an error', () => {
    myProfile.mockReturnValueOnce(
      throwError(
        () => new HttpErrorResponse({ status: 500, error: { message: 'Không tải được hồ sơ.' } })
      )
    );

    const fixture = createComponent();
    query<HTMLButtonElement>(fixture, '.detail-btn').click();
    fixture.detectChanges();
    query<HTMLButtonElement>(fixture, '.detail-request-btn').click();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Không tải được hồ sơ.');

    query<HTMLButtonElement>(fixture, '.renter-info-retry').click();
    fixture.detectChanges();

    expect(myProfile).toHaveBeenCalledTimes(2);
    expect(fixture.nativeElement.textContent).toContain('Nguyễn Văn An');
  });

  it('paginates through the search results', () => {
    const secondRoom: RoomSearchResult = {
      ...room,
      id: 10,
      name: 'Phòng 102'
    };
    searchRooms
      .mockReturnValueOnce(of(page([room], 0, 2, 2)))
      .mockReturnValueOnce(of(page([secondRoom], 1, 2, 2)));

    const fixture = createComponent();

    const nextButton = query<HTMLButtonElement>(fixture, '.pager-btn[aria-label="Trang sau"]');
    nextButton.click();
    fixture.detectChanges();

    expect(searchRooms).toHaveBeenLastCalledWith(expect.objectContaining({ page: 1 }));
    expect(fixture.nativeElement.textContent).toContain('Phòng 102');
    expect(fixture.nativeElement.textContent).toContain('Trang 2 / 2');
  });
});
