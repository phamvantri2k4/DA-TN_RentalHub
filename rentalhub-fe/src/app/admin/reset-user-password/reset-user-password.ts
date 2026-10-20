import { ChangeDetectorRef, Component, EventEmitter, HostListener, Input, Output } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';

import { ApiError } from '../../models/auth.model';
import { UserProfileDetail } from '../../models/user.model';
import { HttpService } from '../../services/http-service';
import { sessionErrorMessage } from '../../utils/http/api-error';

@Component({
  selector: 'app-admin-reset-user-password',
  imports: [FormsModule],
  templateUrl: './reset-user-password.html',
  styleUrl: './reset-user-password.css'
})
export class AdminResetUserPasswordComponent {
  @Input({ required: true }) user!: UserProfileDetail;

  @Output() closed = new EventEmitter<void>();
  @Output() passwordReset = new EventEmitter<UserProfileDetail>();

  form = {
    newPassword: '',
    confirmPassword: ''
  };

  showNewPassword = false;
  showConfirmPassword = false;

  saving = false;
  errorMessage = '';
  fieldErrors: Record<string, string> = {};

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

    this.saving = true;
    this.http.resetUserPassword(this.user.accountId, { newPassword: this.form.newPassword }).subscribe({
      next: (res) => {
        this.saving = false;

        if (!res.data) {
          this.errorMessage = 'Máy chủ không trả về thông tin người dùng. Vui lòng thử lại.';
          this.cdr.markForCheck();
          return;
        }

        this.passwordReset.emit(res.data);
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
    const newPassword = this.form.newPassword;

    if (!newPassword) errors['newPassword'] = 'Vui lòng nhập mật khẩu mới';
    else if (newPassword.length < 8) errors['newPassword'] = 'Mật khẩu phải có tối thiểu 8 ký tự';
    else if (newPassword.length > 72) errors['newPassword'] = 'Mật khẩu không được vượt quá 72 ký tự';

    if (!this.form.confirmPassword) errors['confirmPassword'] = 'Vui lòng xác nhận mật khẩu mới';
    else if (this.form.confirmPassword !== newPassword)
      errors['confirmPassword'] = 'Mật khẩu xác nhận không khớp';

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
          if (detail.field === 'newPassword') {
            this.fieldErrors['newPassword'] = detail.message;
          } else {
            this.errorMessage = detail.message;
          }
        }
        if (!body?.details?.length) {
          this.errorMessage = body?.message ?? 'Dữ liệu đầu vào không hợp lệ';
        }
        break;
      case 'AUTH_PASSWORD_TOO_LONG':
        this.fieldErrors['newPassword'] = body?.message ?? 'Mật khẩu quá dài, vui lòng chọn mật khẩu ngắn hơn';
        break;
      case 'AUTH_PASSWORD_UNCHANGED':
        this.fieldErrors['newPassword'] = body?.message ?? 'Mật khẩu mới không được trùng với mật khẩu hiện tại';
        break;
      case 'AUTH_FORBIDDEN':
        this.errorMessage = body?.message ?? 'Không thể đặt lại mật khẩu của quản trị viên';
        break;
      case 'USER_NOT_FOUND':
        this.errorMessage = body?.message ?? 'Không tìm thấy người dùng. Vui lòng tải lại danh sách.';
        break;
      default:
        this.errorMessage = sessionErrorMessage(body) ?? body?.message ?? 'Có lỗi xảy ra, vui lòng thử lại';
    }
  }
}
