import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { Subject, of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiSuccess } from '../../models/auth.model';
import { Listing } from '../../models/listing.model';
import { PageData } from '../../models/paging.model';
import { HttpService } from '../../services/http-service';
import { OwnerListingListComponent } from './listing-list';

describe('OwnerListingListComponent', () => {
  const listing: Listing = {
    id: 31,
    roomId: 9,
    hostelId: 5,
    hostelName: 'Nhà trọ An',
    roomName: 'Phòng 101',
    title: 'Phòng 101 giá tốt',
    description: 'Phòng thoáng mát, gần trung tâm',
    status: 'PUBLISHED',
    createdAt: '2026-10-20T10:15:00',
    updatedAt: null
  };

  let postList: ReturnType<typeof vi.fn>;

  function page(content: Listing[]): ApiSuccess<PageData<Listing>> {
    return {
      status: 200,
      code: 'SUCCESS',
      message: 'OK',
      data: {
        content,
        page: 0,
        size: 9,
        totalElements: content.length,
        totalPages: 1
      }
    };
  }

  function createComponent(): ComponentFixture<OwnerListingListComponent> {
    const fixture = TestBed.createComponent(OwnerListingListComponent);
    fixture.detectChanges();
    return fixture;
  }

  beforeEach(() => {
    postList = vi.fn(() => of(page([listing])));
    TestBed.configureTestingModule({
      imports: [OwnerListingListComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        { provide: HttpService, useValue: { postList } }
      ]
    });
  });

  afterEach(() => {
    vi.useRealTimers();
    TestBed.resetTestingModule();
  });

  it('renders the owner listing cards returned by the API', () => {
    const fixture = createComponent();

    expect(postList).toHaveBeenCalledWith({ page: 0, size: 9, keyword: '' });
    expect(fixture.nativeElement.querySelectorAll('.listing-card').length).toBe(1);
    expect(fixture.nativeElement.textContent).toContain('Phòng 101 giá tốt');
    expect(fixture.nativeElement.textContent).toContain('Đang hiển thị');
  });

  it('renders the empty state when the owner has no listing', () => {
    postList.mockReturnValue(of(page([])));

    const fixture = createComponent();

    expect(fixture.nativeElement.textContent).toContain('Bạn chưa có tin đăng nào');
  });

  it('renders a retry state when the list request fails', () => {
    postList.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 500,
            error: { message: 'Máy chủ gặp sự cố.' }
          })
      )
    );

    const fixture = createComponent();

    expect(postList).toHaveBeenCalledTimes(1);
    expect(fixture.nativeElement.textContent).toContain('Máy chủ gặp sự cố.');
  });

  it('debounces keyword changes and reloads from the first page', () => {
    vi.useFakeTimers();
    const fixture = createComponent();

    fixture.componentInstance.onKeywordChange('101');
    vi.advanceTimersByTime(320);
    fixture.detectChanges();

    expect(postList).toHaveBeenLastCalledWith({ page: 0, size: 9, keyword: '101' });
    expect(postList).toHaveBeenCalledTimes(2);
  });

  it('ignores a stale search response that arrives after a newer request', () => {
    vi.useFakeTimers();
    const first = new Subject<ApiSuccess<PageData<Listing>>>();
    const second = new Subject<ApiSuccess<PageData<Listing>>>();
    postList.mockReturnValueOnce(first).mockReturnValueOnce(second);
    const fixture = createComponent();

    fixture.componentInstance.onKeywordChange('101');
    vi.advanceTimersByTime(320);
    second.next(page([]));
    first.next(page([listing]));
    fixture.detectChanges();

    expect(fixture.componentInstance.listings.length).toBe(0);
    expect(fixture.nativeElement.textContent).toContain('Không tìm thấy tin đăng phù hợp');
  });
});
