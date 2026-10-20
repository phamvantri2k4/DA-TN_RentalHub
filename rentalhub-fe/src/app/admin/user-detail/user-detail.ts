import { ChangeDetectorRef, Component, EventEmitter, HostListener, Input, OnInit, Output } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';

import { AvatarComponent } from '../../components/avatar/avatar';
import { ApiError } from '../../models/auth.model';
import { UserProfileDetail, UserRole, UserStatus, UserSummary } from '../../models/user.model';
import { HttpService } from '../../services/http-service';
import { formatDate, formatDateTime } from '../../utils/display/date-format';
import { roleLabelOf, statusLabelOf } from '../../utils/display/user-display';
import { describeLoadError } from '../../utils/http/api-error';

@Component({
  selector: 'app-admin-user-detail',
  imports: [AvatarComponent],
  templateUrl: './user-detail.html',
  styleUrl: './user-detail.css'
})
export class AdminUserDetailComponent implements OnInit {
  @Input({ required: true }) user!: UserSummary;

  @Output() closed = new EventEmitter<void>();
  @Output() edit = new EventEmitter<UserProfileDetail>();
  @Output() statusChanged = new EventEmitter<UserProfileDetail>();
  @Output() resetPassword = new EventEmitter<UserProfileDetail>();
  @Output() deleteRequested = new EventEmitter<UserProfileDetail>();

  loading = false;
  loadError = '';
  detail: UserProfileDetail | null = null;

  statusSaving = false;
  statusError = '';
  confirmingDeactivate = false;

  constructor(
    private http: HttpService,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    this.loadDetail();
  }

  @HostListener('document:keydown.escape')
  close(): void {
    if (this.statusSaving) return;

    if (this.confirmingDeactivate) {
      this.cancelDeactivate();
      return;
    }

    this.closed.emit();
  }

  requestEdit(): void {
    if (this.statusSaving) return;

    if (this.detail) {
      this.edit.emit(this.detail);
    }
  }

  requestPasswordReset(): void {
    if (!this.detail || this.statusSaving) return;
    this.resetPassword.emit(this.detail);
  }

  /** Nút "Kích hoạt" chạy ngay; "Vô hiệu hoá" cần xác nhận vì là thao tác phá huỷ. */
  requestStatusToggle(): void {
    if (!this.detail || !this.canToggleStatus || this.statusSaving) return;

    this.statusError = '';

    if (this.detail.status === 'ACTIVE') {
      this.confirmingDeactivate = true;
      return;
    }

    this.applyStatus('ACTIVE');
  }

  cancelDeactivate(): void {
    if (this.statusSaving) return;
    this.confirmingDeactivate = false;
  }

  requestDelete(): void {
    if (!this.detail || !this.canManage || this.statusSaving) return;

    this.statusError = '';
    this.confirmingDeactivate = false;
    this.deleteRequested.emit(this.detail);
  }

  applyStatus(status: 'ACTIVE' | 'INACTIVE'): void {
    if (!this.detail || this.statusSaving) return;

    this.statusSaving = true;
    this.statusError = '';
    this.confirmingDeactivate = false;

    this.http.updateUserStatus(this.user.accountId, { status }).subscribe({
      next: (res) => {
        this.statusSaving = false;

        if (!res.data) {
          this.statusError = 'Máy chủ không trả về thông tin người dùng. Vui lòng thử lại.';
          this.cdr.markForCheck();
          return;
        }

        this.detail = res.data;
        this.statusChanged.emit(res.data);
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.statusSaving = false;
        this.statusError = this.describeStatusError(err);
        this.cdr.markForCheck();
      }
    });
  }

  private describeStatusError(err: HttpErrorResponse): string {
    const body = err.error as ApiError | undefined;

    switch (body?.errorCode) {
      case 'AUTH_FORBIDDEN':
        return body?.message ?? 'Không thể thay đổi trạng thái của quản trị viên';
      case 'USER_NOT_FOUND':
        return body?.message ?? 'Không tìm thấy người dùng. Vui lòng tải lại danh sách.';
      default:
        return describeLoadError(err, 'Không thể cập nhật trạng thái. Vui lòng thử lại.');
    }
  }

  loadDetail(): void {
    if (this.loading) return;

    this.loading = true;
    this.loadError = '';

    this.http.getUserDetail(this.user.accountId).subscribe({
      next: (res) => {
        this.loading = false;

        if (!res.data) {
          this.loadError = 'Máy chủ không trả về thông tin người dùng. Vui lòng thử lại.';
          this.cdr.markForCheck();
          return;
        }

        this.detail = res.data;
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.loading = false;
        this.loadError = describeLoadError(err, 'Không thể tải thông tin người dùng. Vui lòng thử lại.');
        this.cdr.markForCheck();
      }
    });
  }

  get fullName(): string {
    return this.detail?.fullName ?? this.user.fullName;
  }

  get username(): string {
    return this.detail?.username ?? this.user.username;
  }

  get avatarUrl(): string | null {
    return this.detail?.avatarUrl ?? this.user.avatarUrl;
  }

  get role(): UserRole {
    return this.detail?.role ?? this.user.role;
  }

  get status(): UserStatus {
    return this.detail?.status ?? this.user.status;
  }

  get isActive(): boolean {
    return this.status === 'ACTIVE';
  }

  get canManage(): boolean {
    return this.detail !== null && this.role !== 'ADMIN';
  }

  get canToggleStatus(): boolean {
    return this.canManage && this.status !== 'PENDING_DELETION';
  }

  roleLabel(role: UserRole): string {
    return roleLabelOf(role);
  }

  statusLabel(status: UserStatus): string {
    return statusLabelOf(status);
  }

  joinedAtText(iso: string): string {
    return formatDate(iso);
  }

  verifiedAtText(iso: string | null): string {
    return formatDateTime(iso);
  }

  updatedAtText(iso: string | null): string {
    return formatDateTime(iso);
  }
}
