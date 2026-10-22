import { ChangeDetectorRef, Component, OnDestroy, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Subject, takeUntil } from 'rxjs';

import { HostelMiniMapComponent } from '../../components/hostel-minimap/hostel-minimap';
import { ApiError } from '../../models/auth.model';
import { Hostel } from '../../models/hostel.model';
import { Room } from '../../models/room.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { formatDate, formatDateTime } from '../../utils/display/date-format';
import {
  formatHostelAddress,
  hostelStatusClass,
  hostelStatusLabel
} from '../../utils/display/hostel-display';
import {
  formatRoomArea,
  formatRoomPrice,
  roomStatusClass,
  roomStatusLabel
} from '../../utils/display/room-display';
import { describeLoadError } from '../../utils/http/api-error';

@Component({
  selector: 'app-owner-hostel-detail',
  imports: [RouterLink, HostelMiniMapComponent],
  templateUrl: './hostel-detail.html',
  styleUrl: './hostel-detail.css'
})
export class OwnerHostelDetailComponent implements OnInit, OnDestroy {
  hostel: Hostel | null = null;
  hostelId: number | null = null;

  loading = true;
  errorMessage = '';
  togglingStatus = false;

  rooms: Room[] = [];
  roomsLoading = true;
  roomsError = '';

  private readonly destroy$ = new Subject<void>();
  private requestSeq = 0;
  private roomsRequestSeq = 0;

  constructor(
    private route: ActivatedRoute,
    private http: HttpService,
    private toast: ToastService,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    this.route.paramMap.pipe(takeUntil(this.destroy$)).subscribe((params) => {
      const rawId = params.get('hostelId');
      const parsedId = Number(rawId);

      if (!rawId || !Number.isInteger(parsedId) || parsedId <= 0) {
        this.requestSeq++;
        this.roomsRequestSeq++;
        this.hostelId = null;
        this.hostel = null;
        this.rooms = [];
        this.loading = false;
        this.roomsLoading = false;
        this.roomsError = '';
        this.errorMessage = 'Mã nhà trọ không hợp lệ.';
        this.cdr.markForCheck();
        return;
      }

      this.hostelId = parsedId;
      this.rooms = [];
      this.loadHostel();
      this.loadRooms();
    });
  }

  retry(): void {
    this.loadHostel();
    this.loadRooms();
  }

  retryRooms(): void {
    this.loadRooms();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  statusLabel(status: Hostel['status']): string {
    return hostelStatusLabel(status);
  }

  statusClass(status: Hostel['status']): string {
    return hostelStatusClass(status);
  }

  roomPrice(room: Room): string {
    return formatRoomPrice(room.price);
  }

  roomDeposit(room: Room): string {
    return formatRoomPrice(room.deposit);
  }

  roomArea(room: Room): string {
    return formatRoomArea(room.area);
  }

  roomStatusText(status: Room['status']): string {
    return roomStatusLabel(status);
  }

  roomStatusTone(status: Room['status']): string {
    return roomStatusClass(status);
  }

  roomUpdatedAt(room: Room): string {
    return formatDateTime(room.updatedAt) || formatDate(room.createdAt) || 'Chưa cập nhật';
  }

  fullAddress(hostel: Hostel): string {
    return formatHostelAddress(hostel);
  }

  createdAt(hostel: Hostel): string {
    return formatDate(hostel.createdAt) || 'Chưa cập nhật';
  }

  updatedAt(hostel: Hostel): string {
    return formatDateTime(hostel.updatedAt) || 'Chưa cập nhật';
  }

  hasCoordinates(hostel: Hostel): boolean {
    return hostel.latitude !== null && hostel.longitude !== null;
  }

  description(hostel: Hostel): string {
    return hostel.description?.trim() || 'Chưa có mô tả cho nhà trọ này.';
  }

  coordinateText(hostel: Hostel): string {
    if (hostel.latitude === null || hostel.longitude === null) return '';
    return `${hostel.latitude.toFixed(7)}, ${hostel.longitude.toFixed(7)}`;
  }

  get canToggleStatus(): boolean {
    if (!this.hostel) return false;
    return this.hostel.status === 'ACTIVE' || this.hostel.status === 'INACTIVE';
  }

  toggleStatus(): void {
    const hostel = this.hostel;
    if (!hostel || this.togglingStatus || !this.canToggleStatus) return;

    const targetStatus: Hostel['status'] = hostel.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE';
    this.togglingStatus = true;
    this.errorMessage = '';

    this.http.updateHostelStatus(hostel.id, { status: targetStatus }).subscribe({
      next: (res) => {
        this.togglingStatus = false;
        if (!res.data) {
          this.errorMessage = 'Máy chủ không trả về trạng thái mới. Vui lòng thử lại.';
          this.cdr.markForCheck();
          return;
        }
        this.hostel = res.data;
        this.toast.show(res.message ?? (targetStatus === 'ACTIVE'
          ? 'Đã kích hoạt nhà trọ thành công.'
          : 'Đã tạm ngừng nhà trọ thành công.'));
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.togglingStatus = false;
        this.errorMessage = this.describeStatusError(err);
        this.toast.show(this.errorMessage);
        this.cdr.markForCheck();
      }
    });
  }

  private describeStatusError(error: HttpErrorResponse): string {
    const body = error.error as ApiError | undefined;
    switch (body?.errorCode) {
      case 'AUTH_FORBIDDEN':
        return body?.message ?? 'Bạn không có quyền thay đổi trạng thái nhà trọ này.';
      case 'HOSTEL_NOT_FOUND':
        return body?.message ?? 'Nhà trọ không còn tồn tại. Vui lòng tải lại trang.';
      default:
        return body?.message ?? 'Không thể thay đổi trạng thái nhà trọ. Vui lòng thử lại.';
    }
  }

  private loadHostel(): void {
    if (this.hostelId === null) return;

    const requestSeq = ++this.requestSeq;
    this.loading = true;
    this.errorMessage = '';

    this.http.hostelDetail(this.hostelId).subscribe({
      next: (res) => {
        if (requestSeq !== this.requestSeq) return;

        this.loading = false;

        if (!res.data) {
          this.hostel = null;
          this.errorMessage = 'Máy chủ không trả về thông tin nhà trọ.';
          this.cdr.markForCheck();
          return;
        }

        this.hostel = res.data;
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        if (requestSeq !== this.requestSeq) return;

        this.loading = false;
        this.hostel = null;
        this.errorMessage = describeLoadError(
          err,
          'Không thể tải thông tin nhà trọ. Vui lòng thử lại.'
        );
        this.cdr.markForCheck();
      }
    });
  }

  private loadRooms(): void {
    if (this.hostelId === null) return;

    const requestSeq = ++this.roomsRequestSeq;
    this.roomsLoading = true;
    this.roomsError = '';

    this.http.hostelRooms(this.hostelId).subscribe({
      next: (res) => {
        if (requestSeq !== this.roomsRequestSeq) return;

        this.roomsLoading = false;
        this.rooms = res.data ?? [];
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        if (requestSeq !== this.roomsRequestSeq) return;

        this.roomsLoading = false;
        this.rooms = [];
        this.roomsError = describeLoadError(
          err,
          'Không thể tải danh sách phòng. Vui lòng thử lại.'
        );
        this.cdr.markForCheck();
      }
    });
  }
}
