import { ChangeDetectorRef, Component, ElementRef, OnInit, ViewChild } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { Subject, debounceTime, distinctUntilChanged } from 'rxjs';

import { AvatarComponent } from '../../components/avatar/avatar';
import { DropdownComponent, DropdownOption } from '../../components/dropdown/dropdown';
import { AdminCreateUserComponent } from '../create-user/create-user';
import { AdminDeleteUserComponent } from '../delete-user/delete-user';
import { AdminResetUserPasswordComponent } from '../reset-user-password/reset-user-password';
import { AdminUpdateUserComponent } from '../update-user/update-user';
import { AdminUserDetailComponent } from '../user-detail/user-detail';
import { UserProfileDetail, UserRole, UserStatus, UserSummary } from '../../models/user.model';
import { DashboardStats } from '../../models/stats.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { formatDate } from '../../utils/display/date-format';
import { roleLabelOf, statusLabelOf } from '../../utils/display/user-display';
import { describeLoadError } from '../../utils/http/api-error';

const PAGE_SIZE = 20;

@Component({
  selector: 'app-admin-user-list',
  imports: [FormsModule, AvatarComponent, AdminCreateUserComponent, AdminDeleteUserComponent, AdminUserDetailComponent, AdminResetUserPasswordComponent, AdminUpdateUserComponent, DropdownComponent],
  templateUrl: './user-list.html',
  styleUrl: './user-list.css'
})
export class AdminUserListComponent implements OnInit {
  keyword = '';
  role: UserRole | '' = '';
  status: UserStatus | '' = '';
  page = 0;

  users: UserSummary[] = [];
  totalElements = 0;

  loading = false;
  loadingMore = false;
  loadError = '';
  loadMoreError = '';

  @ViewChild('listScroll') listScroll?: ElementRef<HTMLElement>;

  private readonly keywordInput = new Subject<string>();
  private requestSeq = 0;

  showCreateUser = false;
  selectedUser: UserSummary | null = null;
  editTarget: UserProfileDetail | null = null;
  resetTarget: UserProfileDetail | null = null;
  deleteTarget: UserProfileDetail | null = null;

  userStats: DashboardStats['users'] | null = null;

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
    return this.keyword.trim() !== '' || this.role !== '' || this.status !== '';
  }

  ngOnInit(): void {
    const qp = this.route.snapshot.queryParams;
    if (qp['status']) {
      this.status = qp['status'] as UserStatus;
    }
    if (qp['role']) {
      this.role = qp['role'] as UserRole;
    }
    if (qp['keyword']) {
      this.keyword = qp['keyword'];
    }
    if (qp['action'] === 'new') {
      this.openCreateUser();
    }
    this.loadUserStats();
    this.loadUsers();
  }

  loadUserStats(): void {
    this.http.adminStats().subscribe({
      next: (res) => {
        if (res.data?.users) {
          this.userStats = res.data.users;
          this.cdr.markForCheck();
        }
      },
      error: () => {}
    });
  }

  filterByRole(role: UserRole | ''): void {
    this.role = role;
    this.applyFilters();
  }

  filterByStatus(status: UserStatus | ''): void {
    this.status = status;
    this.applyFilters();
  }

  applyFilters(): void {
    this.page = 0;
    this.loadUsers();

    if (this.listScroll) {
      this.listScroll.nativeElement.scrollTop = 0;
    }
  }

  onKeywordChange(value: string): void {
    this.keywordInput.next(value);
  }

  resetFilters(): void {
    this.keyword = '';
    this.role = '';
    this.status = '';
    this.applyFilters();
  }

  onRoleChange(role: string): void {
    this.role = role as UserRole | '';
    this.applyFilters();
  }

  onStatusChange(status: string): void {
    this.status = status as UserStatus | '';
    this.applyFilters();
  }

  private scrollRafPending = false;

  onListScroll(event: Event): void {
    if (this.scrollRafPending) {
      return;
    }
    this.scrollRafPending = true;
    requestAnimationFrame(() => {
      this.scrollRafPending = false;
      const el = event.target as HTMLElement | null;
      if (!el) {
        return;
      }
      if (el.scrollHeight - el.scrollTop - el.clientHeight <= 120) {
        this.loadMore();
      }
    });
  }

  loadMore(): void {
    if (this.loading || this.loadingMore || this.users.length >= this.totalElements) {
      return;
    }

    this.loadPage(true);
  }

  loadUsers(): void {
    this.loadPage(false);
  }

  roleLabel(role: UserRole): string {
    return roleLabelOf(role);
  }

  statusLabel(status: UserStatus): string {
    return statusLabelOf(status);
  }

  joinedAt(iso: string): string {
    return formatDate(iso);
  }

  private loadPage(append: boolean): void {
    const targetPage = append ? this.page + 1 : this.page;
    const requestSeq = ++this.requestSeq;

    if (append) {
      this.loadingMore = true;
    } else {
      this.loading = true;
      this.loadingMore = false;
    }
    this.loadError = '';
    this.loadMoreError = '';

    this.http
      .userList({
        page: targetPage,
        size: PAGE_SIZE,
        keyword: this.keyword.trim(),
        role: this.role,
        status: this.status
      })
      .subscribe({
        next: (res) => {
          if (requestSeq !== this.requestSeq) {
            return;
          }

          this.loading = false;
          this.loadingMore = false;

          const content = res.data?.content ?? [];
          this.users = append ? [...this.users, ...content] : content;
          this.totalElements = res.data?.totalElements ?? 0;
          this.page = res.data?.page ?? targetPage;
          this.cdr.markForCheck();
        },
        error: (err: HttpErrorResponse) => {
          if (requestSeq !== this.requestSeq) {
            return;
          }

          this.loading = false;
          this.loadingMore = false;

          if (append) {
            this.loadMoreError = describeLoadError(err, 'Không thể tải thêm người dùng. Vui lòng thử lại.');
          } else {
            this.users = [];
            this.totalElements = 0;
            this.loadError = describeLoadError(err, 'Không thể tải danh sách người dùng. Vui lòng thử lại.');
          }

          this.cdr.markForCheck();
        }
      });
  }

  openCreateUser(): void {
    this.toast.dismiss();
    this.showCreateUser = true;
  }

  closeCreateUser(): void {
    this.showCreateUser = false;
  }

  onUserCreated(user: UserSummary): void {
    this.showCreateUser = false;
    this.toast.show(`Đã tạo tài khoản ${user.username} (${user.email}) thành công.`);
    this.applyFilters();
  }

  openUserDetail(user: UserSummary): void {
    this.selectedUser = user;
  }

  closeUserDetail(): void {
    this.selectedUser = null;
  }

  onUserEdit(detail: UserProfileDetail): void {
    this.toast.dismiss();
    this.editTarget = detail;
  }

  closeEditUser(): void {
    this.editTarget = null;
  }

  onUserUpdated(detail: UserProfileDetail): void {
    this.editTarget = null;
    this.toast.show(`Đã cập nhật thông tin người dùng ${detail.username} thành công.`);
    this.loadUsers();
  }

  onUserStatusChanged(detail: UserProfileDetail): void {
    this.toast.show(detail.status === 'ACTIVE'
      ? `Đã kích hoạt tài khoản ${detail.username} thành công.`
      : `Đã vô hiệu hoá tài khoản ${detail.username} thành công.`);
    this.loadUsers();
  }

  onUserDeleteRequested(detail: UserProfileDetail): void {
    this.toast.dismiss();
    this.deleteTarget = detail;
  }

  closeDeleteUser(): void {
    this.deleteTarget = null;
  }

  onUserDeleted(detail: UserProfileDetail): void {
    this.deleteTarget = null;
    this.selectedUser = null;
    this.toast.show(`Đã xoá tài khoản ${detail.username} thành công.`);

    if (this.users.length === 1 && this.page > 0) {
      this.page -= 1;
    }

    this.loadUsers();
  }

  onUserResetPasswordRequested(detail: UserProfileDetail): void {
    this.toast.dismiss();
    this.resetTarget = detail;
  }

  closeResetPassword(): void {
    this.resetTarget = null;
  }

  onUserPasswordReset(detail: UserProfileDetail): void {
    this.resetTarget = null;
    this.toast.show(`Đã đặt lại mật khẩu cho tài khoản ${detail.username}. Hãy chia sẻ mật khẩu mới với người dùng.`);
  }

  onRowKeydown(event: KeyboardEvent, user: UserSummary): void {
    if (event.key !== 'Enter' && event.key !== ' ') {
      return;
    }

    event.preventDefault();
    this.openUserDetail(user);
  }

  readonly roleOptions: DropdownOption[] = [
    { value: '', label: 'Tất cả vai trò' },
    { value: 'ADMIN', label: roleLabelOf('ADMIN') },
    { value: 'OWNER', label: roleLabelOf('OWNER') },
    { value: 'RENTER', label: roleLabelOf('RENTER') }
  ];

  readonly statusOptions: DropdownOption[] = [
    { value: '', label: 'Tất cả trạng thái' },
    { value: 'ACTIVE', label: statusLabelOf('ACTIVE') },
    { value: 'INACTIVE', label: statusLabelOf('INACTIVE') },
    { value: 'LOCKED', label: statusLabelOf('LOCKED') },
    { value: 'PENDING_DELETION', label: statusLabelOf('PENDING_DELETION') }
  ];
}
