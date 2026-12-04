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
      ],
    });

    // Mô phỏng URL hiện tại cho OriginNavigationService (peekOrigin đọc router.url).
    if (options?.currentUrl) {
      const router = TestBed.inject(Router);
      Object.defineProperty(router, 'url', { value: options.currentUrl, configurable: true });
    }

    const fixture = TestBed.createComponent(CreateRoomComponent);
    fixture.detectChanges();

    return { fixture, http };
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

  it('saves the selected amenities after the room is created', () => {
    const { fixture, http } = createComponent();
    fillValidForm(fixture);

    fixture.componentInstance.toggleAmenity('PARKING');
    fixture.componentInstance.submit();

    expect(http.createRoom).toHaveBeenCalledWith(
      expect.objectContaining({ hostelId: 5, name: 'Phòng 102', price: 2500000 }),
    );
    expect(http.updateRoomAmenities).toHaveBeenCalledWith(room.id, ['PARKING']);
    expect(fixture.componentInstance.createdRoom).toEqual(room);
    expect(fixture.componentInstance.savingAmenities).toBe(false);
  });

  it('skips the amenity request when no amenity was selected', () => {
    const { fixture, http } = createComponent();
    fillValidForm(fixture);

    fixture.componentInstance.submit();

    expect(http.createRoom).toHaveBeenCalled();
    expect(http.updateRoomAmenities).not.toHaveBeenCalled();
  });

  it('keeps the created room and shows an edit link when amenities fail to save', () => {
    const { fixture } = createComponent({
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

    const component = fixture.componentInstance;
    expect(component.createdRoom).toEqual(room);
    expect(component.savingAmenities).toBe(false);
    expect(component.amenitySaveError).toContain('Phòng đã được tạo nhưng tiện ích chưa lưu được.');
    expect(component.amenitySaveError).toContain('Tiện ích không hợp lệ.');
    expect(fixture.nativeElement.textContent).toContain(
      'Phòng đã được tạo nhưng tiện ích chưa lưu được.',
    );

    const link = fixture.nativeElement.querySelector(
      '.success-alert a.alert-action',
    ) as HTMLAnchorElement | null;
    expect(link).toBeTruthy();
    expect(link?.getAttribute('href')).toBe('/owner/hostels/5/rooms/9/edit');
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

  it('clears the selection when creating another room', () => {
    const { fixture } = createComponent();
    fillValidForm(fixture);

    fixture.componentInstance.toggleAmenity('PARKING');
    fixture.componentInstance.submit();
    fixture.componentInstance.submitAnother();

    expect(fixture.componentInstance.selectedAmenities.size).toBe(0);
    expect(fixture.componentInstance.amenitySaveError).toBe('');
    expect(fixture.componentInstance.createdRoom).toBeNull();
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
