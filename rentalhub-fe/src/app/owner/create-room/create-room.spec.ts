import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { Observable, of, throwError } from 'rxjs';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { ApiSuccess } from '../../models/auth.model';
import { Hostel } from '../../models/hostel.model';
import { AmenityOption, Room, RoomAmenities } from '../../models/room.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { CreateRoomComponent } from './create-room';

describe('CreateRoomComponent', () => {
  const hostel: Hostel = {
    id: 5,
    ownerId: 3,
    name: 'Nhà trọ An',
    address: '12 Nguyễn Trãi',
    ward: 'Bến Thành',
    province: 'TP. Hồ Chí Minh',
    latitude: null,
    longitude: null,
    description: null,
    status: 'ACTIVE',
    createdAt: '2026-10-01T08:00:00',
    updatedAt: null,
    roomCount: 4,
  };

  const room: Room = {
    id: 9,
    hostelId: 5,
    hostelName: 'Nhà trọ An',
    name: 'Phòng 102',
    description: null,
    price: 2500000,
    deposit: 0,
    area: null,
    status: 'AVAILABLE',
    createdAt: '2026-11-14T09:00:00',
    updatedAt: null,
  };

  const catalog: AmenityOption[] = [
    { id: 1, code: 'MEZZANINE', name: 'Gác lửng', category: 'ROOM_FEATURE', selected: false },
    { id: 5, code: 'PARKING', name: 'Chỗ để xe', category: 'FACILITY', selected: false },
  ];

  function success<T>(data: T, message = 'Thành công'): ApiSuccess<T> {
    return { status: 200, code: 'SUCCESS', message, data };
  }

  function createComponent(options?: {
    amenitiesResponse?: Observable<ApiSuccess<AmenityOption[]>>;
    amenitySaveResponse?: Observable<ApiSuccess<RoomAmenities>>;
    currentUrl?: string;
  }) {
    const http = {
      hostelDetail: vi.fn(() => of(success(hostel))),
      amenities: vi.fn(() => options?.amenitiesResponse ?? of(success(catalog))),
      createRoom: vi.fn(() => of(success(room, 'Tạo phòng thành công.'))),
      updateRoomAmenities: vi.fn(
        () =>
          options?.amenitySaveResponse ??
          of(success({ roomId: room.id, amenities: catalog }, 'Cập nhật tiện ích phòng thành công.')),
      ),
    };

    const toast = { show: vi.fn() };

    TestBed.configureTestingModule({
      imports: [CreateRoomComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: {
            paramMap: of(convertToParamMap({ hostelId: '5' })),
          },
        },
        { provide: HttpService, useValue: http },
        { provide: ToastService, useValue: toast },
      ],
    });

    // Mô phỏng URL hiện tại cho OriginNavigationService (peekOrigin đọc router.url).
    if (options?.currentUrl) {
      const router = TestBed.inject(Router);
      Object.defineProperty(router, 'url', { value: options.currentUrl, configurable: true });
    }

    const navigateSpy = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

    const fixture = TestBed.createComponent(CreateRoomComponent);
    fixture.detectChanges();

    return { fixture, http, toast, navigateSpy };
  }

  function fillValidForm(fixture: ReturnType<typeof createComponent>['fixture']): void {
    fixture.componentInstance.form.name = 'Phòng 102';
    fixture.componentInstance.form.price = 2500000;
  }

  afterEach(() => {
    sessionStorage.clear();
    TestBed.resetTestingModule();
  });

  it('loads the amenity catalog and shows the picker on the create form', () => {
    const { fixture, http } = createComponent();

    expect(http.amenities).toHaveBeenCalledTimes(1);
    expect(fixture.componentInstance.amenityOptions).toEqual(catalog);
    expect(fixture.nativeElement.querySelector('.form-layout app-room-amenity-picker')).toBeTruthy();
    expect(fixture.nativeElement.textContent).toContain('Tiện ích phòng');
    expect(fixture.nativeElement.textContent).toContain('Gác lửng');
    expect(fixture.nativeElement.textContent).toContain(
      'Tiện ích sẽ được lưu ngay sau khi phòng được tạo.',
    );
  });

  it('saves the selected amenities and navigates to the room list after create', () => {
    const { fixture, http, toast, navigateSpy } = createComponent();
    fillValidForm(fixture);

    fixture.componentInstance.toggleAmenity('PARKING');
    fixture.componentInstance.submit();

    expect(http.createRoom).toHaveBeenCalledWith(
      expect.objectContaining({ hostelId: 5, name: 'Phòng 102', price: 2500000 }),
    );
    expect(http.updateRoomAmenities).toHaveBeenCalledWith(room.id, ['PARKING']);
    expect(toast.show).toHaveBeenCalledWith('Đã tạo phòng thành công.');
    expect(navigateSpy).toHaveBeenCalledWith(['/owner/hostels', hostel.id]);
  });

  it('skips the amenity request when no amenity was selected', () => {
    const { fixture, http } = createComponent();
    fillValidForm(fixture);

    fixture.componentInstance.submit();

    expect(http.createRoom).toHaveBeenCalled();
    expect(http.updateRoomAmenities).not.toHaveBeenCalled();
  });

  it('still navigates to the room list and notifies when amenities fail to save', () => {
    const { fixture, toast, navigateSpy } = createComponent({
      amenitySaveResponse: throwError(
        () =>
          new HttpErrorResponse({
            status: 400,
            error: { errorCode: 'ROOM_AMENITY_NOT_FOUND', message: 'Tiện ích không hợp lệ.' },
          }),
      ),
    });
    fillValidForm(fixture);

    fixture.componentInstance.toggleAmenity('PARKING');
    fixture.componentInstance.submit();
    fixture.detectChanges();

    expect(toast.show).toHaveBeenCalledWith(
      'Phòng đã tạo nhưng tiện ích chưa lưu được. Tiện ích không hợp lệ.',
    );
    expect(navigateSpy).toHaveBeenCalledWith(['/owner/hostels', hostel.id]);
  });

  it('reloads the catalog when the amenity load failed and retry is requested', () => {
    const { fixture, http } = createComponent({
      amenitiesResponse: throwError(
        () => new HttpErrorResponse({ status: 500, statusText: 'Server Error' }),
      ),
    });

    expect(fixture.componentInstance.amenitiesError).toContain('Không thể tải tiện ích phòng');

    http.amenities.mockReturnValue(of(success(catalog)));
    fixture.componentInstance.retryAmenities();
    fixture.detectChanges();

    expect(http.amenities).toHaveBeenCalledTimes(2);
    expect(fixture.componentInstance.amenitiesError).toBe('');
    expect(fixture.componentInstance.amenityOptions).toEqual(catalog);
  });

  describe('origin navigation', () => {
    it('falls back to the hostel detail page when no origin is captured (direct URL)', () => {
      const { fixture } = createComponent({ currentUrl: '/owner/hostels/5/rooms/create' });

      expect(fixture.componentInstance.backLink).toBe('/owner/hostels/5');
    });

    it('backs to the captured origin page when opened from another page', () => {
      const { fixture } = createComponent({ currentUrl: '/owner/hostels/5/rooms/create' });

      // Người dùng đang ở trang danh sách nhà trọ rồi bấm "Thêm phòng" → entry
      // { target: trang create-room, origin: trang danh sách } được ghi vào sessionStorage.
      sessionStorage.setItem(
        'rh.origin.entry',
        JSON.stringify({
          target: '/owner/hostels/5/rooms/create',
          origin: '/owner/hostels?status=ACTIVE&page=2',
        }),
      );

      expect(fixture.componentInstance.backLink).toBe('/owner/hostels?status=ACTIVE&page=2');
    });

    it('ignores a stale origin that targeted a different page', () => {
      const { fixture } = createComponent({ currentUrl: '/owner/hostels/5/rooms/create' });

      // Entry cũ nhắm trang khác (vd. form sửa phòng) → không dùng, fallback về chi tiết nhà trọ.
      sessionStorage.setItem(
        'rh.origin.entry',
        JSON.stringify({
          target: '/owner/hostels/5/rooms/9/edit',
          origin: '/owner/hostels?status=ACTIVE&page=2',
        }),
      );

      expect(fixture.componentInstance.backLink).toBe('/owner/hostels/5');
    });
  });
});
