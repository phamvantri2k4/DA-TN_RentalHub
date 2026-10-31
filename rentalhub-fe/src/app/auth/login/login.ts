import { ChangeDetectorRef, Component } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';

import { ApiError, LoginRequest } from '../../models/auth.model';
import { AuthService } from '../../services/auth.service';
import { ToastService } from '../../services/toast.service';
import { roleLandingRoute } from '../../utils/navigation/role-landing';

@Component({
  selector: 'app-login',
  imports: [FormsModule, RouterLink],
  templateUrl: './login.html',
  styleUrl: './login.css'
})
export class LoginComponent {
  loading = false;

  form = {
    identifier: '',
    password: ''
  };

  showPassword = false;

  fieldErrors: Record<string, string> = {};
  errorMessage = '';

  constructor(
    private auth: AuthService,
    private router: Router,
    private toast: ToastService,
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
          this.errorMessage = res.message || 'Không nhận được phản hồi.';
          this.cdr.markForCheck();
          return;
        }

        this.toast.show('Đăng nhập thành công.');
        void this.router.navigateByUrl(roleLandingRoute(res.data.user.role));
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
      errors['identifier'] = 'Tối đa 254 ký tự';

    if (!this.form.password) errors['password'] = 'Vui lòng nhập mật khẩu';
    else if (this.form.password.length < 8) errors['password'] = 'Mật khẩu tối thiểu 8 ký tự';

    this.fieldErrors = errors;
    return Object.keys(errors).length === 0;
  }

  private handleLoginError(err: HttpErrorResponse): void {
    if ((err.name as string) === 'TimeoutError') {
      this.errorMessage = 'Máy chủ không phản hồi.';
      return;
    }

    const body = err.error as ApiError | undefined;

    switch (body?.errorCode) {
      case 'VALIDATION_FAILED':
        for (const detail of body?.details ?? []) {
          this.fieldErrors[detail.field] = detail.message;
        }
        if (!body?.details?.length) {
          this.errorMessage = body?.message ?? 'Dữ liệu không hợp lệ';
        }
        break;
      case 'AUTH_ACCOUNT_NOT_FOUND':
        this.errorMessage = body?.message ?? 'Tài khoản không tồn tại.';
        break;
      case 'AUTH_PASSWORD_INCORRECT':
        this.errorMessage = body?.message ?? 'Mật khẩu không đúng.';
        break;
      case 'AUTH_INVALID_CREDENTIALS':
        this.errorMessage = body?.message ?? 'Thông tin đăng nhập không hợp lệ.';
        break;
      case 'AUTH_ACCOUNT_LOCKED':
        this.errorMessage = body?.message ?? 'Tài khoản đã bị khóa.';
        break;
      case 'AUTH_ACCOUNT_INACTIVE':
        this.errorMessage = body?.message ?? 'Tài khoản đã bị vô hiệu hóa.';
        break;
      default:
        this.errorMessage = body?.message ?? 'Có lỗi xảy ra, vui lòng thử lại';
    }
  }
}
