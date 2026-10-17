import { ChangeDetectorRef, Component } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';

import { ApiError, LoginData, LoginRequest, UserProfile } from '../../models/auth.model';
import { AuthService } from '../../services/auth.service';

type LoginStep = 'form' | 'success';

@Component({
  selector: 'app-login',
  imports: [FormsModule, RouterLink],
  templateUrl: './login.html',
  styleUrl: './login.css'
})
export class LoginComponent {
  step: LoginStep = 'form';
  loading = false;

  form = {
    identifier: '',
    password: ''
  };

  showPassword = false;

  fieldErrors: Record<string, string> = {};
  errorMessage = '';

  user: UserProfile | null = null;
  expiresLabel = '';
  successName = '';
  successInitials = '';

  constructor(
    private auth: AuthService,
    private router: Router,
    private cdr: ChangeDetectorRef
  ) {}

  submitForm(): void {
    if (this.loading) return;
    this.errorMessage = '';
    this.fieldErrors = {};

    if (!this.validateForm()) return;

    this.loading = true;
    const payload: LoginRequest = {
      identifier: this.form.identifier.trim(),
      password: this.form.password
    };

    this.auth.login(payload).subscribe({
      next: (res) => {
        this.loading = false;
        if (!res.data) {
          this.errorMessage = res.message || 'Không nhận được thông tin đăng nhập. Vui lòng thử lại.';
          this.cdr.markForCheck();
          return;
        }
        this.openSuccessStep(res.data);
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.loading = false;
        this.handleLoginError(err);
        this.cdr.markForCheck();
      }
    });
  }

  private validateForm(): boolean {
    const errors: Record<string, string> = {};
    const identifier = this.form.identifier.trim();

    if (!identifier) errors['identifier'] = 'Vui lòng nhập tên đăng nhập hoặc email';
    else if (identifier.length > 254)
      errors['identifier'] = 'Tên đăng nhập hoặc email không được vượt quá 254 ký tự';

    if (!this.form.password) errors['password'] = 'Vui lòng nhập mật khẩu';
    else if (this.form.password.length < 8) errors['password'] = 'Mật khẩu phải có tối thiểu 8 ký tự';

    this.fieldErrors = errors;
    return Object.keys(errors).length === 0;
  }

  private handleLoginError(err: HttpErrorResponse): void {
    if ((err.name as string) === 'TimeoutError') {
      this.errorMessage = 'Máy chủ không phản hồi. Vui lòng thử lại sau.';
      return;
    }

    const body = err.error as ApiError | undefined;

    switch (body?.errorCode) {
      case 'VALIDATION_FAILED':
        for (const detail of body?.details ?? []) {
          this.fieldErrors[detail.field] = detail.message;
        }
        if (!body?.details?.length) {
          this.errorMessage = body?.message ?? 'Dữ liệu đầu vào không hợp lệ';
        }
        break;
      case 'AUTH_INVALID_CREDENTIALS':
        this.errorMessage = body?.message ?? 'Username/email hoặc mật khẩu không đúng.';
        break;
      case 'AUTH_ACCOUNT_LOCKED':
        this.errorMessage = body?.message ?? 'Tài khoản đã bị khóa. Vui lòng liên hệ quản trị viên.';
        break;
      case 'AUTH_ACCOUNT_INACTIVE':
        this.errorMessage = body?.message ?? 'Tài khoản đã bị vô hiệu hóa. Vui lòng liên hệ quản trị viên.';
        break;
      default:
        this.errorMessage = body?.message ?? 'Có lỗi xảy ra, vui lòng thử lại';
    }
  }

  private openSuccessStep(data: LoginData): void {
    this.user = data.user;
    this.prepareSuccessInfo(data.user);
    this.expiresLabel = this.formatExpiresIn(data.expiresIn);
    this.errorMessage = '';
    this.fieldErrors = {};
    this.showPassword = false;
    this.step = 'success';
  }

  private prepareSuccessInfo(user: UserProfile): void {
    const fullName = user.fullName.trim();
    const parts = fullName.split(/\s+/).filter(Boolean);
    const givenName = parts.length > 1 ? parts.slice(1).join(' ') : (parts[0] ?? '');
    const name = user.role === 'ADMIN' ? fullName : givenName;
    this.successName = name || fullName;

    const words = this.successName.split(/\s+/).filter(Boolean);
    const initials =
      words.length === 0
        ? ''
        : words.length === 1
          ? words[0].charAt(0)
          : words[0].charAt(0) + words[words.length - 1].charAt(0);
    this.successInitials = initials.toUpperCase();
  }

  private formatExpiresIn(seconds: number): string {
    if (!seconds || seconds <= 0) return '';
    const minutes = Math.max(1, Math.round(seconds / 60));
    return `${minutes} phút`;
  }

  switchAccount(): void {
    this.auth.clearSession();
    this.step = 'form';
    this.loading = false;
    this.user = null;
    this.expiresLabel = '';
    this.successName = '';
    this.successInitials = '';
    this.errorMessage = '';
    this.fieldErrors = {};
    this.showPassword = false;
    this.form.password = '';
  }

  goHome(): void {
    this.resetFlow();
    this.router.navigate(['/']);
  }

  private resetFlow(): void {
    this.step = 'form';
    this.loading = false;
    this.user = null;
    this.expiresLabel = '';
    this.successName = '';
    this.successInitials = '';
    this.errorMessage = '';
    this.fieldErrors = {};
    this.showPassword = false;
    this.form = {
      identifier: '',
      password: ''
    };
  }

  get roleLabel(): string {
    switch (this.user?.role) {
      case 'OWNER':
        return 'Chủ cho thuê';
      case 'ADMIN':
        return 'Quản trị viên';
      default:
        return 'Người thuê';
    }
  }

  get successTitle(): string {
    switch (this.user?.role) {
      case 'OWNER':
        return 'Sẵn sàng đón người thuê!';
      case 'ADMIN':
        return 'Sẵn sàng điều hành!';
      default:
        return 'Sẵn sàng tìm tổ ấm mới!';
    }
  }

  get successSubtitle(): string {
    switch (this.user?.role) {
      case 'OWNER':
        return `Chào ${this.successName}, bạn đã đăng nhập thành công. Cùng đăng tin cho thuê nhé.`;
      case 'ADMIN':
        return `Chào ${this.successName}, bạn đã đăng nhập thành công với quyền quản trị viên.`;
      default:
        return `Chào ${this.successName}, bạn đã đăng nhập thành công. Cùng khám phá nơi ở phù hợp nhé.`;
    }
  }
}
