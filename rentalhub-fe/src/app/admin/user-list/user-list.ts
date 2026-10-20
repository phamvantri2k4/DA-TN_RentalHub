import { ChangeDetectorRef, Component, ElementRef, OnInit, ViewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { Subject, debounceTime, distinctUntilChanged } from 'rxjs';

import { AvatarComponent } from '../../components/avatar/avatar';
import { DropdownComponent, DropdownOption } from '../../components/dropdown/dropdown';
import { ToastComponent } from '../../components/toast/toast';
import { AdminCreateUserComponent } from '../create-user/create-user';
import { AdminResetUserPasswordComponent } from '../reset-user-password/reset-user-password';
import { AdminUpdateUserComponent } from '../update-user/update-user';
import { AdminUserDetailComponent } from '../user-detail/user-detail';
import { UserProfileDetail, UserRole, UserStatus, UserSummary } from '../../models/user.model';
import { HttpService } from '../../services/http-service';
import { formatDate } from '../../utils/display/date-format';
import { roleLabelOf, statusLabelOf } from '../../utils/display/user-display';
import { describeLoadError } from '../../utils/http/api-error';

const PAGE_SIZE = 20;

@Component({
  selector: 'app-admin-user-list',
  imports: [FormsModule, AvatarComponent, AdminCreateUserComponent, AdminUserDetailComponent, AdminResetUserPasswordComponent, AdminUpdateUserComponent, DropdownComponent, ToastComponent],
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

  toastMessage = '';

  @ViewChild('listScroll') listScroll?: ElementRef<HTMLElement>;

  private readonly keywordInput = new Subject<string>();
  private requestSeq = 0;

  showCreateUser = false;
  selectedUser: UserSummary | null = null;
  editTarget: UserProfileDetail | null = null;
  resetTarget: UserProfileDetail | null = null;

  constructor(
    private http: HttpService,
    private cdr: ChangeDetectorRef
  ) {
    this.keywordInput
      .pipe(debounceTime(300), distinctUntilChanged(), takeUntilDestroyed())
      .subscribe(() => this.applyFilters());
  }

  get hasFilters(): boolean {
    return this.keyword.trim() !== '' || this.role !== '' || this.status !== '';
  }

  ngOnInit(): void {
    this.loadUsers();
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

  onListScroll(event: Event): void {
    const el = event.target as HTMLElement;

    if (el.scrollHeight - el.scrollTop - el.clientHeight > 120) {
      return;
    }

    this.loadMore();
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
    this.dismissToast();
    this.showCreateUser = true;
  }

  closeCreateUser(): void {
    this.showCreateUser = false;
  }

  onUserCreated(user: UserSummary): void {
    this.showCreateUser = false;
    this.showToast(`Đã tạo tài khoản ${user.username} (${user.email}) thành công.`);
    this.applyFilters();
  }

  openUserDetail(user: UserSummary): void {
    this.selectedUser = user;
  }

  closeUserDetail(): void {
    this.selectedUser = null;
  }

  onUserEdit(detail: UserProfileDetail): void {
    this.dismissToast();
    this.editTarget = detail;
  }

  closeEditUser(): void {
    this.editTarget = null;
  }

  onUserUpdated(detail: UserProfileDetail): void {
    this.editTarget = null;
    this.showToast(`Đã cập nhật thông tin người dùng ${detail.username} thành công.`);
    this.loadUsers();
  }

  onUserStatusChanged(detail: UserProfileDetail): void {
    this.showToast(detail.status === 'ACTIVE'
      ? `Đã kích hoạt tài khoản ${detail.username} thành công.`
      : `Đã vô hiệu hoá tài khoản ${detail.username} thành công.`);
    this.loadUsers();
  }

  onUserResetPasswordRequested(detail: UserProfileDetail): void {
    this.dismissToast();
    this.resetTarget = detail;
  }

  closeResetPassword(): void {
    this.resetTarget = null;
  }

  onUserPasswordReset(detail: UserProfileDetail): void {
    this.resetTarget = null;
    this.showToast(`Đã đặt lại mật khẩu cho tài khoản ${detail.username}. Hãy chia sẻ mật khẩu mới với người dùng.`);
  }

  dismissToast(): void {
    this.toastMessage = '';
  }

  private showToast(message: string): void {
    this.toastMessage = message;
    this.cdr.markForCheck();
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
    { value: 'LOCKED', label: statusLabelOf('LOCKED') }
  ];
}
