import { ChangeDetectorRef, Component, EventEmitter, HostListener, Input, Output } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { RouterLink } from '@angular/router';

import { ApiError } from '../../models/auth.model';
import { Hostel } from '../../models/hostel.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { formatDate } from '../../utils/display/date-format';
import { CaptureOriginDirective } from '../../utils/navigation/capture-origin.directive';
import {
  formatHostelAddress,
  hostelStatusClass,
  hostelStatusLabel
} from '../../utils/display/hostel-display';

@Component({
  selector: 'app-hostel-card',
  imports: [RouterLink, CaptureOriginDirective],
  templateUrl: './hostel-card.html',
  styleUrl: './hostel-card.css'
})
export class HostelCardComponent {
  @Input({ required: true }) hostel!: Hostel;
  /** Số yêu cầu thuê đang chờ của nhà trọ này — hiện badge cho chủ trọ. */
  @Input() pendingRequestCount = 0;
  @Output() deleted = new EventEmitter<number>();
  showDeleteDialog = false;
  deleting = false;
  errorMessage = '';

  constructor(
    private http: HttpService,
    private toast: ToastService,
    private cdr: ChangeDetectorRef
  ) {}

  @HostListener('document:keydown.escape')
  handleEscape(): void {
    this.closeDeleteDialog();
  }

  get statusLabel(): string {
    return hostelStatusLabel(this.hostel.status);
  }

  get statusClass(): string {
    return hostelStatusClass(this.hostel.status);
  }

  get address(): string {
    return formatHostelAddress(this.hostel);
  }

  get createdDate(): string {
    return formatDate(this.hostel.createdAt);
  }

  deleteHostel(): void {
    if (this.deleting) return;

    this.deleting = true;
    this.errorMessage = '';
    this.http.deleteHostel(this.hostel.id).subscribe({
      next: () => {
        this.deleting = false;
        this.deleted.emit(this.hostel.id);
      },
      error: (error: HttpErrorResponse) => {
        this.deleting = false;
        this.errorMessage = this.describe(error);
        this.cdr.markForCheck();
      }
    });
  }

  private describe(error: HttpErrorResponse): string {
    const body = error.error as ApiError | undefined;
    switch (body?.errorCode) {
      case 'AUTH_FORBIDDEN':
        return body?.message ?? 'Bạn không có quyền xoá nhà trọ này.';
      case 'HOSTEL_NOT_FOUND':
        return body?.message ?? 'Nhà trọ không còn tồn tại. Vui lòng tải lại danh sách.';
      case 'HOSTEL_DELETE_CONFLICT':
        return body?.message ?? 'Không thể xoá nhà trọ đang có phòng hoặc dữ liệu liên quan.';
      default:
        return body?.message ?? 'Không thể xoá nhà trọ. Vui lòng thử lại.';
    }
  }

  openDeleteDialog(): void {
    this.errorMessage = '';
    this.toast.dismiss();
    this.showDeleteDialog = true;
  }

  closeDeleteDialog(): void {
    if (this.deleting) return;
    this.showDeleteDialog = false;
  }
}
