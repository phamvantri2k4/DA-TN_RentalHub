import { ChangeDetectorRef, Component, EventEmitter, HostListener, Input, OnInit, Output } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';

import { AvatarComponent } from '../../components/avatar/avatar';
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

  loading = false;
  loadError = '';
  detail: UserProfileDetail | null = null;

  constructor(
    private http: HttpService,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    this.loadDetail();
  }

  @HostListener('document:keydown.escape')
  close(): void {
    this.closed.emit();
  }

  requestEdit(): void {
    if (this.detail) {
      this.edit.emit(this.detail);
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
