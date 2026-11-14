import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute, convertToParamMap, provideRouter, Router } from '@angular/router';
import { Observable, of, throwError } from 'rxjs';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { ApiSuccess } from '../../models/auth.model';
import { Listing, ListingDetail } from '../../models/listing.model';
import { RoomImage } from '../../models/room.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { RoomImageGalleryComponent } from '../room-detail/room-image-gallery/room-image-gallery';
import { ListingEditComponent } from './listing-edit';

describe('ListingEditComponent', () => {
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
    images: [],
    createdAt: '2026-10-20T10:15:00',
    updatedAt: null
  };

  const updated: Listing = {
    id: 31,
    roomId: 9,
    hostelId: 5,
    hostelName: 'Nhà trọ An',
    roomName: 'Phòng 101',
    title: 'Tiêu đề mới',
    description: 'Mô tả mới cho tin đăng',
    status: 'PUBLISHED',
    createdAt: '2026-10-20T10:15:00',
    updatedAt: '2026-10-25T09:30:00'
  };

  function success<T>(data: T): ApiSuccess<T> {
    return { status: 200, code: 'SUCCESS', message: 'OK', data };
  }

  function createComponent(options?: {
    listingId?: string;
    detailResponse?: Observable<ApiSuccess<ListingDetail>>;
    updateResponse?: Observable<ApiSuccess<Listing>>;
    roomImages?: RoomImage[];
  }): {
    fixture: ComponentFixture<ListingEditComponent>;
    http: {
      listingDetail: ReturnType<typeof vi.fn>;
      updateListing: ReturnType<typeof vi.fn>;
      roomImages: ReturnType<typeof vi.fn>;
    };
    toast: { show: ReturnType<typeof vi.fn> };
    router: Router;
  } {
    const http = {
      listingDetail: vi.fn(() => options?.detailResponse ?? of(success(detail))),
      updateListing: vi.fn(() => options?.updateResponse ?? of(success(updated))),
      roomImages: vi.fn(() => of(success(options?.roomImages ?? [])))
    };
    const toast = { show: vi.fn() };

    TestBed.configureTestingModule({
      imports: [ListingEditComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: {
            paramMap: of(convertToParamMap({ listingId: options?.listingId ?? '31' }))
          }
        },
        { provide: HttpService, useValue: http },
        { provide: ToastService, useValue: toast }
      ]
    });

    const fixture = TestBed.createComponent(ListingEditComponent);
    fixture.detectChanges();

    return { fixture, http, toast, router: TestBed.inject(Router) };
  }

  afterEach(() => {
    TestBed.resetTestingModule();
  });

  it('loads the listing and fills the editable title and description', async () => {
    const { fixture, http } = createComponent();
    const component = fixture.componentInstance;

    expect(http.listingDetail).toHaveBeenCalledWith(31);
    expect(component.form).toEqual({
      title: 'Phòng 101 giá tốt',
      description: 'Phòng thoáng mát, gần trung tâm'
    });

    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('#editListingTitle').value).toBe(
      'Phòng 101 giá tốt'
    );
    expect(fixture.nativeElement.querySelector('#editListingDescription').value).toBe(
      'Phòng thoáng mát, gần trung tâm'
    );
    expect(fixture.nativeElement.textContent).toContain('Phòng 101');
    expect(fixture.nativeElement.textContent).toContain('Đang hiển thị');
    expect(component.backLink).toBe('/owner/listings/31');
  });

  it('renders the room image gallery for the listing room', async () => {
    const images: RoomImage[] = [
      { id: 1, roomId: 9, imageUrl: 'https://cdn.test/room-9-1.jpg', sortOrder: 0, createdAt: '2026-10-20T10:15:00' },
      { id: 2, roomId: 9, imageUrl: 'https://cdn.test/room-9-2.jpg', sortOrder: 1, createdAt: '2026-10-20T10:16:00' }
    ];
    const { fixture, http } = createComponent({ roomImages: images });

    await fixture.whenStable();
    fixture.detectChanges();

    const gallery = fixture.debugElement.query(By.directive(RoomImageGalleryComponent));
    expect(gallery).toBeTruthy();
    expect((gallery.componentInstance as RoomImageGalleryComponent).roomId).toBe(9);
    expect(http.roomImages).toHaveBeenCalledWith(9);
    expect(fixture.nativeElement.textContent).toContain('Thư viện ảnh');
    expect(fixture.nativeElement.textContent).toContain('ảnh bìa của tin đăng');
    expect(fixture.nativeElement.querySelectorAll('.showcase-tile').length).toBe(2);
  });

  it('submits trimmed title and description, then returns to the listing detail', () => {
    const { fixture, http, toast, router } = createComponent();
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);

    fixture.componentInstance.form = {
      title: '  Tiêu đề mới  ',
      description: '  Mô tả mới cho tin đăng  '
    };
    fixture.componentInstance.submit();

    expect(http.updateListing).toHaveBeenCalledWith(31, {
      title: 'Tiêu đề mới',
      description: 'Mô tả mới cho tin đăng'
    });
    expect(toast.show).toHaveBeenCalledWith('OK');
    expect(navigate).toHaveBeenCalledWith(['/owner/listings', 31]);
  });

  it('blocks submit and shows field errors when the form is empty', () => {
    const { fixture, http } = createComponent();

    fixture.componentInstance.form = { title: '   ', description: '' };
    fixture.componentInstance.submit();
    fixture.detectChanges();

    expect(http.updateListing).not.toHaveBeenCalled();
    expect(fixture.componentInstance.fieldErrors['title']).toBe(
      'Vui lòng nhập tiêu đề tin đăng'
    );
    expect(fixture.componentInstance.fieldErrors['description']).toBe(
      'Vui lòng nhập mô tả tin đăng'
    );
    expect(fixture.nativeElement.textContent).toContain('Vui lòng nhập tiêu đề tin đăng');
    expect(fixture.nativeElement.textContent).toContain('Vui lòng nhập mô tả tin đăng');
  });

  it('shows the not-found state without a retry action', () => {
    const { fixture } = createComponent({
      detailResponse: throwError(
        () =>
          new HttpErrorResponse({
            status: 404,
            error: { errorCode: 'POST_NOT_FOUND', message: 'Không tìm thấy tin đăng.' }
          })
      )
    });
    const component = fixture.componentInstance;

    expect(fixture.nativeElement.textContent).toContain('Không tìm thấy tin đăng');
    expect(component.canRetry).toBe(false);
    expect(component.errorTitle).toBe('Không tìm thấy tin đăng');
    expect(component.backLink).toBe('/owner/listings');
  });

  it('maps server validation errors back onto the fields', () => {
    const { fixture, http } = createComponent({
      updateResponse: throwError(
        () =>
          new HttpErrorResponse({
            status: 400,
            error: {
              errorCode: 'VALIDATION_FAILED',
              message: 'Dữ liệu không hợp lệ',
              details: [{ field: 'title', message: 'Tiêu đề tin đăng tối đa 200 ký tự' }]
            }
          })
      )
    });
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

    fixture.componentInstance.submit();
    fixture.detectChanges();

    expect(http.updateListing).toHaveBeenCalledTimes(1);
    expect(fixture.componentInstance.fieldErrors['title']).toBe(
      'Tiêu đề tin đăng tối đa 200 ký tự'
    );
    expect(fixture.nativeElement.textContent).toContain('Tiêu đề tin đăng tối đa 200 ký tự');
    expect(navigate).not.toHaveBeenCalled();
  });

  it('reports a general error when the update fails unexpectedly', () => {
    const { fixture } = createComponent({
      updateResponse: throwError(
        () => new HttpErrorResponse({ status: 500, error: { message: 'Máy chủ gặp sự cố.' } })
      )
    });

    fixture.componentInstance.submit();
    fixture.detectChanges();

    expect(fixture.componentInstance.errorMessage).toBe('Máy chủ gặp sự cố.');
    expect(fixture.nativeElement.textContent).toContain('Máy chủ gặp sự cố.');
    expect(fixture.componentInstance.saving).toBe(false);
  });

  it('rejects an invalid listing id without calling the API', () => {
    const { fixture, http } = createComponent({ listingId: 'abc' });
    const component = fixture.componentInstance;

    expect(http.listingDetail).not.toHaveBeenCalled();
    expect(component.errorTitle).toBe('Đường dẫn không hợp lệ');
    expect(component.canRetry).toBe(false);
    expect(component.backLink).toBe('/owner/listings');
  });

  it('shows a permission message and no retry when the listing belongs to another owner', () => {
    const { fixture } = createComponent({
      detailResponse: throwError(
        () =>
          new HttpErrorResponse({
            status: 403,
            error: {
              errorCode: 'AUTH_FORBIDDEN',
              message: 'Bạn không có quyền chỉnh sửa tin đăng này.'
            }
          })
      )
    });
    const component = fixture.componentInstance;

    expect(fixture.nativeElement.textContent).toContain('Không có quyền chỉnh sửa tin đăng');
    expect(component.canRetry).toBe(false);
    expect(component.errorTitle).toBe('Không có quyền chỉnh sửa tin đăng');
    expect(component.backLink).toBe('/owner/listings');
  });

  it('keeps the form open when the listing disappears before saving', () => {
    const { fixture, http } = createComponent({
      updateResponse: throwError(
        () =>
          new HttpErrorResponse({
            status: 404,
            error: {
              errorCode: 'POST_NOT_FOUND',
              message: 'Không tìm thấy tin đăng.'
            }
          })
      )
    });
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

    fixture.componentInstance.submit();
    fixture.detectChanges();

    expect(http.updateListing).toHaveBeenCalledTimes(1);
    expect(fixture.componentInstance.errorMessage).toBe('Không tìm thấy tin đăng.');
    expect(fixture.componentInstance.saving).toBe(false);
    expect(fixture.nativeElement.textContent).toContain('Không tìm thấy tin đăng.');
    expect(navigate).not.toHaveBeenCalled();
  });
});
