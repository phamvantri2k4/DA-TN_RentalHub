import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { provideRouter } from '@angular/router';
import { Subject, of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiSuccess } from '../../models/auth.model';
import {
  AiSearchConversationHistory,
  AiSearchConversationSummary,
  AiSearchSavedMessage,
  AiRoomResult,
  AiRoomSearchResponse,
  AiSearchCriteria,
  AiSearchOptions
} from '../../models/ai-search.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { AiSearchComponent } from './ai-search';

describe('AiSearchComponent', () => {
  const options: AiSearchOptions = {
    amenities: [
      { code: 'AIR_CONDITIONER', name: 'Máy lạnh', category: 'Nội thất' },
      { code: 'PARKING', name: 'Chỗ để xe', category: 'Tiện ích chung' }
    ],
    sortOptions: ['RELEVANCE', 'PRICE_ASC'],
    exampleQueries: ['Phòng gần Đại học Quy Nhơn dưới 2 triệu']
  };

  const criteria = (overrides: Partial<AiSearchCriteria> = {}): AiSearchCriteria => ({
    keyword: null,
    minPrice: null,
    maxPrice: 2_000_000,
    minArea: null,
    maxArea: null,
    amenities: [],
    location: null,
    radiusKm: null,
    sort: 'RELEVANCE',
    locationResolved: false,
    ...overrides
  });

  const result = (overrides: Partial<AiRoomResult> = {}): AiRoomResult => ({
    postId: 10,
    roomId: 20,
    hostelId: 30,
    hostelName: 'Nhà trọ An',
    hostelAddress: '12 Lê Lợi',
    hostelWard: 'Phường 1',
    hostelProvince: 'Gia Lai',
    roomName: 'Phòng 101',
    price: 1_500_000,
    deposit: 1_500_000,
    area: 25,
    title: 'Cho thuê phòng 101',
    description: 'Phòng thoáng',
    coverImageUrl: 'http://img/cover.jpg',
    distanceKm: 1.2,
    matchScore: 82,
    semanticSimilarity: 74,
    hardConstraintMatch: true,
    matchReasons: ['Khớp nội dung tìm kiếm', 'Đúng khoảng giá'],
    ownerId: 5,
    ownerName: 'Chủ trọ A',
    ownerAverageRating: 4.5,
    ownerTotalReviews: 12,
    createdAt: '2026-10-20T10:15:00',
    updatedAt: null,
    amenities: ['Máy lạnh', 'Chỗ để xe'],
    ...overrides
  });

  const response = (overrides: Partial<AiRoomSearchResponse> = {}): AiRoomSearchResponse => ({
    conversationId: 7,
    answer: 'Mình tìm thấy 1 phòng đang trống phù hợp.',
    criteria: criteria(),
    unmetCriteria: [],
    nearMatch: false,
    locationRequested: false,
    locationResolved: false,
    results: [result()],
    page: 0,
    size: 6,
    totalElements: 1,
    totalPages: 1,
    hasMore: false,
    engine: 'ai-chat',
    retrievedDocuments: 1,
    ...overrides
  });

  let aiRoomSearch: ReturnType<typeof vi.fn>;
  let aiSearchOptions: ReturnType<typeof vi.fn>;
  let aiSearchHistory: ReturnType<typeof vi.fn>;
  let aiSearchConversationHistory: ReturnType<typeof vi.fn>;
  let deleteAiSearchHistory: ReturnType<typeof vi.fn>;
  let favoriteRoomIds: ReturnType<typeof vi.fn>;
  let addFavoriteRoom: ReturnType<typeof vi.fn>;
  let removeFavoriteRoom: ReturnType<typeof vi.fn>;
  let toastShow: ReturnType<typeof vi.fn>;

  function ok<T>(data: T, status = 200): ApiSuccess<T> {
    return { status, code: 'SUCCESS', message: 'OK', data };
  }

  function createComponent(): ComponentFixture<AiSearchComponent> {
    const fixture = TestBed.createComponent(AiSearchComponent);
    fixture.detectChanges();
    return fixture;
  }

  function askQuestion(fixture: ComponentFixture<AiSearchComponent>, text: string): void {
    const component = fixture.componentInstance;
    component.question.set(text);
    component.submit();
    fixture.detectChanges();
  }

  beforeEach(() => {
    aiRoomSearch = vi.fn(() => of(ok(response())));
    aiSearchOptions = vi.fn(() => of(ok(options)));
    aiSearchHistory = vi.fn(() => of(ok({ content: [], page: 0, size: 1, totalElements: 0, totalPages: 0 })));
    aiSearchConversationHistory = vi.fn(() => of(ok<AiSearchConversationHistory>({ id: 7, messages: [] })));
    deleteAiSearchHistory = vi.fn(() => of(ok<void>(undefined)));
    favoriteRoomIds = vi.fn(() => of(ok<number[]>([])));
    addFavoriteRoom = vi.fn(() => of(ok<void>(null as unknown as void, 201)));
    removeFavoriteRoom = vi.fn(() => of(ok<void>(null as unknown as void)));
    toastShow = vi.fn();

    TestBed.configureTestingModule({
      imports: [AiSearchComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        {
          provide: HttpService,
          useValue: {
            aiRoomSearch,
            aiSearchOptions,
            aiSearchHistory,
            aiSearchConversationHistory,
            deleteAiSearchHistory,
            favoriteRoomIds,
            addFavoriteRoom,
            removeFavoriteRoom
          }
        },
        { provide: ToastService, useValue: { show: toastShow } }
      ]
    });
  });

  afterEach(() => {
    TestBed.resetTestingModule();
  });

  it('loads options and shows example queries before any question', () => {
    const fixture = createComponent();

    expect(aiSearchOptions).toHaveBeenCalledTimes(1);
    expect(fixture.nativeElement.textContent).not.toContain('Chat mới');
    expect(fixture.nativeElement.textContent).toContain('Xóa hết tin nhắn');
  });

  it('resumes the latest conversation automatically as a single chat session', () => {
    const summary: AiSearchConversationSummary = {
      id: 7,
      title: 'Saved chat',
      preview: 'Last answer',
      updatedAt: '2026-11-09T08:00:00',
      messageCount: 2
    };
    const savedResponse = response();
    const messages: AiSearchSavedMessage[] = [
      { id: 1, role: 'USER', content: 'Search near campus', createdAt: '', criteria: null, resultCount: null, response: null },
      { id: 2, role: 'ASSISTANT', content: savedResponse.answer, createdAt: '', criteria: savedResponse.criteria, resultCount: 1, response: savedResponse }
    ];
    aiSearchHistory.mockReturnValue(of(ok({ content: [summary], page: 0, size: 1, totalElements: 1, totalPages: 1 })));
    aiSearchConversationHistory.mockReturnValue(of(ok({ id: 7, messages })));

    const fixture = createComponent();

    expect(aiSearchConversationHistory).toHaveBeenCalledWith(7);
    expect(fixture.componentInstance.selectedConversationId()).toBe(7);
    expect(fixture.nativeElement.querySelectorAll('.ai-row.is-user').length).toBe(1);
    expect(fixture.nativeElement.querySelectorAll('.ai-card').length).toBe(1);
  });

  it('re-opens the current conversation explicitly without refetching', () => {
    const savedResponse = response();
    const messages: AiSearchSavedMessage[] = [
      { id: 1, role: 'USER', content: 'Search near campus', createdAt: '', criteria: null, resultCount: null, response: null },
      { id: 2, role: 'ASSISTANT', content: savedResponse.answer, createdAt: '', criteria: savedResponse.criteria, resultCount: 1, response: savedResponse }
    ];
    aiSearchHistory.mockReturnValue(of(ok({ content: [], page: 0, size: 1, totalElements: 0, totalPages: 0 })));
    aiSearchConversationHistory.mockReturnValue(of(ok({ id: 7, messages })));

    const fixture = createComponent();
    expect(fixture.nativeElement.querySelectorAll('.ai-row').length).toBe(0);

    fixture.componentInstance.openConversation(7);
    fixture.detectChanges();

    expect(aiSearchConversationHistory).toHaveBeenCalledWith(7);
    expect(fixture.nativeElement.querySelector('.ai-history-item')).toBeNull();
    expect(fixture.componentInstance.selectedConversationId()).toBe(7);
    expect(fixture.nativeElement.querySelectorAll('.ai-row.is-user').length).toBe(1);
    expect(fixture.nativeElement.querySelectorAll('.ai-card').length).toBe(1);
  });

  it('falls back to a clean thread when resuming history fails', () => {
    aiSearchHistory.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 500 })));
    const fixture = createComponent();
    expect(fixture.nativeElement.textContent).toContain('Trò chuyện để tinh chỉnh kết quả');
    expect(fixture.nativeElement.querySelector('.ai-retry-history')).toBeNull();
    expect(fixture.componentInstance.turns()).toEqual([]);
  });

  it('sends a natural-language query and renders the real listing card', () => {
    const fixture = createComponent();
    askQuestion(fixture, '  phòng dưới 2 triệu  ');

    expect(aiRoomSearch).toHaveBeenCalledWith({
      message: 'phòng dưới 2 triệu',
      conversationId: null,
      page: 0,
      size: 6
    });
    expect(fixture.nativeElement.querySelectorAll('.ai-card').length).toBe(1);
    expect(fixture.nativeElement.textContent).toContain('Nhà trọ An');
    expect(fixture.nativeElement.textContent).toContain('Cho thuê phòng 101');
    expect(fixture.nativeElement.textContent).toContain('1.500.000 đ');
    expect(fixture.nativeElement.textContent).toContain('Gia Lai');
    expect(fixture.nativeElement.textContent).toContain('82% phù hợp');
    expect(fixture.nativeElement.textContent).toContain('1.2 km');
  });

  it('keeps the same conversation for follow-up questions so context is preserved', () => {
    const fixture = createComponent();
    askQuestion(fixture, 'phòng dưới 2 triệu');
    askQuestion(fixture, 'thêm máy lạnh');
    expect(aiRoomSearch.mock.calls[0][0].conversationId).toBeNull();
    expect(aiRoomSearch.mock.calls[1][0].conversationId).toBe(7);
  });

  it('deletes chat history after confirmation and clears the visible conversation', () => {
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    const fixture = createComponent();
    askQuestion(fixture, 'phòng dưới 2 triệu');
    fixture.componentInstance.deleteHistory();
    expect(deleteAiSearchHistory).toHaveBeenCalledOnce();
    expect(fixture.componentInstance.turns()).toEqual([]);
    expect(fixture.componentInstance.selectedConversationId()).toBeNull();
  });

  it('renders amenities returned by the verified backend data', () => {
    const fixture = createComponent();
    askQuestion(fixture, 'phòng dưới 2 triệu');

    const amenities = Array.from(
      fixture.nativeElement.querySelectorAll('.ai-amenity') as NodeListOf<HTMLElement>
    ).map((item) => item.textContent ?? '');

    expect(amenities).toContain('Máy lạnh');
    expect(amenities).toContain('Chỗ để xe');
  });

  it('does not send when the question is empty', () => {
    const fixture = createComponent();
    askQuestion(fixture, '   ');
    expect(aiRoomSearch).not.toHaveBeenCalled();
  });

  it('shows extracted criteria as chips', () => {
    const fixture = createComponent();
    askQuestion(fixture, 'phòng dưới 2 triệu có máy lạnh');

    const chips = Array.from(
      fixture.nativeElement.querySelectorAll('.ai-chip') as NodeListOf<HTMLElement>
    ).map((chip) => chip.textContent ?? '');

    expect(chips.some((chip) => chip.includes('Giá tối đa: 2.000.000đ'))).toBe(true);
  });

  it('appends new messages to the visible thread instead of replacing them', () => {
    const fixture = createComponent();
    askQuestion(fixture, 'câu hỏi 1');
    askQuestion(fixture, 'câu hỏi 2');

    expect(aiRoomSearch).toHaveBeenLastCalledWith(
      expect.objectContaining({ conversationId: 7, page: 0 })
    );
    expect(fixture.nativeElement.querySelectorAll('.ai-row.is-user').length).toBe(2);
  });

  it('shows a loading state while the search is pending', () => {
    const pending = new Subject<ApiSuccess<AiRoomSearchResponse>>();
    aiRoomSearch.mockReturnValue(pending.asObservable());

    const fixture = createComponent();
    askQuestion(fixture, 'phòng dưới 2 triệu');

    expect(fixture.nativeElement.textContent).toContain('Đang tìm phòng phù hợp');

    pending.next(ok(response()));
    pending.complete();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelectorAll('.ai-card').length).toBe(1);
  });

  it('shows an error state and retries the same question', () => {
    aiRoomSearch
      .mockReturnValueOnce(
        throwError(
          () => new HttpErrorResponse({ status: 500, error: { message: 'Máy chủ gặp sự cố.' } })
        )
      )
      .mockReturnValueOnce(of(ok(response())));

    const fixture = createComponent();
    askQuestion(fixture, 'phòng dưới 2 triệu');

    expect(fixture.nativeElement.textContent).toContain('Máy chủ gặp sự cố.');

    const retry = fixture.nativeElement.querySelector('.ai-retry') as HTMLButtonElement;
    retry.click();
    fixture.detectChanges();

    expect(aiRoomSearch).toHaveBeenCalledTimes(2);
    expect(fixture.nativeElement.querySelectorAll('.ai-card').length).toBe(1);
  });

  it('renders the empty state when nothing matches', () => {
    aiRoomSearch.mockReturnValue(
      of(ok(response({ results: [], totalElements: 0, totalPages: 0, hasMore: false })))
    );

    const fixture = createComponent();
    askQuestion(fixture, 'phòng giá 100k');

    expect(fixture.nativeElement.querySelector('.ai-no-result')).toBeTruthy();
    expect(fixture.nativeElement.textContent).toContain('Chưa có phòng nào khớp');
  });

  it('announces near-match and relaxed criteria honestly', () => {
    aiRoomSearch.mockReturnValue(
      of(
        ok(
          response({
            nearMatch: true,
            unmetCriteria: ['tiện ích (AIR_CONDITIONER)'],
            locationRequested: true,
            locationResolved: true
          })
        )
      )
    );

    const fixture = createComponent();
    askQuestion(fixture, 'phòng có máy lạnh');

    expect(fixture.nativeElement.textContent).toContain('Đã nới bớt tiêu chí');
    expect(fixture.nativeElement.textContent).toContain('tiện ích (AIR_CONDITIONER)');
  });

  it('does not render technical location or pipeline notes', () => {
    aiRoomSearch.mockReturnValue(
      of(
        ok(
          response({
            locationRequested: true,
            locationResolved: false
          })
        )
      )
    );

    const fixture = createComponent();
    askQuestion(fixture, 'phòng ở vũng tàu');

    const text = fixture.nativeElement.textContent as string;
    expect(text).not.toContain('Chưa xác định được toạ độ');
    expect(text).not.toContain('khoảng cách chưa xác minh');
    expect(text).not.toContain('Cách mình tìm và xếp hạng');
  });

  it('adds a room to favorites from a result card', () => {
    const fixture = createComponent();
    askQuestion(fixture, 'phòng dưới 2 triệu');

    const button = fixture.nativeElement.querySelector('.favorite-btn') as HTMLButtonElement;
    expect(button.classList.contains('is-favorite')).toBe(false);

    button.click();
    fixture.detectChanges();

    expect(addFavoriteRoom).toHaveBeenCalledWith(20);
    expect(button.classList.contains('is-favorite')).toBe(true);
    expect(button.getAttribute('aria-pressed')).toBe('true');
    expect(toastShow).toHaveBeenCalledWith('Đã thêm phòng vào danh sách yêu thích.');
  });

  it('removes a favorited room and updates the heart state', () => {
    favoriteRoomIds.mockReturnValue(of(ok([20])));

    const fixture = createComponent();
    askQuestion(fixture, 'phòng dưới 2 triệu');

    const button = fixture.nativeElement.querySelector('.favorite-btn') as HTMLButtonElement;
    expect(button.classList.contains('is-favorite')).toBe(true);

    button.click();
    fixture.detectChanges();

    expect(removeFavoriteRoom).toHaveBeenCalledWith(20);
    expect(button.classList.contains('is-favorite')).toBe(false);
    expect(toastShow).toHaveBeenCalledWith('Đã bỏ phòng khỏi danh sách yêu thích.');
  });

  it('loads the next page and appends results', () => {
    const second = result({ postId: 11, roomId: 21, roomName: 'Phòng 202', title: 'Cho thuê phòng 202' });
    aiRoomSearch
      .mockReturnValueOnce(
        of(ok(response({ results: [result()], totalElements: 2, totalPages: 2, hasMore: true })))
      )
      .mockReturnValueOnce(
        of(
          ok(
            response({
              results: [second],
              page: 1,
              totalElements: 2,
              totalPages: 2,
              hasMore: false
            })
          )
        )
      );

    const fixture = createComponent();
    askQuestion(fixture, 'phòng dưới 2 triệu');

    const more = fixture.nativeElement.querySelector('.ai-load-more') as HTMLButtonElement;
    expect(more).toBeTruthy();
    more.click();
    fixture.detectChanges();

    expect(aiRoomSearch).toHaveBeenLastCalledWith(
      expect.objectContaining({ page: 1, conversationId: 7 })
    );
    expect(fixture.nativeElement.querySelectorAll('.ai-card').length).toBe(2);
    expect(fixture.nativeElement.textContent).toContain('Cho thuê phòng 202');
    expect(fixture.nativeElement.querySelector('.ai-load-more')).toBeNull();
  });

  it('retries a failed next page without requesting page zero again', () => {
    const second = result({ postId: 11, roomId: 21, roomName: 'Phòng 202', title: 'Cho thuê phòng 202' });
    aiRoomSearch
      .mockReturnValueOnce(of(ok(response({ totalElements: 2, totalPages: 2, hasMore: true }))))
      .mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 503 })))
      .mockReturnValueOnce(of(ok(response({ results: [second], page: 1, totalElements: 2, totalPages: 2 }))));

    const fixture = createComponent();
    askQuestion(fixture, 'phòng dưới 2 triệu');
    (fixture.nativeElement.querySelector('.ai-load-more') as HTMLButtonElement).click();
    fixture.detectChanges();
    (fixture.nativeElement.querySelector('.ai-retry') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(aiRoomSearch).toHaveBeenLastCalledWith(
      expect.objectContaining({ conversationId: 7, page: 1 })
    );
    expect(fixture.nativeElement.querySelectorAll('.ai-card').length).toBe(2);
  });

  it('fills the composer from an example query without sending', () => {
    const fixture = createComponent();
    const example = fixture.nativeElement.querySelector('.ai-example') as HTMLButtonElement;

    example.click();
    fixture.detectChanges();

    expect(fixture.componentInstance.question()).toBe(
      'Phòng gần Đại học Quy Nhơn dưới 2 triệu'
    );
    expect(aiRoomSearch).not.toHaveBeenCalled();
  });

  it('continues the latest conversation for follow-up questions', () => {
    const summary: AiSearchConversationSummary = {
      id: 7,
      title: 'Saved chat',
      preview: 'Last answer',
      updatedAt: '2026-11-09T08:00:00',
      messageCount: 2
    };
    aiSearchHistory.mockReturnValue(of(ok({ content: [summary], page: 0, size: 1, totalElements: 1, totalPages: 1 })));
    aiSearchConversationHistory.mockReturnValue(of(ok({ id: 7, messages: [] })));

    const fixture = createComponent();
    expect(fixture.componentInstance.selectedConversationId()).toBe(7);
    askQuestion(fixture, 'follow-up search');

    expect(aiRoomSearch).toHaveBeenLastCalledWith(
      expect.objectContaining({ conversationId: 7 })
    );
    expect(fixture.nativeElement.querySelector('.ai-history-item')).toBeNull();
  });

  it('falls back to a placeholder when the cover image fails', () => {
    const fixture = createComponent();
    askQuestion(fixture, 'phòng dưới 2 triệu');

    const image = fixture.nativeElement.querySelector('.ai-card-cover img') as HTMLImageElement;
    expect(image).toBeTruthy();

    image.dispatchEvent(new Event('error'));
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.ai-cover-fallback')).toBeTruthy();
  });
});
