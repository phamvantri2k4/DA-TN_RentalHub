import { ChangeDetectorRef, Component, OnDestroy, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Subject, takeUntil } from 'rxjs';

import { ApiError } from '../../models/auth.model';
import { Hostel } from '../../models/hostel.model';
import { CreateRoomRequest, Room } from '../../models/room.model';
import { HttpService } from '../../services/http-service';
import { sessionErrorMessage } from '../../utils/http/api-error';

@Component({
  selector: 'app-create-room',
  imports: [FormsModule, RouterLink],
  templateUrl: './create-room.html',
  styleUrl: './create-room.css'
})
export class CreateRoomComponent implements OnInit, OnDestroy {
  form = {
    name: '',
    description: '',
    price: null as number | null,
    deposit: '' as number | string,
    area: '' as number | string
  };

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

  formatPrice(value: number): string {
    return new Intl.NumberFormat('vi-VN').format(value) + ' đ';
  }

  formatArea(value: number): string {
    return `${new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 2 }).format(value)} m²`;
  }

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
    this.form = {
      name: '',
      description: '',
      price: null,
      deposit: '',
      area: ''
    };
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
      deposit: this.form.deposit === '' ? undefined : Number(this.form.deposit),
      area: this.form.area === '' ? null : Number(this.form.area)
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
    const errors: Record<string, string> = {};
    const name = this.form.name.trim();
    const description = this.form.description.trim();
    const price = this.form.price;
    const deposit = this.form.deposit;
    const area = this.form.area;

    if (!name) errors['name'] = 'Vui lòng nhập tên phòng';
    else if (name.length > 200) errors['name'] = 'Tên phòng tối đa 200 ký tự';

    if (description.length > 2000) errors['description'] = 'Mô tả tối đa 2000 ký tự';

    if (price === null) errors['price'] = 'Vui lòng nhập giá thuê';
    else if (Number.isNaN(price) || price < 0) errors['price'] = 'Giá thuê phải là số không âm';
    else if (price > 9999999999999999.99) errors['price'] = 'Giá thuê quá lớn';

    if (deposit !== '' && deposit !== null) {
      const depositValue = Number(deposit);
      if (Number.isNaN(depositValue) || depositValue < 0) {
        errors['deposit'] = 'Tiền cọc phải là số không âm';
      } else if (depositValue > 9999999999999999.99) {
        errors['deposit'] = 'Tiền cọc quá lớn';
      }
    }

    if (area !== '' && area !== null) {
      const areaValue = Number(area);
      if (Number.isNaN(areaValue) || areaValue <= 0) {
        errors['area'] = 'Diện tích phải là số lớn hơn 0';
      } else if (areaValue > 999999.99) {
        errors['area'] = 'Diện tích quá lớn';
      }
    }

    this.fieldErrors = errors;
    return Object.keys(errors).length === 0;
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
