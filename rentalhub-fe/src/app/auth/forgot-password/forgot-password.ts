import { ChangeDetectorRef, Component, OnDestroy, ViewChild } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';

import { OtpVerifyComponent } from '../../components/otp-verify/otp-verify';
import { ApiError, ForgotPasswordRequest } from '../../models/auth.model';
import { AuthService } from '../../services/auth.service';

type ForgotStep = 'form' | 'otp' | 'reset' | 'success';

@Component({
  selector: 'app-forgot-password',
  imports: [FormsModule, RouterLink, OtpVerifyComponent],
  templateUrl: './forgot-password.html',
  styleUrl: './forgot-password.css'
})
export class ForgotPasswordComponent implements OnDestroy {
  private static readonly RESEND_COOLDOWN_SECONDS = 45;

  step: ForgotStep = 'form';
  loading = false;

  form = {
    email: '',
    password: '',
    confirmPassword: ''
  };

  showPassword = false;
  showConfirmPassword = false;

  fieldErrors: Record<string, string> = {};
  errorMessage = '';

  @ViewChild(OtpVerifyComponent) private otpPanel?: OtpVerifyComponent;
  tempToken = '';
  otpCode = '';
  otpError = '';
  otpNotice = '';
  sessionDead = false;
  resendCooldown = 0;
  private resendTimer?: ReturnType<typeof setInterval>;

  successInitials = '';

  constructor(
    private auth: AuthService,
    private router: Router,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnDestroy(): void {
    this.stopResendTimer();
  }

  submitForm(): void {
    if (this.loading) return;
    this.errorMessage = '';
    this.fieldErrors = {};

    if (!this.validateForm()) return;

    this.loading = true;
    const payload: ForgotPasswordRequest = { email: this.form.email.trim() };

    this.auth.forgotPassword(payload).subscribe({
      next: (res) => {
        this.loading = false;
        this.tempToken = res.data?.tempToken ?? '';
        this.openOtpStep();
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.loading = false;
        this.handleRequestError(err);
        this.cdr.markForCheck();
      }
    });
  }

  private validateForm(): boolean {
    const errors: Record<string, string> = {};
    const email = this.form.email.trim();

    if (!email) errors['email'] = 'Vui lòng nhập email';
    else if (email.length > 254) errors['email'] = 'Email không được vượt quá 254 ký tự';
    else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) errors['email'] = 'Email không đúng định dạng';

    this.fieldErrors = errors;
    return Object.keys(errors).length === 0;
  }

  private handleRequestError(err: HttpErrorResponse): void {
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
      case 'AUTH_EMAIL_NOT_FOUND':
        this.fieldErrors['email'] = body?.message ?? 'Email chưa được đăng ký trong hệ thống.';
        break;
      case 'AUTH_EMAIL_UNDELIVERABLE':
        this.fieldErrors['email'] =
          body?.message ?? 'Email không tồn tại hoặc không thể nhận thư. Vui lòng kiểm tra lại địa chỉ email.';
        break;
      case 'AUTH_EMAIL_SEND_FAILED':
      case 'AUTH_OTP_GENERATION_FAILED':
        this.errorMessage = body?.message ?? 'Không gửi được email xác thực. Vui lòng thử lại sau.';
        break;
      default:
        this.errorMessage = body?.message ?? 'Có lỗi xảy ra, vui lòng thử lại';
    }
  }

  private openOtpStep(): void {
    this.step = 'otp';
    this.otpError = '';
    this.otpNotice = '';
    this.sessionDead = false;
    this.startResendCooldown();
  }

  backToForm(): void {
    this.stopResendTimer();
    this.step = 'form';
    this.otpError = '';
    this.otpNotice = '';
    this.sessionDead = false;
    this.loading = false;
  }

  verifyOtp(otpCode: string): void {
    if (this.loading) return;

    this.loading = true;
    this.otpError = '';
    this.otpNotice = '';

    this.auth.verifyResetOtp({ tempToken: this.tempToken, otpCode }).subscribe({
      next: () => {
        this.loading = false;
        this.otpCode = otpCode;
        this.stopResendTimer();
        this.errorMessage = '';
        this.fieldErrors = {};
        this.step = 'reset';
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.loading = false;
        this.handleVerifyError(err);
        this.cdr.markForCheck();
      }
    });
  }

  private handleVerifyError(err: HttpErrorResponse): void {
    if ((err.name as string) === 'TimeoutError') {
      this.otpError = 'Máy chủ không phản hồi. Vui lòng thử lại sau.';
      return;
    }

    const body = err.error as ApiError | undefined;

    switch (body?.errorCode) {
      case 'AUTH_OTP_INCORRECT':
        this.otpError = body?.message ?? 'Mã xác thực không đúng. Vui lòng thử lại.';
        this.otpPanel?.clearInput(true);
        break;
      case 'AUTH_OTP_EXPIRED':
        this.otpError = body?.message ?? 'Mã xác thực đã hết hạn.';
        this.otpNotice = 'Bạn có thể bấm "Gửi lại" để nhận mã mới.';
        this.stopResendTimer();
        break;
      case 'AUTH_OTP_MAX_ATTEMPTS':
      case 'AUTH_OTP_SESSION_INVALID':
        this.otpError = body?.message ?? 'Phiên đặt lại mật khẩu đã hết hiệu lực, vui lòng nhập lại email.';
        this.sessionDead = true;
        this.stopResendTimer();
        break;
      case 'VALIDATION_FAILED':
        this.otpError =
          (body?.details ?? []).map((detail) => detail.message).join(' ') ||
          body?.message ||
          'Dữ liệu không hợp lệ';
        break;
      default:
        this.otpError = body?.message ?? 'Có lỗi xảy ra, vui lòng thử lại';
    }
  }

  backToOtp(): void {
    this.step = 'otp';
    this.loading = false;
    this.errorMessage = '';
    this.fieldErrors = {};
  }

  resendOtp(): void {
    if (this.loading || this.resendCooldown > 0 || this.sessionDead) return;

    this.loading = true;
    this.otpError = '';
    this.otpNotice = '';

    this.auth.resendResetOtp({ email: this.form.email.trim() }).subscribe({
      next: (res) => {
        this.loading = false;
        this.tempToken = res.data?.tempToken ?? this.tempToken;
        this.otpNotice = 'Mã xác thực mới đã được gửi đến email của bạn.';
        this.startResendCooldown();
        this.otpPanel?.clearInput(true);
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.loading = false;
        this.handleResendError(err);
        this.cdr.markForCheck();
      }
    });
  }

  private handleResendError(err: HttpErrorResponse): void {
    if ((err.name as string) === 'TimeoutError') {
      this.otpError = 'Máy chủ không phản hồi. Vui lòng thử lại sau.';
      return;
    }

    const body = err.error as ApiError | undefined;

    switch (body?.errorCode) {
      case 'AUTH_OTP_SESSION_NOT_FOUND':
        this.otpError = body?.message ?? 'Không tìm thấy phiên đặt lại mật khẩu cho email này. Vui lòng nhập lại email.';
        this.sessionDead = true;
        this.stopResendTimer();
        break;
      case 'AUTH_EMAIL_SEND_FAILED':
      case 'AUTH_OTP_GENERATION_FAILED':
        this.otpError = body?.message ?? 'Không gửi được email xác thực. Vui lòng thử lại sau.';
        break;
      default:
        this.otpError = body?.message ?? 'Có lỗi xảy ra, vui lòng thử lại';
    }
  }

  submitReset(): void {
    if (this.loading) return;
    this.errorMessage = '';
    this.fieldErrors = {};

    if (!this.validateResetForm()) return;

    this.loading = true;

    this.auth
      .resetPassword({
        tempToken: this.tempToken,
        otpCode: this.otpCode,
        newPassword: this.form.password
      })
      .subscribe({
        next: () => {
          this.loading = false;
          this.prepareSuccessInfo();
          this.step = 'success';
          this.cdr.markForCheck();
        },
        error: (err: HttpErrorResponse) => {
          this.loading = false;
          this.handleResetError(err);
          this.cdr.markForCheck();
        }
      });
  }

  private validateResetForm(): boolean {
    const errors: Record<string, string> = {};

    if (!this.form.password) errors['password'] = 'Vui lòng nhập mật khẩu mới';
    else if (this.form.password.length < 8) errors['password'] = 'Mật khẩu phải có tối thiểu 8 ký tự';
    else if (this.form.password.length > 72) errors['password'] = 'Mật khẩu không được vượt quá 72 ký tự';

    if (!this.form.confirmPassword) errors['confirmPassword'] = 'Vui lòng xác nhận mật khẩu mới';
    else if (this.form.confirmPassword !== this.form.password)
      errors['confirmPassword'] = 'Mật khẩu xác nhận không khớp';

    this.fieldErrors = errors;
    return Object.keys(errors).length === 0;
  }

  private handleResetError(err: HttpErrorResponse): void {
    if ((err.name as string) === 'TimeoutError') {
      this.errorMessage = 'Máy chủ không phản hồi. Vui lòng thử lại sau.';
      return;
    }

    const body = err.error as ApiError | undefined;

    switch (body?.errorCode) {
      case 'VALIDATION_FAILED':
        for (const detail of body?.details ?? []) {
          const field = detail.field === 'newPassword' ? 'password' : detail.field;
          if (field === 'password' || field === 'confirmPassword') this.fieldErrors[field] = detail.message;
          else this.errorMessage = detail.message;
        }
        if (!body?.details?.length) {
          this.errorMessage = body?.message ?? 'Dữ liệu đầu vào không hợp lệ';
        }
        break;
      case 'AUTH_PASSWORD_TOO_LONG':
        this.fieldErrors['password'] = body?.message ?? 'Mật khẩu quá dài, vui lòng chọn mật khẩu ngắn hơn';
        break;
      case 'AUTH_OTP_SESSION_INVALID':
      case 'AUTH_OTP_EXPIRED':
      case 'AUTH_OTP_MAX_ATTEMPTS':
        this.errorMessage = body?.message ?? 'Phiên đặt lại mật khẩu đã hết hiệu lực. Vui lòng gửi lại yêu cầu.';
        this.otpError = this.errorMessage;
        this.sessionDead = true;
        break;
      default:
        this.errorMessage = body?.message ?? 'Có lỗi xảy ra, vui lòng thử lại';
    }
  }

  private startResendCooldown(): void {
    this.stopResendTimer();
    this.resendCooldown = ForgotPasswordComponent.RESEND_COOLDOWN_SECONDS;
    this.resendTimer = setInterval(() => {
      this.resendCooldown -= 1;
      if (this.resendCooldown <= 0) this.stopResendTimer();
      this.cdr.markForCheck();
    }, 1000);
  }

  private stopResendTimer(): void {
    if (this.resendTimer) {
      clearInterval(this.resendTimer);
      this.resendTimer = undefined;
    }
    this.resendCooldown = 0;
  }

  private prepareSuccessInfo(): void {
    const local = this.form.email.trim().split('@')[0] ?? '';
    const words = local.split(/[._-]+/).filter(Boolean);
    const initials =
      words.length === 0
        ? ''
        : words.length === 1
          ? words[0].slice(0, 2)
          : words[0].charAt(0) + words[1].charAt(0);
    this.successInitials = initials.toUpperCase();
  }

  goLogin(): void {
    this.router.navigate(['/auth/login']);
  }
}
