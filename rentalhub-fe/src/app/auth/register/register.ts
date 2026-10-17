import { ChangeDetectorRef, Component, OnDestroy, ViewChild } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';

import { OtpVerifyComponent } from '../../components/otp-verify/otp-verify';
import { ApiError, RegisterRequest } from '../../models/auth.model';
import { AuthService } from '../../services/auth.service';

type RegisterStep = 'form' | 'otp' | 'success';
type RoleChoice = 'RENTER' | 'OWNER';

@Component({
  selector: 'app-register',
  imports: [FormsModule, RouterLink, OtpVerifyComponent],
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
  resendCooldown = 0;
  private resendTimer?: ReturnType<typeof setInterval>;

  successName = '';
  successInitials = '';

  constructor(
    private auth: AuthService,
    private router: Router,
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
        this.prepareSuccessInfo();
        this.openOtpStep();
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.loading = false;
        this.handleRegisterError(err);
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

    if (!fullName) errors['fullName'] = 'Vui lòng nhập họ và tên';
    else if (fullName.length > 150) errors['fullName'] = 'Họ và tên không được vượt quá 150 ký tự';

    if (!username) errors['username'] = 'Vui lòng nhập tên đăng nhập';
    else if (username.length < 3 || username.length > 100)
      errors['username'] = 'Tên đăng nhập phải từ 3 đến 100 ký tự';

    if (!email) errors['email'] = 'Vui lòng nhập email';
    else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) errors['email'] = 'Email không đúng định dạng';

    if (phone && !/^[0-9]{10,15}$/.test(phone)) errors['phone'] = 'Số điện thoại phải gồm 10 đến 15 chữ số';

    if (!this.form.password) errors['password'] = 'Vui lòng nhập mật khẩu';
    else if (this.form.password.length < 8) errors['password'] = 'Mật khẩu phải có tối thiểu 8 ký tự';

    if (!this.form.confirmPassword) errors['confirmPassword'] = 'Vui lòng xác nhận mật khẩu';
    else if (this.form.confirmPassword !== this.form.password)
      errors['confirmPassword'] = 'Mật khẩu xác nhận không khớp';

    this.fieldErrors = errors;
    return Object.keys(errors).length === 0;
  }

  private handleRegisterError(err: HttpErrorResponse): void {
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
      case 'AUTH_USERNAME_EXISTS':
        this.fieldErrors['username'] = body?.message ?? 'Tên đăng nhập đã tồn tại';
        break;
      case 'AUTH_EMAIL_EXISTS':
        this.fieldErrors['email'] = body?.message ?? 'Email đã tồn tại';
        break;
      case 'AUTH_PHONE_EXISTS':
        this.errorMessage = body?.message ?? 'Số điện thoại đã tồn tại';
        break;
      case 'AUTH_PASSWORD_TOO_LONG':
        this.fieldErrors['password'] = body?.message ?? 'Mật khẩu quá dài, vui lòng chọn mật khẩu ngắn hơn';
        break;
      case 'AUTH_EMAIL_UNDELIVERABLE':
        this.fieldErrors['email'] =
          body?.message ?? 'Email không tồn tại hoặc không thể nhận thư. Vui lòng kiểm tra lại địa chỉ email.';
        break;
      case 'AUTH_EMAIL_SEND_FAILED':
      case 'AUTH_OTP_GENERATION_FAILED':
        this.errorMessage = body?.message ?? 'Không gửi được email xác minh. Vui lòng thử lại sau.';
        break;
      case 'REGISTRATION_CONFLICT':
        this.errorMessage = body?.message ?? 'Username, email hoặc số điện thoại đã được sử dụng';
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

    this.auth.verifyRegistrationOtp({ tempToken: this.tempToken, otpCode }).subscribe({
      next: () => {
        this.loading = false;
        this.stopResendTimer();
        this.step = 'success';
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
        this.otpError = body?.message ?? 'OTP không đúng. Vui lòng thử lại.';
        this.otpPanel?.clearInput(true);
        break;
      case 'AUTH_OTP_EXPIRED':
        this.otpError = body?.message ?? 'OTP đã hết hạn.';
        this.otpNotice = 'Bạn có thể bấm "Gửi lại" để nhận mã mới.';
        this.stopResendTimer();
        break;
      case 'AUTH_OTP_MAX_ATTEMPTS':
      case 'AUTH_OTP_SESSION_INVALID':
        this.otpError = body?.message ?? 'Phiên xác minh đã hết hiệu lực, vui lòng đăng ký lại.';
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
        this.otpError = body?.message ?? 'Không tìm thấy phiên đăng ký cho email này. Vui lòng đăng ký lại.';
        this.sessionDead = true;
        this.stopResendTimer();
        break;
      case 'AUTH_EMAIL_SEND_FAILED':
      case 'AUTH_OTP_GENERATION_FAILED':
        this.otpError = body?.message ?? 'Không gửi được email xác minh. Vui lòng thử lại sau.';
        break;
      default:
        this.otpError = body?.message ?? 'Có lỗi xảy ra, vui lòng thử lại';
    }
  }

  private startResendCooldown(): void {
    this.stopResendTimer();
    this.resendCooldown = RegisterComponent.RESEND_COOLDOWN_SECONDS;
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
    const parts = this.form.fullName.trim().split(/\s+/).filter(Boolean);
    const givenName = parts.length > 1 ? parts.slice(1).join(' ') : (parts[0] ?? '');
    this.successName = givenName || this.form.fullName.trim();

    const words = givenName.split(/\s+/).filter(Boolean);
    const initials =
      words.length === 0
        ? ''
        : words.length === 1
          ? words[0].charAt(0)
          : words[0].charAt(0) + words[words.length - 1].charAt(0);
    this.successInitials = initials.toUpperCase();
  }

  get roleLabel(): string {
    return this.form.role === 'OWNER' ? 'Chủ cho thuê' : 'Người thuê';
  }

  get successTitle(): string {
    return this.form.role === 'OWNER' ? 'Sẵn sàng đón người thuê!' : 'Sẵn sàng tìm tổ ấm mới!';
  }

  get successSubtitle(): string {
    return this.form.role === 'OWNER'
      ? `Chào ${this.successName}, tài khoản chủ cho thuê của bạn đã được tạo thành công. Cùng đăng tin cho thuê nhé.`
      : `Chào ${this.successName}, tài khoản của bạn đã được tạo thành công. Cùng khám phá nơi ở phù hợp nhé.`;
  }

  get successCta(): string {
    return this.form.role === 'OWNER' ? 'Đăng tin cho thuê' : 'Tìm nhà phù hợp';
  }

  get successNote(): string {
    return this.form.role === 'OWNER'
      ? 'Tạo tin đăng để tiếp cận người thuê phù hợp.'
      : 'Chọn khu vực và ngân sách để tìm nhà theo nhu cầu của bạn.';
  }

  goHome(): void {
    this.resetFlow();
    this.router.navigate(['/']);
  }

  private resetFlow(): void {
    this.stopResendTimer();
    this.step = 'form';
    this.loading = false;
    this.errorMessage = '';
    this.fieldErrors = {};
    this.otpError = '';
    this.otpNotice = '';
    this.tempToken = '';
    this.sessionDead = false;
    this.showPassword = false;
    this.showConfirmPassword = false;
    this.successName = '';
    this.successInitials = '';
    this.form = {
      fullName: '',
      username: '',
      email: '',
      phone: '',
      password: '',
      confirmPassword: '',
      role: 'RENTER'
    };
  }
}
