import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';

import { ApiSuccess } from '../../models/auth.model';
import { Report, ReportStatus } from '../../models/report.model';
import { PageData } from '../../models/paging.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { formatDateTimeText } from '../../utils/display/date-format';
import { describeLoadError } from '../../utils/http/api-error';

const PAGE_SIZE = 20;

/** Lý do báo cáo nhanh cho người thuê chọn. */
export const REPORT_REASON_OPTIONS = [
  'Thông tin sai sự thật',
  'Phòng đã cho thuê',
  'Giá không đúng',
  'Spam / lừa đảo',
  'Nội dung không phù hợp',
  'Khác'
] as const;

@Component({
  selector: 'app-admin-report-list',
  imports: [FormsModule],
  templateUrl: './report-list.html',
  styleUrl: './report-list.css'
})
export class AdminReportListComponent implements OnInit {
  reports: Report[] = [];
  totalElements = 0;
  page = 0;
  totalPages = 0;

  statusFilter: ReportStatus | '' = '';
  readonly statusOptions: { value: ReportStatus | ''; label: string }[] = [
    { value: '', label: 'Tất cả trạng thái' },
    { value: 'PENDING', label: 'Chờ xử lý' },
    { value: 'REVIEWING', label: 'Đang xử lý' },
    { value: 'ACCEPTED', label: 'Đã chấp nhận' },
    { value: 'REJECTED', label: 'Đã loại bỏ' },
    { value: 'CLOSED', label: 'Đã đóng' }
  ];

  loading = true;
  errorMessage = '';

  /** Báo cáo đang mở panel xử lý. */
  activeReport: Report | null = null;
  reviewNote = '';
  actionBusy = false;
  actionError = '';

  constructor(
    private http: HttpService,
    private toast: ToastService,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    this.loadReports();
  }

  loadReports(): void {
    this.loading = true;
    this.errorMessage = '';
    this.cdr.markForCheck();

    this.http.reports(this.statusFilter, this.page, PAGE_SIZE).subscribe({
      next: (res: ApiSuccess<PageData<Report>>) => {
        this.reports = res.data?.content ?? [];
        this.totalElements = res.data?.totalElements ?? 0;
        this.totalPages = res.data?.totalPages ?? 0;
        this.loading = false;
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.loading = false;
        this.errorMessage = describeLoadError(err, 'Không thể tải danh sách báo cáo.');
        this.cdr.markForCheck();
      }
    });
  }

  onStatusChange(status: ReportStatus | ''): void {
    this.statusFilter = status;
    this.page = 0;
    this.loadReports();
  }

  nextPage(): void {
    if (this.page + 1 >= this.totalPages) return;
    this.page += 1;
    this.loadReports();
  }

  prevPage(): void {
    if (this.page === 0) return;
    this.page -= 1;
    this.loadReports();
  }

  openReview(report: Report): void {
    this.activeReport = report;
    this.reviewNote = report.reviewNote ?? '';
    this.actionError = '';
    this.cdr.markForCheck();
  }

  closeReview(): void {
    this.activeReport = null;
    this.actionError = '';
    this.cdr.markForCheck();
  }

  /** Nhận xử lý: PENDING → REVIEWING. */
  startReview(): void {
    const report = this.activeReport;
    if (!report || this.actionBusy) return;

    this.actionBusy = true;
    this.http.startReportReview(report.id).subscribe({
      next: (res: ApiSuccess<Report>) => {
        this.actionBusy = false;
        if (res.data) this.applyUpdate(res.data);
        this.toast.show('Đã nhận xử lý báo cáo.');
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.actionBusy = false;
        this.actionError = describeLoadError(err, 'Không thể nhận xử lý báo cáo.');
        this.cdr.markForCheck();
      }
    });
  }

  /** Chốt báo cáo: accepted = tin vi phạm (ẩn tin), ngược lại chỉ loại bỏ báo cáo. */
  resolve(accepted: boolean): void {
    const report = this.activeReport;
    if (!report || this.actionBusy) return;

    this.actionBusy = true;
    this.actionError = '';
    const payload = { reviewNote: this.reviewNote };
    const request$ = accepted
      ? this.http.acceptReport(report.id, payload)
      : this.http.rejectReport(report.id, payload);

    request$.subscribe({
      next: (res: ApiSuccess<Report>) => {
        if (res.data) this.applyUpdate(res.data);
        // Khi chấp nhận (tin vi phạm) → ẩn luôn tin đăng để đồng bộ hai bên.
        if (accepted) {
          this.moderateListing(report.postId, 'HIDDEN');
        } else {
          this.actionBusy = false;
          this.toast.show('Đã loại bỏ báo cáo.');
          this.closeReview();
        }
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.actionBusy = false;
        this.actionError = describeLoadError(err, 'Không thể chốt báo cáo.');
        this.cdr.markForCheck();
      }
    });
  }

  /** Ẩn/hiện tin đăng bị báo cáo, cập nhật trạng thái hiển thị lên UI. */
  moderateListing(postId: number, status: 'PUBLISHED' | 'HIDDEN'): void {
    this.http.moderateListing(postId, status).subscribe({
      next: () => {
        this.actionBusy = false;
        this.toast.show(status === 'HIDDEN' ? 'Đã ẩn tin đăng vi phạm.' : 'Đã hiển thị lại tin đăng.');
        this.closeReview();
        this.loadReports();
      },
      error: (err: HttpErrorResponse) => {
        this.actionBusy = false;
        this.actionError = describeLoadError(err, 'Không thể cập nhật trạng thái tin đăng.');
        this.cdr.markForCheck();
      }
    });
  }

  statusLabel(status: ReportStatus): string {
    switch (status) {
      case 'PENDING': return 'Chờ xử lý';
      case 'REVIEWING': return 'Đang xử lý';
      case 'ACCEPTED': return 'Đã chấp nhận';
      case 'REJECTED': return 'Đã loại bỏ';
      case 'CLOSED': return 'Đã đóng';
      default: return status;
    }
  }

  statusClass(status: ReportStatus): string {
    return `status-${status.toLowerCase()}`;
  }

  createdAtText(report: Report): string {
    return formatDateTimeText(report.createdAt);
  }

  trackReport(_index: number, report: Report): number {
    return report.id;
  }

  private applyUpdate(updated: Report): void {
    this.reports = this.reports.map((r) => (r.id === updated.id ? updated : r));
    if (this.activeReport?.id === updated.id) this.activeReport = updated;
  }
}
