import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { Observable, Subject, of, throwError } from 'rxjs';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { ApiSuccess } from '../../models/auth.model';
import { Hostel } from '../../models/hostel.model';
import { Listing } from '../../models/listing.model';
import { Room, RoomTenant } from '../../models/room.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { OwnerRoomDetailComponent } from './room-detail';

describe('OwnerRoomDetailComponent', () => {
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
    activeListingResponse: Observable<ApiSuccess<Listing>>,
    tenantResponse: Observable<ApiSuccess<RoomTenant | null>> = of(success(null))
  ): { fixture: ComponentFixture<OwnerRoomDetailComponent>; http: Record<string, ReturnType<typeof vi.fn>> } {
    const http = {
      roomDetail: vi.fn(() => of(success(room))),
      hostelDetail: vi.fn(() => of(success(hostel))),
      roomTenant: vi.fn(() => tenantResponse),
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

  it('changes the room status through the shared dropdown', () => {
    const { fixture, http } = createComponent(
      of({ status: 200, code: 'SUCCESS', message: 'OK' })
    );
    http['updateRoomStatus'].mockReturnValue(of(success({ ...room, status: 'RENTED' })));

    const field = fixture.nativeElement.querySelector('.room-status-field') as HTMLElement;
    const trigger = field.querySelector('.dropdown-trigger') as HTMLButtonElement;
    const selectedValue = (): string =>
      field.querySelector('.dropdown-value')?.textContent?.trim() ?? '';

    expect(field).toBeTruthy();
    expect(field.querySelector('select')).toBeNull();
    expect(selectedValue()).toBe('Trống');
    expect(trigger.getAttribute('aria-label')).toContain('Trạng thái phòng Phòng 101');

    trigger.click();
    fixture.detectChanges();

    const rentedOption = Array.from(
      field.querySelectorAll<HTMLElement>('.dropdown-option')
    ).find((option) => option.textContent?.trim() === 'Đã thuê');
    expect(rentedOption).toBeTruthy();

    rentedOption?.click();
    fixture.detectChanges();

    expect(http['updateRoomStatus']).toHaveBeenCalledWith(9, { status: 'RENTED' });
    expect(fixture.componentInstance.statusSelection).toBe('RENTED');
    expect(fixture.componentInstance.room?.status).toBe('RENTED');
    expect(field.className).toContain('room-status-rented');
    expect(selectedValue()).toBe('Đã thuê');
  });

  it('disables the status dropdown and shows a spinner while saving', () => {
    const pending = new Subject<ApiSuccess<Room>>();
    const { fixture, http } = createComponent(
      of({ status: 200, code: 'SUCCESS', message: 'OK' })
    );
    http['updateRoomStatus'].mockReturnValue(pending);

    const field = fixture.nativeElement.querySelector('.room-status-field') as HTMLElement;
    (field.querySelector('.dropdown-trigger') as HTMLButtonElement).click();
    fixture.detectChanges();

    const rentedOption = Array.from(
      field.querySelectorAll<HTMLElement>('.dropdown-option')
    ).find((option) => option.textContent?.trim() === 'Đã thuê');
    rentedOption?.click();
    fixture.detectChanges();

    const savingTrigger = field.querySelector('.dropdown-trigger') as HTMLButtonElement;
    expect(savingTrigger.disabled).toBe(true);
    expect(field.querySelector('.status-spinner')).toBeTruthy();

    pending.next(success({ ...room, status: 'RENTED' }));
    pending.complete();
    fixture.detectChanges();

    const savedTrigger = field.querySelector('.dropdown-trigger') as HTMLButtonElement;
    expect(savedTrigger.disabled).toBe(false);
    expect(field.querySelector('.status-spinner')).toBeNull();
  });

  it('shows the current tenant details for a rented room', () => {
    const tenant: RoomTenant = {
      contractId: 2,
      rentalRequestId: 1,
      renterId: 21,
      fullName: 'Nguyễn Văn Dev',
      phone: '0932569878',
      email: 'anhdevviet@gmail.com',
      avatarUrl: null,
      contractStatus: 'ACTIVE',
      startDate: '2026-10-31T13:57:12',
      endDate: '2027-10-31T13:57:12',
      monthlyPrice: 3500000,
      deposit: 7000000,
      paymentDueDay: 5
    };
    const { fixture } = createComponent(
      of({ status: 200, code: 'SUCCESS', message: 'OK' }),
      of(success(tenant))
    );

    const card = fixture.nativeElement.querySelector('.tenant-card') as HTMLElement;
    expect(card.textContent).toContain('Nguyễn Văn Dev');
    expect(card.textContent).toContain('Đang thuê');
    expect(card.textContent).toContain('0932569878');
    expect(card.textContent).toContain('anhdevviet@gmail.com');
    expect(card.textContent).toContain('3.500.000 đ');
    expect(card.textContent).toContain('7.000.000 đ');
    expect(card.textContent).toContain('Ngày 5 hàng tháng');
    expect(card.textContent).not.toContain('Chưa có người thuê');
  });

  it('shows a reserved tenant before the contract is active', () => {
    const tenant: RoomTenant = {
      contractId: 3,
      rentalRequestId: 2,
      renterId: 22,
      fullName: 'Trần Thị Thuê',
      phone: null,
      email: 'thue@example.com',
      avatarUrl: null,
      contractStatus: 'PENDING_SIGNATURE',
      startDate: '2026-11-10T00:00:00',
      endDate: null,
      monthlyPrice: 2500000,
      deposit: 2500000,
      paymentDueDay: null
    };
    const { fixture } = createComponent(
      of({ status: 200, code: 'SUCCESS', message: 'OK' }),
      of(success(tenant))
    );

    const card = fixture.nativeElement.querySelector('.tenant-card') as HTMLElement;
    expect(card.textContent).toContain('Trần Thị Thuê');
    expect(card.textContent).toContain('Chờ nhận phòng');
    expect(card.textContent).toContain('2.500.000 đ');
    expect(card.textContent).not.toContain('Ngày thanh toán');
  });
});
