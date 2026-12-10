import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  OnInit,
  computed,
  inject,
  signal,
  viewChild
} from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { ApiSuccess } from '../../models/auth.model';
import {
  AiSearchConversationHistory,
  AiSearchSavedMessage,
  AiRoomResult,
  AiRoomSearchResponse,
  AiSearchCriteria,
  AiSearchOptions
} from '../../models/ai-search.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { formatRoomArea, formatRoomPrice } from '../../utils/display/room-display';
import { describeLoadError } from '../../utils/http/api-error';
import { CaptureOriginDirective } from '../../utils/navigation/capture-origin.directive';

const PAGE_SIZE = 6;
const PRICE_CHIP_FORMATTER = new Intl.NumberFormat('vi-VN');

/** Một lượt trả lời của trợ lý AI trong khung hội thoại. */
interface AssistantTurn {
  kind: 'assistant';
  sourceMessage: string;
  answer: string;
  historyOnly: boolean;
  savedResultCount: number;
  response: AiRoomSearchResponse | null;
  results: AiRoomResult[];
  loading: boolean;
  loadingMore: boolean;
  retryPage: number;
  retryAppend: boolean;
  error: string;
}

/** Một câu hỏi của người dùng. */
interface UserTurn {
  kind: 'user';
  text: string;
}

type Turn = UserTurn | AssistantTurn;

/**
 * Chatbot AI tìm phòng bằng ngôn ngữ tự nhiên — RIÊNG BIỆT với chat chủ trọ–người thuê.
 * Chỉ hiển thị dữ liệu thật do backend trả về; không tự bịa phòng, giá hay địa chỉ.
 */
@Component({
  selector: 'app-ai-search',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, RouterLink, CaptureOriginDirective],
  templateUrl: './ai-search.html',
  styleUrl: './ai-search.css'
})
export class AiSearchComponent implements OnInit {
  private readonly http = inject(HttpService);
  private readonly toast = inject(ToastService);

  private readonly composer = viewChild<ElementRef<HTMLTextAreaElement>>('composer');
  private readonly history = viewChild<ElementRef<HTMLElement>>('history');

  readonly question = signal('');
  readonly turns = signal<Turn[]>([]);
  readonly options = signal<AiSearchOptions | null>(null);
  readonly historyLoading = signal(false);
  readonly historyError = signal('');
  readonly openingConversationId = signal<number | null>(null);
  readonly conversationError = signal('');
  readonly deletingHistory = signal(false);
  readonly selectedConversationId = signal<number | null>(null);
  readonly favoriteRoomIds = signal<ReadonlySet<number>>(new Set());
  readonly favoritePending = signal<ReadonlySet<number>>(new Set());
  readonly failedCoverPostIds = signal<ReadonlySet<number>>(new Set());

  readonly submitting = computed(() =>
    this.turns().some((turn) => turn.kind === 'assistant' && (turn.loading || turn.loadingMore))
  );

  readonly busy = computed(() =>
    this.historyLoading() || !!this.historyError() || this.submitting()
      || this.openingConversationId() !== null || !!this.conversationError()
  );

  readonly examples = computed(() => this.options()?.exampleQueries ?? []);

  private conversationId: number | null = null;
  private seq = 0;

  ngOnInit(): void {
    this.loadOptions();
    this.loadFavoriteRoomIds();
    // Single-session model like modern chatbots: resume the latest conversation
    // automatically so the user sees one continuous thread.
    this.resumeLatestConversation();
  }

  /** Mở lại hội thoại gần nhất (nếu có) để giữ một luồng chat duy nhất. */
  private resumeLatestConversation(): void {
    this.historyLoading.set(true);
    this.http.aiSearchHistory(0, 1).subscribe({
      next: (res) => {
        const latest = res.data?.content?.[0];
        this.historyLoading.set(false);
        if (latest) {
          this.openConversation(latest.id);
        } else {
          // Chưa có hội thoại nào: hiển thị màn chào với các câu mẫu.
          this.turns.set([]);
        }
      },
      error: () => {
        this.historyLoading.set(false);
        this.turns.set([]);
      }
    });
  }

  /** Gửi câu hỏi mới trong cùng hội thoại (giữ ngữ cảnh các lượt trước). */
  submit(): void {
    const message = this.question().trim();
    if (!message || this.busy()) return;

    const turn: AssistantTurn = {
      kind: 'assistant',
      sourceMessage: message,
      answer: '',
      historyOnly: false,
      savedResultCount: 0,
      response: null,
      results: [],
      loading: true,
      loadingMore: false,
      retryPage: 0,
      retryAppend: false,
      error: ''
    };

    // Append to the current thread so earlier messages stay visible; the backend keeps the
    // conversation context because the active conversationId is sent with every message.
    this.turns.update((turns) => [...turns, { kind: 'user', text: message }, turn]);
    this.question.set('');
    this.runSearch(message, 0, turn, false);
    this.scrollToEnd(true);
  }

  /** Tải thêm kết quả của lượt hiện tại (cùng tiêu chí, trang kế tiếp). */
  loadMore(turn: AssistantTurn): void {
    if (!turn.response?.hasMore || turn.loadingMore || turn.loading) return;

    const page = (turn.response?.page ?? 0) + 1;
    this.patchTurn(turn, { loadingMore: true, retryPage: page, retryAppend: true, error: '' });
    this.runSearch(turn.sourceMessage, page, turn, true);
  }

  /** Thử lại lượt bị lỗi với đúng câu hỏi đã gửi. */
  retry(turn: AssistantTurn): void {
    if (turn.loading || turn.loadingMore) return;

    const page = turn.retryPage;
    const append = turn.retryAppend;
    this.patchTurn(turn, {
      loading: !append,
      loadingMore: append,
      error: '',
      results: append ? turn.results : []
    });
    this.runSearch(turn.sourceMessage, page, turn, append);
  }

  retryHistory(): void {
    // History is not loaded automatically; opening a new chat starts with a clean thread.
  }

  retryOpenConversation(): void {
    const conversationId = this.selectedConversationId();
    if (conversationId !== null) this.openConversation(conversationId);
  }

  deleteHistory(): void {
    if (this.deletingHistory() || this.submitting()) return;
    if (!window.confirm('Xóa hết tin nhắn với trợ lý AI? Thao tác này không thể hoàn tác.')) return;
    this.deletingHistory.set(true);
    this.http.deleteAiSearchHistory().subscribe({
      next: () => {
        this.seq++;
        this.conversationId = null;
        this.selectedConversationId.set(null);
        this.turns.set([]);
        this.question.set('');
        this.deletingHistory.set(false);
        this.toast.show('Đã xóa hết tin nhắn với trợ lý AI.');
        this.scrollToEnd(true);
      },
      error: (err: HttpErrorResponse) => {
        this.deletingHistory.set(false);
        this.toast.show(describeLoadError(err, 'Không thể xóa tin nhắn. Vui lòng thử lại.'));
      }
    });
  }

  useExample(example: string): void {
    this.question.set(example);
    this.focusComposer();
  }

  /** Enter gửi câu hỏi; Shift+Enter xuống dòng. */
  onEnter(event: Event): void {
    if (event instanceof KeyboardEvent && event.shiftKey) return;
    event.preventDefault();
    this.submit();
  }

  /** Đưa người dùng về ô nhập để chỉnh câu hỏi (giữ nguyên kết quả đang xem). */
  adjust(turn?: AssistantTurn): void {
    if (turn) this.question.set(turn.sourceMessage);
    this.focusComposer();
  }

  /** Bắt đầu hội thoại hoàn toàn mới (quên ngữ cảnh cũ). */
  openConversation(conversationId: number): void {
    if (this.conversationId === conversationId && this.turns().length > 0) return;

    const seq = ++this.seq;
    this.selectedConversationId.set(conversationId);
    this.openingConversationId.set(conversationId);
    this.conversationError.set('');
    this.turns.set([]);

    this.http.aiSearchConversationHistory(conversationId).subscribe({
      next: (res: ApiSuccess<AiSearchConversationHistory>) => {
        if (seq !== this.seq) return;
        if (!res.data) {
          this.openingConversationId.set(null);
          this.conversationError.set('Không nhận được lịch sử hội thoại. Vui lòng thử lại.');
          return;
        }
        this.conversationId = conversationId;
        this.turns.set(this.restoreTurns(res.data));
        this.openingConversationId.set(null);
        this.scrollToEnd(true);
      },
      error: (err: HttpErrorResponse) => {
        if (seq !== this.seq) return;
        this.openingConversationId.set(null);
        this.conversationError.set(describeLoadError(err, 'Không thể tải lịch sử hội thoại.'));
      }
    });
  }

  isFavorite(roomId: number): boolean {
    return this.favoriteRoomIds().has(roomId);
  }

  isFavoritePending(roomId: number): boolean {
    return this.favoritePending().has(roomId);
  }

  toggleFavorite(result: AiRoomResult): void {
    const roomId = result.roomId;
    if (this.favoritePending().has(roomId)) return;

    const removing = this.favoriteRoomIds().has(roomId);
    this.favoritePending.update((ids) => new Set(ids).add(roomId));

    const request = removing
      ? this.http.removeFavoriteRoom(roomId)
      : this.http.addFavoriteRoom(roomId);

    request.subscribe({
      next: () => {
        this.favoritePending.update((ids) => {
          const next = new Set(ids);
          next.delete(roomId);
          return next;
        });
        this.favoriteRoomIds.update((ids) => {
          const next = new Set(ids);
          if (removing) {
            next.delete(roomId);
          } else {
            next.add(roomId);
          }
          return next;
        });
        this.toast.show(
          removing
            ? 'Đã bỏ phòng khỏi danh sách yêu thích.'
            : 'Đã thêm phòng vào danh sách yêu thích.'
        );
      },
      error: (err: HttpErrorResponse) => {
        this.favoritePending.update((ids) => {
          const next = new Set(ids);
          next.delete(roomId);
          return next;
        });
        this.toast.show(
          describeLoadError(err, 'Không thể cập nhật phòng yêu thích. Vui lòng thử lại.')
        );
      }
    });
  }

  onCoverError(postId: number): void {
    this.failedCoverPostIds.update((ids) => new Set(ids).add(postId));
    // Ảnh lỗi → thẻ chuyển sang placeholder, chiều cao đổi; giữ đúng vị trí tin nhắn mới nhất.
    this.scrollToEnd(false);
  }

  /** Ảnh tải xong làm chiều cao khung chat đổi — bám lại cuối nếu người dùng đang ở gần cuối. */
  onCoverLoad(): void {
    this.scrollToEnd(false);
  }

  hasCover(result: AiRoomResult): boolean {
    return !!result.coverImageUrl && !this.failedCoverPostIds().has(result.postId);
  }

  addressOf(result: AiRoomResult): string {
    return [result.hostelAddress, result.hostelWard, result.hostelProvince]
      .filter((part) => !!part && part.trim().length > 0)
      .join(', ');
  }

  distanceLabel(result: AiRoomResult): string | null {
    if (result.distanceKm === null || result.distanceKm === undefined) return null;
    return `${result.distanceKm} km`;
  }

  ownerRatingLabel(result: AiRoomResult): string | null {
    if (!result.ownerAverageRating || result.ownerAverageRating <= 0) return null;
    const total = result.ownerTotalReviews ?? 0;
    return `★ ${result.ownerAverageRating}${total > 0 ? ` (${total})` : ''}`;
  }

  amenityLabel(code: string): string {
    const option = this.options()?.amenities.find((item) => item.code === code);
    return option?.name ?? code;
  }

  /** Chip mô tả tiêu chí đã trích xuất — để người dùng thấy rõ AI hiểu gì. */
  criteriaChips(criteria: AiSearchCriteria | null): string[] {
    if (!criteria) return [];
    const chips: string[] = [];
    if (criteria.keyword) chips.push(`Từ khoá: ${criteria.keyword}`);
    chips.push(...this.priceChips(criteria));
    chips.push(...this.areaChips(criteria));
    if (criteria.amenities?.length) {
      chips.push(`Tiện ích: ${criteria.amenities.map((code) => this.amenityLabel(code)).join(', ')}`);
    }
    if (criteria.location) {
      chips.push(`Khu vực: ${criteria.location}`);
    }
    if (criteria.radiusKm) chips.push(`Bán kính: ${criteria.radiusKm} km`);
    return chips;
  }

  /** Giải thích ngắn gọn ý nghĩa điểm phù hợp, không phơi chi tiết kỹ thuật. */
  readonly matchScoreHint =
    'Điểm phù hợp dựa trên tiêu chí bạn đặt ra và dữ liệu thực tế của tin đăng.';

  trackTurn(index: number, turn: Turn): string {
    return turn.kind === 'user' ? `u-${index}` : `a-${index}-${turn.sourceMessage}`;
  }

  canLoadMore(turn: AssistantTurn): boolean {
    const latest = [...this.turns()].reverse().find((item) => item.kind === 'assistant');
    return latest === turn;
  }

  canRetry(turn: AssistantTurn): boolean {
    return this.canLoadMore(turn);
  }

  private priceChips(criteria: AiSearchCriteria): string[] {
    if (criteria.minPrice !== null && criteria.maxPrice !== null) {
      return [`Giá: ${this.money(criteria.minPrice)} – ${this.money(criteria.maxPrice)}`];
    }
    if (criteria.maxPrice !== null) return [`Giá tối đa: ${this.money(criteria.maxPrice)}`];
    if (criteria.minPrice !== null) return [`Giá tối thiểu: ${this.money(criteria.minPrice)}`];
    return [];
  }

  private areaChips(criteria: AiSearchCriteria): string[] {
    if (criteria.minArea !== null && criteria.maxArea !== null) {
      return [`Diện tích: ${criteria.minArea}–${criteria.maxArea} m²`];
    }
    if (criteria.maxArea !== null) return [`Diện tích tối đa: ${criteria.maxArea} m²`];
    if (criteria.minArea !== null) return [`Diện tích tối thiểu: ${criteria.minArea} m²`];
    return [];
  }

  private money(value: number): string {
    return `${PRICE_CHIP_FORMATTER.format(value)}đ`;
  }

  private runSearch(
    message: string,
    page: number,
    turn: AssistantTurn,
    append: boolean
  ): void {
    const seq = this.seq;

    this.http
      .aiRoomSearch({ message, conversationId: this.conversationId, page, size: PAGE_SIZE })
      .subscribe({
        next: (res: ApiSuccess<AiRoomSearchResponse>) => {
          if (seq !== this.seq) return;
          const data = res.data;
          if (!data) {
            this.patchTurn(turn, {
              loading: false,
              loadingMore: false,
              error: 'Không nhận được kết quả tìm kiếm. Vui lòng thử lại.'
            });
            return;
          }
          this.conversationId = data.conversationId;
          this.selectedConversationId.set(data.conversationId);
          const results = append ? [...turn.results, ...data.results] : data.results;
          this.patchTurn(turn, {
            response: data,
            answer: data.answer,
            results,
            loading: false,
            loadingMore: false,
            error: ''
          });
          this.scrollToEnd(!append);
        },
        error: (err: HttpErrorResponse) => {
          if (seq !== this.seq) return;
          this.patchTurn(turn, {
            loading: false,
            loadingMore: false,
            error: describeLoadError(
              err,
              'Không thể tìm phòng lúc này. Vui lòng thử lại.'
            )
          });
        }
      });
  }

  private patchTurn(turn: AssistantTurn, patch: Partial<AssistantTurn>): void {
    Object.assign(turn, patch);
    // Đổi tham chiếu mảng để signal OnPush phát hiện thay đổi.
    this.turns.set([...this.turns()]);
  }

  private loadOptions(): void {
    this.http.aiSearchOptions().subscribe({
      next: (res: ApiSuccess<AiSearchOptions>) => this.options.set(res.data ?? null),
      error: () => this.options.set(null)
    });
  }

  private restoreTurns(history: AiSearchConversationHistory): Turn[] {
    let sourceMessage = '';
    const turns: Turn[] = [];
    for (const message of history.messages) {
      if (message.role === 'USER') {
        sourceMessage = message.content;
        turns.push({ kind: 'user', text: message.content });
      } else {
        const response = message.response ?? this.historyResponse(history.id, message);
        turns.push({
          kind: 'assistant',
          sourceMessage,
          answer: message.content,
          historyOnly: true,
          savedResultCount: message.resultCount ?? 0,
          response: { ...response, answer: message.content },
          results: response.results ?? [],
          loading: false,
          loadingMore: false,
          retryPage: 0,
          retryAppend: false,
          error: ''
        });
        sourceMessage = '';
      }
    }
    return turns;
  }

  private historyResponse(conversationId: number, message: AiSearchSavedMessage): AiRoomSearchResponse {
    return {
      conversationId,
      answer: message.content,
      criteria: message.criteria ?? {
        keyword: null,
        minPrice: null,
        maxPrice: null,
        minArea: null,
        maxArea: null,
        amenities: [],
        location: null,
        radiusKm: null,
        sort: 'RELEVANCE',
        locationResolved: false
      },
      unmetCriteria: [],
      nearMatch: false,
      locationRequested: false,
      locationResolved: false,
      results: [],
      page: 0,
      size: PAGE_SIZE,
      totalElements: message.resultCount ?? 0,
      totalPages: 0,
      hasMore: false,
      engine: 'conversation-history',
      retrievedDocuments: 0
    };
  }

  private loadFavoriteRoomIds(): void {
    this.http.favoriteRoomIds().subscribe({
      next: (res: ApiSuccess<number[]>) => this.favoriteRoomIds.set(new Set(res.data ?? [])),
      error: () => this.favoriteRoomIds.set(new Set())
    });
  }

  private focusComposer(): void {
    queueMicrotask(() => this.composer()?.nativeElement.focus());
  }

  /**
   * Cuộn tới cuối khung chat bằng scrollTop trực tiếp (không smooth) để không phải "trượt"
   * qua toàn bộ lịch sử mỗi lần mở đoạn chat. Khi chỉ cập nhật thêm kết quả, chỉ tự cuộn
   * nếu người dùng đang ở gần cuối — tránh giật màn hình khi họ đang đọc phía trên.
   */
  private scrollToEnd(force: boolean): void {
    setTimeout(() => {
      const element = this.history()?.nativeElement;
      if (!element) return;
      if (!force && !this.isNearBottom(element)) return;
      element.scrollTop = element.scrollHeight;
    }, 0);
  }

  private isNearBottom(element: HTMLElement): boolean {
    return element.scrollHeight - element.scrollTop - element.clientHeight < 160;
  }

  /** Dùng trong template để hiển thị giá/diện tích phòng. */
  readonly formatPrice = formatRoomPrice;
  readonly formatArea = formatRoomArea;
}
