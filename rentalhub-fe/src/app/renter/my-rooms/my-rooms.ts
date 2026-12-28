import {
  ChangeDetectorRef,
  Component,
  ElementRef,
  HostListener,
  OnInit,
  ViewChild
} from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { UserProfile } from '../../models/auth.model';
import { CaptureOriginDirective } from '../../utils/navigation/capture-origin.directive';
import {
  ContractReviewEligibility,
  Review
} from '../../models/review.model';
import { RentalContract } from '../../models/rental-contract.model';
import { RentalRequest } from '../../models/rental-request.model';
import { AuthService } from '../../services/auth.service';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { formatDateText } from '../../utils/display/date-format';
import { formatRoomPrice } from '../../utils/display/room-display';
import { describeLoadError } from '../../utils/http/api-error';

const REVIEW_MIN_MONTHS = 3;

/** Trạng thái form đánh giá của một kỳ thuê. */
interface ReviewDraft {
  rating: number;
  comment: string;
  editingId: number | null;
  saving: boolean;
  error: string;
}

/** Tab danh sách phòng thuê. */
type RoomTab = 'active' | 'ended';

/**
 * Trang "Phòng thuê" của người thuê:
 * - Quản lý các phòng đang thuê và gửi yêu cầu trả trọ.
 * - Sau khi chủ trọ duyệt, nhập đánh giá (số sao + bình luận) ngay tại thẻ phòng.
 * - Mỗi kỳ thuê có một đánh giá và có thể sửa lại.
 */
@Component({
  selector: 'app-my-rooms',
  imports: [RouterLink, FormsModule, CaptureOriginDirective],
  templateUrl: './my-rooms.html',
  styleUrl: './my-rooms.css'
})
export class MyRoomsComponent implements OnInit {
  role: UserProfile['role'] = 'RENTER';

  contracts: RentalContract[] = [];
  loading = true;
  loadError = '';
  /** Tab đang mở: phòng đang thuê hoặc phòng đã thuê. */
  activeTab: RoomTab = 'active';

  /** Yêu cầu trả trọ đang chờ duyệt, gắn theo roomId. */
  pendingMoveOutByRoom = new Map<number, RentalRequest>();
  pendingMoveOutLoading = false;

  /** Hợp đồng đủ điều kiện đánh giá (backend đã kiểm tra). */
  reviewableByContract = new Map<number, ContractReviewEligibility>();
  /** Đánh giá đã gửi của người thuê, gắn theo contractId. */
  reviewsByContract = new Map<number, Review>();
  /** Đang tải dữ liệu đánh giá — tránh hiện nhầm trạng thái "chưa đủ điều kiện". */
  reviewDataLoading = true;

  /* ---------- Hộp thoại gửi yêu cầu trả trọ ---------- */
  moveOutTarget: RentalContract | null = null;
  moveOutNote = '';
  moveOutSubmitting = false;
  moveOutError = '';

  /* ---------- Đánh giá ngay trong thẻ phòng ---------- */
  /** Bản nháp đánh giá theo contractId — mỗi kỳ thuê một đánh giá. */
  reviewDrafts = new Map<number, ReviewDraft>();
  /** Các kỳ thuê đang mở form sửa đánh giá. */
  editingReviewIds = new Set<number>();

  readonly formatPrice = formatRoomPrice;
  readonly formatDate = formatDateText;

  private contractsRequestSeq = 0;
  private moveOutTrigger: HTMLElement | null = null;

  @ViewChild('moveOutDialog') private moveOutDialog?: ElementRef<HTMLElement>;
  @ViewChild('pageContent') private pageContent?: ElementRef<HTMLElement>;

  constructor(
    private http: HttpService,
    private auth: AuthService,
    private toast: ToastService,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    this.role = this.auth.getSession()?.user.role ?? 'RENTER';
    this.loadContracts();
    this.loadPendingMoveOutRequests();
    this.loadReviewData();
  }

  /* ---------- Dữ liệu ---------- */

  get activeContracts(): RentalContract[] {
    return this.contracts
      .filter((contract) => contract.status === 'ACTIVE')
      .sort(
        (a, b) =>
          this.timeOf(b.createdAt) - this.timeOf(a.createdAt) || b.id - a.id
      );
  }

  get historyContracts(): RentalContract[] {
    return this.contracts
      .filter(
        (contract) => contract.status === 'TERMINATED' || contract.status === 'COMPLETED'
      )
      .sort(
        (a, b) =>
          this.timeOf(b.endedAt ?? b.endDate) - this.timeOf(a.endedAt ?? a.endDate) ||
          this.timeOf(b.createdAt) - this.timeOf(a.createdAt) ||
          b.id - a.id
      );
  }

  /** Danh sách đang hiển thị theo tab: đang thuê hoặc đã thuê. */
  get visibleContracts(): RentalContract[] {
    return this.activeTab === 'active' ? this.activeContracts : this.historyContracts;
  }

  private timeOf(value: string | null | undefined): number {
    if (!value) return 0;
    const time = new Date(value).getTime();
    return Number.isNaN(time) ? 0 : time;
  }

  selectTab(tab: RoomTab): void {
    if (this.activeTab === tab) return;
    this.activeTab = tab;
    this.cdr.markForCheck();
  }

  get pendingMoveOutCount(): number {
    return this.pendingMoveOutByRoom.size;
  }

  get reviewWaitingCount(): number {
    return this.historyContracts.filter((contract) =>
      this.reviewableByContract.has(contract.id)
    ).length;
  }

  get hasAnyRental(): boolean {
    return this.activeContracts.length > 0 || this.historyContracts.length > 0;
  }

  loadContracts(): void {
    const requestSeq = ++this.contractsRequestSeq;
    this.loading = true;
    this.loadError = '';
    this.cdr.markForCheck();

    this.http.myContracts().subscribe({
      next: (res) => {
        if (requestSeq !== this.contractsRequestSeq) return;
        this.contracts = res.data ?? [];
        // Trả trọ xong (không còn phòng đang thuê) thì mở sẵn tab "Đã thuê".
        if (this.activeTab === 'active'
            && this.activeContracts.length === 0
            && this.historyContracts.length > 0) {
          this.activeTab = 'ended';
        }
        this.loading = false;
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        if (requestSeq !== this.contractsRequestSeq) return;
        this.contracts = [];
        this.loading = false;
        this.loadError = describeLoadError(
          err,
          'Không thể tải danh sách phòng đang thuê. Vui lòng thử lại.'
        );
        this.cdr.markForCheck();
      }
    });
  }

  refresh(): void {
    this.loadContracts();
    this.loadPendingMoveOutRequests();
    this.loadReviewData();
  }

  private loadPendingMoveOutRequests(): void {
    this.pendingMoveOutLoading = true;
    this.http.rentalRequests(0, 50, 'PENDING', null).subscribe({
      next: (res) => {
        const pending = new Map<number, RentalRequest>();
        for (const request of res.data?.content ?? []) {
          if (
            request.requestType === 'MOVE_OUT' &&
            request.status === 'PENDING' &&
            !pending.has(request.roomId)
          ) {
            pending.set(request.roomId, request);
          }
        }
        this.pendingMoveOutByRoom = pending;
        this.pendingMoveOutLoading = false;
        this.cdr.markForCheck();
      },
      error: () => {
        // Trạng thái trả trọ là thông tin phụ; không chặn trang chính.
        this.pendingMoveOutLoading = false;
        this.cdr.markForCheck();
      }
    });
  }

  private loadReviewData(): void {
    this.reviewDataLoading = true;
    let pending = 2;
    const settle = (): void => {
      pending -= 1;
      if (pending <= 0) {
        this.reviewDataLoading = false;
      }
      this.cdr.markForCheck();
    };

    this.http.reviewableContracts().subscribe({
      next: (res) => {
        this.reviewableByContract = new Map(
          (res.data ?? []).map((item) => [item.contractId, item])
        );
        settle();
      },
      error: () => {
        // Không có dữ liệu đánh giá vẫn xem được phòng và gửi yêu cầu trả trọ.
        settle();
      }
    });

    this.http.myReviews(0, 50).subscribe({
      next: (res) => {
        this.reviewsByContract = new Map(
          (res.data?.content ?? []).map((review) => [review.rentalContractId, review])
        );
        settle();
      },
      error: () => {
        // Bỏ qua: phần đánh giá sẽ hiện sau khi tải lại.
        settle();
      }
    });
  }

  /* ---------- Hiển thị ---------- */

  pendingMoveOutOf(contract: RentalContract): RentalRequest | null {
    return this.pendingMoveOutByRoom.get(contract.roomId) ?? null;
  }

  reviewOf(contract: RentalContract): Review | null {
    return this.reviewsByContract.get(contract.id) ?? null;
  }

  canReview(contract: RentalContract): boolean {
    return this.reviewableByContract.has(contract.id);
  }

  monthsRented(contract: RentalContract): number {
    const start = new Date(contract.startDate);
    const end = contract.endedAt
      ? new Date(contract.endedAt)
      : contract.endDate
        ? new Date(contract.endDate)
        : new Date();
    if (Number.isNaN(start.getTime()) || Number.isNaN(end.getTime())) return 0;

    let months =
      (end.getFullYear() - start.getFullYear()) * 12 + (end.getMonth() - start.getMonth());
    if (end.getDate() < start.getDate()) months -= 1;
    return Math.max(0, months);
  }

  reviewHint(contract: RentalContract): string {
    const months = this.monthsRented(contract);
    if (months < REVIEW_MIN_MONTHS) {
      return `Cần thuê thực tế tối thiểu ${REVIEW_MIN_MONTHS} tháng (bạn đã thuê ${months} tháng).`;
    }
    return 'Chưa đủ điều kiện đánh giá.';
  }

  historyEndText(contract: RentalContract): string {
    return this.formatDate(contract.endedAt ?? contract.endDate, 'Chưa xác định');
  }

  starsText(rating: number): string {
    return '★'.repeat(rating) + '☆'.repeat(5 - rating);
  }

  /* ---------- Gửi yêu cầu trả trọ ---------- */

  openMoveOutDialog(contract: RentalContract): void {
    if (this.pendingMoveOutOf(contract) || this.moveOutSubmitting) return;
    this.moveOutTrigger = document.activeElement instanceof HTMLElement
      ? document.activeElement
      : null;
    this.moveOutTarget = contract;
    this.moveOutNote = '';
    this.moveOutError = '';
    this.cdr.detectChanges();
    this.pageContent?.nativeElement.setAttribute('inert', '');
    this.moveOutDialog?.nativeElement.querySelector<HTMLElement>('textarea')?.focus();
  }

  closeMoveOutDialog(restoreFocus = true): void {
    if (this.moveOutSubmitting) return;
    this.moveOutTarget = null;
    this.moveOutError = '';
    this.pageContent?.nativeElement.removeAttribute('inert');
    this.cdr.markForCheck();
    if (restoreFocus) this.moveOutTrigger?.focus();
    this.moveOutTrigger = null;
  }

  submitMoveOut(): void {
    const contract = this.moveOutTarget;
    if (!contract || this.moveOutSubmitting) return;

    this.moveOutSubmitting = true;
    this.moveOutError = '';
    this.cdr.markForCheck();

    this.http
      .createRentalRequest({
        roomId: contract.roomId,
        requestType: 'MOVE_OUT',
        note: this.moveOutNote.trim() || null
      })
      .subscribe({
        next: () => {
          this.moveOutSubmitting = false;
          this.closeMoveOutDialog(false);
          this.moveOutNote = '';
          this.toast.show(
            'Đã gửi yêu cầu trả trọ. Chủ trọ sẽ xem xét và xác nhận cho bạn.'
          );
          this.loadPendingMoveOutRequests();
        },
        error: (err: HttpErrorResponse) => {
          this.moveOutSubmitting = false;
          this.moveOutError = describeLoadError(
            err,
            'Không thể gửi yêu cầu trả trọ. Vui lòng thử lại.'
          );
          this.cdr.markForCheck();
        }
      });
  }

  /* ---------- Đánh giá sau khi trả phòng ---------- */

  /**
   * Lấy bản nháp đánh giá của một kỳ thuê. Phòng chưa đánh giá sẽ có form
   * hiển thị sẵn ngay tại thẻ phòng; phòng đã đánh giá dùng lại nội dung cũ khi sửa.
   */
  reviewDraftOf(contract: RentalContract): ReviewDraft {
    let draft = this.reviewDrafts.get(contract.id);
    if (!draft) {
      const existing = this.reviewOf(contract);
      draft = {
        rating: existing?.rating ?? 5,
        comment: existing?.comment ?? '',
        editingId: existing?.id ?? null,
        saving: false,
        error: ''
      };
      this.reviewDrafts.set(contract.id, draft);
    }
    return draft;
  }

  startEditReview(contract: RentalContract): void {
    const existing = this.reviewOf(contract);
    this.reviewDrafts.set(contract.id, {
      rating: existing?.rating ?? 5,
      comment: existing?.comment ?? '',
      editingId: existing?.id ?? null,
      saving: false,
      error: ''
    });
    this.editingReviewIds.add(contract.id);
    this.cdr.markForCheck();
  }

  cancelEditReview(contract: RentalContract): void {
    const draft = this.reviewDrafts.get(contract.id);
    if (draft?.saving) return;
    this.editingReviewIds.delete(contract.id);
    this.reviewDrafts.delete(contract.id);
    this.cdr.markForCheck();
  }

  submitReview(contract: RentalContract): void {
    const draft = this.reviewDraftOf(contract);
    if (draft.saving) return;

    if (draft.rating < 1) {
      draft.error = 'Vui lòng chọn số sao đánh giá.';
      this.cdr.markForCheck();
      return;
    }
    if (!draft.comment.trim()) {
      draft.error = 'Vui lòng nhập nội dung đánh giá.';
      this.cdr.markForCheck();
      return;
    }

    draft.saving = true;
    draft.error = '';
    this.cdr.markForCheck();

    const editingId = draft.editingId;
    const request = editingId
      ? this.http.updateReview(editingId, {
          rating: draft.rating,
          comment: draft.comment.trim()
        })
      : this.http.createReview({
          rentalContractId: contract.id,
          rating: draft.rating,
          comment: draft.comment.trim()
        });

    request.subscribe({
      next: (res) => {
        if (res.data) {
          this.reviewsByContract.set(contract.id, res.data);
        }
        this.reviewDrafts.delete(contract.id);
        this.editingReviewIds.delete(contract.id);
        this.toast.show(
          editingId
            ? 'Đã cập nhật đánh giá của bạn.'
            : 'Cảm ơn bạn đã đánh giá trải nghiệm thuê trọ!'
        );
        this.loadReviewData();
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        draft.saving = false;
        draft.error = describeLoadError(
          err,
          'Không thể gửi đánh giá. Vui lòng thử lại.'
        );
        this.cdr.markForCheck();
      }
    });
  }

  @HostListener('document:keydown.escape')
  onEscape(): void {
    if (this.moveOutTarget) {
      this.closeMoveOutDialog();
    }
  }

  @HostListener('document:keydown.tab', ['$event'])
  onDialogTab(rawEvent: Event): void {
    const dialog = this.moveOutDialog?.nativeElement;
    if (!this.moveOutTarget || !dialog) return;
    const event = rawEvent as KeyboardEvent;

    const focusable = Array.from(
      dialog.querySelectorAll<HTMLElement>(
        'button:not(:disabled), textarea:not(:disabled), [href], [tabindex]:not([tabindex="-1"])'
      )
    );
    if (focusable.length === 0) return;

    const first = focusable[0];
    const last = focusable[focusable.length - 1];
    if (event.shiftKey && document.activeElement === first) {
      event.preventDefault();
      last.focus();
    } else if (!event.shiftKey && document.activeElement === last) {
      event.preventDefault();
      first.focus();
    } else if (!dialog.contains(document.activeElement)) {
      event.preventDefault();
      first.focus();
    }
  }
}
