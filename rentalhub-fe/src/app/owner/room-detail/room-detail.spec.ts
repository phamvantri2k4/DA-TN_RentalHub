import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { Observable, Subject, of, throwError } from 'rxjs';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { ApiSuccess } from '../../models/auth.model';
import { Hostel } from '../../models/hostel.model';
import { Listing } from '../../models/listing.model';
import { Room } from '../../models/room.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { OwnerRoomDetailComponent } from './room-detail';

describe('OwnerRoomDetailComponent active listing CTA', () => {
  const room: Room = {
    id: 9,
    hostelId: 5,
    hostelName: 'Nhà trọ An',
    name: 'Phòng 101',
    description: 'Phòng thoáng mát',
    price: 2000000,
    deposit: 1000000,
    area: 18.5,
    status: 'AVAILABLE',
    createdAt: '2026-10-20T10:15:00',
    updatedAt: null
  };

  const hostel: Hostel = {
    id: 5,
    ownerId: 1,
    name: 'Nhà trọ An',
    address: '1 Lê Lợi',
    ward: 'Phường Bến Nghé',
    province: 'TP. Hồ Chí Minh',
    latitude: null,
    longitude: null,
    description: null,
    status: 'ACTIVE',
    createdAt: '2026-10-20T10:15:00',
    updatedAt: null,
    roomCount: 1
  };

  const listing: Listing = {
    id: 31,
    roomId: 9,
    hostelId: 5,
    hostelName: 'Nhà trọ An',
    roomName: 'Phòng 101',
    title: 'Phòng 101 giá tốt',
    description: 'Phòng thoáng mát',
    status: 'PUBLISHED',
    createdAt: '2026-10-20T10:15:00',
    updatedAt: null
  };

  function success<T>(data: T): ApiSuccess<T> {
    return { status: 200, code: 'SUCCESS', message: 'OK', data };
  }

  function createComponent(
    activeListingResponse: Observable<ApiSuccess<Listing>>
  ): { fixture: ComponentFixture<OwnerRoomDetailComponent>; http: Record<string, ReturnType<typeof vi.fn>> } {
    const http = {
      roomDetail: vi.fn(() => of(success(room))),
      hostelDetail: vi.fn(() => of(success(hostel))),
      activeListingForRoom: vi.fn(() => activeListingResponse),
      roomImages: vi.fn(() => of(success([]))),
      deleteRoom: vi.fn(),
      updateRoomStatus: vi.fn()
    };

    TestBed.configureTestingModule({
      imports: [OwnerRoomDetailComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: {
            paramMap: of(convertToParamMap({ hostelId: '5', roomId: '9' }))
          }
        },
        { provide: HttpService, useValue: http },
        { provide: ToastService, useValue: { show: vi.fn(), dismiss: vi.fn() } }
      ]
    });

    const fixture = TestBed.createComponent(OwnerRoomDetailComponent);
    fixture.detectChanges();
    return { fixture, http };
  }

  function ctaText(fixture: ComponentFixture<OwnerRoomDetailComponent>): string {
    return fixture.nativeElement.querySelector('.create-listing-btn')?.textContent ?? '';
  }

  afterEach(() => {
    TestBed.resetTestingModule();
  });

  it('shows a neutral retry action instead of the create CTA when loading the active listing fails', () => {
    const { fixture } = createComponent(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 500,
            error: { message: 'Máy chủ gặp sự cố.' }
          })
      )
    );

    expect(ctaText(fixture)).toContain('Thử tải tin đăng');
    expect(ctaText(fixture)).not.toContain('Đăng tin');
  });

  it('shows the active listing link after a successful retry', () => {
    const { fixture, http } = createComponent(
      throwError(() => new HttpErrorResponse({ status: 500 }))
    );

    http['activeListingForRoom'].mockReturnValue(of(success(listing)));
    fixture.componentInstance.retryActiveListing();
    fixture.detectChanges();

    expect(ctaText(fixture)).toContain('Xem tin đăng');
    expect(http['activeListingForRoom']).toHaveBeenCalledTimes(2);
  });

  it('does not offer the create CTA until the active-listing lookup succeeds', () => {
    const activeListingResponse = new Subject<ApiSuccess<Listing>>();
    const { fixture } = createComponent(activeListingResponse);

    expect(ctaText(fixture)).toBe('');

    activeListingResponse.next({ status: 200, code: 'SUCCESS', message: 'OK' });
    activeListingResponse.complete();
    fixture.detectChanges();

    expect(ctaText(fixture)).toContain('Đăng tin');
  });

  it('shows the create CTA only when the room has no active listing', () => {
    const { fixture } = createComponent(of({ status: 200, code: 'SUCCESS', message: 'OK' }));

    expect(ctaText(fixture)).toContain('Đăng tin');
  });
});
