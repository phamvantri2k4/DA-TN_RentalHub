import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute, convertToParamMap, provideRouter, Router } from '@angular/router';
import { Observable, of, throwError } from 'rxjs';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { ApiSuccess } from '../../models/auth.model';
import { Room, RoomAmenities } from '../../models/room.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { OwnerRoomEditComponent } from './room-edit';

describe('OwnerRoomEditComponent', () => {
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
    updatedAt: null,
  };

  const amenities: RoomAmenities = {
    roomId: 9,
    amenities: [
      { id: 2, code: 'AIR_CONDITIONER', name: 'Máy lạnh', category: 'APPLIANCE', selected: true },
      { id: 5, code: 'PARKING', name: 'Chỗ để xe', category: 'FACILITY', selected: false },
    ],
  };

  function success<T>(data: T, message = 'Thành công'): ApiSuccess<T> {
    return { status: 200, code: 'SUCCESS', message, data };
  }

  function createComponent(options?: {
    amenitiesResponse?: Observable<ApiSuccess<RoomAmenities>>;
    amenitySaveResponse?: Observable<ApiSuccess<RoomAmenities>>;
  }) {
    const http = {
      roomDetail: vi.fn(() => of(success(room))),
      roomAmenities: vi.fn(() => options?.amenitiesResponse ?? of(success(amenities))),
      updateRoom: vi.fn(() => of(success(room, 'Cập nhật thông tin phòng thành công.'))),
      updateRoomAmenities: vi.fn(
        () =>
          options?.amenitySaveResponse ??
          of(success(amenities, 'Cập nhật tiện ích phòng thành công.')),
      ),
    };
    const toast = { show: vi.fn() };

    TestBed.configureTestingModule({
      imports: [OwnerRoomEditComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: {
            paramMap: of(convertToParamMap({ hostelId: '5', roomId: '9' })),
          },
        },
        { provide: HttpService, useValue: http },
        { provide: ToastService, useValue: toast },
      ],
    });

    const fixture = TestBed.createComponent(OwnerRoomEditComponent);
    fixture.detectChanges();

    const router = TestBed.inject(Router);
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);

    return { fixture, http, toast, navigate };
  }

  afterEach(() => {
    TestBed.resetTestingModule();
  });

  it('loads the room and its amenities into the edit form', () => {
    const { fixture, http } = createComponent();
    const component = fixture.componentInstance;

    expect(http.roomDetail).toHaveBeenCalledWith(9);
    expect(http.roomAmenities).toHaveBeenCalledWith(9);
    expect(component.form.name).toBe('Phòng 101');
    expect(component.amenityOptions).toEqual(amenities.amenities);
    expect([...component.selectedAmenities]).toEqual(['AIR_CONDITIONER']);
    expect(
      fixture.nativeElement.querySelector('.form-layout app-room-amenity-picker'),
    ).toBeTruthy();
    expect(fixture.nativeElement.textContent).toContain('Tiện ích phòng');
  });

  it('saves only the room when the amenity selection did not change', () => {
    const { fixture, http, toast, navigate } = createComponent();

    fixture.componentInstance.submit();

    expect(http.updateRoom).toHaveBeenCalledWith(
      9,
      expect.objectContaining({ name: 'Phòng 101', price: 2000000 }),
    );
    expect(http.updateRoomAmenities).not.toHaveBeenCalled();
    expect(toast.show).toHaveBeenCalledWith('Cập nhật thông tin phòng thành công.');
    expect(navigate).toHaveBeenCalledWith(['/owner/hostels', 5, 'rooms', 9]);
  });

  it('saves the room and the changed amenity selection in one submit', () => {
    const { fixture, http, toast, navigate } = createComponent();

    fixture.componentInstance.toggleAmenity('PARKING');
    fixture.componentInstance.submit();

    expect(http.updateRoomAmenities).toHaveBeenCalledWith(
      9,
      expect.arrayContaining(['AIR_CONDITIONER', 'PARKING']),
    );
    expect(toast.show).toHaveBeenCalledWith('Đã cập nhật thông tin phòng và tiện ích.');
    expect(navigate).toHaveBeenCalledWith(['/owner/hostels', 5, 'rooms', 9]);
  });

  it('shows the amenity load error and still allows saving the room', () => {
    const { fixture, http } = createComponent({
      amenitiesResponse: throwError(
        () => new HttpErrorResponse({ status: 500, statusText: 'Server Error' }),
      ),
    });

    fixture.detectChanges();

    expect(fixture.componentInstance.amenitiesError).toContain('Không thể tải tiện ích phòng');
    expect(fixture.nativeElement.textContent).toContain('Không thể tải tiện ích phòng');

    fixture.componentInstance.submit();

    expect(http.updateRoom).toHaveBeenCalled();
    expect(http.updateRoomAmenities).not.toHaveBeenCalled();
  });

  it('reports a partial save when the room succeeds but amenities fail', () => {
    const { fixture, http, navigate } = createComponent({
      amenitySaveResponse: throwError(
        () =>
          new HttpErrorResponse({
            status: 400,
            error: { errorCode: 'ROOM_AMENITY_NOT_FOUND', message: 'Tiện ích không hợp lệ.' },
          }),
      ),
    });
    const component = fixture.componentInstance;

    component.toggleAmenity('PARKING');
    component.submit();

    expect(http.updateRoom).toHaveBeenCalled();
    expect(component.errorMessage).toContain('Thông tin phòng đã được lưu');
    expect(component.errorMessage).toContain('Tiện ích không hợp lệ.');
    expect(component.saving).toBe(false);
    expect(navigate).not.toHaveBeenCalled();
  });
});
