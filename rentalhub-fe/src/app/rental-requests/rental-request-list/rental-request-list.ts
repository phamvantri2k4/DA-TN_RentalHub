import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { RouterLink } from '@angular/router';

import { ApiSuccess, UserProfile } from '../../models/auth.model';
import { PageData } from '../../models/paging.model';
import { RentalRequest, RentalRequestStatus } from '../../models/rental-request.model';
import { AuthService } from '../../services/auth.service';
import { HttpService } from '../../services/http-service';
import { formatDateTimeText } from '../../utils/display/date-format';
import {
  RENTAL_REQUEST_STATUS_FILTER_OPTIONS,
  rentalRequestStatusClass,
  rentalRequestStatusLabel,
  rentalRequestTypeLabel
} from '../../utils/display/rental-request-display';
import { describeLoadError } from '../../utils/http/api-error';

const PAGE_SIZE = 9;

@Component({
  selector: 'app-rental-request-list',
  imports: [RouterLink],
  styleUrls: ['../../renter/room-search/room-search.css', './rental-request-list.css'],
  templateUrl: './rental-request-list.html'
})
export class RentalRequestListComponent implements OnInit {
  requests: RentalRequest[] = [];
  totalElements = 0;
  totalPages = 0;
  page = 0;

  loading = true;
  errorMessage = '';
  statusFilter: RentalRequestStatus | '' = '';
  role: UserProfile['role'] = 'RENTER';

  readonly statusOptions = RENTAL_REQUEST_STATUS_FILTER_OPTIONS;
  readonly statusLabel = rentalRequestStatusLabel;
  readonly statusClass = rentalRequestStatusClass;
  readonly typeLabel = rentalRequestTypeLabel;
  readonly sentAtText = formatDateTimeText;

  private requestSeq = 0;

  constructor(
    private http: HttpService,
    private auth: AuthService,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    this.role = this.auth.getSession()?.user.role ?? 'RENTER';
    this.loadRequests();
  }

  get isOwnerView(): boolean {
    return this.role === 'OWNER';
  }

  get pageLabel(): string {
    return `Trang ${this.page + 1} / ${Math.max(this.totalPages, 1)}`;
  }

  get canGoPrevious(): boolean {
    return this.page > 0 && !this.loading;
  }

  get canGoNext(): boolean {
    return this.page + 1 < this.totalPages && !this.loading;
  }

  selectStatus(status: RentalRequestStatus | ''): void {
    if (this.statusFilter === status) return;

    this.statusFilter = status;
    this.page = 0;
    this.loadRequests();
  }

  retry(): void {
    this.loadRequests();
  }

  previousPage(): void {
    if (!this.canGoPrevious) return;
    this.page -= 1;
    this.loadRequests();
  }

  nextPage(): void {
    if (!this.canGoNext) return;
    this.page += 1;
    this.loadRequests();
  }

  private loadRequests(): void {
    const requestSeq = ++this.requestSeq;
    this.loading = true;
    this.errorMessage = '';
    this.cdr.markForCheck();

    this.http.rentalRequests(this.page, PAGE_SIZE, this.statusFilter).subscribe({
      next: (res: ApiSuccess<PageData<RentalRequest>>) => {
        if (requestSeq !== this.requestSeq) return;

        this.loading = false;
        this.requests = res.data?.content ?? [];
        this.totalElements = res.data?.totalElements ?? 0;
        this.totalPages = res.data?.totalPages ?? 0;
        this.page = res.data?.page ?? this.page;
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        if (requestSeq !== this.requestSeq) return;

        this.loading = false;
        this.requests = [];
        this.totalElements = 0;
        this.totalPages = 0;
        this.errorMessage = describeLoadError(
          err,
          'Không thể tải danh sách yêu cầu thuê. Vui lòng thử lại.'
        );
        this.cdr.markForCheck();
      }
    });
  }
}
