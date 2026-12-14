import { ChangeDetectorRef, Component, ElementRef, OnInit, ViewChild } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { Subject, debounceTime, distinctUntilChanged } from 'rxjs';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';

import { AdminPost, AdminPostHostelOption, AdminPostOwnerOption } from '../../models/admin-post.model';
import { DropdownComponent, DropdownOption } from '../../components/dropdown/dropdown';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { formatDate } from '../../utils/display/date-format';

const PAGE_SIZE = 15;

@Component({
  selector: 'app-admin-post-list',
  standalone: true,
  imports: [CommonModule, FormsModule, DropdownComponent],
  templateUrl: './post-list.html',
  styleUrl: './post-list.css'
})
export class AdminPostListComponent implements OnInit {
  keyword = '';
  selectedOwnerId: number | '' = '';
  selectedHostelId: number | '' = '';
  selectedStatus = '';
  page = 0;

  posts: AdminPost[] = [];
  totalElements = 0;
  totalPages = 0;

  loading = false;
  loadingMore = false;
  loadError = '';

  // Options
  owners: AdminPostOwnerOption[] = [];
  hostels: AdminPostHostelOption[] = [];

  ownerOptions: DropdownOption[] = [{ value: '', label: 'Tất cả chủ trọ' }];
  hostelOptions: DropdownOption[] = [{ value: '', label: 'Tất cả khu trọ' }];
  statusOptions: DropdownOption[] = [
    { value: '', label: 'Tất cả trạng thái' },
    { value: 'PENDING_REVIEW', label: 'Chờ duyệt' },
    { value: 'PUBLISHED', label: 'Đang hiển thị' },
    { value: 'HIDDEN', label: 'Đang bị ẩn' },
    { value: 'REJECTED', label: 'Bị từ chối' },
    { value: 'RENTED', label: 'Đã thuê' }
  ];

  // Stats
  publishedCount = 0;
  hiddenCount = 0;

  // Detail Modal
  selectedPost: AdminPost | null = null;
  activeImageIndex = 0;
  updatingPostId: number | null = null;

  @ViewChild('listScroll') listScroll?: ElementRef<HTMLElement>;

  private readonly keywordInput = new Subject<string>();
  private requestSeq = 0;
  private scrollRafPending = false;

  constructor(
    private http: HttpService,
    private toast: ToastService,
    private cdr: ChangeDetectorRef,
    private route: ActivatedRoute
  ) {
    this.keywordInput
      .pipe(debounceTime(300), distinctUntilChanged(), takeUntilDestroyed())
      .subscribe(() => this.applyFilters());
  }

  get hasFilters(): boolean {
    return (
      this.keyword.trim() !== '' ||
      this.selectedOwnerId !== '' ||
      this.selectedHostelId !== '' ||
      this.selectedStatus !== ''
    );
  }

  get ownerIdValue(): string {
    return this.selectedOwnerId !== '' ? String(this.selectedOwnerId) : '';
  }

  get hostelIdValue(): string {
    return this.selectedHostelId !== '' ? String(this.selectedHostelId) : '';
  }

  ngOnInit(): void {
    const qp = this.route.snapshot.queryParams;
    if (qp['status']) {
      this.selectedStatus = qp['status'];
    }
    if (qp['ownerId']) {
      this.selectedOwnerId = Number(qp['ownerId']);
    }
    if (qp['hostelId']) {
      this.selectedHostelId = Number(qp['hostelId']);
    }
    if (qp['keyword']) {
      this.keyword = qp['keyword'];
    }
    this.loadOwners();
    this.loadHostels();
    this.loadPosts();
  }

  loadOwners(): void {
    this.http.getAdminPostOwners().subscribe({
      next: (res) => {
        const list = res.data ?? [];
        this.owners = list;
        this.ownerOptions = [
          { value: '', label: 'Tất cả chủ trọ' },
          ...list.map((o) => ({
            value: String(o.id),
            label: `${o.fullName}${o.phone ? ' (' + o.phone + ')' : ''} — ${o.postCount} tin`
          }))
        ];
        this.cdr.markForCheck();
      },
      error: () => {
        // Fallback gracefully
      }
    });
  }

  loadHostels(): void {
    const ownerId = this.selectedOwnerId !== '' ? Number(this.selectedOwnerId) : undefined;
    this.http.getAdminPostHostels(ownerId).subscribe({
      next: (res) => {
        const list = res.data ?? [];
        this.hostels = list;
        this.hostelOptions = [
          { value: '', label: 'Tất cả khu trọ' },
          ...list.map((h) => ({
            value: String(h.id),
            label: `${h.name} (${h.province})`
          }))
        ];
        this.cdr.markForCheck();
      },
      error: () => {}
    });
  }

  applyFilters(): void {
    this.page = 0;
    this.loadPosts();

    if (this.listScroll) {
      this.listScroll.nativeElement.scrollTop = 0;
    }
  }

  onKeywordChange(value: string): void {
    this.keywordInput.next(value);
  }

  onOwnerChange(ownerId: string): void {
    this.selectedOwnerId = ownerId ? Number(ownerId) : '';
    this.selectedHostelId = '';
    this.loadHostels();
    this.applyFilters();
  }

  onHostelChange(hostelId: string): void {
    this.selectedHostelId = hostelId ? Number(hostelId) : '';
    this.applyFilters();
  }

  onStatusChange(status: string): void {
    this.selectedStatus = status;
    this.applyFilters();
  }

  filterByQuickStatus(status: string): void {
    this.selectedStatus = status;
    this.applyFilters();
  }

  resetFilters(): void {
    this.keyword = '';
    this.selectedOwnerId = '';
    this.selectedHostelId = '';
    this.selectedStatus = '';
    this.loadHostels();
    this.applyFilters();
  }

  loadPosts(append = false): void {
    if (append) {
      this.loadingMore = true;
    } else {
      this.loading = true;
      this.loadError = '';
    }

    const seq = ++this.requestSeq;
    this.http
      .getAdminPosts({
        page: this.page,
        size: PAGE_SIZE,
        keyword: this.keyword.trim() || undefined,
        ownerId: this.selectedOwnerId !== '' ? Number(this.selectedOwnerId) : undefined,
        hostelId: this.selectedHostelId !== '' ? Number(this.selectedHostelId) : undefined,
        status: this.selectedStatus || undefined
      })
      .subscribe({
        next: (res) => {
          if (seq !== this.requestSeq) return;

          const data = res.data;
          const items = data?.content ?? [];
          this.totalElements = data?.totalElements ?? 0;
          this.totalPages = data?.totalPages ?? 0;

          if (append) {
            this.posts = [...this.posts, ...items];
            this.loadingMore = false;
          } else {
            this.posts = items;
            this.loading = false;
          }

          this.cdr.markForCheck();
        },
        error: (err: { error?: { message?: string } }) => {
          if (seq !== this.requestSeq) return;
          this.loading = false;
          this.loadingMore = false;
          this.loadError = err.error?.message || 'Không thể tải danh sách bài đăng. Vui lòng thử lại sau.';
          this.cdr.markForCheck();
        }
      });
  }

  onListScroll(event: Event): void {
    if (this.scrollRafPending) return;
    this.scrollRafPending = true;
    requestAnimationFrame(() => {
      this.scrollRafPending = false;
      const el = event.target as HTMLElement | null;
      if (!el) return;
      if (el.scrollHeight - el.scrollTop - el.clientHeight <= 120) {
        this.loadMore();
      }
    });
  }

  loadMore(): void {
    if (this.loading || this.loadingMore || this.posts.length >= this.totalElements) {
      return;
    }
    this.page++;
    this.loadPosts(true);
  }

  updatePostStatus(post: AdminPost, newStatus: string, event?: Event): void {
    if (event) event.stopPropagation();
    if (this.updatingPostId != null) return;

    this.updatingPostId = post.id;

    // Duyệt / từ chối dùng endpoint kiểm duyệt riêng; ẩn–hiện dùng endpoint trạng thái chung.
    const request$ =
      newStatus === 'REJECTED'
        ? this.http.rejectAdminPost(post.id)
        : newStatus === 'PUBLISHED' && post.status === 'PENDING_REVIEW'
        ? this.http.approveAdminPost(post.id)
        : this.http.updateAdminPostStatus(post.id, newStatus);

    request$.subscribe({
      next: (res) => {
        this.updatingPostId = null;
        const updated = res.data;
        if (updated) {
          const index = this.posts.findIndex((p) => p.id === post.id);
          if (index !== -1) {
            this.posts[index] = { ...this.posts[index], ...updated };
          }
          if (this.selectedPost && this.selectedPost.id === post.id) {
            this.selectedPost = { ...this.selectedPost, ...updated };
          }
        }
        this.toast.show(this.statusActionText(post, newStatus));
        this.cdr.markForCheck();
      },
      error: (err: { error?: { message?: string } }) => {
        this.updatingPostId = null;
        this.toast.show(err.error?.message || 'Không thể cập nhật trạng thái bài đăng.');
        this.cdr.markForCheck();
      }
    });
  }

  private statusActionText(post: AdminPost, newStatus: string): string {
    if (newStatus === 'REJECTED') {
      return 'Đã từ chối bài đăng thành công!';
    }
    if (newStatus === 'PUBLISHED') {
      return post.status === 'PENDING_REVIEW'
        ? 'Đã duyệt và công khai bài đăng thành công!'
        : 'Đã mở lại hiển thị bài đăng thành công!';
    }
    if (newStatus === 'HIDDEN') {
      return 'Đã ẩn bài đăng thành công!';
    }
    return 'Đã cập nhật trạng thái bài đăng!';
  }

  openPostDetail(post: AdminPost): void {
    this.selectedPost = post;
    this.activeImageIndex = 0;
  }

  closePostDetail(): void {
    this.selectedPost = null;
  }

  formatDateStr(dateStr?: string | null): string {
    return dateStr ? formatDate(dateStr) : '—';
  }

  formatMoney(amount?: number | null): string {
    if (amount == null) return '0 ₫';
    return new Intl.NumberFormat('vi-VN').format(amount) + ' ₫';
  }

  statusBadgeClass(status: string): string {
    switch (status) {
      case 'PUBLISHED':
        return 'badge-published';
      case 'PENDING_REVIEW':
        return 'badge-pending';
      case 'HIDDEN':
        return 'badge-hidden';
      case 'REJECTED':
        return 'badge-rejected';
      case 'RENTED':
        return 'badge-rented';
      default:
        return 'badge-default';
    }
  }

  statusLabel(status: string): string {
    switch (status) {
      case 'PUBLISHED':
        return 'Đang hiển thị';
      case 'PENDING_REVIEW':
        return 'Chờ duyệt';
      case 'HIDDEN':
        return 'Đang bị ẩn';
      case 'REJECTED':
        return 'Bị từ chối';
      case 'RENTED':
        return 'Đã thuê';
      default:
        return status;
    }
  }
}
