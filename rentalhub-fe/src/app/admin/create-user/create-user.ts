import { ChangeDetectorRef, Component, EventEmitter, HostListener, OnDestroy, Output, ViewChild } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';

import { OtpVerifyComponent } from '../../components/otp-verify/otp-verify';
import { DropdownComponent, DropdownOption } from '../../components/dropdown/dropdown';
import { ApiError } from '../../models/auth.model';
import { CreateUserRequest, UserRole, UserSummary } from '../../models/user.model';
import { HttpService } from '../../services/http-service';
import { roleLabelOf } from '../../utils/display/user-display';
import { ResendCooldown } from '../../utils/form/resend-cooldown';
import { isValidEmail, isValidPhone } from '../../utils/form/validators';
import { sessionErrorMessage } from '../../utils/http/api-error';

type CreateUserStep = 'form' | 'otp';

@Component({
  selector: 'app-admin-create-user',
  imports: [FormsModule, OtpVerifyComponent, DropdownComponent],
  templateUrl: './create-user.html',
  styleUrl: './create-user.css'
})
export class AdminCreateUserComponent implements OnDestroy {
  private static readonly RESEND_COOLDOWN_SECONDS = 45;

  @Output() closed = new EventEmitter<void>();
  @Output() created = new EventEmitter<UserSummary>();

  form = {
    fullName: '',
    username: '',
    email: '',
    phone: '',
    role: 'RENTER' as UserRole,
    password: ''
  };

  showPassword = false;
  saving = false;
  errorMessage = '';
  fieldErrors: Record<string, string> = {};

  step: CreateUserStep = 'form';
  tempToken = '';
  otpError = '';
  otpNotice = '';
  sessionDead = false;

  @ViewChild(OtpVerifyComponent) private otpPanel?: OtpVerifyComponent;
  private readonly cooldown = new ResendCooldown(
    AdminCreateUserComponent.RESEND_COOLDOWN_SECONDS,
    () => this.cdr.markForCheck()
  );

  constructor(
    private http: HttpService,
    private cdr: ChangeDetectorRef
  ) {}

  @HostListener('document:keydown.escape')
  close(): void {
    if (this.saving) return;
    this.closed.emit();
  }

  submit(): void {
    if (this.saving) return;

    this.errorMessage = '';
    this.fieldErrors = {};

    if (!this.validateForm()) return;

    const payload: CreateUserRequest = {
      username: this.form.username.trim(),
      password: this.form.password,
      fullName: this.form.fullName.trim(),
      email: this.form.email.trim(),
      phone: this.form.phone.trim() || undefined,
      role: this.form.role
    };

    this.saving = true;
    this.http.createUser(payload).subscribe({
      next: (res) => {
        this.saving = false;
        this.tempToken = res.data?.tempToken ?? '';

        if (!this.tempToken) {
          this.errorMessage = 'Máy chủ không trả về phiên xác thực. Vui lòng thử lại.';
          this.cdr.markForCheck();
          return;
        }

        this.openOtpStep();
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.saving = false;
        this.handleSubmitError(err);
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
    else if (!isValidEmail(email)) errors['email'] = 'Email không đúng định dạng';

    if (phone && !isValidPhone(phone)) errors['phone'] = 'Số điện thoại phải gồm 10 đến 15 chữ số';

    if (!this.form.password) errors['password'] = 'Vui lòng nhập mật khẩu';
    else if (this.form.password.length < 8) errors['password'] = 'Mật khẩu phải có tối thiểu 8 ký tự';

    this.fieldErrors = errors;
    return Object.keys(errors).length === 0;
  }

  private handleSubmitError(err: HttpErrorResponse): void {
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
        this.fieldErrors['username'] = body?.message ?? 'Username đã tồn tại';
        break;
      case 'AUTH_EMAIL_EXISTS':
        this.fieldErrors['email'] = body?.message ?? 'Email đã tồn tại';
        break;
      case 'AUTH_PHONE_EXISTS':
        this.fieldErrors['phone'] = body?.message ?? 'Số điện thoại đã tồn tại';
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
        this.errorMessage = sessionErrorMessage(body) ?? body?.message ?? 'Có lỗi xảy ra, vui lòng thử lại';
    }
  }

  ngOnDestroy(): void {
    this.stopResendTimer();
  }

  get resendCooldown(): number {
    return this.cooldown.seconds;
  }

  backToForm(): void {
    this.stopResendTimer();
    this.step = 'form';
    this.otpError = '';
    this.otpNotice = '';
    this.sessionDead = false;
    this.saving = false;
  }

  verifyOtp(otpCode: string): void {
    if (this.saving) return;

    this.saving = true;
    this.otpError = '';
    this.otpNotice = '';

    this.http.verifyUserCreation({ tempToken: this.tempToken, otpCode }).subscribe({
      next: (res) => {
        this.saving = false;
        this.stopResendTimer();

        if (!res.data) {
          this.otpError = 'Máy chủ không trả về thông tin tài khoản vừa tạo. Vui lòng thử lại.';
          this.cdr.markForCheck();
          return;
        }

        this.created.emit(res.data);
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
    if (this.saving || this.resendCooldown > 0 || this.sessionDead) return;

    this.saving = true;
    this.otpError = '';
    this.otpNotice = '';

    this.http.resendUserCreationOtp({ email: this.form.email.trim() }).subscribe({
      next: (res) => {
        this.saving = false;
        this.tempToken = res.data?.tempToken ?? this.tempToken;
        this.otpNotice = 'Mã xác thực mới đã được gửi đến email của người dùng.';
        this.startResendCooldown();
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

  private openOtpStep(): void {
    this.step = 'otp';
    this.otpError = '';
    this.otpNotice = '';
    this.sessionDead = false;
    this.startResendCooldown();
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
        this.otpError = body?.message ?? 'Phiên xác minh đã hết hiệu lực, vui lòng thực hiện lại.';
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

  private handleResendError(err: HttpErrorResponse): void {
    if ((err.name as string) === 'TimeoutError') {
      this.otpError = 'Máy chủ không phản hồi. Vui lòng thử lại sau.';
      return;
    }

    const body = err.error as ApiError | undefined;

    switch (body?.errorCode) {
      case 'AUTH_OTP_SESSION_NOT_FOUND':
        this.otpError = body?.message ?? 'Không tìm thấy phiên tạo tài khoản cho email này. Vui lòng thực hiện lại.';
        this.sessionDead = true;
        this.stopResendTimer();
        break;
      case 'AUTH_EMAIL_UNDELIVERABLE':
        this.otpError =
          body?.message ?? 'Email không tồn tại hoặc không thể nhận thư. Vui lòng kiểm tra lại địa chỉ email.';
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
    this.cooldown.start();
  }

  private stopResendTimer(): void {
    this.cooldown.stop();
  }

  onRoleChange(role: string): void {
    this.form.role = role as UserRole;
  }

  readonly roleOptions: DropdownOption[] = [
    { value: 'RENTER', label: roleLabelOf('RENTER') },
    { value: 'OWNER', label: roleLabelOf('OWNER') }
  ];
}
