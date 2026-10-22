import { ChangeDetectorRef, Component, OnDestroy, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Subject, takeUntil } from 'rxjs';

import { ApiError } from '../../models/auth.model';
import { Hostel } from '../../models/hostel.model';
import { CreateRoomRequest, Room } from '../../models/room.model';
import { HttpService } from '../../services/http-service';
import {
  formatRoomArea,
  formatRoomPrice
} from '../../utils/display/room-display';
import { emptyRoomForm, RoomFormValue, validateRoomForm } from '../../utils/form/room-form';
import { sessionErrorMessage } from '../../utils/http/api-error';

@Component({
  selector: 'app-create-room',
  imports: [FormsModule, RouterLink],
  templateUrl: './create-room.html',
  styleUrl: './create-room.css'
})
export class CreateRoomComponent implements OnInit, OnDestroy {
  form: RoomFormValue = emptyRoomForm();

  hostel: Hostel | null = null;
  loading = true;
  loadError = '';

  fieldErrors: Record<string, string> = {};
  errorMessage = '';
  saving = false;
  createdRoom: Room | null = null;

  private readonly destroy$ = new Subject<void>();

  constructor(
    private route: ActivatedRoute,
    private http: HttpService,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    this.route.paramMap.pipe(takeUntil(this.destroy$)).subscribe((params) => {
      const hostelIdParam = params.get('hostelId');
      if (!hostelIdParam) {
        this.loading = false;
        this.loadError = 'Thiếu thông tin nhà trọ. Vui lòng quay lại danh sách.';
        this.cdr.markForCheck();
        return;
      }
      this.loadHostel(Number(hostelIdParam));
    });
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  formatPrice = formatRoomPrice;
  formatArea = formatRoomArea;

  clearFieldError(field: string): void {
    if (!this.fieldErrors[field]) return;

    const next = { ...this.fieldErrors };
    delete next[field];
    this.fieldErrors = next;
  }

  submitAnother(): void {
    if (this.saving) return;

    this.createdRoom = null;
    this.errorMessage = '';
    this.fieldErrors = {};
    this.form = emptyRoomForm();
  }

  retry(): void {
    const id = this.route.snapshot.paramMap.get('hostelId');
    if (id) {
      this.loadHostel(Number(id));
    }
  }

  submit(): void {
    if (this.saving || !this.hostel) return;

    this.errorMessage = '';
    this.fieldErrors = {};

    if (!this.validateForm()) {
      this.cdr.markForCheck();
      return;
    }

    this.saving = true;
    const payload: CreateRoomRequest = {
      hostelId: this.hostel.id,
      name: this.form.name.trim(),
      description: this.form.description.trim() || undefined,
      price: this.form.price as number,
      deposit:
        this.form.deposit === '' || this.form.deposit === null
          ? undefined
          : Number(this.form.deposit),
      area: this.form.area === '' || this.form.area === null ? null : Number(this.form.area)
    };

    this.http.createRoom(payload).subscribe({
      next: (res) => {
        this.saving = false;
        this.createdRoom = res.data ?? null;
        if (!res.data) {
          this.errorMessage = 'Máy chủ không trả về thông tin phòng.';
        }
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.saving = false;
        this.handleSubmitError(err);
        this.cdr.markForCheck();
      }
    });
  }

  private loadHostel(hostelId: number): void {
    this.loading = true;
    this.loadError = '';
    this.http.hostelDetail(hostelId).subscribe({
      next: (res) => {
        this.loading = false;
        this.hostel = res.data ?? null;
        if (!res.data) {
          this.loadError = 'Không tìm thấy nhà trọ.';
        }
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.loading = false;
        this.loadError = this.describeLoadError(err);
        this.cdr.markForCheck();
      }
    });
  }

  private describeLoadError(error: HttpErrorResponse): string {
    const body = error.error as ApiError | undefined;
    switch (body?.errorCode) {
      case 'HOSTEL_NOT_FOUND':
        return body?.message ?? 'Nhà trọ không còn tồn tại.';
      case 'AUTH_FORBIDDEN':
        return body?.message ?? 'Bạn không có quyền truy cập nhà trọ này.';
      default:
        return sessionErrorMessage(body) ?? body?.message ?? 'Không thể tải thông tin nhà trọ. Vui lòng thử lại.';
    }
  }

  private validateForm(): boolean {
    this.fieldErrors = validateRoomForm(this.form);
    return Object.keys(this.fieldErrors).length === 0;
  }

  private handleSubmitError(err: HttpErrorResponse): void {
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
      case 'HOSTEL_NOT_FOUND':
        this.errorMessage = body?.message ?? 'Không tìm thấy nhà trọ.';
        break;
      case 'ROOM_NAME_EXISTS':
        this.fieldErrors['name'] = body?.message ?? 'Tên phòng đã tồn tại trong nhà trọ này.';
        break;
      case 'AUTH_FORBIDDEN':
        this.errorMessage = body?.message ?? 'Bạn không có quyền tạo phòng trong nhà trọ này.';
        break;
      default:
        this.errorMessage =
          sessionErrorMessage(body) ?? body?.message ?? 'Có lỗi xảy ra, vui lòng thử lại';
    }
  }
}
