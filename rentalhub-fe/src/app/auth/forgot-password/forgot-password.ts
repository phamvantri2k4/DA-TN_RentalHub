import { ChangeDetectorRef, Component, HostListener, OnDestroy, ViewChild } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';

import { OtpVerifyComponent } from '../../components/otp-verify/otp-verify';
import { PageTransitionDirective } from '../../components/page-transition/page-transition';
import { PageTransitionService } from '../../services/page-transition.service';
import { StatusFeedbackService } from '../../services/status-feedback.service';
import { ApiError, ForgotPasswordRequest } from '../../models/auth.model';
import { AuthService } from '../../services/auth.service';
import { ResendCooldown } from '../../utils/form/resend-cooldown';
import { isValidEmail } from '../../utils/form/validators';

type ForgotStep = 'form' | 'otp' | 'reset' | 'success';

@Component({
  selector: 'app-forgot-password',
  imports: [FormsModule, RouterLink, OtpVerifyComponent, PageTransitionDirective],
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
  private readonly cooldown = new ResendCooldown(
    ForgotPasswordComponent.RESEND_COOLDOWN_SECONDS,
    () => this.cdr.markForCheck()
  );

  successInitials = '';

  constructor(
    private auth: AuthService,
    private router: Router,
    public transition: PageTransitionService,
    private feedback: StatusFeedbackService,
    private cdr: ChangeDetectorRef
  ) {}

  get resendCooldown(): number {
    return this.cooldown.seconds;
  }

  ngOnDestroy(): void {
    this.stopResendTimer();
  }

  @HostListener('window:popstate', ['$event'])
  onPopState(event: PopStateEvent): void {
    const state = event.state as { step?: ForgotStep } | null;
    if (state?.step) {
      if (state.step === 'form') {
        this.stopResendTimer();
        this.step = 'form';
      } else if (state.step === 'otp') {
        this.step = 'otp';
      } else if (state.step === 'reset') {
        this.step = 'reset';
      } else if (state.step === 'success') {
        this.step = 'success';
      }
      this.cdr.markForCheck();
    } else {
      this.stopResendTimer();
      this.step = 'form';
      this.cdr.markForCheck();
    }
  }

  private pushStepHistory(step: ForgotStep): void {
    if (typeof window !== 'undefined' && window.history) {
      window.history.pushState({ step }, '', '/auth/forgot-password');
    }
  }

  submitForm(): void {
    if (this.loading) return;
    this.errorMessage = '';
    this.fieldErrors = {};

    if (!this.validateForm()) return;

    this.loading = true;
    this.feedback.showLoading('Đang gửi mã xác thực...');
    const payload: ForgotPasswordRequest = { email: this.form.email.trim() };

    this.auth.forgotPassword(payload).subscribe({
      next: (res) => {
        this.loading = false;
        this.tempToken = res.data?.tempToken ?? '';
        this.feedback.showSuccess('Đã gửi mã xác thực!', 'Vui lòng kiểm tra email của bạn.', 1000);
        this.cdr.markForCheck();

        setTimeout(() => {
          this.openOtpStep();
          this.cdr.markForCheck();
        }, 1000);
      },
      error: (err: HttpErrorResponse) => {
        this.loading = false;
        this.handleRequestError(err);
        this.feedback.showError('Không thể gửi mã', this.errorMessage || this.fieldErrors['email']);
        this.cdr.markForCheck();
      }
    });
  }

  private validateForm(): boolean {
    const errors: Record<string, string> = {};
    const email = this.form.email.trim();

    if (!email) errors['email'] = 'Vui lòng nhập email';
    else if (email.length > 254) errors['email'] = 'Email không được vượt quá 254 ký tự';
    else if (!isValidEmail(email)) errors['email'] = 'Email không đúng định dạng';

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
    this.pushStepHistory('otp');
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
    this.feedback.showLoading('Đang kiểm tra mã xác thực...');
    this.otpError = '';
    this.otpNotice = '';

    this.auth.verifyResetOtp({ tempToken: this.tempToken, otpCode }).subscribe({
      next: () => {
        this.loading = false;
        this.otpCode = otpCode;
        this.stopResendTimer();
        this.errorMessage = '';
        this.fieldErrors = {};
        this.feedback.showSuccess('Xác thực thành công!', 'Tiến hành thiết lập mật khẩu mới...', 1000);
        this.cdr.markForCheck();

        setTimeout(() => {
          this.step = 'reset';
          this.pushStepHistory('reset');
          this.cdr.markForCheck();
        }, 1000);
      },
      error: (err: HttpErrorResponse) => {
        this.loading = false;
        this.handleVerifyError(err);
        this.feedback.showError('Xác thực thất bại', this.otpError);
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
    this.feedback.showLoading('Đang gửi lại mã xác thực...');
    this.otpError = '';
    this.otpNotice = '';

    this.auth.resendResetOtp({ email: this.form.email.trim() }).subscribe({
      next: (res) => {
        this.loading = false;
        this.tempToken = res.data?.tempToken ?? this.tempToken;
        this.otpNotice = 'Mã xác thực mới đã được gửi đến email của bạn.';
        this.feedback.showSuccess('Đã gửi lại mã mới!', 'Vui lòng kiểm tra hộp thư đến.', 1000);
        this.startResendCooldown();
        this.otpPanel?.clearInput(true);
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.loading = false;
        this.handleResendError(err);
        this.feedback.showError('Gửi lại thất bại', this.otpError);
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
    this.feedback.showLoading('Đang cập nhật mật khẩu...');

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
          this.feedback.showSuccess('Đặt lại mật khẩu thành công!', 'Mật khẩu đã được cập nhật.', 1200);
          this.cdr.markForCheck();

          setTimeout(() => {
            this.step = 'success';
            this.pushStepHistory('success');
            this.cdr.markForCheck();
          }, 1200);
        },
        error: (err: HttpErrorResponse) => {
          this.loading = false;
          this.handleResetError(err);
          this.feedback.showError(
            'Đặt lại mật khẩu thất bại',
            this.errorMessage || this.fieldErrors['password'] || this.fieldErrors['confirmPassword']
          );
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
    this.cooldown.start();
  }

  private stopResendTimer(): void {
    this.cooldown.stop();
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
    void this.transition.navigateWithTransition('/auth/login');
  }
}
