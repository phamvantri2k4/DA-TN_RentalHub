import { ChangeDetectorRef, Directive, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Observable, Subject, debounceTime, distinctUntilChanged } from 'rxjs';

import { ApiSuccess } from '../../models/auth.model';
import { PageData } from '../../models/paging.model';
import { describeLoadError } from '../../utils/http/api-error';

export interface OwnerCollectionListOptions {
  pageSize: number;
  emptyDataMessage: string;
  loadErrorMessage: string;
}

/** Shared search, incremental loading and request-state logic for owner collection list pages. */
@Directive()
export abstract class OwnerCollectionListBase<T> implements OnInit {
  keyword = '';
  items: T[] = [];
  totalElements = 0;
  totalPages = 0;
  page = 0;

  loading = true;
  loadingMore = false;
  errorMessage = '';

  protected readonly pageSize: number;

  private readonly emptyDataMessage: string;
  private readonly loadErrorMessage: string;
  private readonly keywordInput = new Subject<string>();
  private requestSeq = 0;

  protected constructor(
    protected readonly cdr: ChangeDetectorRef,
    options: OwnerCollectionListOptions
  ) {
    this.pageSize = options.pageSize;
    this.emptyDataMessage = options.emptyDataMessage;
    this.loadErrorMessage = options.loadErrorMessage;

    this.keywordInput
      .pipe(debounceTime(320), distinctUntilChanged(), takeUntilDestroyed())
      .subscribe(() => {
        this.page = 0;
        this.loadItems();
      });
  }

  ngOnInit(): void {
    this.loadItems();
  }

  get hasMore(): boolean {
    return this.page + 1 < this.totalPages;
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

  /** Cuộn gần cuối danh sách → nạp tiếp trang kế tiếp (không dùng nút phân trang). */
  loadMore(): void {
    if (this.loading || this.loadingMore || !this.hasMore) return;

    const requestSeq = ++this.requestSeq;
    const nextPage = this.page + 1;
    this.page = nextPage;
    this.loadingMore = true;

    this.fetchPage(this.keyword.trim()).subscribe({
      next: (res) => {
        if (requestSeq !== this.requestSeq) return;

        this.loadingMore = false;
        if (!res.data) {
          this.page = nextPage - 1;
          this.cdr.markForCheck();
          return;
        }

        this.items = [...this.items, ...(res.data.content ?? [])];
        this.totalElements = res.data.totalElements ?? this.totalElements;
        this.totalPages = res.data.totalPages ?? this.totalPages;
        this.page = res.data.page ?? nextPage;
        this.cdr.markForCheck();
      },
      error: () => {
        if (requestSeq !== this.requestSeq) return;

        this.loadingMore = false;
        this.page = nextPage - 1;
        this.cdr.markForCheck();
      }
    });
  }

  retry(): void {
    this.loadItems();
  }

  protected removeItem(match: (item: T) => boolean): void {
    this.items = this.items.filter((item) => !match(item));
    this.totalElements = Math.max(0, this.totalElements - 1);

    if (this.items.length === 0 && this.page > 0) {
      this.page -= 1;
      this.loadItems();
      return;
    }

    this.totalPages = Math.ceil(this.totalElements / this.pageSize);
    this.cdr.markForCheck();
  }

  protected abstract fetchPage(keyword: string): Observable<ApiSuccess<PageData<T>>>;

  protected loadItems(): void {
    const requestSeq = ++this.requestSeq;
    this.loading = true;
    this.loadingMore = false;
    this.errorMessage = '';

    this.fetchPage(this.keyword.trim()).subscribe({
      next: (res) => {
        if (requestSeq !== this.requestSeq) return;

        this.loading = false;

        if (!res.data) {
          this.items = [];
          this.totalElements = 0;
          this.totalPages = 0;
          this.errorMessage = this.emptyDataMessage;
          this.cdr.markForCheck();
          return;
        }

        this.items = res.data.content ?? [];
        this.totalElements = res.data.totalElements ?? 0;
        this.totalPages = res.data.totalPages ?? 0;
        this.page = res.data.page ?? this.page;
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        if (requestSeq !== this.requestSeq) return;

        this.loading = false;
        this.items = [];
        this.totalElements = 0;
        this.totalPages = 0;
        this.errorMessage = describeLoadError(err, this.loadErrorMessage);
        this.cdr.markForCheck();
      }
    });
  }
}
