import { ChangeDetectionStrategy, Component, HostListener, OnInit, inject, isDevMode, signal } from '@angular/core';
import { Location } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';

import { ApiSuccess } from '../../models/auth.model';
import { PostFeedItem } from '../../models/listing.model';
import { RoomReviewSummary } from '../../models/review.model';
import { RentalRequestType } from '../../models/rental-request.model';
import { AuthService } from '../../services/auth.service';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { HostelMiniMapComponent } from '../../components/hostel-minimap/hostel-minimap';
import { formatDateText } from '../../utils/display/date-format';
import { formatRoomArea, formatRoomPrice, roomStatusLabel } from '../../utils/display/room-display';
import { describeLoadError } from '../../utils/http/api-error';
import { ROOM_REVIEW_DEMO } from './room-review-demo';

/** Trang bài đăng riêng — đích khi bấm tin đăng trong khung chat. */
@Component({
  selector: 'app-post-view',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CommonModule, FormsModule, RouterLink, HostelMiniMapComponent],
  templateUrl: './post-view.html',
  styleUrl: './post-view.css'
})
export class PostViewComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly location = inject(Location);
  private readonly http = inject(HttpService);
  private readonly auth = inject(AuthService);
  private readonly toast = inject(ToastService);

  post = signal<PostFeedItem | null>(null);
  loading = signal(true);
  errorMessage = signal('');
  /** Ảnh phòng theo thứ tự hiển thị; rỗng nghĩa là tin đăng chưa có ảnh. */
  images = signal<string[]>([]);
  imageIndex = signal(0);
  roomReviewSummary = signal<RoomReviewSummary | null>(null);
  reviewSummaryLoading = signal(false);
  reviewSummaryError = signal('');
  reviewSummaryRefreshing = signal(false);
  reviewSummaryDemo = signal(false);
  requestOpen = signal(false);
  requestType = signal<RentalRequestType>('RENT');
  requestNote = '';
  requestSubmitting = signal(false);
  requestError = signal('');

  readonly formatPrice = formatRoomPrice;
  readonly formatArea = formatRoomArea;

  ngOnInit(): void {
    const postId = Number(this.route.snapshot.paramMap.get('postId'));
    if (!Number.isInteger(postId) || postId <= 0) {
      this.loading.set(false);
      this.errorMessage.set('Bài đăng không tồn tại.');
      return;
    }

    this.http.postView(postId).subscribe({
      next: (res: ApiSuccess<PostFeedItem>) => {
        this.post.set(res.data ?? null);
        const urls = (res.data?.images ?? [])
          .map((image) => image.imageUrl?.trim())
          .filter((url): url is string => !!url);
        const cover = res.data?.coverImageUrl?.trim() ?? '';
        this.images.set(urls.length ? urls : (cover ? [cover] : []));
        this.imageIndex.set(0);
        this.loading.set(false);
        if (res.data?.roomId) {
          const demoRequested = isDevMode()
            && this.route.snapshot.queryParamMap.get('demo-reviews') === '1';
          if (demoRequested) {
            this.showDemoReviewSummary(res.data.roomId);
          } else {
            this.loadRoomReviewSummary(res.data.roomId);
          }
        }
      },
      error: (err: HttpErrorResponse) => {
        this.loading.set(false);
        this.errorMessage.set(describeLoadError(err, 'Không thể tải bài đăng.'));
      }
    });
  }

  private loadRoomReviewSummary(roomId: number): void {
    this.reviewSummaryLoading.set(true);
    this.http.roomReviewSummary(roomId).subscribe({
      next: (res) => {
        // The seeded data has no reviews yet. In development, fall back to clearly-labelled UI-only
        // demo data so the AI summarization layout can be verified without writing to the database.
        if (isDevMode() && (res.data?.totalReviews ?? 0) === 0) {
          this.showDemoReviewSummary(roomId);
          return;
        }
        this.roomReviewSummary.set(res.data ?? null);
        this.reviewSummaryLoading.set(false);
      },
      error: () => {
        this.reviewSummaryError.set('Chưa thể tải tổng quan đánh giá. Các đánh giá gốc vẫn được giữ nguyên.');
        this.reviewSummaryLoading.set(false);
      }
    });
  }

  /** Dữ liệu demo chỉ dựng trên giao diện (development); không gửi hay lưu vào database. */
  private showDemoReviewSummary(roomId: number): void {
    this.reviewSummaryDemo.set(true);
    this.roomReviewSummary.set({ ...ROOM_REVIEW_DEMO, roomId });
    this.reviewSummaryLoading.set(false);
  }

  refreshRoomReviewSummary(): void {
    const roomId = this.post()?.roomId;
    if (!roomId || this.reviewSummaryRefreshing() || this.reviewSummaryDemo()) return;
    this.reviewSummaryRefreshing.set(true);
    this.reviewSummaryError.set('');
    this.http.refreshRoomReviewSummary(roomId).subscribe({
      next: (res) => {
        this.roomReviewSummary.set(res.data ?? null);
        this.reviewSummaryRefreshing.set(false);
        this.toast.show('Đã cập nhật tổng hợp đánh giá.');
      },
      error: (err: HttpErrorResponse) => {
        this.reviewSummaryRefreshing.set(false);
        this.reviewSummaryError.set(describeLoadError(err, 'Không thể cập nhật tổng hợp đánh giá.'));
      }
    });
  }

  starCounts(summary: RoomReviewSummary): number[] {
    return [summary.ratingDistribution.fiveStars, summary.ratingDistribution.fourStars,
      summary.ratingDistribution.threeStars, summary.ratingDistribution.twoStars,
      summary.ratingDistribution.oneStar];
  }

  starLabel(index: number): string {
    return `${5 - index} sao`;
  }

  aspectLabel(aspect: string): string {
    const labels: Record<string, string> = {
      Location: 'Vị trí', Cleanliness: 'Vệ sinh', 'Room Quality': 'Chất lượng phòng',
      Space: 'Không gian', Amenities: 'Tiện ích', Price: 'Giá thuê', Landlord: 'Chủ trọ',
      Security: 'An ninh', Noise: 'Tiếng ồn', Utilities: 'Điện nước'
    };
    return labels[aspect] ?? aspect;
  }

  get isRenter(): boolean {
    return this.auth.getSession()?.user?.role === 'RENTER';
  }

  statusLabel(status: string): string {
    return roomStatusLabel(status);
  }

  addressOf(post: PostFeedItem): string {
    return [post.hostelAddress, post.hostelWard, post.hostelProvince].filter(Boolean).join(', ');
  }

  hasMapLocation(post: PostFeedItem): boolean {
    const latitude = post.hostelLatitude;
    const longitude = post.hostelLongitude;
    if (
      typeof latitude === 'number' &&
      typeof longitude === 'number' &&
      Number.isFinite(latitude) &&
      Number.isFinite(longitude) &&
      latitude >= -90 &&
      latitude <= 90 &&
      longitude >= -180 &&
      longitude <= 180
    ) {
      return true;
    }

    // Chưa có toạ độ vẫn hiện khu vực bằng cách tra từ địa chỉ.
    return this.addressOf(post).trim().length > 0;
  }

  goBack(): void {
    this.location.back();
  }

  /** Ảnh đang hiển thị trong thư viện ảnh phòng. */
  activeImage(): string {
    return this.images()[this.imageIndex()] ?? '';
  }

  selectImage(index: number): void {
    if (index < 0 || index >= this.images().length) return;
    this.imageIndex.set(index);
  }

  nextImage(): void {
    const total = this.images().length;
    if (total === 0) return;
    this.imageIndex.set((this.imageIndex() + 1) % total);
  }

  prevImage(): void {
    const total = this.images().length;
    if (total === 0) return;
    this.imageIndex.set((this.imageIndex() - 1 + total) % total);
  }

  onImageError(): void {
    const broken = this.activeImage();
    this.images.update((list) => list.filter((url) => url !== broken));
    if (this.imageIndex() >= this.images().length) {
      this.imageIndex.set(Math.max(0, this.images().length - 1));
    }
  }

  openChat(): void {
    const post = this.post();
    if (!post || !this.isRenter) return;
    this.router.navigate(['/chat'], { queryParams: { postId: post.id } });
  }

  openRentalRequest(): void {
    if (!this.post() || !this.isRenter) return;
    this.requestType.set('RENT');
    this.requestNote = '';
    this.requestError.set('');
    this.requestOpen.set(true);
  }

  closeRentalRequest(): void {
    if (this.requestSubmitting()) return;
    this.requestOpen.set(false);
    this.requestError.set('');
  }

  @HostListener('document:keydown.escape')
  onEscape(): void {
    if (this.requestOpen()) this.closeRentalRequest();
  }

  submitRentalRequest(): void {
    const post = this.post();
    if (!post || !this.isRenter || this.requestSubmitting()) return;

    this.requestSubmitting.set(true);
    this.requestError.set('');

    this.http.createRentalRequest({
      roomId: post.roomId,
      requestType: this.requestType(),
      note: this.requestNote.trim() || null
    }).subscribe({
      next: () => {
        this.requestSubmitting.set(false);
        this.requestOpen.set(false);
        this.requestNote = '';
        this.toast.show('Đã gửi yêu cầu thuê phòng.');
      },
      error: (err: HttpErrorResponse) => {
        this.requestSubmitting.set(false);
        this.requestError.set(describeLoadError(err, 'Không thể gửi yêu cầu. Vui lòng thử lại.'));
      }
    });
  }

  postedDate(iso: string | null): string {
    return formatDateText(iso, '');
  }
}
