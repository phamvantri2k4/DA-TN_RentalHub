import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiSuccess } from '../../models/auth.model';
import { PageData } from '../../models/paging.model';
import { RentalContract } from '../../models/rental-contract.model';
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
    hostelId: 5,
    renterId: 3,
    renterName: 'Nguyễn Văn An',
    requestType: 'RENT',
    status: 'PENDING',
    roomStatus: 'AVAILABLE',
    roomPrice: 3500000,
    roomDeposit: 7000000,
    note: 'Muốn thuê',
    sentAt: '2026-10-31T09:00:00',
    updatedAt: null
  };

  let rentalRequests: ReturnType<typeof vi.fn>;
  let hostelList: ReturnType<typeof vi.fn>;
  let hostelRooms: ReturnType<typeof vi.fn>;
  let updateRentalRequestStatus: ReturnType<typeof vi.fn>;
  let confirmRentalRequest: ReturnType<typeof vi.fn>;
  let cancelRentalRequest: ReturnType<typeof vi.fn>;
  let activeContracts: ReturnType<typeof vi.fn>;
  let contractByRentalRequest: ReturnType<typeof vi.fn>;
  let updateContract: ReturnType<typeof vi.fn>;
  let updateContractStatus: ReturnType<typeof vi.fn>;
  let authGetSession: ReturnType<typeof vi.fn>;
  let toastShow: ReturnType<typeof vi.fn>;
  let markAllRentalRequestsRead: ReturnType<typeof vi.fn>;
  let rentalRequestPendingSummary: ReturnType<typeof vi.fn>;
  let rentalRequestTypeSummary: ReturnType<typeof vi.fn>;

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

  function successContract(
    data: RentalContract,
    message = 'OK'
  ): ApiSuccess<RentalContract> {
    return { status: 200, code: 'SUCCESS', message, data };
  }

  function createComponent(): ComponentFixture<RentalRequestListComponent> {
    const fixture = TestBed.createComponent(RentalRequestListComponent);
    fixture.detectChanges();
    // Owner view: điều hướng trọ → phòng. Test đưa thẳng tới cấp yêu cầu
    // của phòng 9 để kiểm tra hành vi xử lý yêu cầu như trước.
    if (fixture.componentInstance.isOwnerView) {
      enterOwnerRequestsLevel(fixture);
    } else {
      // Renter view: mặc định là cấp phòng; test yêu cầu xem danh sách phẳng.
      fixture.componentInstance.openAllRenterRequests();
      fixture.detectChanges();
    }
    return fixture;
  }

  function enterOwnerRequestsLevel(
    fixture: ComponentFixture<RentalRequestListComponent>
  ): void {
    const component = fixture.componentInstance;
    // Mock trả of() nên các subscription chạy đồng bộ — có thể điều hướng trực tiếp.
    component.openHostel(component.hostels[0]);
    fixture.detectChanges();
    component.openRoomRequests(component.rooms[0]);
    fixture.detectChanges();
  }

  beforeEach(() => {
    rentalRequests = vi.fn(() => of(page([rentalRequest])));
    hostelList = vi.fn(() =>
      of({
        status: 200,
        code: 'SUCCESS',
        message: 'OK',
        data: {
          content: [
            {
              id: 5,
              ownerId: 7,
              name: 'Nhà trọ An',
              address: '123 Đường Cầu Giấy',
              ward: null,
              province: 'Hà Nội',
              latitude: null,
              longitude: null,
              description: null,
              status: 'ACTIVE',
              createdAt: '2026-10-01T00:00:00',
              updatedAt: null,
              roomCount: 1
            }
          ],
          page: 0,
          size: 100,
          totalElements: 1,
          totalPages: 1
        }
      })
    );
    hostelRooms = vi.fn(() =>
      of({
        status: 200,
        code: 'SUCCESS',
        message: 'OK',
        data: [
          {
            id: 9,
            hostelId: 5,
            hostelName: 'Nhà trọ An',
            name: 'Phòng 101',
            description: null,
            price: 3500000,
            deposit: 7000000,
            area: 20,
            status: 'AVAILABLE',
            createdAt: '2026-10-01T00:00:00',
            updatedAt: null
          }
        ]
      })
    );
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
    markAllRentalRequestsRead = vi.fn(() =>
      of({ status: 200, code: 'SUCCESS', message: 'OK', data: 0 })
    );
    rentalRequestPendingSummary = vi.fn(() =>
      of({ status: 200, code: 'SUCCESS', message: 'OK', data: { total: 1, moveOut: 0 } })
    );
    rentalRequestTypeSummary = vi.fn(() =>
      of({
        status: 200,
        code: 'SUCCESS',
        message: 'OK',
        data: { total: 1, rent: 1, viewing: 0, moveOut: 0 }
      })
    );
    activeContracts = vi.fn(() => of({ status: 200, code: 'OK', message: 'OK', data: [] }));
    contractByRentalRequest = vi.fn(() =>
      of(
        successContract(
          {
            id: 1,
            rentalRequestId: 11,
            roomId: 9,
            roomName: 'Phòng 101',
            hostelName: 'Nhà trọ An',
            hostelAddress: '123 Đường Cầu Giấy',
            ownerId: 7,
            ownerName: 'Chủ trọ B',
            ownerPhone: '0900000000',
            ownerEmail: 'owner@example.com',
            renterId: 3,
            renterName: 'Nguyễn Văn An',
            renterPhone: '0911111111',
            renterEmail: 'renter@example.com',
            startDate: '2026-11-02T00:00:00Z',
            endDate: null,
            monthlyPrice: 3500000,
            deposit: 7000000,
            paymentDueDay: null,
            terms: 'Điều 1. Đối tượng hợp đồng\nĐiều 2. Giá thuê và tiền cọc',
            status: 'DRAFT',
            createdAt: '2026-11-01T00:00:00Z',
            updatedAt: null
          },
          'Lấy hợp đồng thuê thành công'
        )
      )
    );
    updateContract = vi.fn(() =>
      of(
        successContract(
          {
            id: 1,
            rentalRequestId: 11,
            roomId: 9,
            roomName: 'Phòng 101',
            hostelName: 'Nhà trọ An',
            hostelAddress: '123 Đường Cầu Giấy',
            ownerId: 7,
            ownerName: 'Chủ trọ B',
            ownerPhone: '0900000000',
            ownerEmail: 'owner@example.com',
            renterId: 3,
            renterName: 'Nguyễn Văn An',
            renterPhone: '0911111111',
            renterEmail: 'renter@example.com',
            startDate: '2026-11-05T00:00:00Z',
            endDate: '2027-05-05T00:00:00Z',
            monthlyPrice: 4000000,
            deposit: 8000000,
            paymentDueDay: 10,
            terms: 'Điều khoản đã chỉnh sửa.',
            status: 'DRAFT',
            createdAt: '2026-11-01T00:00:00Z',
            updatedAt: '2026-11-02T10:00:00Z'
          },
          'Cập nhật hợp đồng thuê thành công'
        )
      )
    );
    updateContractStatus = vi.fn(() =>
      of(
        successContract(
          {
            id: 1,
            rentalRequestId: 11,
            roomId: 9,
            roomName: 'Phòng 101',
            hostelName: 'Nhà trọ An',
            hostelAddress: '123 Đường Cầu Giấy',
            ownerId: 7,
            ownerName: 'Chủ trọ B',
            ownerPhone: '0900000000',
            ownerEmail: 'owner@example.com',
            renterId: 3,
            renterName: 'Nguyễn Văn An',
            renterPhone: '0911111111',
            renterEmail: 'renter@example.com',
            startDate: '2026-11-05T00:00:00Z',
            endDate: '2027-05-05T00:00:00Z',
            monthlyPrice: 3500000,
            deposit: 7000000,
            paymentDueDay: 5,
            terms: 'Điều 1. Đối tượng hợp đồng',
            status: 'ACTIVE',
            createdAt: '2026-11-01T00:00:00Z',
            updatedAt: '2026-11-02T11:00:00Z'
          },
          'Cập nhật trạng thái hợp đồng thành công'
        )
      )
    );
    TestBed.configureTestingModule({
      imports: [RentalRequestListComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        {
          provide: HttpService,
          useValue: {
            rentalRequests,
            hostelList,
            hostelRooms,
            updateRentalRequestStatus,
            confirmRentalRequest,
            cancelRentalRequest,
            activeContracts,
            contractByRentalRequest,
            updateContract,
            updateContractStatus,
            markAllRentalRequestsRead,
            rentalRequestPendingSummary,
            rentalRequestTypeSummary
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

    expect(rentalRequests).toHaveBeenCalledWith(0, 9, '', null, '');
    expect(fixture.nativeElement.textContent).toContain('Yêu cầu của tôi');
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

  it('shows the pending count on the matching hostel card and opens all pending requests', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });
    const fixture = TestBed.createComponent(RentalRequestListComponent);
    fixture.detectChanges();

    const component = fixture.componentInstance;
    component.hostels = [{
      id: 5, ownerId: 7, name: 'Nhà trọ An', address: '123 Đường Cầu Giấy', ward: null,
      province: 'Hà Nội', latitude: null, longitude: null, description: null,
      status: 'ACTIVE', createdAt: '2026-10-01T00:00:00', updatedAt: null, roomCount: 1
    }];
    component.pendingByHostel = new Map([[5, 1]]);
    component.hostelsLoading = false;
    fixture.detectChanges();

    const hostelCard = fixture.nativeElement.querySelector('.hostel-card') as HTMLElement;
    expect(hostelCard.textContent).toContain('1 chờ xử lý');
    expect(hostelCard.textContent).toContain('1 phòng');

    component.openHostel(component.hostels[0]);
    fixture.detectChanges();
    const roomCard = fixture.nativeElement.querySelector('.room-tile') as HTMLElement;
    expect(roomCard.querySelector('.room-request-count')?.textContent?.trim()).toBe('1');
    expect(roomCard.textContent).toContain('Phòng 101');

    component.openAllOwnerPendingRequests();
    expect(component.ownerLevel).toBe('requests');
    expect(component.statusFilter).toBe('PENDING');
    expect(component.selectedHostel).toBeNull();
  });

  it('refreshes pending count without marking requests as read when owner opens page', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });

    createComponent();

    expect(rentalRequestPendingSummary).toHaveBeenCalled();
    expect(markAllRentalRequestsRead).not.toHaveBeenCalled();
  });

  it('does not mark requests as read for a renter', () => {
    const fixture = createComponent();

    expect(markAllRentalRequestsRead).not.toHaveBeenCalled();
    expect(fixture.componentInstance.isOwnerView).toBe(false);
  });

  it('filters requests by status and returns to the first page', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;
    component.page = 2;
    const statusButtons = fixture.nativeElement.querySelectorAll('.status-tab') as NodeListOf<HTMLButtonElement>;

    statusButtons[1].click();
    fixture.detectChanges();

    expect(component.statusFilter).toBe('PENDING');
    expect(rentalRequests).toHaveBeenLastCalledWith(0, 9, 'PENDING', null, '');
  });

  it('classifies requests by type and reloads from the first page', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;
    component.page = 2;

    const typeButtons = fixture.nativeElement.querySelectorAll(
      '.type-tab'
    ) as NodeListOf<HTMLButtonElement>;

    expect(typeButtons.length).toBe(4);
    expect(typeButtons[0].textContent).toContain('Tất cả');
    expect(typeButtons[1].textContent).toContain('Thuê phòng');
    expect(typeButtons[2].textContent).toContain('Xem phòng');
    expect(typeButtons[3].textContent).toContain('Trả phòng');
    expect(typeButtons[1].querySelector('.type-tab-count')?.textContent?.trim()).toBe('1');

    typeButtons[1].click();
    fixture.detectChanges();

    expect(component.typeFilter).toBe('RENT');
    expect(rentalRequests).toHaveBeenLastCalledWith(0, 9, '', null, 'RENT');
  });

  it('shows the move-out type count from the type summary', () => {
    rentalRequestTypeSummary.mockReturnValue(
      of({
        status: 200,
        code: 'SUCCESS',
        message: 'OK',
        data: { total: 3, rent: 0, viewing: 1, moveOut: 2 }
      })
    );

    const fixture = createComponent();
    const component = fixture.componentInstance;

    expect(component.typeCount('MOVE_OUT')).toBe(2);
    expect(component.typeCount('')).toBe(3);
  });

  it('requests the next page with the active filter', () => {
    rentalRequests.mockReturnValue(of(page([rentalRequest], 0, 2, 10)));

    const fixture = createComponent();
    const component = fixture.componentInstance;
    component.nextPage();
    fixture.detectChanges();

    expect(rentalRequests).toHaveBeenLastCalledWith(1, 9, '', null, '');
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
    expect(rentalRequests).toHaveBeenCalledTimes(3);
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
    expect(rentalRequests).toHaveBeenCalledTimes(2);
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
    expect(rentalRequests).toHaveBeenCalledTimes(4);
  });

  it('auto-opens the contract document after accepting a rent request', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });

    const fixture = createComponent();
    const approve = fixture.nativeElement.querySelector(
      '.request-action-approve'
    ) as HTMLButtonElement;

    approve.click();
    fixture.detectChanges();

    expect(contractByRentalRequest).toHaveBeenCalledWith(11);
    expect(fixture.nativeElement.textContent).toContain('HỢP ĐỒNG THUÊ PHÒNG TRỌ');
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
    expect(rentalRequests).toHaveBeenCalledTimes(3);
  });

  it('hides decision actions for requests that are no longer pending', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });
    rentalRequests.mockReturnValue(of(page([{ ...rentalRequest, status: 'ACCEPTED' }])));

    const fixture = createComponent();

    expect(fixture.nativeElement.querySelectorAll('.request-action-approve').length).toBe(0);
    expect(fixture.nativeElement.querySelectorAll('.request-action-reject').length).toBe(0);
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
    expect(rentalRequests).toHaveBeenCalledTimes(4);
  });

  it('auto-opens the contract document after confirming a viewing rental', () => {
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

    expect(contractByRentalRequest).toHaveBeenCalledWith(11);
    expect(fixture.nativeElement.textContent).toContain('HỢP ĐỒNG THUÊ PHÒNG TRỌ');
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
    expect(rentalRequests).toHaveBeenCalledTimes(3);
  });

  it('offers a contract action for accepted rent requests with a rented room', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });
    rentalRequests.mockReturnValue(
      of(
        page([
          {
            ...rentalRequest,
            requestType: 'RENT',
            status: 'ACCEPTED',
            roomStatus: 'RENTED'
          }
        ])
      )
    );

    const fixture = createComponent();
    const view = fixture.nativeElement.querySelector(
      '.request-action-view-contract'
    ) as HTMLButtonElement;

    expect(view.textContent).toContain('Hợp đồng');
    expect(fixture.nativeElement.textContent).toContain(
      'Yêu cầu thuê đã được chấp nhận. Hợp đồng được tạo tự động từ mẫu chuẩn của hệ thống.'
    );
  });

  it('offers a contract action for accepted rent requests whose room went back to available', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });
    rentalRequests.mockReturnValue(
      of(
        page([
          {
            ...rentalRequest,
            requestType: 'RENT',
            status: 'ACCEPTED',
            roomStatus: 'AVAILABLE'
          }
        ])
      )
    );

    const fixture = createComponent();
    const view = fixture.nativeElement.querySelector(
      '.request-action-view-contract'
    ) as HTMLButtonElement;

    expect(view.textContent).toContain('Hợp đồng');
    expect(fixture.nativeElement.textContent).toContain(
      'Hợp đồng trước đó đã kết thúc. Mở hợp đồng để tạo bản nháp mới cho yêu cầu này.'
    );
  });

  it('offers a contract action for confirmed viewing requests holding the room', () => {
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
    const view = fixture.nativeElement.querySelector(
      '.request-action-view-contract'
    ) as HTMLButtonElement;

    expect(view.textContent).toContain('Hợp đồng');
    expect(fixture.nativeElement.textContent).toContain(
      'Đã xác nhận khách thuê. Hợp đồng nháp đang giữ phòng — mở để kích hoạt.'
    );
  });

  it('shows an inline error when opening a contract fails', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });
    rentalRequests.mockReturnValue(
      of(
        page([
          {
            ...rentalRequest,
            requestType: 'RENT',
            status: 'ACCEPTED',
            roomStatus: 'RENTED'
          }
        ])
      )
    );
    contractByRentalRequest.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 409,
            error: { message: 'Chỉ yêu cầu thuê đã được chấp nhận mới có hợp đồng.' }
          })
      )
    );

    const fixture = createComponent();
    const view = fixture.nativeElement.querySelector(
      '.request-action-view-contract'
    ) as HTMLButtonElement;
    view.click();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain(
      'Chỉ yêu cầu thuê đã được chấp nhận mới có hợp đồng.'
    );
    expect(toastShow).not.toHaveBeenCalled();
  });

  it('opens the contract document modal and renders contract details', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });
    rentalRequests.mockReturnValue(
      of(
        page([
          {
            ...rentalRequest,
            requestType: 'RENT',
            status: 'ACCEPTED',
            roomStatus: 'RENTED'
          }
        ])
      )
    );

    const fixture = createComponent();
    const view = fixture.nativeElement.querySelector(
      '.request-action-view-contract'
    ) as HTMLButtonElement;
    view.click();
    fixture.detectChanges();

    expect(contractByRentalRequest).toHaveBeenCalledWith(11);
    expect(fixture.nativeElement.textContent).toContain('HỢP ĐỒNG THUÊ PHÒNG TRỌ');
    expect(fixture.nativeElement.textContent).toContain('1/HD-9');
    expect(fixture.nativeElement.textContent).toContain('CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM');
    expect(fixture.nativeElement.textContent).toContain('Chủ trọ B');
    expect(fixture.nativeElement.textContent).toContain('Nguyễn Văn An');
    expect(fixture.nativeElement.textContent).toContain('Điều 1. Đối tượng hợp đồng');
  });

  it('renter can open the contract document for an accepted request', () => {
    authGetSession.mockReturnValue({ user: { role: 'RENTER' } });
    rentalRequests.mockReturnValue(
      of(page([{ ...rentalRequest, requestType: 'RENT', status: 'ACCEPTED' }]))
    );

    const fixture = createComponent();
    const view = fixture.nativeElement.querySelector(
      '.request-action-view-contract'
    ) as HTMLButtonElement;
    view.click();
    fixture.detectChanges();

    expect(contractByRentalRequest).toHaveBeenCalledWith(11);
    expect(fixture.nativeElement.textContent).toContain('HỢP ĐỒNG THUÊ PHÒNG TRỌ');
  });

  it('shows an error inside the contract modal when loading fails', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });
    rentalRequests.mockReturnValue(
      of(
        page([
          {
            ...rentalRequest,
            requestType: 'RENT',
            status: 'ACCEPTED',
            roomStatus: 'RENTED'
          }
        ])
      )
    );
    contractByRentalRequest.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 500 }))
    );

    const fixture = createComponent();
    const view = fixture.nativeElement.querySelector(
      '.request-action-view-contract'
    ) as HTMLButtonElement;
    view.click();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Không tải được hợp đồng');
  });

  it('closes the contract document modal', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });
    rentalRequests.mockReturnValue(
      of(
        page([
          {
            ...rentalRequest,
            requestType: 'RENT',
            status: 'ACCEPTED',
            roomStatus: 'RENTED'
          }
        ])
      )
    );

    const fixture = createComponent();
    const view = fixture.nativeElement.querySelector(
      '.request-action-view-contract'
    ) as HTMLButtonElement;
    view.click();
    fixture.detectChanges();

    const closeButtons = fixture.nativeElement.querySelectorAll(
      '.contract-action.secondary'
    ) as NodeListOf<HTMLButtonElement>;
    const close = closeButtons[closeButtons.length - 1];
    close.click();
    fixture.detectChanges();

    expect(fixture.componentInstance.selectedContract).toBeNull();
    expect(fixture.componentInstance.showContractDocument).toBe(false);
  });

  it('shows the edit action for a draft contract in the owner view', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });
    rentalRequests.mockReturnValue(
      of(
        page([
          {
            ...rentalRequest,
            requestType: 'RENT',
            status: 'ACCEPTED',
            roomStatus: 'RENTED'
          }
        ])
      )
    );

    const fixture = createComponent();
    const view = fixture.nativeElement.querySelector(
      '.request-action-view-contract'
    ) as HTMLButtonElement;
    view.click();
    fixture.detectChanges();

    const edit = fixture.nativeElement.querySelector(
      '.contract-actions .contract-action.secondary'
    ) as HTMLButtonElement;
    expect(edit).toBeTruthy();
    expect(edit.textContent).toContain('Chỉnh sửa');
  });

  it('hides the edit action for non-owner viewers', () => {
    authGetSession.mockReturnValue({ user: { role: 'RENTER' } });
    rentalRequests.mockReturnValue(
      of(page([{ ...rentalRequest, requestType: 'RENT', status: 'ACCEPTED' }]))
    );

    const fixture = createComponent();
    const view = fixture.nativeElement.querySelector(
      '.request-action-view-contract'
    ) as HTMLButtonElement;
    view.click();
    fixture.detectChanges();

    expect(fixture.componentInstance.canEditSelectedContract).toBe(false);
    expect(fixture.componentInstance.selectedContract?.status).toBe('DRAFT');
  });

  it('opens the edit dialog with prefilled contract values and saves changes', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });
    rentalRequests.mockReturnValue(
      of(
        page([
          {
            ...rentalRequest,
            requestType: 'RENT',
            status: 'ACCEPTED',
            roomStatus: 'RENTED'
          }
        ])
      )
    );

    const fixture = createComponent();
    const view = fixture.nativeElement.querySelector(
      '.request-action-view-contract'
    ) as HTMLButtonElement;
    view.click();
    fixture.detectChanges();

    const edit = fixture.nativeElement.querySelector(
      '.contract-actions .contract-action.secondary'
    ) as HTMLButtonElement;
    edit.click();
    fixture.detectChanges();

    expect(fixture.componentInstance.showEditContractDialog).toBe(true);
    expect(fixture.componentInstance.editMonthlyPriceInput).toBe(3500000);
    expect(fixture.componentInstance.editDepositInput).toBe(7000000);

    const component = fixture.componentInstance;
    component.editMonthlyPriceInput = 4000000;
    component.editDepositInput = 8000000;
    component.editPaymentDueDayInput = 10;
    fixture.detectChanges();

    const submit = fixture.nativeElement.querySelector(
      '.contract-btn-primary'
    ) as HTMLButtonElement;
    submit.click();
    fixture.detectChanges();

    expect(updateContract).toHaveBeenCalledWith(
      1,
      expect.objectContaining({
        monthlyPrice: 4000000,
        deposit: 8000000,
        paymentDueDay: 10
      })
    );

    expect(fixture.componentInstance.selectedContract?.monthlyPrice).toBe(4000000);
    expect(toastShow).toHaveBeenCalledWith('Cập nhật hợp đồng thuê thành công');
  });

  it('shows a validation error when the edit form is invalid', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });
    rentalRequests.mockReturnValue(
      of(
        page([
          {
            ...rentalRequest,
            requestType: 'RENT',
            status: 'ACCEPTED',
            roomStatus: 'RENTED'
          }
        ])
      )
    );

    const fixture = createComponent();
    const view = fixture.nativeElement.querySelector(
      '.request-action-view-contract'
    ) as HTMLButtonElement;
    view.click();
    fixture.detectChanges();

    const edit = fixture.nativeElement.querySelector(
      '.contract-actions .contract-action.secondary'
    ) as HTMLButtonElement;
    edit.click();
    fixture.detectChanges();

    const component = fixture.componentInstance;
    component.editStartDateInput = '';
    fixture.detectChanges();

    const submit = fixture.nativeElement.querySelector(
      '.contract-btn-primary'
    ) as HTMLButtonElement;
    submit.click();
    fixture.detectChanges();

    expect(updateContract).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('Vui lòng chọn ngày bắt đầu.');
  });

  it('shows an inline error when saving the contract fails', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });
    rentalRequests.mockReturnValue(
      of(
        page([
          {
            ...rentalRequest,
            requestType: 'RENT',
            status: 'ACCEPTED',
            roomStatus: 'RENTED'
          }
        ])
      )
    );
    updateContract.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 409,
            error: { message: 'Chỉ hợp đồng ở trạng thái nháp mới có thể chỉnh sửa.' }
          })
      )
    );

    const fixture = createComponent();
    const view = fixture.nativeElement.querySelector(
      '.request-action-view-contract'
    ) as HTMLButtonElement;
    view.click();
    fixture.detectChanges();

    const edit = fixture.nativeElement.querySelector(
      '.contract-actions .contract-action.secondary'
    ) as HTMLButtonElement;
    edit.click();
    fixture.detectChanges();

    const submit = fixture.nativeElement.querySelector(
      '.contract-btn-primary'
    ) as HTMLButtonElement;
    submit.click();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain(
      'Chỉ hợp đồng ở trạng thái nháp mới có thể chỉnh sửa.'
    );
    expect(toastShow).not.toHaveBeenCalled();
  });

  it('shows status badge and available status actions for the owner', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });
    rentalRequests.mockReturnValue(
      of(
        page([
          {
            ...rentalRequest,
            requestType: 'RENT',
            status: 'ACCEPTED',
            roomStatus: 'RENTED'
          }
        ])
      )
    );

    const fixture = createComponent();
    const view = fixture.nativeElement.querySelector(
      '.request-action-view-contract'
    ) as HTMLButtonElement;
    view.click();
    fixture.detectChanges();

    const badge = fixture.nativeElement.querySelector(
      '.contract-status-badge'
    ) as HTMLElement;
    expect(badge).toBeTruthy();
    expect(badge.textContent).toContain('Nháp');

    const actions = Array.from(
      fixture.nativeElement.querySelectorAll('.contract-status-actions button')
    ) as HTMLButtonElement[];
    const labels = actions.map((button) => button.textContent?.trim());

    expect(labels).toEqual(['Huỷ hợp đồng']);
  });

  it('hides status actions for non-owner viewers', () => {
    authGetSession.mockReturnValue({ user: { role: 'RENTER' } });
    rentalRequests.mockReturnValue(
      of(page([{ ...rentalRequest, requestType: 'RENT', status: 'ACCEPTED' }]))
    );

    const fixture = createComponent();
    const view = fixture.nativeElement.querySelector(
      '.request-action-view-contract'
    ) as HTMLButtonElement;
    view.click();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.contract-status-badge')).toBeTruthy();
    expect(
      fixture.nativeElement.querySelector('.contract-status-actions')
    ).toBeNull();
  });

  it('shows only terminal actions for an active contract', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });
    rentalRequests.mockReturnValue(
      of(
        page([
          {
            ...rentalRequest,
            requestType: 'RENT',
            status: 'ACCEPTED',
            roomStatus: 'RENTED'
          }
        ])
      )
    );
    contractByRentalRequest.mockReturnValue(
      of(
        successContract(
          {
            id: 1,
            rentalRequestId: 11,
            roomId: 9,
            roomName: 'Phòng 101',
            hostelName: 'Nhà trọ An',
            hostelAddress: '123 Đường Cầu Giấy',
            ownerId: 7,
            ownerName: 'Chủ trọ B',
            ownerPhone: '0900000000',
            ownerEmail: 'owner@example.com',
            renterId: 3,
            renterName: 'Nguyễn Văn An',
            renterPhone: '0911111111',
            renterEmail: 'renter@example.com',
            startDate: '2026-11-05T00:00:00Z',
            endDate: '2027-05-05T00:00:00Z',
            monthlyPrice: 3500000,
            deposit: 7000000,
            paymentDueDay: 5,
            terms: 'Điều 1. Đối tượng hợp đồng',
            status: 'ACTIVE',
            createdAt: '2026-11-01T00:00:00Z',
            updatedAt: '2026-11-02T11:00:00Z'
          },
          'Lấy hợp đồng thuê thành công'
        )
      )
    );

    const fixture = createComponent();
    const view = fixture.nativeElement.querySelector(
      '.request-action-view-contract'
    ) as HTMLButtonElement;
    view.click();
    fixture.detectChanges();

    const actions = Array.from(
      fixture.nativeElement.querySelectorAll('.contract-status-actions button')
    ) as HTMLButtonElement[];
    const labels = actions.map((button) => button.textContent?.trim());
    expect(labels).toEqual(['Hoàn tất', 'Chấm dứt']);
  });

  it('shows an inline error when the status update fails', () => {
    authGetSession.mockReturnValue({ user: { role: 'OWNER' } });
    rentalRequests.mockReturnValue(
      of(
        page([
          {
            ...rentalRequest,
            requestType: 'RENT',
            status: 'ACCEPTED',
            roomStatus: 'RENTED'
          }
        ])
      )
    );
    updateContractStatus.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 409,
            error: { message: 'Chỉ có thể cập nhật hợp đồng đang hiện hành.' }
          })
      )
    );

    const fixture = createComponent();
    const view = fixture.nativeElement.querySelector(
      '.request-action-view-contract'
    ) as HTMLButtonElement;
    view.click();
    fixture.detectChanges();

    const cancel = Array.from(
      fixture.nativeElement.querySelectorAll('.contract-status-actions button') as NodeListOf<HTMLButtonElement>
    ).find((button) => button.textContent?.includes('Huỷ hợp đồng')) as HTMLButtonElement;
    cancel.click();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain(
      'Chỉ có thể cập nhật hợp đồng đang hiện hành.'
    );

    expect(fixture.componentInstance.selectedContract?.status).toBe('DRAFT');
  });
});
