import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';

import { HostelMiniMapComponent } from '../../components/hostel-minimap/hostel-minimap';
import { Hostel } from '../../models/hostel.model';
import { HttpService } from '../../services/http-service';
import { formatDate, formatDateTime } from '../../utils/display/date-format';
import {
  formatHostelAddress,
  hostelStatusClass,
  hostelStatusLabel
} from '../../utils/display/hostel-display';
import { describeLoadError } from '../../utils/http/api-error';

@Component({
  selector: 'app-owner-hostel-detail',
  imports: [RouterLink, HostelMiniMapComponent],
  templateUrl: './hostel-detail.html',
  styleUrl: './hostel-detail.css'
})
export class OwnerHostelDetailComponent implements OnInit {
  hostel: Hostel | null = null;
  hostelId: number | null = null;

  loading = true;
  errorMessage = '';

  private requestSeq = 0;

  constructor(
    private route: ActivatedRoute,
    private http: HttpService,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    this.route.paramMap.pipe(takeUntilDestroyed()).subscribe((params) => {
      const rawId = params.get('hostelId');
      const parsedId = Number(rawId);

      if (!rawId || !Number.isInteger(parsedId) || parsedId <= 0) {
        this.requestSeq++;
        this.hostelId = null;
        this.hostel = null;
        this.loading = false;
        this.errorMessage = 'Mã nhà trọ không hợp lệ.';
        this.cdr.markForCheck();
        return;
      }

      this.hostelId = parsedId;
      this.loadHostel();
    });
  }

  retry(): void {
    this.loadHostel();
  }

  statusLabel(status: Hostel['status']): string {
    return hostelStatusLabel(status);
  }

  statusClass(status: Hostel['status']): string {
    return hostelStatusClass(status);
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
}
