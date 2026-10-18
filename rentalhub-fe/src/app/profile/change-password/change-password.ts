import { ChangeDetectorRef, Component, OnDestroy, OnInit, ViewChild } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';

import { AvatarComponent } from '../../components/avatar/avatar';
import { OtpVerifyComponent } from '../../components/otp-verify/otp-verify';
import { TopbarComponent } from '../../components/topbar/topbar';
import { ApiError, UserProfile } from '../../models/auth.model';
import { AuthService } from '../../services/auth.service';
import { ResendCooldown } from '../../utils/form/resend-cooldown';
import { sessionErrorMessage } from '../../utils/http/api-error';

type ChangePasswordStep = 'form' | 'otp' | 'done';

@Component({
  selector: 'app-change-password',
  imports: [FormsModule, RouterLink, AvatarComponent, OtpVerifyComponent, TopbarComponent],
  templateUrl: './change-password.html',
  styleUrl: './change-password.css'
})
export class ChangePasswordComponent implements OnInit, OnDestroy {
  private static readonly RESEND_COOLDOWN_SECONDS = 45;

  step: ChangePasswordStep = 'form';
  sessionUser: UserProfile | null = null;

  form = {
    currentPassword: '',
    newPassword: '',
    confirmPassword: ''
  };

  showCurrentPassword = false;
  showNewPassword = false;
  showConfirmPassword = false;

  saving = false;
  errorMessage = '';
  fieldErrors: Record<string, string> = {};

  @ViewChild(OtpVerifyComponent) private otpPanel?: OtpVerifyComponent;
  private readonly cooldown = new ResendCooldown(
    ChangePasswordComponent.RESEND_COOLDOWN_SECONDS,
    () => this.cdr.markForCheck()
  );
  tempToken = '';
  otpError = '';
  otpNotice = '';
  sessionDead = false;

  constructor(
    private auth: AuthService,
    private router: Router,
    private cdr: ChangeDetectorRef
  ) {}

  get resendCooldown(): number {
    return this.cooldown.seconds;
  }

  ngOnInit(): void {
    this.sessionUser = this.auth.getSession()?.user ?? null;

    if (!this.sessionUser) {
      void this.router.navigate(['/auth/login']);
    }
  }

  ngOnDestroy(): void {
    this.cooldown.stop();
  }

  submit(): void {
    if (this.saving || this.step !== 'form') return;

    this.errorMessage = '';
    this.fieldErrors = {};

    if (!this.validateForm()) return;

    this.saving = true;

    this.auth
      .changePassword({
        currentPassword: this.form.currentPassword,
        newPassword: this.form.newPassword
      })
      .subscribe({
        next: (res) => {
          this.saving = false;

          const tempToken = res.data?.tempToken;
          if (!tempToken) {
            this.errorMessage = 'Máy chủ không trả về phiên xác thực. Vui lòng thử lại.';
            this.cdr.markForCheck();
            return;
          }

          this.openOtpStep(tempToken);
          this.cdr.markForCheck();
        },
        error: (err: HttpErrorResponse) => {
          this.saving = false;
          this.handleRequestError(err);
          this.cdr.markForCheck();
        }
      });
  }

  verifyOtp(otpCode: string): void {
    if (this.saving || this.step !== 'otp') return;

    this.saving = true;
    this.otpError = '';
    this.otpNotice = '';

    this.auth.verifyChangePasswordOtp({ tempToken: this.tempToken, otpCode }).subscribe({
      next: () => {
        this.saving = false;
        this.cooldown.stop();
        this.step = 'done';
        this.auth.clearSession();
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.saving = false;
        this.handleVerifyError(err);
        this.cdr.markForCheck();
      }
    });
  }

  resendOtp(): void {
    if (this.saving || this.cooldown.active || this.sessionDead) return;

    this.saving = true;
    this.otpError = '';
    this.otpNotice = '';

    this.auth.resendChangePasswordOtp().subscribe({
      next: (res) => {
        this.saving = false;
        this.tempToken = res.data?.tempToken ?? this.tempToken;
        this.otpNotice = 'Mã xác thực mới đã được gửi đến email của bạn.';
        this.cooldown.start();
        this.otpPanel?.clearInput(true);
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.saving = false;
        this.handleResendError(err);
        this.cdr.markForCheck();
      }
    });
  }

  backToForm(): void {
    this.cooldown.stop();
    this.step = 'form';
    this.tempToken = '';
    this.otpError = '';
    this.otpNotice = '';
    this.sessionDead = false;
  }

  cancel(): void {
    if (this.saving) return;
    void this.router.navigate(['/profile']);
  }

  goLogin(): void {
    void this.router.navigate(['/auth/login']);
  }

  onNewPasswordChange(value: string): void {
    this.form.newPassword = value;
    this.syncConfirmError();
  }

  onConfirmPasswordChange(value: string): void {
    this.form.confirmPassword = value;
    this.syncConfirmError();
  }

  private syncConfirmError(): void {
    const mismatch =
      this.form.newPassword !== '' &&
      this.form.confirmPassword !== '' &&
      this.form.newPassword !== this.form.confirmPassword;

    if (mismatch) {
      this.fieldErrors['confirmPassword'] = 'Mật khẩu xác nhận không khớp';
      return;
    }

    if (this.fieldErrors['confirmPassword'] === 'Mật khẩu xác nhận không khớp') {
      delete this.fieldErrors['confirmPassword'];
    }
  }

  private validateForm(): boolean {
    const errors: Record<string, string> = {};

    if (!this.form.currentPassword) errors['currentPassword'] = 'Vui lòng nhập mật khẩu hiện tại';

    if (!this.form.newPassword) errors['newPassword'] = 'Vui lòng nhập mật khẩu mới';
    else if (this.form.newPassword.length < 8) errors['newPassword'] = 'Mật khẩu phải có tối thiểu 8 ký tự';
    else if (this.form.newPassword.length > 72) errors['newPassword'] = 'Mật khẩu không được vượt quá 72 ký tự';
    else if (this.form.newPassword === this.form.currentPassword)
      errors['newPassword'] = 'Mật khẩu mới không được trùng với mật khẩu hiện tại';

    if (!this.form.confirmPassword) errors['confirmPassword'] = 'Vui lòng xác nhận mật khẩu mới';
    else if (this.form.confirmPassword !== this.form.newPassword)
      errors['confirmPassword'] = 'Mật khẩu xác nhận không khớp';

    this.fieldErrors = errors;
    return Object.keys(errors).length === 0;
  }

  private openOtpStep(tempToken: string): void {
    this.step = 'otp';
    this.tempToken = tempToken;
    this.otpError = '';
    this.otpNotice = '';
    this.sessionDead = false;
    this.cooldown.start();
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
          if (detail.field === 'currentPassword' || detail.field === 'newPassword') {
            this.fieldErrors[detail.field] = detail.message;
          } else {
            this.errorMessage = detail.message;
          }
        }
        if (!body?.details?.length) {
          this.errorMessage = body?.message ?? 'Dữ liệu đầu vào không hợp lệ';
        }
        break;
      case 'AUTH_PASSWORD_INCORRECT':
        this.fieldErrors['currentPassword'] = body?.message ?? 'Mật khẩu hiện tại không đúng';
        break;
      case 'AUTH_PASSWORD_UNCHANGED':
        this.fieldErrors['newPassword'] = body?.message ?? 'Mật khẩu mới không được trùng với mật khẩu hiện tại';
        break;
      case 'AUTH_PASSWORD_TOO_LONG':
        this.fieldErrors['newPassword'] = body?.message ?? 'Mật khẩu quá dài, vui lòng chọn mật khẩu ngắn hơn';
        break;
      case 'AUTH_EMAIL_SEND_FAILED':
      case 'AUTH_OTP_GENERATION_FAILED':
        this.errorMessage = body?.message ?? 'Không gửi được email xác thực. Vui lòng thử lại sau.';
        break;
      default:
        this.errorMessage = sessionErrorMessage(body) ?? body?.message ?? 'Có lỗi xảy ra, vui lòng thử lại';
    }
  }

  private handleVerifyError(err: HttpErrorResponse): void {
    if ((err.name as string) === 'TimeoutError') {
      this.otpError = 'Máy chủ không phản hồi. Vui lòng thử lại sau.';
      return;
    }

    const body = err.error as ApiError | undefined;
    const sessionMessage = sessionErrorMessage(body);
    if (sessionMessage) {
      this.otpError = sessionMessage;
      this.sessionDead = true;
      this.cooldown.stop();
      return;
    }

    switch (body?.errorCode) {
      case 'AUTH_OTP_INCORRECT':
        this.otpError = body?.message ?? 'Mã xác thực không đúng. Vui lòng thử lại.';
        this.otpPanel?.clearInput(true);
        break;
      case 'AUTH_OTP_EXPIRED':
        this.otpError = body?.message ?? 'Mã xác thực đã hết hạn.';
        this.otpNotice = 'Bạn có thể bấm "Gửi lại" để nhận mã mới.';
        this.cooldown.stop();
        break;
      case 'AUTH_OTP_MAX_ATTEMPTS':
      case 'AUTH_OTP_SESSION_INVALID':
        this.otpError =
          body?.message ?? 'Phiên xác thực đã hết hiệu lực. Vui lòng thực hiện lại thao tác đổi mật khẩu.';
        this.sessionDead = true;
        this.cooldown.stop();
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

  private handleResendError(err: HttpErrorResponse): void {
    if ((err.name as string) === 'TimeoutError') {
      this.otpError = 'Máy chủ không phản hồi. Vui lòng thử lại sau.';
      return;
    }

    const body = err.error as ApiError | undefined;

    switch (body?.errorCode) {
      case 'AUTH_OTP_SESSION_NOT_FOUND':
        this.otpError =
          body?.message ?? 'Không tìm thấy phiên đổi mật khẩu. Vui lòng thực hiện lại thao tác đổi mật khẩu.';
        this.sessionDead = true;
        this.cooldown.stop();
        break;
      case 'AUTH_EMAIL_SEND_FAILED':
      case 'AUTH_OTP_GENERATION_FAILED':
        this.otpError = body?.message ?? 'Không gửi được email xác thực. Vui lòng thử lại sau.';
        break;
      default:
        this.otpError = sessionErrorMessage(body) ?? body?.message ?? 'Có lỗi xảy ra, vui lòng thử lại';
    }
  }
}
