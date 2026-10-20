import { ChangeDetectorRef, Component, EventEmitter, HostListener, Input, Output } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';

import { ApiError } from '../../models/auth.model';
import { UserProfileDetail } from '../../models/user.model';
import { HttpService } from '../../services/http-service';
import { describeLoadError } from '../../utils/http/api-error';

@Component({
  selector: 'app-admin-delete-user',
  templateUrl: './delete-user.html',
  styleUrl: './delete-user.css'
})
export class AdminDeleteUserComponent {
  @Input({ required: true }) user!: UserProfileDetail;

  @Output() closed = new EventEmitter<void>();
  @Output() deleted = new EventEmitter<UserProfileDetail>();

  deleting = false;
  errorMessage = '';

  constructor(
    private http: HttpService,
    private cdr: ChangeDetectorRef
  ) {}

  @HostListener('document:keydown.escape')
  close(): void {
    if (this.deleting) return;
    this.closed.emit();
  }

  confirmDelete(): void {
    if (this.deleting) return;

    this.deleting = true;
    this.errorMessage = '';

    this.http.deleteUser(this.user.accountId).subscribe({
      next: () => {
        this.deleting = false;
        this.cdr.markForCheck();
        this.deleted.emit(this.user);
      },
      error: (err: HttpErrorResponse) => {
        this.deleting = false;
        this.errorMessage = this.describeDeleteError(err);
        this.cdr.markForCheck();
      }
    });
  }

  private describeDeleteError(err: HttpErrorResponse): string {
    const body = err.error as ApiError | undefined;

    switch (body?.errorCode) {
      case 'AUTH_FORBIDDEN':
        return body?.message ?? 'Không thể xoá tài khoản quản trị viên.';
      case 'USER_NOT_FOUND':
        return body?.message ?? 'Không tìm thấy người dùng. Vui lòng tải lại danh sách.';
      case 'USER_DELETE_CONFLICT':
        return body?.message
          ?? 'Không thể xoá người dùng vì tài khoản còn dữ liệu liên quan. Hãy vô hiệu hoá tài khoản thay vì xoá.';
      default:
        return describeLoadError(err, 'Không thể xoá người dùng. Vui lòng thử lại.');
    }
  }
}
