import { ChangeDetectorRef, Component, OnDestroy, ViewChild } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';

import { OtpVerifyComponent } from '../../components/otp-verify/otp-verify';
import { ApiError, RegisterRequest } from '../../models/auth.model';
import { AuthService } from '../../services/auth.service';
import { ToastService } from '../../services/toast.service';
import { StatusFeedbackService } from '../../services/status-feedback.service';
import { ResendCooldown } from '../../utils/form/resend-cooldown';
import { isValidEmail, isValidPhone } from '../../utils/form/validators';

import { PageTransitionDirective } from '../../components/page-transition/page-transition';
import { PageTransitionService } from '../../services/page-transition.service';

type RegisterStep = 'form' | 'otp';
type RoleChoice = 'RENTER' | 'OWNER';

@Component({
  selector: 'app-register',
  imports: [FormsModule, RouterLink, OtpVerifyComponent, PageTransitionDirective],
  templateUrl: './register.html',
  styleUrl: './register.css'
})
export class RegisterComponent implements OnDestroy {
  private static readonly RESEND_COOLDOWN_SECONDS = 45;

  step: RegisterStep = 'form';
  loading = false;

  form = {
    fullName: '',
    username: '',
    email: '',
    phone: '',
    password: '',
    confirmPassword: '',
    role: 'RENTER' as RoleChoice
  };

  showPassword = false;
  showConfirmPassword = false;

  fieldErrors: Record<string, string> = {};
  errorMessage = '';

  @ViewChild(OtpVerifyComponent) private otpPanel?: OtpVerifyComponent;
  tempToken = '';
  otpError = '';
  otpNotice = '';
  sessionDead = false;
  private readonly cooldown = new ResendCooldown(
    RegisterComponent.RESEND_COOLDOWN_SECONDS,
    () => this.cdr.markForCheck()
  );

  constructor(
    private auth: AuthService,
    private router: Router,
    private toast: ToastService,
    private feedback: StatusFeedbackService,
    public transition: PageTransitionService,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnDestroy(): void {
    this.stopResendTimer();
  }

  selectRole(role: RoleChoice): void {
    this.form.role = role;
  }

  submitForm(): void {
    if (this.loading) return;
    this.errorMessage = '';
    this.fieldErrors = {};

    if (!this.validateForm()) return;

    this.loading = true;
    this.feedback.showLoading('Đang xử lý thông tin...');

    const payload: RegisterRequest = {
      username: this.form.username.trim(),
      password: this.form.password,
      fullName: this.form.fullName.trim(),
      email: this.form.email.trim(),
      phone: this.form.phone.trim() || undefined,
      role: this.form.role
    };

    this.auth.register(payload).subscribe({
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
        this.handleRegisterError(err);
        this.feedback.showError('Đăng ký không thành công', this.errorMessage);
        this.cdr.markForCheck();
      }
    });
  }

  private validateForm(): boolean {
    const errors: Record<string, string> = {};
    const fullName = this.form.fullName.trim();
    const username = this.form.username.trim();
    const email = this.form.email.trim();
    const phone = this.form.phone.trim();

    if (!fullName) errors['fullName'] = 'Vui lòng nhập họ tên';
    else if (fullName.length > 150) errors['fullName'] = 'Họ tên tối đa 150 ký tự';

    if (!username) errors['username'] = 'Vui lòng nhập tên đăng nhập';
    else if (username.length < 3 || username.length > 100)
      errors['username'] = 'Tên đăng nhập từ 3-100 ký tự';

    if (!email) errors['email'] = 'Vui lòng nhập email';
    else if (!isValidEmail(email)) errors['email'] = 'Email không đúng định dạng';

    if (phone && !isValidPhone(phone)) errors['phone'] = 'Số điện thoại 10-15 chữ số';

    if (!this.form.password) errors['password'] = 'Vui lòng nhập mật khẩu';
    else if (this.form.password.length < 8) errors['password'] = 'Mật khẩu tối thiểu 8 ký tự';

    if (!this.form.confirmPassword) errors['confirmPassword'] = 'Vui lòng xác nhận mật khẩu';
    else if (this.form.confirmPassword !== this.form.password)
      errors['confirmPassword'] = 'Mật khẩu xác nhận không khớp';

    this.fieldErrors = errors;
    return Object.keys(errors).length === 0;
  }

  private handleRegisterError(err: HttpErrorResponse): void {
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
      case 'AUTH_USERNAME_EXISTS':
        this.fieldErrors['username'] = body?.message ?? 'Tên đăng nhập đã tồn tại.';
        break;
      case 'AUTH_EMAIL_EXISTS':
        this.fieldErrors['email'] = body?.message ?? 'Email đã được đăng ký.';
        break;
      case 'AUTH_PHONE_EXISTS':
        this.fieldErrors['phone'] = body?.message ?? 'Số điện thoại đã được đăng ký.';
        break;
      case 'AUTH_PASSWORD_TOO_LONG':
        this.fieldErrors['password'] = body?.message ?? 'Mật khẩu quá dài (tối đa 72 bytes).';
        break;
      case 'AUTH_EMAIL_UNDELIVERABLE':
        this.fieldErrors['email'] = body?.message ?? 'Email không thể nhận thư.';
        break;
      case 'AUTH_EMAIL_SEND_FAILED':
      case 'AUTH_OTP_GENERATION_FAILED':
        this.errorMessage = body?.message ?? 'Không gửi được email xác minh.';
        break;
      case 'REGISTRATION_CONFLICT':
        this.errorMessage = body?.message ?? 'Thông tin đăng ký đã được sử dụng.';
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
    this.feedback.showLoading('Đang kiểm tra mã OTP...');
    this.otpError = '';
    this.otpNotice = '';

    this.auth.verifyRegistrationOtp({ tempToken: this.tempToken, otpCode }).subscribe({
      next: () => {
        this.loading = false;
        this.stopResendTimer();
        this.feedback.showSuccess('Đăng ký tài khoản thành công!', 'Đang chuyển đến trang đăng nhập...', 1200);
        this.cdr.markForCheck();

        setTimeout(() => {
          this.toast.show('Đăng ký thành công.');
          void this.transition.navigateWithTransition('/auth/login');
        }, 1200);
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
      this.otpError = 'Máy chủ không phản hồi.';
      return;
    }

    const body = err.error as ApiError | undefined;

    switch (body?.errorCode) {
      case 'AUTH_OTP_INCORRECT':
        this.otpError = body?.message ?? 'OTP không đúng.';
        this.otpPanel?.clearInput(true);
        break;
      case 'AUTH_OTP_EXPIRED':
        this.otpError = body?.message ?? 'OTP đã hết hạn. Vui lòng đăng ký lại.';
        this.sessionDead = true;
        this.stopResendTimer();
        break;
      case 'AUTH_OTP_MAX_ATTEMPTS':
      case 'AUTH_OTP_SESSION_INVALID':
        this.otpError = body?.message ?? 'Phiên xác minh đã hết hiệu lực.';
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

  resendOtp(): void {
    if (this.loading || this.resendCooldown > 0 || this.sessionDead) return;

    this.loading = true;
    this.otpError = '';
    this.otpNotice = '';

    this.auth.resendRegistrationOtp({ email: this.form.email.trim() }).subscribe({
      next: (res) => {
        this.loading = false;
        this.tempToken = res.data?.tempToken ?? this.tempToken;
        this.otpNotice = 'Đã gửi mã mới.';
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
      this.otpError = 'Máy chủ không phản hồi.';
      return;
    }

    const body = err.error as ApiError | undefined;

    switch (body?.errorCode) {
      case 'AUTH_OTP_SESSION_NOT_FOUND':
        this.otpError = body?.message ?? 'Không tìm thấy phiên đăng ký.';
        this.sessionDead = true;
        this.stopResendTimer();
        break;
      case 'AUTH_EMAIL_SEND_FAILED':
      case 'AUTH_OTP_GENERATION_FAILED':
        this.otpError = body?.message ?? 'Không gửi được email xác minh.';
        break;
      default:
        this.otpError = body?.message ?? 'Có lỗi xảy ra, vui lòng thử lại';
    }
  }

  private startResendCooldown(): void {
    this.cooldown.start();
  }

  private stopResendTimer(): void {
    this.cooldown.stop();
  }

  get resendCooldown(): number {
    return this.cooldown.seconds;
  }
}
