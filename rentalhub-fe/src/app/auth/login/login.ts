import { ChangeDetectorRef, Component, OnDestroy } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';

import { ApiError, LoginRequest } from '../../models/auth.model';
import { AuthService } from '../../services/auth.service';
import { ToastService } from '../../services/toast.service';
import { roleLandingRoute } from '../../utils/navigation/role-landing';

import { PageTransitionDirective } from '../../components/page-transition/page-transition';
import { PageTransitionService } from '../../services/page-transition.service';
import { StatusFeedbackService } from '../../services/status-feedback.service';

@Component({
  selector: 'app-login',
  imports: [FormsModule, RouterLink, PageTransitionDirective],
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
    private feedback: StatusFeedbackService,
    public transition: PageTransitionService,
    private cdr: ChangeDetectorRef
  ) {}

  submitForm(): void {
    if (this.loading) return;
    this.errorMessage = '';
    this.fieldErrors = {};

    if (!this.validateForm()) return;

    this.loading = true;
    this.feedback.showLoading('Đang xác thực thông tin...');

    const payload: LoginRequest = {
      identifier: this.form.identifier.trim(),
      password: this.form.password
    };

    this.auth.login(payload).subscribe({
      next: (res) => {
        const authData = res.data;
        if (!authData) {
          this.loading = false;
          this.errorMessage = res.message || 'Không nhận được phản hồi.';
          this.feedback.showError('Đăng nhập thất bại', this.errorMessage);
          this.cdr.markForCheck();
          return;
        }

        this.loading = false;
        this.feedback.showSuccess('Đăng nhập thành công!', 'Đang chuyển hướng vào hệ thống...', 1100);
        this.cdr.markForCheck();

        const landingUrl = roleLandingRoute(authData.user.role);
        setTimeout(() => {
          this.toast.show('Đăng nhập thành công.');
          void this.router.navigateByUrl(landingUrl);
        }, 1100);
      },
      error: (err: HttpErrorResponse) => {
        this.loading = false;
        this.handleLoginError(err);
        this.feedback.showError('Đăng nhập thất bại', this.errorMessage);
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
