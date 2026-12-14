import {
  ChangeDetectorRef,
  Component,
  OnDestroy,
  OnInit
} from '@angular/core';
import { HttpErrorResponse, HttpEvent, HttpEventType } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { OriginNavigationService } from '../../utils/navigation/origin-navigation.service';
import { Subject, takeUntil } from 'rxjs';

import { ApiError, ApiSuccess } from '../../models/auth.model';
import { Hostel } from '../../models/hostel.model';
import { AmenityOption, CreateRoomRequest, Room, RoomImage } from '../../models/room.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import {
  formatRoomArea,
  formatRoomPrice
} from '../../utils/display/room-display';
import { emptyRoomForm, RoomFormValue, validateRoomForm } from '../../utils/form/room-form';
import { describeAmenityLoadError, describeAmenitySaveError } from '../../utils/http/amenity-error';
import { sessionErrorMessage } from '../../utils/http/api-error';
import { prepareRoomImagesForUpload } from '../../utils/image/room-image-compress';
import {
  ROOM_IMAGE_MAX_COUNT
} from '../../utils/http/room-image';
import { RoomAmenityPickerComponent } from '../shared/room-amenity-picker/room-amenity-picker';
import { RoomImagePickerComponent } from './room-image-picker/room-image-picker';

@Component({
  selector: 'app-create-room',
  imports: [FormsModule, RouterLink, RoomImagePickerComponent, RoomAmenityPickerComponent],
  templateUrl: './create-room.html',
  styleUrl: './create-room.css'
})
export class CreateRoomComponent implements OnInit, OnDestroy {
  readonly maxImages = ROOM_IMAGE_MAX_COUNT;
  form: RoomFormValue = emptyRoomForm();

  hostel: Hostel | null = null;
  loading = true;
  loadError = '';

  fieldErrors: Record<string, string> = {};
  errorMessage = '';
  saving = false;

  selectedFiles: File[] = [];

  amenityOptions: AmenityOption[] = [];
  selectedAmenities = new Set<string>();
  amenitiesLoading = false;
  amenitiesError = '';

  private readonly destroy$ = new Subject<void>();

  constructor(
    private route: ActivatedRoute,
    private http: HttpService,
    private cdr: ChangeDetectorRef,
    private originNav: OriginNavigationService,
    private router: Router,
    private toast: ToastService
  ) {}

  /** "Mở từ đâu → đóng quay về đó": back về trang đã mở form (fallback: chi tiết nhà trọ). */
  get backLink(): string {
    return this.originNav.peekOrigin() ?? (this.hostel ? `/owner/hostels/${this.hostel.id}` : '/owner/hostels');
  }

  ngOnInit(): void {
    this.loadAmenities();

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

  retry(): void {
    const id = this.route.snapshot.paramMap.get('hostelId');
    if (id) {
      this.loadHostel(Number(id));
    }
  }

  onSelectedImagesChange(files: File[]): void {
    this.selectedFiles = files;
  }

  toggleAmenity(code: string): void {
    if (this.saving) return;

    const next = new Set(this.selectedAmenities);
    if (next.has(code)) {
      next.delete(code);
    } else {
      next.add(code);
    }
    this.selectedAmenities = next;
  }

  retryAmenities(): void {
    if (this.amenitiesLoading) return;
    this.loadAmenities();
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
        const room = res.data ?? null;

        if (!room) {
          this.saving = false;
          this.errorMessage = 'Máy chủ không trả về thông tin phòng.';
          this.cdr.markForCheck();
          return;
        }

        this.saveAmenities(room.id);
        if (this.selectedFiles.length > 0) {
          // Chờ ảnh tải xong rồi mới rời trang để không huỷ request upload.
          void this.uploadCreatedRoomImages(room.id, () => this.goToRoomList(room));
        } else {
          this.goToRoomList(room);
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

  /** Tạo xong quay về danh sách phòng (chi tiết nhà trọ) thay vì màn hình xác nhận. */
  private goToRoomList(room: Room): void {
    this.saving = false;
    this.toast.show('Đã tạo phòng thành công.');
    const hostelId = this.hostel?.id ?? room.hostelId;
    void this.router.navigate(['/owner/hostels', hostelId]);
  }

  private async uploadCreatedRoomImages(roomId: number, onDone?: () => void): Promise<void> {
    if (this.selectedFiles.length === 0) return;

    const originalFiles = [...this.selectedFiles];

    // Nén ảnh lớn trước khi gửi để giảm dung lượng và tăng tốc tải lên.
    let files = originalFiles;
    try {
      files = await prepareRoomImagesForUpload(originalFiles);
    } catch {
      files = originalFiles;
    }

    if (this.destroy$.isStopped) return;

    this.http
      .uploadRoomImages(roomId, files)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (event: HttpEvent<ApiSuccess<RoomImage[]>>) => {
          if (event.type === HttpEventType.Response) {
            onDone?.();
          }
        },
        error: () => {
          this.toast.show(
            'Phòng đã tạo nhưng chưa tải được ảnh. Bạn có thể thêm ảnh trong trang chi tiết phòng.'
          );
          onDone?.();
        }
      });
  }

  private loadAmenities(): void {
    this.amenitiesLoading = true;
    this.amenitiesError = '';

    this.http.amenities().subscribe({
      next: (res) => {
        this.amenitiesLoading = false;
        if (!res.data) {
          this.amenitiesError = 'Máy chủ không trả về danh mục tiện ích. Vui lòng thử lại.';
          this.cdr.markForCheck();
          return;
        }

        this.amenityOptions = res.data;
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.amenitiesLoading = false;
        this.amenitiesError = describeAmenityLoadError(err);
        this.cdr.markForCheck();
      }
    });
  }

  private saveAmenities(roomId: number): void {
    if (this.selectedAmenities.size === 0) return;

    this.http.updateRoomAmenities(roomId, [...this.selectedAmenities]).subscribe({
      error: (err: HttpErrorResponse) => {
        this.toast.show(
          `Phòng đã tạo nhưng tiện ích chưa lưu được. ${describeAmenitySaveError(err)}`
        );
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
