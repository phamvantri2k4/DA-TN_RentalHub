import { ApplicationRef, provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { Subject, of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiSuccess } from '../../models/auth.model';
import { PostFeedItem } from '../../models/listing.model';
import { AuthService } from '../../services/auth.service';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { PostViewComponent } from './post-view';

describe('PostViewComponent', () => {
  const post: PostFeedItem = {
    id: 3,
    roomId: 1,
    hostelId: 25,
    hostelName: 'Nhà trọ An',
    hostelAddress: '26 Ngô Mây',
    hostelWard: 'Quy Nhơn Nam',
    hostelProvince: 'Gia Lai',
    hostelLatitude: 13.782,
    hostelLongitude: 109.219,
    roomName: 'Phòng 101',
    price: 2000000,
    deposit: 1000000,
    area: 25,
    title: 'cho thuê phòng giá rẻ',
    description: 'Phòng sạch sẽ',
    coverImageUrl: null,
    createdAt: '2026-10-31T14:00:00',
    updatedAt: null
  };

  let postViewFn: ReturnType<typeof vi.fn>;
  let roomSummaryFn: ReturnType<typeof vi.fn>;
  let refreshSummaryFn: ReturnType<typeof vi.fn>;
  let postId: string | null;
  let demoReviews: string | null;

  function summaryResponse(
    total: number,
    average: number | null,
    summary: string,
    reviews: { id: number; rating: number; comment: string; createdAt: string }[] = []
  ) {
    return { status: 200, code: 'SUCCESS', message: 'OK', data: {
      roomId: 1, totalReviews: total, averageRating: average,
      ratingDistribution: { oneStar: 0, twoStars: 0, threeStars: 0, fourStars: total, fiveStars: 0 },
      sentimentDistribution: { positive: total, neutral: 0, negative: 0, mixed: 0 },
      aspectStatistics: [], reviews, summary, positiveAspects: [],
      negativeAspects: [], status: 'READY', lastSummarizedAt: null
    } };
  }

  function configure(): void {
    TestBed.configureTestingModule({
      imports: [PostViewComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: {
          paramMap: { get: () => postId }, queryParamMap: { get: () => demoReviews }
        } } },
        { provide: HttpService, useValue: {
          postView: postViewFn,
          roomReviewSummary: roomSummaryFn,
          refreshRoomReviewSummary: refreshSummaryFn,
          hostelDetail: vi.fn(() => of({ data: null }))
        } },
        { provide: AuthService, useValue: { getSession: () => ({ user: { role: 'RENTER' } }) } },
        { provide: ToastService, useValue: { show: vi.fn() } }
      ]
    });
  }

  beforeEach(() => {
    // Bản đồ tự tra toạ độ từ địa chỉ khi thiếu lat/lon; chặn gọi mạng thật.
    vi.stubGlobal('fetch', vi.fn(async () => ({ ok: false, status: 503, json: async () => ({}) })));
    postId = '3';
    demoReviews = null;
    roomSummaryFn = vi.fn(() => of(summaryResponse(4, 4.3, 'Người thuê khen phòng sạch sẽ và vị trí thuận tiện.')));
    refreshSummaryFn = vi.fn(() => of(summaryResponse(4, 4.3, 'Người thuê khen phòng sạch sẽ và vị trí thuận tiện.')));
    postViewFn = vi.fn(() => of({ status: 200, code: 'SUCCESS', message: 'OK', data: post }));
    configure();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    TestBed.resetTestingModule();
    vi.restoreAllMocks();
  });

  it('renders the post when the API response arrives in zoneless mode', () => {
    const response = new Subject<ApiSuccess<PostFeedItem>>();
    postViewFn = vi.fn(() => response);
    TestBed.resetTestingModule();
    configure();

    const fixture = TestBed.createComponent(PostViewComponent);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Đang tải tin đăng…');

    response.next({ status: 200, code: 'SUCCESS', message: 'OK', data: post });
    response.complete();
    TestBed.inject(ApplicationRef).tick();

    expect(fixture.nativeElement.textContent).toContain(post.title);
    expect(fixture.nativeElement.textContent).not.toContain('Đang tải bài đăng…');
  });

  it('shows an error state when the post cannot be loaded', () => {
    postViewFn = vi.fn(() => throwError(() => new Error('boom')));
    TestBed.resetTestingModule();
    configure();

    const fixture = TestBed.createComponent(PostViewComponent);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Không thể tải bài đăng.');
    expect(fixture.nativeElement.textContent).not.toContain('Đang tải bài đăng…');
  });

  it('rejects an invalid post id without calling the API', () => {
    postId = 'abc';
    TestBed.resetTestingModule();
    configure();

    const fixture = TestBed.createComponent(PostViewComponent);
    fixture.detectChanges();

    expect(postViewFn).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('Bài đăng không tồn tại.');
  });

  it('refreshes the review summary for the displayed room', () => {
    const fixture = TestBed.createComponent(PostViewComponent);
    fixture.detectChanges();
    fixture.componentInstance.refreshRoomReviewSummary();
    expect(refreshSummaryFn).toHaveBeenCalledWith(post.roomId);
    expect(fixture.componentInstance.reviewSummaryRefreshing()).toBe(false);
  });

  it('shows a simple area map on the post detail when coordinates are available', () => {
    const fixture = TestBed.createComponent(PostViewComponent);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Khu vực nhà trọ');
    expect(fixture.nativeElement.querySelector('app-hostel-minimap')).not.toBeNull();
  });

  it('still shows the area map from the address when coordinates are missing', () => {
    postViewFn = vi.fn(() => of({
      status: 200, code: 'SUCCESS', message: 'OK', data: { ...post, hostelLatitude: null, hostelLongitude: null }
    }));
    TestBed.resetTestingModule();
    configure();

    const fixture = TestBed.createComponent(PostViewComponent);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('app-hostel-minimap')).not.toBeNull();
    expect(fixture.nativeElement.textContent).toContain('Khu vực nhà trọ');
  });

  it('hides the map when the post has neither coordinates nor an address', () => {
    postViewFn = vi.fn(() => of({
      status: 200, code: 'SUCCESS', message: 'OK',
      data: { ...post, hostelLatitude: null, hostelLongitude: null, hostelAddress: '', hostelWard: '', hostelProvince: '' }
    }));
    TestBed.resetTestingModule();
    configure();

    const fixture = TestBed.createComponent(PostViewComponent);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('app-hostel-minimap')).toBeNull();
    expect(fixture.nativeElement.textContent).not.toContain('Khu vực nhà trọ');
  });

  it('shows detailed reviews in a scrollable card below the AI summary', () => {
    roomSummaryFn = vi.fn(() => of(summaryResponse(2, 4.5, 'Phòng được khen sạch sẽ.', [
      { id: 10, rating: 5, comment: 'Phòng sạch sẽ, chủ trọ thân thiện.', createdAt: '2026-12-01T10:00:00' },
      { id: 11, rating: 4, comment: 'Vị trí thuận tiện nhưng hơi ồn.', createdAt: '2026-11-20T10:00:00' }
    ])));
    TestBed.resetTestingModule();
    configure();

    const fixture = TestBed.createComponent(PostViewComponent);
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.room-review-card')).not.toBeNull();
    const reviewList = fixture.nativeElement.querySelector('.room-review-list') as HTMLElement;
    expect(reviewList.getAttribute('tabindex')).toBe('0');
    expect(reviewList.querySelectorAll('.room-review-item').length).toBe(2);
    expect(reviewList.textContent).toContain('Phòng sạch sẽ, chủ trọ thân thiện.');
    expect(reviewList.textContent).toContain('Vị trí thuận tiện nhưng hơi ồn.');
    expect(fixture.nativeElement.textContent).toContain('2 đánh giá');
  });

  it('falls back to UI-only demo reviews for a room without reviews in development', () => {
    roomSummaryFn = vi.fn(() => of(summaryResponse(0, null, 'Chưa có đánh giá.')));
    TestBed.resetTestingModule();
    configure();
    const fixture = TestBed.createComponent(PostViewComponent);
    fixture.detectChanges();
    expect(fixture.componentInstance.reviewSummaryDemo()).toBe(true);
    expect(fixture.componentInstance.roomReviewSummary()?.totalReviews).toBe(8);
    expect(fixture.nativeElement.textContent).toContain('Đang xem dữ liệu demo');
  });

  it('shows UI-only demo reviews when explicitly requested in development', () => {
    demoReviews = '1';
    TestBed.resetTestingModule();
    configure();
    const fixture = TestBed.createComponent(PostViewComponent);
    fixture.detectChanges();
    expect(fixture.componentInstance.reviewSummaryDemo()).toBe(true);
    expect(fixture.componentInstance.roomReviewSummary()?.totalReviews).toBe(8);
    expect(fixture.nativeElement.textContent).toContain('Đang xem dữ liệu demo');
    expect(fixture.nativeElement.textContent).toContain('không được lưu');
    expect(refreshSummaryFn).not.toHaveBeenCalled();
  });
});
