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
    tenantResponse: Observable<ApiSuccess<RoomTenant | null>> = of(success(null)),
    queryParams: Record<string, string> = {}
  ): { fixture: ComponentFixture<OwnerRoomDetailComponent>; http: Record<string, ReturnType<typeof vi.fn>> } {
    const http = {
      roomDetail: vi.fn(() => of(success(room))),
      hostelDetail: vi.fn(() => of(success(hostel))),
      roomTenant: vi.fn(() => tenantResponse),
      activeListingForRoom: vi.fn(() => activeListingResponse),
      roomImages: vi.fn(() => of(success([]))),
      roomPaymentHistory: vi.fn(() => of(success({ roomId: 9, roomName: 'Phòng 101', invoices: [] }))),
      utilityBillHistory: vi.fn(() => of(success([]))),
      rentalHistory: vi.fn(() => of(success({ content: [], page: 0, size: 9, totalElements: 0, totalPages: 0 }))),
      utilityBillContext: vi.fn(() => of(success({ tenantCount: 0, lastIndex: null }))),
      invoiceContext: vi.fn(
        () =>
          of(
            success({
              roomId: 9,
              roomName: 'Phòng 101',
              hostelId: 5,
              hostelName: 'Nhà trọ An',
              contractId: 2,
              contractStatus: 'ACTIVE',
              renterId: 21,
              renterName: 'Nguyễn Văn Dev',
              renterPhone: null,
              renterEmail: null,
              periodMonth: 12,
              periodYear: 2026,
              rentAmount: room.price,
              electricityAmount: null,
              waterAmount: null,
              utilityBillId: null,
              utilityCalculated: false,
              noChargeConfirmed: false,
              totalAmount: null,
              dueDate: '',
              dueDateSource: 'CONTRACT',
              existingInvoiceId: null,
              existingInvoiceStatus: null
            })
          )
      ),
      deleteRoom: vi.fn(),
      updateRoomStatus: vi.fn(),
      assignTenant: vi.fn(),
      moveOutTenant: vi.fn()
    };

    TestBed.configureTestingModule({
      imports: [OwnerRoomDetailComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: {
            paramMap: of(convertToParamMap({ hostelId: '5', roomId: '9' })),
            snapshot: { queryParamMap: convertToParamMap(queryParams) }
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

  it('groups only the rarely-used actions inside the "Thao tác khác" menu', () => {
    const { fixture } = createComponent(of({ status: 200, code: 'SUCCESS', message: 'OK' }));
    const host = fixture.nativeElement as HTMLElement;
    const moreButton = host.querySelector('.room-more-btn') as HTMLButtonElement;

    expect(moreButton).toBeTruthy();
    expect(moreButton.getAttribute('aria-expanded')).toBe('false');
    expect(host.querySelector('.room-more-menu')).toBeNull();

    moreButton.click();
    fixture.detectChanges();

    const menu = host.querySelector('.room-more-menu') as HTMLElement;
    expect(menu).toBeTruthy();
    expect(moreButton.getAttribute('aria-expanded')).toBe('true');
    expect(menu.textContent).toContain('Xoá phòng');
    expect(menu.textContent).not.toContain('Lịch sử thuê');
    expect(menu.textContent).not.toContain('Lịch sử thanh toán');
    expect(menu.textContent).not.toContain('Tính điện nước');
    expect(menu.querySelectorAll('.room-more-item')).toHaveLength(1);
    expect(menu.querySelector('.room-more-item.is-danger')?.textContent).toContain('Xoá phòng');
  });

  it('shows the main feature tabs on the page and loads their content lazily', () => {
    const { fixture } = createComponent(of({ status: 200, code: 'SUCCESS', message: 'OK' }));
    const host = fixture.nativeElement as HTMLElement;

    const tabs = host.querySelectorAll('.room-tab') as NodeListOf<HTMLButtonElement>;
    expect(tabs.length).toBe(3);
    expect(tabs[0].textContent).toContain('Điện nước');
    expect(tabs[1].textContent).toContain('Lịch sử thanh toán');
    expect(tabs[2].textContent).toContain('Lịch sử thuê');
    expect(host.querySelector('.room-tab-panel')).toBeNull();
  });

  it('opens the utility tab with the calculation form and saved history', () => {
    const { fixture, http } = createComponent(of({ status: 200, code: 'SUCCESS', message: 'OK' }));
    const host = fixture.nativeElement as HTMLElement;

    (host.querySelectorAll('.room-tab')[0] as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(fixture.componentInstance.activeTab).toBe('utility');
    expect(http['utilityBillContext']).toHaveBeenCalledWith(9);
    expect(http['utilityBillHistory']).toHaveBeenCalledWith(9);
    expect(host.querySelector('.utility-form')).toBeTruthy();
    expect(host.querySelector('.room-tab-subsection')?.textContent).toContain('Lịch sử điện nước');
  });

  it('opens the payments tab and loads the room payment history', () => {
    const { fixture, http } = createComponent(of({ status: 200, code: 'SUCCESS', message: 'OK' }));
    const host = fixture.nativeElement as HTMLElement;

    (host.querySelectorAll('.room-tab')[1] as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(fixture.componentInstance.activeTab).toBe('payments');
    expect(http['roomPaymentHistory']).toHaveBeenCalledWith(9);
    expect(host.querySelector('.payment-history-summary')).toBeNull();
  });

  it('opens the rental-history tab with status filters', () => {
    const { fixture, http } = createComponent(of({ status: 200, code: 'SUCCESS', message: 'OK' }));
    const host = fixture.nativeElement as HTMLElement;

    (host.querySelectorAll('.room-tab')[2] as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(fixture.componentInstance.activeTab).toBe('history');
    expect(http['rentalHistory']).toHaveBeenCalled();
    expect(host.querySelector('.history-status-tabs')).toBeTruthy();
  });

  it('toggles the active tab closed when clicked again', () => {
    const { fixture } = createComponent(of({ status: 200, code: 'SUCCESS', message: 'OK' }));
    const host = fixture.nativeElement as HTMLElement;

    (host.querySelectorAll('.room-tab')[0] as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(fixture.componentInstance.activeTab).toBe('utility');

    (host.querySelectorAll('.room-tab')[0] as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(fixture.componentInstance.activeTab).toBe('');
    expect(host.querySelector('.room-tab-panel')).toBeNull();
  });

  it('opens the delete dialog from the more menu and closes the menu', () => {
    const { fixture } = createComponent(of({ status: 200, code: 'SUCCESS', message: 'OK' }));
    const host = fixture.nativeElement as HTMLElement;

    (host.querySelector('.room-more-btn') as HTMLButtonElement).click();
    fixture.detectChanges();

    (host.querySelector('.room-more-item.is-danger') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(fixture.componentInstance.showActionMenu).toBe(false);
    expect(host.querySelector('.room-more-menu')).toBeNull();
    expect(host.querySelector('.delete-dialog')).toBeTruthy();
  });

  it('closes the more menu when Escape is pressed', () => {
    const { fixture } = createComponent(of({ status: 200, code: 'SUCCESS', message: 'OK' }));
    const host = fixture.nativeElement as HTMLElement;

    (host.querySelector('.room-more-btn') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(host.querySelector('.room-more-menu')).toBeTruthy();

    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    fixture.detectChanges();

    expect(fixture.componentInstance.showActionMenu).toBe(false);
    expect(host.querySelector('.room-more-menu')).toBeNull();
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

  const primaryTenantEntry = {
    contractId: 2,
    rentalRequestId: 1,
    renterId: 21,
    assignmentId: null,
    fullName: 'Nguyễn Văn Dev',
    phone: '0932569878',
    email: 'anhdevviet@gmail.com',
    avatarUrl: null,
    contractStatus: 'ACTIVE' as const,
    source: 'CONTRACT' as const,
    note: null,
    startDate: '2026-10-31T13:57:12',
    endDate: '2027-10-31T13:57:12',
    monthlyPrice: 3500000,
    deposit: 7000000,
    paymentDueDay: 5,
    additionalRent: null
  };

  const coTenantEntry = {
    contractId: null,
    rentalRequestId: null,
    renterId: null,
    assignmentId: 7,
    fullName: 'Trần Ở Chung',
    phone: '0987654321',
    email: null,
    avatarUrl: null,
    contractStatus: 'ACTIVE' as const,
    source: 'MANUAL' as const,
    note: 'Ở chung phòng',
    startDate: '2026-11-01T00:00:00',
    endDate: null,
    monthlyPrice: null,
    deposit: null,
    paymentDueDay: null,
    additionalRent: null
  };

  it('hides the assign button when the room has no tenant', () => {
    const { fixture } = createComponent(of({ status: 200, code: 'SUCCESS', message: 'OK' }));

    const card = fixture.nativeElement.querySelector('.tenant-card') as HTMLElement;
    expect(card.textContent).toContain('Chưa có người thuê');

    const assignButton = card.querySelector('.tenant-assign-btn') as HTMLButtonElement;
    expect(assignButton).toBeNull();
  });

  it('disables the assign button when the contract is not active', () => {
    const { fixture } = createComponent(
      of({ status: 200, code: 'SUCCESS', message: 'OK' }),
      of(success({ primaryTenant: { ...primaryTenantEntry, contractStatus: 'PENDING_SIGNATURE' as const }, coTenants: [] }))
    );

    const assignButton = (fixture.nativeElement.querySelector('.tenant-card') as HTMLElement)
      .querySelector('.tenant-assign-btn') as HTMLButtonElement;
    expect(assignButton).not.toBeNull();
    expect(assignButton.disabled).toBe(true);
  });

  it('assigns a co-tenant when the room already has a primary tenant', () => {
    const { fixture, http } = createComponent(
      of({ status: 200, code: 'SUCCESS', message: 'OK' }),
      of(success({ primaryTenant: primaryTenantEntry, coTenants: [] }))
    );
    http['assignTenant'].mockReturnValue(
      of({ status: 201, code: 'CREATED', message: 'Đã thêm người ở chung vào phòng', data: { primaryTenant: null, coTenants: [coTenantEntry] } })
    );
    // Sau khi thêm, component refetch danh sách đầy đủ.
    http['roomTenant'].mockReturnValue(
      of(success({ primaryTenant: primaryTenantEntry, coTenants: [coTenantEntry] }))
    );
    fixture.detectChanges();

    fixture.componentInstance.openAssignDialog();
    fixture.componentInstance.assignForm = {
      ...fixture.componentInstance.assignForm,
      fullName: 'Trần Ở Chung',
      phone: '0987654321'
    };
    fixture.detectChanges();
    fixture.componentInstance.submitAssignTenant();
    fixture.detectChanges();

    expect(http['assignTenant']).toHaveBeenCalledWith(9, expect.objectContaining({
      fullName: 'Trần Ở Chung',
      phone: '0987654321'
    }));
    expect(http['roomTenant']).toHaveBeenCalledTimes(2);
    expect(fixture.componentInstance.showAssignDialog).toBe(false);
    expect(fixture.componentInstance.room?.status).toBe('AVAILABLE');

    const card = fixture.nativeElement.querySelector('.tenant-card') as HTMLElement;
    expect(card.textContent).toContain('Nguyễn Văn Dev');
    expect(card.textContent).toContain('Trần Ở Chung');
    expect(card.textContent).toContain('Người ở chung (1)');
  });

  it('blocks submit and shows field errors when required assignment fields are missing', () => {
    const { fixture, http } = createComponent(of({ status: 200, code: 'SUCCESS', message: 'OK' }));

    fixture.componentInstance.openAssignDialog();
    fixture.componentInstance.assignForm = { ...fixture.componentInstance.assignForm, fullName: '', phone: '' };
    fixture.componentInstance.submitAssignTenant();
    fixture.detectChanges();

    expect(http['assignTenant']).not.toHaveBeenCalled();
    expect(fixture.componentInstance.assignFieldErrors['fullName']).toBeTruthy();
    expect(fixture.componentInstance.assignFieldErrors['phone']).toBeTruthy();
    expect(fixture.componentInstance.showAssignDialog).toBe(true);
  });

  it('shows the server conflict message when the room has no primary tenant', () => {
    const { fixture, http } = createComponent(of({ status: 200, code: 'SUCCESS', message: 'OK' }));
    http['assignTenant'].mockReturnValue(
      throwError(() => new HttpErrorResponse({
        status: 409,
        error: { errorCode: 'ROOM_TENANT_NO_PRIMARY_TENANT', message: 'Phòng chưa có người thuê.' }
      }))
    );

    fixture.componentInstance.openAssignDialog();
    fixture.componentInstance.assignForm = {
      ...fixture.componentInstance.assignForm,
      fullName: 'Trần Ở Chung',
      phone: '0987654321'
    };
    fixture.componentInstance.submitAssignTenant();
    fixture.detectChanges();

    expect(fixture.componentInstance.showAssignDialog).toBe(false);
    expect(fixture.componentInstance.tenantError).toBe('Phòng chưa có người thuê.');
  });

  it('records a co-tenant move-out and keeps the room rented', () => {
    const { fixture, http } = createComponent(
      of({ status: 200, code: 'SUCCESS', message: 'OK' }),
      of(success({ primaryTenant: primaryTenantEntry, coTenants: [coTenantEntry] }))
    );
    http['moveOutTenant'].mockReturnValue(
      of({ status: 200, code: 'SUCCESS', message: 'Đã ghi nhận người ở chung chuyển đi', data: { primaryTenant: primaryTenantEntry, coTenants: [] } })
    );
    // Sau khi ghi nhận chuyển đi, component refetch danh sách đầy đủ.
    http['roomTenant'].mockReturnValue(
      of(success({ primaryTenant: primaryTenantEntry, coTenants: [] }))
    );
    fixture.detectChanges();

    const removeButton = fixture.nativeElement.querySelector('.co-tenant-remove') as HTMLButtonElement;
    expect(removeButton).toBeTruthy();
    removeButton.click();
    fixture.detectChanges();

    // Nút remove giờ chỉ mở hộp thoại move-out, chưa gọi API.
    expect(http['moveOutTenant']).not.toHaveBeenCalled();
    expect(fixture.componentInstance.showMoveOutDialog).toBe(true);
    expect(fixture.componentInstance.moveOutTarget?.fullName).toBe('Trần Ở Chung');

    fixture.componentInstance.moveOutForm = {
      moveOutDate: '2026-11-02T17:00',
      note: 'Chuyển đi làm xa'
    };
    fixture.componentInstance.submitMoveOutTenant();
    fixture.detectChanges();

    expect(http['moveOutTenant']).toHaveBeenCalledWith(9, 7, {
      moveOutDate: '2026-11-02T17:00',
      note: 'Chuyển đi làm xa'
    });
    expect(fixture.componentInstance.tenant?.coTenants.length).toBe(0);
    expect(fixture.componentInstance.tenant?.primaryTenant?.fullName).toBe('Nguyễn Văn Dev');
    expect(fixture.componentInstance.showMoveOutDialog).toBe(false);
    expect(fixture.componentInstance.room?.status).toBe('AVAILABLE');

    const card = fixture.nativeElement.querySelector('.tenant-card') as HTMLElement;
    expect(card.textContent).not.toContain('Trần Ở Chung');
  });

  it('shows an error and keeps the dialog open when move-out fails', () => {
    const { fixture, http } = createComponent(
      of({ status: 200, code: 'SUCCESS', message: 'OK' }),
      of(success({ primaryTenant: primaryTenantEntry, coTenants: [coTenantEntry] }))
    );
    http['moveOutTenant'].mockReturnValue(
      throwError(() => new HttpErrorResponse({
        status: 404,
        error: { errorCode: 'ROOM_TENANT_NOT_FOUND', message: 'Không tìm thấy người ở chung của phòng này.' }
      }))
    );
    fixture.detectChanges();

    (fixture.nativeElement.querySelector('.co-tenant-remove') as HTMLButtonElement).click();
    fixture.detectChanges();

    fixture.componentInstance.moveOutForm = { moveOutDate: '2026-11-02T17:00', note: '' };
    fixture.componentInstance.submitMoveOutTenant();
    fixture.detectChanges();

    expect(fixture.componentInstance.moveOutErrorMessage).toBe('Không tìm thấy người ở chung của phòng này.');
    expect(fixture.componentInstance.tenant?.coTenants.length).toBe(1);
  });

  it('blocks move-out submit when the move-out date is missing', () => {
    const { fixture, http } = createComponent(
      of({ status: 200, code: 'SUCCESS', message: 'OK' }),
      of(success({ primaryTenant: primaryTenantEntry, coTenants: [coTenantEntry] }))
    );
    fixture.detectChanges();

    (fixture.nativeElement.querySelector('.co-tenant-remove') as HTMLButtonElement).click();
    fixture.detectChanges();

    fixture.componentInstance.moveOutForm = { moveOutDate: '', note: '' };
    fixture.componentInstance.submitMoveOutTenant();
    fixture.detectChanges();

    expect(http['moveOutTenant']).not.toHaveBeenCalled();
    expect(fixture.componentInstance.moveOutFieldErrors['moveOutDate']).toBeTruthy();
  });

  it('shows the primary tenant details for a rented room', () => {
    const { fixture } = createComponent(
      of({ status: 200, code: 'SUCCESS', message: 'OK' }),
      of(success({ primaryTenant: primaryTenantEntry, coTenants: [] }))
    );

    const card = fixture.nativeElement.querySelector('.tenant-card') as HTMLElement;
    expect(card.textContent).toContain('Người thuê chính');
    expect(card.textContent).toContain('Nguyễn Văn Dev');
    expect(card.textContent).toContain('Đang thuê');
    expect(card.textContent).toContain('0932569878');
    expect(card.textContent).toContain('anhdevviet@gmail.com');
    expect(card.textContent).toContain('3.500.000 đ');
    expect(card.textContent).toContain('7.000.000 đ');
    expect(card.textContent).toContain('Ngày 5 hàng tháng');
    expect(card.textContent).not.toContain('Chưa có người thuê');
  });

  it('shows a reserved primary tenant before the contract is active', () => {
    const tenant: RoomTenant = {
      primaryTenant: {
        ...primaryTenantEntry,
        contractStatus: 'PENDING_SIGNATURE',
        paymentDueDay: null
      },
      coTenants: []
    };
    const { fixture } = createComponent(
      of({ status: 200, code: 'SUCCESS', message: 'OK' }),
      of(success(tenant))
    );

    const card = fixture.nativeElement.querySelector('.tenant-card') as HTMLElement;
    expect(card.textContent).toContain('Nguyễn Văn Dev');
    expect(card.textContent).toContain('Chờ nhận phòng');
    expect(card.textContent).toContain('3.500.000 đ');
    expect(card.textContent).not.toContain('Ngày thanh toán');
  });

  it('shows co-tenant list alongside the primary tenant', () => {
    const { fixture } = createComponent(
      of({ status: 200, code: 'SUCCESS', message: 'OK' }),
      of(success({ primaryTenant: primaryTenantEntry, coTenants: [coTenantEntry, { ...coTenantEntry, assignmentId: 8, fullName: 'Lê Ở Chung Hai', phone: '0908070605', note: null }] }))
    );

    const card = fixture.nativeElement.querySelector('.tenant-card') as HTMLElement;
    expect(card.textContent).toContain('Người ở chung (2)');
    expect(card.textContent).toContain('Trần Ở Chung');
    expect(card.textContent).toContain('Lê Ở Chung Hai');
    expect(card.textContent).toContain('0987654321');
    expect(card.textContent).toContain('Ở chung phòng');
  });

  it('auto-opens the invoice dialog when navigated with ?tab=invoice', () => {
    const { fixture } = createComponent(
      of({ status: 200, code: 'SUCCESS', message: 'OK' }),
      of(success(null)),
      { tab: 'invoice' }
    );

    expect(fixture.componentInstance.showInvoiceDialog).toBe(true);
    expect(fixture.nativeElement.querySelector('.utility-dialog')).toBeTruthy();
  });
});
