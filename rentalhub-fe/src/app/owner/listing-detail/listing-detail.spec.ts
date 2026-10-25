import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute, convertToParamMap, provideRouter, Router } from '@angular/router';
import { Observable, of, throwError } from 'rxjs';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { ApiSuccess } from '../../models/auth.model';
import { Listing, ListingDetail } from '../../models/listing.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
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

  const deleteSuccess: ApiSuccess<void> = {
    status: 200,
    code: 'SUCCESS',
    message: 'Xoá tin đăng thành công'
  };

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

  function listingSuccess(status: Listing['status']): ApiSuccess<Listing> {
    return {
      status: 200,
      code: 'SUCCESS',
      message: 'Cập nhật trạng thái tin đăng thành công',
      data: { ...listing, status }
    };
  }

  function createComponent(options?: {
    detailResponse?: Observable<ApiSuccess<ListingDetail>>;
    deleteResponse?: Observable<ApiSuccess<void>>;
    statusResponse?: Observable<ApiSuccess<Listing>>;
  }): {
    fixture: ComponentFixture<ListingDetailComponent>;
    http: {
      listingDetail: ReturnType<typeof vi.fn>;
      deleteListing: ReturnType<typeof vi.fn>;
      updateListingStatus: ReturnType<typeof vi.fn>;
    };
    toast: { show: ReturnType<typeof vi.fn>; dismiss: ReturnType<typeof vi.fn> };
    router: Router;
  } {
    const http = {
      listingDetail: vi.fn(() => options?.detailResponse ?? of(success(detail))),
      deleteListing: vi.fn(() => options?.deleteResponse ?? of(deleteSuccess)),
      updateListingStatus: vi.fn(() => options?.statusResponse ?? of(listingSuccess('HIDDEN')))
    };
    const toast = { show: vi.fn(), dismiss: vi.fn() };

    TestBed.configureTestingModule({
      imports: [ListingDetailComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: { paramMap: of(convertToParamMap({ listingId: '31' })) }
        },
        { provide: HttpService, useValue: http },
        { provide: ToastService, useValue: toast }
      ]
    });

    const fixture = TestBed.createComponent(ListingDetailComponent);
    fixture.detectChanges();
    return { fixture, http, toast, router: TestBed.inject(Router) };
  }

  afterEach(() => {
    TestBed.resetTestingModule();
  });

  it('renders the aggregated listing, gallery and room back link', () => {
    const { fixture } = createComponent({ detailResponse: of(success(detail)) });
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
    expect(component.backLink).toBe('/owner/listings');
    expect(component.backLabel).toBe('Về danh sách tin đăng');
  });

  it('shows a permission message and no retry for a forbidden listing', () => {
    const { fixture } = createComponent({
      detailResponse: throwError(
        () =>
          new HttpErrorResponse({
            status: 403,
            error: {
              errorCode: 'AUTH_FORBIDDEN',
              message: 'Bạn không có quyền xem tin đăng này.'
            }
          })
      )
    });
    const component = fixture.componentInstance;

    expect(fixture.nativeElement.textContent).toContain('Không có quyền xem tin đăng');
    expect(component.canRetry).toBe(false);
    expect(component.backLink).toBe('/owner/listings');
  });

  it('treats a missing image list as empty', () => {
    const { fixture } = createComponent({
      detailResponse: of(success({ ...detail, images: undefined as never }))
    });
    const component = fixture.componentInstance;

    expect(component.imageCount).toBe(0);
    expect(fixture.nativeElement.querySelectorAll('.gallery-thumb').length).toBe(0);
    expect(fixture.nativeElement.textContent).toContain('Phòng chưa có ảnh');
  });

  it('opens the delete dialog and closes it without deleting the listing', () => {
    const { fixture, http, toast } = createComponent({
      detailResponse: of(success(detail))
    });

    const deleteButton = fixture.nativeElement.querySelector(
      '.delete-listing-btn'
    ) as HTMLButtonElement;
    deleteButton.click();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.delete-dialog')).not.toBeNull();
    expect(fixture.nativeElement.textContent).toContain('Xoá tin đăng');
    expect(fixture.nativeElement.textContent).toContain('Phòng 101 giá tốt');
    expect(http.deleteListing).not.toHaveBeenCalled();
    expect(toast.dismiss).toHaveBeenCalled();

    const cancelButton = fixture.nativeElement.querySelector(
      '.dialog-actions .btn-outline'
    ) as HTMLButtonElement;
    cancelButton.click();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.delete-dialog')).toBeNull();
  });

  it('deletes the listing, shows a toast and returns to the room', () => {
    const { fixture, http, toast, router } = createComponent({
      detailResponse: of(success(detail))
    });
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);

    (fixture.nativeElement.querySelector('.delete-listing-btn') as HTMLButtonElement).click();
    fixture.detectChanges();
    (fixture.nativeElement.querySelector('.dialog-actions .btn-danger') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(http.deleteListing).toHaveBeenCalledWith(31);
    expect(fixture.nativeElement.querySelector('.delete-dialog')).toBeNull();
    expect(toast.show).toHaveBeenCalledWith('Xoá tin đăng thành công');
    expect(navigate).toHaveBeenCalledWith(['/owner/hostels', 5, 'rooms', 9]);
  });

  it('keeps the dialog open and shows the conflict message when deletion fails', () => {
    const { fixture, toast, router } = createComponent({
      detailResponse: of(success(detail)),
      deleteResponse: throwError(
        () =>
          new HttpErrorResponse({
            status: 409,
            error: {
              errorCode: 'POST_DELETE_CONFLICT',
              message: 'Không thể xoá tin đăng đang có báo cáo hoặc dữ liệu kiểm duyệt liên quan.'
            }
          })
      )
    });
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);

    (fixture.nativeElement.querySelector('.delete-listing-btn') as HTMLButtonElement).click();
    fixture.detectChanges();
    (fixture.nativeElement.querySelector('.dialog-actions .btn-danger') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.delete-dialog')).not.toBeNull();
    expect(fixture.nativeElement.textContent).toContain(
      'Không thể xoá tin đăng đang có báo cáo hoặc dữ liệu kiểm duyệt liên quan.'
    );
    expect(fixture.componentInstance.deleting).toBe(false);
    expect(toast.show).not.toHaveBeenCalled();
    expect(navigate).not.toHaveBeenCalled();
  });

  it('hides a published listing and updates the status chip', () => {
    const { fixture, http, toast } = createComponent({
      detailResponse: of(success(detail)),
      statusResponse: of(listingSuccess('HIDDEN'))
    });

    const button = fixture.nativeElement.querySelector('.status-toggle-btn') as HTMLButtonElement;
    expect(button.textContent).toContain('Ẩn tin');

    button.click();
    fixture.detectChanges();

    expect(http.updateListingStatus).toHaveBeenCalledWith(31, { status: 'HIDDEN' });
    expect(fixture.componentInstance.listing?.status).toBe('HIDDEN');
    expect(fixture.nativeElement.querySelector('.listing-status').textContent).toContain('Đã ẩn');
    expect(toast.show).toHaveBeenCalledWith('Cập nhật trạng thái tin đăng thành công');
    expect(fixture.componentInstance.updatingStatus).toBe(false);
  });

  it('publishes a hidden listing again', () => {
    const { fixture, http, toast } = createComponent({
      detailResponse: of(success({ ...detail, status: 'HIDDEN' })),
      statusResponse: of(listingSuccess('PUBLISHED'))
    });

    const button = fixture.nativeElement.querySelector('.status-toggle-btn') as HTMLButtonElement;
    expect(button.textContent).toContain('Hiển thị tin');

    button.click();
    fixture.detectChanges();

    expect(http.updateListingStatus).toHaveBeenCalledWith(31, { status: 'PUBLISHED' });
    expect(fixture.componentInstance.listing?.status).toBe('PUBLISHED');
    expect(fixture.nativeElement.querySelector('.listing-status').textContent).toContain(
      'Đang hiển thị'
    );
    expect(toast.show).toHaveBeenCalledWith('Cập nhật trạng thái tin đăng thành công');
  });

  it('keeps the current status and shows the conflict message when publishing fails', () => {
    const { fixture, toast } = createComponent({
      detailResponse: of(success({ ...detail, status: 'HIDDEN' })),
      statusResponse: throwError(
        () =>
          new HttpErrorResponse({
            status: 409,
            error: {
              errorCode: 'POST_ALREADY_EXISTS',
              message: 'Phòng đã có tin đăng đang hoạt động. Vui lòng quản lý tin đăng hiện có.'
            }
          })
      )
    });

    (fixture.nativeElement.querySelector('.status-toggle-btn') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.status-alert')).not.toBeNull();
    expect(fixture.nativeElement.textContent).toContain(
      'Phòng đã có tin đăng đang hoạt động. Vui lòng quản lý tin đăng hiện có.'
    );
    expect(fixture.componentInstance.listing?.status).toBe('HIDDEN');
    expect(fixture.componentInstance.updatingStatus).toBe(false);
    expect(toast.show).not.toHaveBeenCalled();
  });

  it('offers no publish or hide action for a rented listing', () => {
    const { fixture } = createComponent({
      detailResponse: of(success({ ...detail, status: 'RENTED' }))
    });

    expect(fixture.nativeElement.querySelector('.status-toggle-btn')).toBeNull();
    expect(fixture.componentInstance.statusToggleTarget).toBeNull();
  });
});
