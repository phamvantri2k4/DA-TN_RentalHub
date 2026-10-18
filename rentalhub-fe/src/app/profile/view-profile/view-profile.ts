import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { Router } from '@angular/router';

import { TopbarComponent } from '../../components/topbar/topbar';
import { ApiError, UserProfile } from '../../models/auth.model';
import { UserProfileDetail } from '../../models/user.model';
import { AuthService } from '../../services/auth.service';
import { HttpService } from '../../services/http-service';
import { initialsOf, roleLabelOf, statusLabelOf } from '../../utils/user-display';

@Component({
  selector: 'app-view-profile',
  imports: [TopbarComponent],
  templateUrl: './view-profile.html',
  styleUrl: './view-profile.css'
})
export class ViewProfileComponent implements OnInit {
  sessionUser: UserProfile | null = null;
  profile: UserProfileDetail | null = null;

  loading = false;
  errorMessage = '';

  initials = '';
  roleLabel = '';
  statusLabel = '';
  createdLabel = '';
  updatedLabel = '';

  constructor(
    private auth: AuthService,
    private http: HttpService,
    private router: Router,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    this.sessionUser = this.auth.getSession()?.user ?? null;

    if (!this.sessionUser) {
      void this.router.navigate(['/auth/login']);
      return;
    }

    this.initials = initialsOf(this.sessionUser.fullName);
    this.roleLabel = roleLabelOf(this.sessionUser.role);

    this.loadProfile();
  }

  loadProfile(): void {
    if (this.loading) return;

    this.loading = true;
    this.errorMessage = '';

    // API cần xác thực — nếu access token hết hạn, interceptor sẽ tự refresh rồi gọi lại.
    this.http.myProfile().subscribe({
      next: (res) => {
        this.loading = false;

        if (!res.data) {
          this.errorMessage = 'Máy chủ không trả về thông tin cá nhân. Vui lòng thử lại.';
          this.cdr.markForCheck();
          return;
        }

        this.profile = res.data;
        this.applyProfile(res.data);
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.loading = false;
        this.errorMessage = describeLoadError(err);
        this.cdr.markForCheck();
      }
    });
  }

  private applyProfile(profile: UserProfileDetail): void {
    this.initials = initialsOf(profile.fullName);
    this.roleLabel = roleLabelOf(profile.role);
    this.statusLabel = statusLabelOf(profile.status);
    this.createdLabel = formatDate(profile.createdAt);
    this.updatedLabel = formatDateTime(profile.updatedAt);
  }
}

function formatDate(iso: string | null): string {
  const date = iso ? new Date(iso) : null;
  if (!date || Number.isNaN(date.getTime())) return '';

  const pad = (value: number): string => value.toString().padStart(2, '0');
  return `${pad(date.getDate())}/${pad(date.getMonth() + 1)}/${date.getFullYear()}`;
}

function formatDateTime(iso: string | null): string {
  const date = iso ? new Date(iso) : null;
  if (!date || Number.isNaN(date.getTime())) return '';

  const pad = (value: number): string => value.toString().padStart(2, '0');
  return `${pad(date.getDate())}/${pad(date.getMonth() + 1)}/${date.getFullYear()} ${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

function describeLoadError(err: HttpErrorResponse): string {
  if ((err.name as string) === 'TimeoutError') {
    return 'Máy chủ không phản hồi. Vui lòng kiểm tra backend rồi thử lại.';
  }

  const body = err.error as ApiError | undefined;

  switch (body?.errorCode) {
    case 'AUTH_TOKEN_INVALID':
    case 'AUTH_UNAUTHORIZED':
      return 'Phiên đăng nhập không hợp lệ. Vui lòng đăng nhập lại.';
    case 'AUTH_REFRESH_TOKEN_NOT_FOUND':
    case 'AUTH_REFRESH_TOKEN_EXPIRED':
    case 'AUTH_REFRESH_TOKEN_REVOKED':
      return 'Phiên đăng nhập đã hết hiệu lực. Vui lòng đăng nhập lại.';
    default:
      return body?.message ?? 'Có lỗi xảy ra khi tải thông tin cá nhân.';
  }
}
