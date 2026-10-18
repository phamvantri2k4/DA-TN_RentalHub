import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { Router, RouterLink } from '@angular/router';

import { ApiError, LoginData, UserProfile } from '../models/auth.model';
import { AuthService } from '../services/auth.service';
import { HttpService } from '../services/http-service';

@Component({
  selector: 'app-home',
  imports: [RouterLink],
  templateUrl: './home.html',
  styleUrl: './home.css'
})
export class HomeComponent implements OnInit {
  session: LoginData | null = null;
  user: UserProfile | null = null;

  initials = '';
  greetingName = '';
  roleLabel = '';
  accessLabel = '';
  refreshLabel = '';

  checkingSession = false;
  sessionCheckMessage = '';
  sessionCheckError = false;

  loggingOut = false;

  constructor(
    private auth: AuthService,
    private http: HttpService,
    private router: Router,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    this.loadSession();
  }

  checkSession(): void {
    if (this.checkingSession) return;

    this.checkingSession = true;
    this.sessionCheckMessage = '';
    this.sessionCheckError = false;

    const tokenBefore = this.auth.getSession()?.accessToken;

    // Gọi API cần xác thực — nếu access token đã hết hạn, interceptor sẽ tự refresh rồi gọi lại.
    this.http.me().subscribe({
      next: (res) => {
        this.checkingSession = false;
        this.session = this.auth.getSession();
        if (res.data) this.applyUser(res.data);

        const tokenAfter = this.session?.accessToken;
        const renewed = !!tokenBefore && !!tokenAfter && tokenBefore !== tokenAfter;

        this.sessionCheckMessage = renewed
          ? `Phiên hợp lệ — access token vừa được tự động gia hạn lúc ${formatTime(new Date())}.`
          : `Phiên hợp lệ — kết nối API xác thực thành công lúc ${formatTime(new Date())}.`;
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.checkingSession = false;
        this.sessionCheckError = true;
        this.sessionCheckMessage = describeCheckError(err);
        this.cdr.markForCheck();
      }
    });
  }

  logout(): void {
    if (this.loggingOut) return;

    this.loggingOut = true;

    // Phiên cục bộ được xoá đồng bộ trong auth.logout(); phần thu hồi token trên server chạy nền.
    this.auth.logout().subscribe();
    void this.router.navigate(['/auth/login']);
  }

  private loadSession(): void {
    this.session = this.auth.getSession();

    if (!this.session) {
      void this.router.navigate(['/auth/login']);
      return;
    }

    this.applyUser(this.session.user);
    this.accessLabel = formatMinutes(this.session.expiresIn);
    this.refreshLabel = formatDays(this.session.refreshExpiresIn);
  }

  private applyUser(user: UserProfile): void {
    this.user = user;
    this.initials = initialsOf(user.fullName);
    this.greetingName = greetingNameOf(user.fullName, user.role);
    this.roleLabel = roleLabelOf(user.role);
  }
}

function initialsOf(fullName: string): string {
  const words = fullName.trim().split(/\s+/).filter(Boolean);
  if (words.length === 0) return '';
  if (words.length === 1) return words[0].charAt(0).toUpperCase();
  return (words[0].charAt(0) + words[words.length - 1].charAt(0)).toUpperCase();
}

function greetingNameOf(fullName: string, role: UserProfile['role']): string {
  const trimmed = fullName.trim();
  if (role === 'ADMIN') return trimmed;

  const parts = trimmed.split(/\s+/).filter(Boolean);
  return parts.length > 1 ? parts.slice(1).join(' ') : (parts[0] ?? trimmed);
}

function roleLabelOf(role: UserProfile['role']): string {
  switch (role) {
    case 'OWNER':
      return 'Chủ cho thuê';
    case 'ADMIN':
      return 'Quản trị viên';
    default:
      return 'Người thuê';
  }
}

function formatMinutes(seconds: number): string {
  if (!seconds || seconds <= 0) return '';
  return `${Math.max(1, Math.round(seconds / 60))} phút`;
}

function formatDays(seconds: number): string {
  if (!seconds || seconds <= 0) return '';
  const days = Math.round(seconds / 86400);
  if (days >= 1) return `${days} ngày`;
  return `${Math.max(1, Math.round(seconds / 3600))} giờ`;
}

function formatTime(date: Date): string {
  const pad = (value: number): string => value.toString().padStart(2, '0');
  return `${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`;
}

function describeCheckError(err: HttpErrorResponse): string {
  if ((err.name as string) === 'TimeoutError') {
    return 'Máy chủ không phản hồi. Vui lòng kiểm tra backend rồi thử lại.';
  }

  const body = err.error as ApiError | undefined;

  switch (body?.errorCode) {
    case 'AUTH_TOKEN_EXPIRED':
    case 'AUTH_REFRESH_TOKEN_EXPIRED':
      return 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.';
    case 'AUTH_TOKEN_INVALID':
    case 'AUTH_UNAUTHORIZED':
      return 'Phiên đăng nhập không hợp lệ. Vui lòng đăng nhập lại.';
    case 'AUTH_REFRESH_TOKEN_NOT_FOUND':
    case 'AUTH_REFRESH_TOKEN_REVOKED':
      return 'Phiên đăng nhập đã bị thu hồi hoặc không còn tồn tại. Vui lòng đăng nhập lại.';
    default:
      return body?.message ?? 'Có lỗi xảy ra khi kiểm tra phiên đăng nhập.';
  }
}
