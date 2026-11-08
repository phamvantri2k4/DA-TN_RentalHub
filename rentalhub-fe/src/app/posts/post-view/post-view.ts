import { ChangeDetectionStrategy, Component, OnInit, inject } from '@angular/core';
import { Location } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';

import { ApiSuccess } from '../../models/auth.model';
import { PostFeedItem } from '../../models/listing.model';
import { AuthService } from '../../services/auth.service';
import { HttpService } from '../../services/http-service';
import { formatDateText } from '../../utils/display/date-format';
import { formatRoomArea, formatRoomPrice, roomStatusLabel } from '../../utils/display/room-display';
import { describeLoadError } from '../../utils/http/api-error';

/** Trang bài đăng riêng — đích khi bấm tin đăng trong khung chat. */
@Component({
  selector: 'app-post-view',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink],
  templateUrl: './post-view.html',
  styleUrl: './post-view.css'
})
export class PostViewComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly location = inject(Location);
  private readonly http = inject(HttpService);
  private readonly auth = inject(AuthService);

  post: PostFeedItem | null = null;
  loading = true;
  errorMessage = '';
  imageFailed = false;

  readonly formatPrice = formatRoomPrice;
  readonly formatArea = formatRoomArea;

  ngOnInit(): void {
    const postId = Number(this.route.snapshot.paramMap.get('postId'));
    if (!Number.isInteger(postId) || postId <= 0) {
      this.loading = false;
      this.errorMessage = 'Bài đăng không tồn tại.';
      return;
    }

    this.http.postView(postId).subscribe({
      next: (res: ApiSuccess<PostFeedItem>) => {
        this.post = res.data ?? null;
        this.loading = false;
      },
      error: (err: HttpErrorResponse) => {
        this.loading = false;
        this.errorMessage = describeLoadError(err, 'Không thể tải bài đăng.');
      }
    });
  }

  get isRenter(): boolean {
    return this.auth.getSession()?.user?.role === 'RENTER';
  }

  statusLabel(status: string): string {
    return roomStatusLabel(status);
  }

  goBack(): void {
    this.location.back();
  }

  openChat(): void {
    if (!this.post || !this.isRenter) return;
    this.router.navigate(['/chat'], { queryParams: { postId: this.post.id } });
  }

  postedDate(iso: string | null): string {
    return formatDateText(iso, '');
  }
}
