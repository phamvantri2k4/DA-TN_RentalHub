import { ChangeDetectorRef, Component, EventEmitter, HostListener, Input, Output } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';

import { ApiError } from '../../models/auth.model';
import { HttpService } from '../../services/http-service';
import { describeLoadError } from '../../utils/http/api-error';

@Component({
  selector: 'app-delete-account',
  templateUrl: './delete-account.html',
  styleUrl: './delete-account.css'
})
export class DeleteAccountComponent {
  @Input({ required: true }) username!: string;

  @Output() closed = new EventEmitter<void>();
  @Output() deleted = new EventEmitter<string>();

  requestingDeletion = false;
  errorMessage = '';

  constructor(
    private http: HttpService,
    private cdr: ChangeDetectorRef
  ) {}

  @HostListener('document:keydown.escape')
  close(): void {
    if (this.requestingDeletion) return;
    this.closed.emit();
  }

  confirmDeletion(): void {
    if (this.requestingDeletion) return;

    this.requestingDeletion = true;
    this.errorMessage = '';

    this.http.requestAccountDeletion().subscribe({
      next: (res) => {
        this.requestingDeletion = false;
        this.cdr.markForCheck();
        this.deleted.emit(res.message
          || 'Đã gửi yêu cầu xoá tài khoản. Bạn có 30 ngày để đăng nhập lại và khôi phục.');
      },
      error: (err: HttpErrorResponse) => {
        this.requestingDeletion = false;
        this.errorMessage = this.describeDeletionError(err);
        this.cdr.markForCheck();
      }
    });
  }

  private describeDeletionError(err: HttpErrorResponse): string {
    if ((err.name as string) === 'TimeoutError') {
      return 'Máy chủ không phản hồi. Vui lòng thử lại sau.';
    }

    const body = err.error as ApiError | undefined;

    switch (body?.errorCode) {
      case 'AUTH_FORBIDDEN':
        return body?.message ?? 'Tài khoản quản trị viên không thể tự xoá.';
      case 'USER_NOT_FOUND':
        return 'Tài khoản không còn tồn tại. Vui lòng đăng nhập lại.';
      case 'AUTH_ACCOUNT_LOCKED':
      case 'AUTH_ACCOUNT_INACTIVE':
        return body?.message ?? 'Tài khoản hiện không thể gửi yêu cầu xoá.';
      default:
        return describeLoadError(err, 'Không thể gửi yêu cầu xoá tài khoản. Vui lòng thử lại.');
    }
  }
}
