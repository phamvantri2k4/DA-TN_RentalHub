import { ChangeDetectorRef, Component, OnDestroy, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Subject, takeUntil } from 'rxjs';

import { ApiError } from '../../models/auth.model';
import { AmenityOption, Room, RoomAmenities, UpdateRoomRequest } from '../../models/room.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { roomStatusLabel } from '../../utils/display/room-display';
import { emptyRoomForm, RoomFormValue, validateRoomForm } from '../../utils/form/room-form';
import { describeAmenityLoadError, describeAmenitySaveError } from '../../utils/http/amenity-error';
import { describeLoadError, sessionErrorMessage } from '../../utils/http/api-error';
import { parsePositiveId } from '../../utils/route/route-id';
import { OriginNavigationService } from '../../utils/navigation/origin-navigation.service';
import { RoomAmenityPickerComponent } from '../shared/room-amenity-picker/room-amenity-picker';

@Component({
  selector: 'app-owner-room-edit',
  imports: [FormsModule, RouterLink, RoomAmenityPickerComponent],
  templateUrl: './room-edit.html',
  styleUrls: ['../create-room/create-room.css', './room-edit.css'],
})
export class OwnerRoomEditComponent implements OnInit, OnDestroy {
  form: RoomFormValue = emptyRoomForm();
  room: Room | null = null;
  hostelId: number | null = null;
  roomId: number | null = null;

  loading = true;
  loadError = '';
  errorCode = '';

  fieldErrors: Record<string, string> = {};
  errorMessage = '';
  saving = false;

  amenityOptions: AmenityOption[] = [];
  selectedAmenities = new Set<string>();
  amenitiesLoading = false;
  amenitiesError = '';

  private savedAmenities = new Set<string>();
  private readonly destroy$ = new Subject<void>();
  private requestSeq = 0;
  private amenityRequestSeq = 0;

  constructor(
    private route: ActivatedRoute,
    private http: HttpService,
    private toast: ToastService,
    private router: Router,
    private cdr: ChangeDetectorRef,
    private originNav: OriginNavigationService,
  ) {}

  ngOnInit(): void {
    this.route.paramMap.pipe(takeUntil(this.destroy$)).subscribe((params) => {
      const hostelId = parsePositiveId(params.get('hostelId'));
      const roomId = parsePositiveId(params.get('roomId'));

      this.hostelId = hostelId;
      this.roomId = roomId;
      this.room = null;
      this.form = emptyRoomForm();
      this.loadError = '';
      this.errorCode = '';
      this.fieldErrors = {};
      this.errorMessage = '';
      this.saving = false;
      this.resetAmenities();

      if (hostelId === null) {
        this.requestSeq++;
        this.loading = false;
        this.errorCode = 'INVALID_ROUTE';
        this.loadError = 'Mã nhà trọ không hợp lệ.';
        this.cdr.markForCheck();
        return;
      }

      if (roomId === null) {
        this.requestSeq++;
        this.loading = false;
        this.errorCode = 'INVALID_ROUTE';
        this.loadError = 'Mã phòng không hợp lệ.';
        this.cdr.markForCheck();
        return;
      }

      this.loadRoom(hostelId, roomId);
    });
  }

  ngOnDestroy(): void {
    this.requestSeq++;
    this.amenityRequestSeq++;
    this.destroy$.next();
    this.destroy$.complete();
  }

  statusLabel = roomStatusLabel;

  statusDotClass(status: Room['status']): string {
    switch (status) {
      case 'RENTED':
        return 'status-dot--rented';
      case 'UNAVAILABLE':
        return 'status-dot--unavailable';
      default:
        return '';
    }
  }

  clearFieldError(field: string): void {
    if (!this.fieldErrors[field]) return;

    const next = { ...this.fieldErrors };
    delete next[field];
    this.fieldErrors = next;
  }

  retry(): void {
    if (this.hostelId === null || this.roomId === null || this.loading) return;
    this.loadRoom(this.hostelId, this.roomId);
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
    if (this.roomId === null || this.amenitiesLoading) return;
    this.loadAmenities(this.roomId);
  }

  get canRetry(): boolean {
    return (
      this.hostelId !== null &&
      this.roomId !== null &&
      this.errorCode !== 'ROOM_NOT_FOUND' &&
      this.errorCode !== 'AUTH_FORBIDDEN' &&
      this.errorCode !== 'INVALID_ROUTE'
    );
  }

  get errorTitle(): string {
    switch (this.errorCode) {
      case 'ROOM_NOT_FOUND':
        return 'Không tìm thấy phòng';
      case 'AUTH_FORBIDDEN':
        return 'Không có quyền chỉnh sửa phòng';
      case 'INVALID_ROUTE':
        return 'Đường dẫn không hợp lệ';
      default:
        return 'Không thể tải phòng';
    }
  }

  get backLink(): string {
    // "Mở từ đâu → đóng quay về đó": nguồn được ghi nhận khi bấm nút sửa phòng.
    return this.originNav.peekOrigin() ?? this.fallbackBackLink;
  }

  private get fallbackBackLink(): string {
    if (this.hostelId !== null && this.roomId !== null) {
      return `/owner/hostels/${this.hostelId}/rooms/${this.roomId}`;
    }
    if (this.hostelId !== null) {
      return `/owner/hostels/${this.hostelId}`;
    }
    return '/owner/hostels';
  }

  get backLabel(): string {
    if (this.backLink !== this.fallbackBackLink) return 'Quay lại trang trước';
    if (this.hostelId !== null && this.roomId !== null) return 'Về chi tiết phòng';
    if (this.hostelId !== null) return 'Về chi tiết nhà trọ';
    return 'Về danh sách nhà trọ';
  }

  get errorBackLink(): string {
    return this.hostelId !== null ? `/owner/hostels/${this.hostelId}` : '/owner/hostels';
  }

  get errorBackLabel(): string {
    return this.hostelId !== null ? 'Về chi tiết nhà trọ' : 'Về danh sách nhà trọ';
  }

  submit(): void {
    const room = this.room;
    const roomId = this.roomId;
    if (this.saving || !room || roomId === null) return;

    this.errorMessage = '';
    this.fieldErrors = {};

    if (!this.validateForm()) {
      this.cdr.markForCheck();
      return;
    }

    this.saving = true;
    const payload: UpdateRoomRequest = {
      name: this.form.name.trim(),
      description: this.form.description.trim() || undefined,
      price: this.form.price as number,
      deposit:
        this.form.deposit === '' || this.form.deposit === null
          ? undefined
          : Number(this.form.deposit),
      area: this.form.area === '' || this.form.area === null ? null : Number(this.form.area),
    };

    this.http.updateRoom(roomId, payload).subscribe({
      next: (res) => {
        if (!res.data) {
          this.saving = false;
          this.errorMessage = 'Máy chủ không trả về thông tin phòng. Vui lòng thử lại.';
          this.cdr.markForCheck();
          return;
        }

        if (this.amenitiesDirty) {
          this.saveAmenities(roomId, room.hostelId);
          return;
        }

        this.saving = false;
        this.toast.show(res.message ?? 'Cập nhật thông tin phòng thành công.');
        void this.router.navigate(['/owner/hostels', room.hostelId, 'rooms', roomId]);
      },
      error: (err: HttpErrorResponse) => {
        this.saving = false;
        this.handleSubmitError(err);
        this.cdr.markForCheck();
      },
    });
  }

  private loadRoom(hostelId: number, roomId: number): void {
    const requestSeq = ++this.requestSeq;
    this.loading = true;
    this.loadError = '';
    this.errorCode = '';
    this.room = null;

    this.http.roomDetail(roomId).subscribe({
      next: (res) => {
        if (requestSeq !== this.requestSeq) return;

        this.loading = false;

        if (!res.data) {
          this.loadError = 'Máy chủ không trả về thông tin phòng. Vui lòng thử lại.';
          this.cdr.markForCheck();
          return;
        }

        if (res.data.hostelId !== hostelId) {
          this.errorCode = 'ROOM_NOT_FOUND';
          this.loadError = 'Phòng không thuộc nhà trọ đang mở. Vui lòng quay lại danh sách phòng.';
          this.cdr.markForCheck();
          return;
        }

        this.room = res.data;
        this.populateForm(res.data);
        this.loadAmenities(roomId);
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        if (requestSeq !== this.requestSeq) return;

        this.loading = false;
        this.room = null;
        this.loadError = this.describeRoomError(err);
        this.cdr.markForCheck();
      },
    });
  }

  private populateForm(room: Room): void {
    this.form = {
      name: room.name,
      description: room.description ?? '',
      price: room.price,
      deposit: room.deposit,
      area: room.area ?? '',
    };
  }

  private get amenitiesDirty(): boolean {
    if (this.selectedAmenities.size !== this.savedAmenities.size) return true;
    for (const code of this.selectedAmenities) {
      if (!this.savedAmenities.has(code)) return true;
    }
    return false;
  }

  private resetAmenities(): void {
    this.amenityRequestSeq++;
    this.amenityOptions = [];
    this.selectedAmenities = new Set<string>();
    this.savedAmenities = new Set<string>();
    this.amenitiesLoading = false;
    this.amenitiesError = '';
  }

  private loadAmenities(roomId: number): void {
    const requestSeq = ++this.amenityRequestSeq;
    this.amenitiesLoading = true;
    this.amenitiesError = '';

    this.http.roomAmenities(roomId).subscribe({
      next: (res) => {
        if (requestSeq !== this.amenityRequestSeq) return;

        this.amenitiesLoading = false;
        if (!res.data) {
          this.amenitiesError = 'Máy chủ không trả về danh mục tiện ích. Vui lòng thử lại.';
          this.cdr.markForCheck();
          return;
        }

        this.applyAmenities(res.data);
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        if (requestSeq !== this.amenityRequestSeq) return;

        this.amenitiesLoading = false;
        this.amenitiesError = describeAmenityLoadError(err);
        this.cdr.markForCheck();
      },
    });
  }

  private applyAmenities(data: RoomAmenities): void {
    const selected = data.amenities.filter((item) => item.selected).map((item) => item.code);
    this.amenityOptions = data.amenities;
    this.savedAmenities = new Set(selected);
    this.selectedAmenities = new Set(selected);
  }

  private saveAmenities(roomId: number, hostelId: number): void {
    this.http.updateRoomAmenities(roomId, [...this.selectedAmenities]).subscribe({
      next: (res) => {
        this.saving = false;
        if (res.data) {
          this.applyAmenities(res.data);
        } else {
          this.savedAmenities = new Set(this.selectedAmenities);
        }
        this.toast.show('Đã cập nhật thông tin phòng và tiện ích.');
        void this.router.navigate(['/owner/hostels', hostelId, 'rooms', roomId]);
      },
      error: (err: HttpErrorResponse) => {
        this.saving = false;
        this.errorMessage = `Thông tin phòng đã được lưu, nhưng tiện ích chưa lưu được. ${describeAmenitySaveError(err)}`;
        this.cdr.markForCheck();
      },
    });
  }

  private validateForm(): boolean {
    this.fieldErrors = validateRoomForm(this.form);
    return Object.keys(this.fieldErrors).length === 0;
  }

  private describeRoomError(error: HttpErrorResponse): string {
    const body = error.error as ApiError | undefined;
    this.errorCode = body?.errorCode ?? '';

    switch (body?.errorCode) {
      case 'ROOM_NOT_FOUND':
        return body?.message ?? 'Phòng không còn tồn tại. Vui lòng quay lại danh sách phòng.';
      case 'AUTH_FORBIDDEN':
        return body?.message ?? 'Bạn không có quyền chỉnh sửa phòng này.';
      default:
        return describeLoadError(error, 'Không thể tải thông tin phòng. Vui lòng thử lại.');
    }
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
      case 'ROOM_NAME_EXISTS':
        this.fieldErrors['name'] = body?.message ?? 'Tên phòng đã tồn tại trong nhà trọ này.';
        break;
      case 'ROOM_NOT_FOUND':
        this.errorMessage = body?.message ?? 'Không tìm thấy phòng.';
        break;
      case 'AUTH_FORBIDDEN':
        this.errorMessage = body?.message ?? 'Bạn không có quyền cập nhật phòng này.';
        break;
      default:
        this.errorMessage =
          sessionErrorMessage(body) ?? body?.message ?? 'Có lỗi xảy ra, vui lòng thử lại';
    }
  }
}
