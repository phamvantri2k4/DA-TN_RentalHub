import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Subject, debounceTime, distinctUntilChanged } from 'rxjs';

import { Hostel } from '../../models/hostel.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { describeLoadError } from '../../utils/http/api-error';
import { HostelCardComponent } from '../hostel-card/hostel-card';

const PAGE_SIZE = 9;

@Component({
  selector: 'app-owner-hostel-list',
  imports: [FormsModule, RouterLink, HostelCardComponent],
  templateUrl: './hostel-list.html',
  styleUrl: './hostel-list.css'
})
export class OwnerHostelListComponent implements OnInit {
  keyword = '';
  hostels: Hostel[] = [];
  totalElements = 0;
  totalPages = 0;
  page = 0;

  loading = true;
  errorMessage = '';

  private readonly keywordInput = new Subject<string>();
  private requestSeq = 0;

  constructor(
    private http: HttpService,
    private toast: ToastService,
    private cdr: ChangeDetectorRef
  ) {
    this.keywordInput
      .pipe(debounceTime(320), distinctUntilChanged(), takeUntilDestroyed())
      .subscribe(() => {
        this.page = 0;
        this.loadHostels();
      });
  }

  ngOnInit(): void {
    this.loadHostels();
  }

  get hasKeyword(): boolean {
    return this.keyword.trim().length > 0;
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

  onKeywordChange(value: string): void {
    this.keyword = value;
    this.keywordInput.next(value);
  }

  clearSearch(): void {
    this.keyword = '';
    this.page = 0;
    this.keywordInput.next('');
  }

  previousPage(): void {
    if (!this.canGoPrevious) return;
    this.page -= 1;
    this.loadHostels();
  }

  nextPage(): void {
    if (!this.canGoNext) return;
    this.page += 1;
    this.loadHostels();
  }

  retry(): void {
    this.loadHostels();
  }

  onHostelDeleted(hostelId: number): void {
    this.hostels = this.hostels.filter((hostel) => hostel.id !== hostelId);
    this.totalElements = Math.max(0, this.totalElements - 1);
    this.toast.show(`Đã xoá nhà trọ thành công.`);
    if (this.hostels.length === 0 && this.page > 0) {
      this.page -= 1;
      this.loadHostels();
      return;
    }
    this.totalPages = Math.ceil(this.totalElements / PAGE_SIZE);
    this.cdr.markForCheck();
  }

  private loadHostels(): void {
    const requestSeq = ++this.requestSeq;
    this.loading = true;
    this.errorMessage = '';

    this.http
      .hostelList({
        page: this.page,
        size: PAGE_SIZE,
        keyword: this.keyword.trim()
      })
      .subscribe({
        next: (res) => {
          if (requestSeq !== this.requestSeq) return;

          this.loading = false;

          if (!res.data) {
            this.hostels = [];
            this.totalElements = 0;
            this.totalPages = 0;
            this.errorMessage = 'Máy chủ không trả về danh sách nhà trọ.';
            this.cdr.markForCheck();
            return;
          }

          this.hostels = res.data.content ?? [];
          this.totalElements = res.data.totalElements ?? 0;
          this.totalPages = res.data.totalPages ?? 0;
          this.page = res.data.page ?? this.page;
          this.cdr.markForCheck();
        },
        error: (err: HttpErrorResponse) => {
          if (requestSeq !== this.requestSeq) return;

          this.loading = false;
          this.hostels = [];
          this.totalElements = 0;
          this.totalPages = 0;
          this.errorMessage = describeLoadError(
            err,
            'Không thể tải danh sách nhà trọ. Vui lòng thử lại.'
          );
          this.cdr.markForCheck();
        }
      });
  }
}
