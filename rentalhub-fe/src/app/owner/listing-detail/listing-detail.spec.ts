import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { Observable, of, throwError } from 'rxjs';
import { describe, expect, it, vi } from 'vitest';

import { ApiSuccess } from '../../models/auth.model';
import { ListingDetail } from '../../models/listing.model';
import { HttpService } from '../../services/http-service';
import { ListingDetailComponent } from './listing-detail';

describe('ListingDetailComponent', () => {
  const detail: ListingDetail = {
    id: 31,
    roomId: 9,
    hostelId: 5,
    hostelName: 'Nhà trọ An',
    hostelAddress: '1 Lê Lợi',
    hostelWard: 'Phường Bến Nghé',
    hostelProvince: 'TP. Hồ Chí Minh',
    roomName: 'Phòng 101',
    price: 2000000,
    deposit: 1000000,
    area: 18.5,
    roomStatus: 'AVAILABLE',
    title: 'Phòng 101 giá tốt',
    description: 'Phòng thoáng mát, gần trung tâm',
    status: 'PUBLISHED',
    images: [
      { id: 1, roomId: 9, imageUrl: 'https://example.com/1.jpg', sortOrder: 0, createdAt: '' },
      { id: 2, roomId: 9, imageUrl: 'https://example.com/2.jpg', sortOrder: 1, createdAt: '' }
    ],
    createdAt: '2026-10-20T10:15:00',
    updatedAt: null
  };

  function success(data: ListingDetail): ApiSuccess<ListingDetail> {
    return { status: 200, code: 'SUCCESS', message: 'OK', data };
  }

  function createComponent(
    response: Observable<ApiSuccess<ListingDetail>>
  ): ComponentFixture<ListingDetailComponent> {
    TestBed.configureTestingModule({
      imports: [ListingDetailComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: { paramMap: of(convertToParamMap({ listingId: '31' })) }
        },
        { provide: HttpService, useValue: { listingDetail: vi.fn(() => response) } }
      ]
    });

    const fixture = TestBed.createComponent(ListingDetailComponent);
    fixture.detectChanges();
    return fixture;
  }

  it('renders the aggregated listing, gallery and room back link', () => {
    const fixture = createComponent(of(success(detail)));
    const component = fixture.componentInstance;

    expect(fixture.nativeElement.querySelector('.page-title').textContent).toContain(
      'Phòng 101 giá tốt'
    );
    expect(fixture.nativeElement.querySelectorAll('.gallery-thumb').length).toBe(2);
    expect(fixture.nativeElement.querySelector('.secondary-action').getAttribute('href')).toBe(
      '/owner/listings/31/edit'
    );
    expect(component.imageCount).toBe(2);
    expect(component.backLink).toBe('/owner/hostels/5/rooms/9');
    expect(component.backLabel).toBe('Về chi tiết phòng');
  });

  it('falls back to the listing collection when the listing cannot be loaded', () => {
    const fixture = createComponent(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 404,
            error: { errorCode: 'POST_NOT_FOUND', message: 'Không tìm thấy tin đăng.' }
          })
      )
    );
    const component = fixture.componentInstance;

    expect(fixture.nativeElement.textContent).toContain('Không tìm thấy tin đăng');
    expect(component.canRetry).toBe(false);
    expect(component.backLink).toBe('/owner/listings');
    expect(component.backLabel).toBe('Về danh sách tin đăng');
  });

  it('shows a permission message and no retry for a forbidden listing', () => {
    const fixture = createComponent(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 403,
            error: {
              errorCode: 'AUTH_FORBIDDEN',
              message: 'Bạn không có quyền xem tin đăng này.'
            }
          })
      )
    );
    const component = fixture.componentInstance;

    expect(fixture.nativeElement.textContent).toContain('Không có quyền xem tin đăng');
    expect(component.canRetry).toBe(false);
    expect(component.backLink).toBe('/owner/listings');
  });

  it('treats a missing image list as empty', () => {
    const fixture = createComponent(of(success({ ...detail, images: undefined as never })));
    const component = fixture.componentInstance;

    expect(component.imageCount).toBe(0);
    expect(fixture.nativeElement.querySelectorAll('.gallery-thumb').length).toBe(0);
    expect(fixture.nativeElement.textContent).toContain('Phòng chưa có ảnh');
  });
});
