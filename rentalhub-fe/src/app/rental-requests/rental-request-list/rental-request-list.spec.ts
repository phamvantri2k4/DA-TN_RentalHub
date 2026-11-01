import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiSuccess } from '../../models/auth.model';
import { PageData } from '../../models/paging.model';
import { RentalRequest } from '../../models/rental-request.model';
import { AuthService } from '../../services/auth.service';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { RentalRequestListComponent } from './rental-request-list';

describe('RentalRequestListComponent', () => {
  const rentalRequest: RentalRequest = {
    id: 11,
    roomId: 9,
    roomName: 'Phòng 101',
    hostelName: 'Nhà trọ An',
    renterId: 3,
    renterName: 'Nguyễn Văn An',
    requestType: 'RENT',
    status: 'PENDING',
    roomStatus: 'AVAILABLE',
    note: 'Muốn thuê',
    sentAt: '2026-10-31T09:00:00',
    updatedAt: null
  };

  let rentalRequests: ReturnType<typeof vi.fn>;
  let updateRentalRequestStatus: ReturnType<typeof vi.fn>;
  let confirmRentalRequest: ReturnType<typeof vi.fn>;
  let cancelRentalRequest: ReturnType<typeof vi.fn>;
  let authGetSession: ReturnType<typeof vi.fn>;
  let toastShow: ReturnType<typeof vi.fn>;

  function page(
    content: RentalRequest[],
    pageIndex = 0,
    totalPages = 1,
    totalElements = content.length
  ): ApiSuccess<PageData<RentalRequest>> {
    return {
      status: 200,
      code: 'SUCCESS',
      message: 'OK',
      data: {
        content,
        page: pageIndex,
        size: 9,
        totalElements,
        totalPages
      }
    };
  }

  function success(data: RentalRequest, message = 'OK'): ApiSuccess<RentalRequest> {
    return { status: 200, code: 'SUCCESS', message, data };
  }

  function createComponent(): ComponentFixture<RentalRequestListComponent> {
    const fixture = TestBed.createComponent(RentalRequestListComponent);
    fixture.detectChanges();
    return fixture;
  }

  beforeEach(() => {
    rentalRequests = vi.fn(() => of(page([rentalRequest])));
    updateRentalRequestStatus = vi.fn(() =>
      of(success({ ...rentalRequest, status: 'ACCEPTED' }, 'Đã xác nhận thuê phòng và tạm ẩn tin đăng'))
    );
    confirmRentalRequest = vi.fn(() =>
      of(
        success(
          {
            ...rentalRequest,
            requestType: 'VIEWING',
            status: 'ACCEPTED',
            roomStatus: 'RENTED'
          },
          'Đã xác nhận thuê phòng và ẩn tin đăng'
        )
      )
    );
    cancelRentalRequest = vi.fn(() =>
      of(
        success(
          { ...rentalRequest, status: 'CANCELLED' },
          'Đã huỷ yêu cầu thuê phòng'
        )
      )
    );
    authGetSession = vi.fn(() => ({ user: { role: 'RENTER' } }));
    toastShow = vi.fn();
    TestBed.configureTestingModule({
      imports: [RentalRequestListComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        {
          provide: HttpService,
          useValue: {
            rentalRequests,
            updateRentalRequestStatus,
            confirmRentalRequest,
            cancelRentalRequest
          }
        },
        { provide: AuthService, useValue: { getSession: authGetSession } },
        { provide: ToastService, useValue: { show: toastShow } }
      ]
    });
  });

  afterEach(() => {
    TestBed.resetTestingModule();
  });

  it('loads the renter requests and renders their room, type, status and note', () => {
    const fixture = createComponent();

    expect(rentalRequests).toHaveBeenCalledWith(0, 9, '');
    expect(fixture.nativeElement.textContent).toContain('Yêu cầu thuê của tôi');
    expect(fixture.nativeElement.textContent).toContain('Phòng 101');
    expect(fixture.nativeElement.textContent).toContain('Nhà trọ An');
    expect(fixture.nativeElement.textContent).toContain('Thuê phòng');
    expect(fixture.nativeElement.textContent).toContain('Chờ xử lý');
    expect(fixture.nativeElement.textContent).toContain('Muốn thuê');
    expect(fixture.nativeElement.textContent).not.toContain('Nguyễn Văn An');
  });

  it('renders the owner view with the renter name', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });

    const fixture = createComponent();

    expect(fixture.nativeElement.textContent).toContain('Yêu cầu nhận được');
    expect(fixture.nativeElement.textContent).toContain('Nguyễn Văn An');
  });

  it('filters requests by status and returns to the first page', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;
    component.page = 2;
    const statusButtons = fixture.nativeElement.querySelectorAll('.status-tab') as NodeListOf<HTMLButtonElement>;

    statusButtons[1].click();
    fixture.detectChanges();

    expect(component.statusFilter).toBe('PENDING');
    expect(rentalRequests).toHaveBeenLastCalledWith(0, 9, 'PENDING');
  });

  it('requests the next page with the active filter', () => {
    rentalRequests.mockReturnValue(of(page([rentalRequest], 0, 2, 10)));

    const fixture = createComponent();
    const component = fixture.componentInstance;
    component.nextPage();
    fixture.detectChanges();

    expect(rentalRequests).toHaveBeenLastCalledWith(1, 9, '');
  });

  it('renders the renter empty state with a link to room search', () => {
    rentalRequests.mockReturnValue(of(page([])));

    const fixture = createComponent();

    expect(fixture.nativeElement.textContent).toContain('Chưa có yêu cầu thuê');
    expect(fixture.nativeElement.querySelector('a[href="/"]')).toBeTruthy();
  });

  it('renders the owner empty state without a room search link', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });
    rentalRequests.mockReturnValue(of(page([])));

    const fixture = createComponent();

    expect(fixture.nativeElement.textContent).toContain('Chưa có yêu cầu nhận được');
    expect(fixture.nativeElement.querySelector('a[href="/"]')).toBeNull();
  });

  it('renders a retry state when loading requests fails', () => {
    rentalRequests.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 500, error: { message: 'Máy chủ gặp sự cố.' } }))
    );

    const fixture = createComponent();

    expect(fixture.nativeElement.textContent).toContain('Không thể tải yêu cầu thuê');
    expect(fixture.nativeElement.textContent).toContain('Máy chủ gặp sự cố.');
  });

  it('shows approve and reject actions for pending requests in the owner view', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });

    const fixture = createComponent();
    const approve = fixture.nativeElement.querySelector(
      '.request-action-approve'
    ) as HTMLButtonElement;
    const reject = fixture.nativeElement.querySelector(
      '.request-action-reject'
    ) as HTMLButtonElement;

    expect(approve.textContent).toContain('Xác nhận thuê');
    expect(reject.textContent).toContain('Từ chối');
    expect(fixture.nativeElement.textContent).toContain(
      'Xác nhận thuê sẽ đánh dấu phòng đã thuê và tạm ẩn tin đăng.'
    );
    expect(fixture.nativeElement.querySelector('.request-action-cancel')).toBeNull();
  });

  it('shows a cancel action for pending renter requests instead of owner decisions', () => {
    const fixture = createComponent();
    const cancel = fixture.nativeElement.querySelector(
      '.request-action-cancel'
    ) as HTMLButtonElement;

    expect(cancel.textContent).toContain('Huỷ yêu cầu');
    expect(fixture.nativeElement.textContent).toContain(
      'Bạn có thể huỷ yêu cầu này trước khi chủ trọ xử lý.'
    );
    expect(fixture.nativeElement.querySelector('.request-action-approve')).toBeNull();
    expect(fixture.nativeElement.querySelector('.request-action-reject')).toBeNull();
  });

  it('cancels a pending request and refreshes the list', () => {
    const fixture = createComponent();
    const cancel = fixture.nativeElement.querySelector(
      '.request-action-cancel'
    ) as HTMLButtonElement;

    cancel.click();
    fixture.detectChanges();

    expect(cancelRentalRequest).toHaveBeenCalledWith(11);
    expect(toastShow).toHaveBeenCalledWith('Đã huỷ yêu cầu thuê phòng');
    expect(rentalRequests).toHaveBeenCalledTimes(2);
  });

  it('hides the cancel action when the request is no longer pending', () => {
    rentalRequests.mockReturnValue(of(page([{ ...rentalRequest, status: 'ACCEPTED' }])));

    const fixture = createComponent();

    expect(fixture.nativeElement.querySelector('.request-action-cancel')).toBeNull();
  });

  it('shows an inline error when cancelling a request fails', () => {
    cancelRentalRequest.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 409,
            error: { message: 'Chỉ có thể huỷ yêu cầu đang chờ xử lý.' }
          })
      )
    );

    const fixture = createComponent();
    const cancel = fixture.nativeElement.querySelector(
      '.request-action-cancel'
    ) as HTMLButtonElement;

    cancel.click();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain(
      'Chỉ có thể huỷ yêu cầu đang chờ xử lý.'
    );
    expect(toastShow).not.toHaveBeenCalled();
    expect(rentalRequests).toHaveBeenCalledTimes(1);
  });

  it('approves a pending request and refreshes the list', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });

    const fixture = createComponent();
    const approve = fixture.nativeElement.querySelector(
      '.request-action-approve'
    ) as HTMLButtonElement;

    approve.click();
    fixture.detectChanges();

    expect(updateRentalRequestStatus).toHaveBeenCalledWith(11, 'ACCEPTED');
    expect(toastShow).toHaveBeenCalledWith('Đã xác nhận thuê phòng và tạm ẩn tin đăng');
    expect(rentalRequests).toHaveBeenCalledTimes(2);
  });

  it('rejects a pending request', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });
    updateRentalRequestStatus.mockReturnValue(
      of(success({ ...rentalRequest, status: 'REJECTED' }, 'Đã từ chối yêu cầu thuê phòng'))
    );

    const fixture = createComponent();
    const reject = fixture.nativeElement.querySelector(
      '.request-action-reject'
    ) as HTMLButtonElement;

    reject.click();
    fixture.detectChanges();

    expect(updateRentalRequestStatus).toHaveBeenCalledWith(11, 'REJECTED');
    expect(toastShow).toHaveBeenCalledWith('Đã từ chối yêu cầu thuê phòng');
  });

  it('shows an inline error when a decision fails', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });
    updateRentalRequestStatus.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 409,
            error: { message: 'Phòng không còn trống nên không thể xác nhận thuê.' }
          })
      )
    );

    const fixture = createComponent();
    const approve = fixture.nativeElement.querySelector(
      '.request-action-approve'
    ) as HTMLButtonElement;

    approve.click();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain(
      'Phòng không còn trống nên không thể xác nhận thuê.'
    );
    expect(toastShow).not.toHaveBeenCalled();
    expect(rentalRequests).toHaveBeenCalledTimes(1);
  });

  it('hides decision actions for requests that are no longer pending', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });
    rentalRequests.mockReturnValue(of(page([{ ...rentalRequest, status: 'ACCEPTED' }])));

    const fixture = createComponent();

    expect(fixture.nativeElement.querySelectorAll('.request-action').length).toBe(0);
  });

  it('labels the approve action for viewing requests', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });
    rentalRequests.mockReturnValue(of(page([{ ...rentalRequest, requestType: 'VIEWING' }])));

    const fixture = createComponent();

    expect(fixture.nativeElement.textContent).toContain('Chấp nhận xem phòng');
  });

  it('offers a confirm-rental action for accepted viewing requests while the room is available', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });
    rentalRequests.mockReturnValue(
      of(page([{ ...rentalRequest, requestType: 'VIEWING', status: 'ACCEPTED' }]))
    );

    const fixture = createComponent();
    const confirm = fixture.nativeElement.querySelector(
      '.request-action-confirm'
    ) as HTMLButtonElement;

    expect(confirm.textContent).toContain('Xác nhận đã thuê');
    expect(fixture.nativeElement.textContent).toContain(
      'Sau khi khách đồng ý thuê, xác nhận để đánh dấu phòng đã thuê và ẩn tin đăng.'
    );
  });

  it('confirms an accepted viewing request and refreshes the list', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });
    rentalRequests.mockReturnValue(
      of(page([{ ...rentalRequest, requestType: 'VIEWING', status: 'ACCEPTED' }]))
    );

    const fixture = createComponent();
    const confirm = fixture.nativeElement.querySelector(
      '.request-action-confirm'
    ) as HTMLButtonElement;

    confirm.click();
    fixture.detectChanges();

    expect(confirmRentalRequest).toHaveBeenCalledWith(11);
    expect(toastShow).toHaveBeenCalledWith('Đã xác nhận thuê phòng và ẩn tin đăng');
    expect(rentalRequests).toHaveBeenCalledTimes(2);
  });

  it('hides the confirm-rental action once the room is rented', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });
    rentalRequests.mockReturnValue(
      of(
        page([
          {
            ...rentalRequest,
            requestType: 'VIEWING',
            status: 'ACCEPTED',
            roomStatus: 'RENTED'
          }
        ])
      )
    );

    const fixture = createComponent();

    expect(fixture.nativeElement.querySelector('.request-action-confirm')).toBeNull();
  });

  it('shows an inline error when confirming a rental fails', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });
    rentalRequests.mockReturnValue(
      of(page([{ ...rentalRequest, requestType: 'VIEWING', status: 'ACCEPTED' }]))
    );
    confirmRentalRequest.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 409,
            error: { message: 'Phòng không còn trống nên không thể xác nhận thuê.' }
          })
      )
    );

    const fixture = createComponent();
    const confirm = fixture.nativeElement.querySelector(
      '.request-action-confirm'
    ) as HTMLButtonElement;

    confirm.click();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain(
      'Phòng không còn trống nên không thể xác nhận thuê.'
    );
    expect(toastShow).not.toHaveBeenCalled();
    expect(rentalRequests).toHaveBeenCalledTimes(1);
  });
});
