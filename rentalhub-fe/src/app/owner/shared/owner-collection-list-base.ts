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

/** Shared search, pagination and request-state logic for owner collection list pages. */
@Directive()
export abstract class OwnerCollectionListBase<T> implements OnInit {
  keyword = '';
  items: T[] = [];
  totalElements = 0;
  totalPages = 0;
  page = 0;

  loading = true;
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
    this.loadItems();
  }

  nextPage(): void {
    if (!this.canGoNext) return;
    this.page += 1;
    this.loadItems();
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
