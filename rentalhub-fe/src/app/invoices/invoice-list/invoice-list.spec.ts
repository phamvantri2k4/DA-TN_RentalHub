import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiSuccess, UserProfile } from '../../models/auth.model';
import {
  Invoice,
  InvoicePeriodOverview,
  InvoicePeriodRoom
} from '../../models/invoice.model';
import { PageData } from '../../models/paging.model';
import { AuthService } from '../../services/auth.service';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { InvoiceListComponent } from './invoice-list';

describe('InvoiceListComponent', () => {
  const invoice: Invoice = {
    id: 21,
    contractId: 12,
    roomId: 9,
    roomName: 'Phòng 101',
    hostelId: 5,
    hostelName: 'Nhà trọ An',
    renterId: 3,
    renterName: 'Nguyễn Văn An',
    periodMonth: 11,
    periodYear: 2026,
    rentAmount: 3000000,
    electricityAmount: 250000,
    waterAmount: 75000,
    totalAmount: 3325000,
    issuedAt: '2026-11-01T09:00:00',
    dueDate: '2026-11-25',
    status: 'UNPAID',
    utilityPending: false,
    note: null,
    paymentReference: 'HD-2026-11-21',
    emailStatus: 'SENT',
    attemptCount: 1,
    createdAt: '2026-11-01T09:00:00',
    updatedAt: null
  };

  const now = new Date();
  const currentMonth = now.getMonth() + 1;
  const currentYear = now.getFullYear();

  function periodRoom(
    overrides: Partial<InvoicePeriodRoom>
  ): InvoicePeriodRoom {
    return {
      roomId: 9,
      roomName: 'Phòng 101',
      hostelId: 5,
      hostelName: 'Nhà trọ An',
      contractId: 12,
      renterId: 3,
      renterName: 'Nguyễn Văn An',
      invoiceId: 21,
      status: 'UNPAID',
      totalAmount: 3325000,
      paidAmount: 0,
      dueDate: `${currentYear}-${String(currentMonth).padStart(2, '0')}-25`,
      overdueDays: 0,
      ...overrides
    };
  }

  function overview(rooms: InvoicePeriodRoom[]): InvoicePeriodOverview {
    const paid = rooms.filter((room) => room.status === 'PAID').length;
    const unpaid = rooms.filter((room) => room.status === 'UNPAID').length;
    const overdue = rooms.filter((room) => room.status === 'OVERDUE').length;
    return {
      month: currentMonth,
      year: currentYear,
      paidTotal: rooms
        .filter((room) => room.status === 'PAID')
        .reduce((sum, room) => sum + (room.totalAmount ?? 0), 0),
      unpaidTotal: 0,
      overdueTotal: 0,
      paidRooms: paid,
      unpaidRooms: unpaid,
      overdueRooms: overdue,
      pendingRooms: 0,
      emptyRooms: rooms.filter((room) => room.status === 'NOT_CREATED').length,
      rooms
    };
  }

  let invoiceList: ReturnType<typeof vi.fn>;
  let invoiceOverview: ReturnType<typeof vi.fn>;
  let markInvoicePaid: ReturnType<typeof vi.fn>;
  let toastShow: ReturnType<typeof vi.fn>;
  let authGetSession: ReturnType<typeof vi.fn>;

  function page(
    content: Invoice[],
    pageIndex = 0,
    totalPages = 1,
    totalElements = content.length
  ): ApiSuccess<PageData<Invoice>> {
    return {
      status: 200,
      code: 'SUCCESS',
      message: 'OK',
      data: { content, page: pageIndex, size: 12, totalElements, totalPages }
    };
  }

  function overviewResponse(
    rooms: InvoicePeriodRoom[]
  ): ApiSuccess<InvoicePeriodOverview> {
    return { status: 200, code: 'SUCCESS', message: 'OK', data: overview(rooms) };
  }

  function createComponent(): ComponentFixture<InvoiceListComponent> {
    const fixture = TestBed.createComponent(InvoiceListComponent);
    fixture.detectChanges();
    return fixture;
  }

  function mockRole(role: UserProfile['role']): void {
    authGetSession.mockReturnValue({ user: { role } });
  }

  beforeEach(() => {
    invoiceList = vi.fn(() => of(page([invoice])));
    invoiceOverview = vi.fn(() => of(overviewResponse([periodRoom({})])));
    markInvoicePaid = vi.fn(
      () =>
        throwError(
          () => new HttpErrorResponse({ status: 500, error: { message: 'err' } })
        )
    );
    toastShow = vi.fn();
    authGetSession = vi.fn(() => ({ user: { role: 'OWNER' } }));

    TestBed.configureTestingModule({
      imports: [InvoiceListComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        {
          provide: HttpService,
          useValue: {
            invoiceList,
            invoiceOverview,
            markInvoicePaid,
            // Dialog tạo hóa đơn mở đè trên trang: mock đủ các API nó gọi khi khởi động.
            invoiceContext: vi.fn(() => of({ status: 200, code: 'SUCCESS', message: 'OK', data: null })),
            utilityBillContext: vi.fn(() => of({ status: 200, code: 'SUCCESS', message: 'OK', data: null }))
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

  it('loads the money board for the current month', () => {
    const fixture = createComponent();

    expect(invoiceOverview).toHaveBeenCalledWith(currentMonth, currentYear);
    expect(fixture.nativeElement.textContent).toContain('Phòng 101');
    expect(fixture.nativeElement.textContent).toContain('Nguyễn Văn An');
    expect(fixture.nativeElement.textContent).toContain('Chưa thu');
    expect(fixture.nativeElement.querySelector('.collect-row')).toBeTruthy();
  });

  it('sorts unpaid rooms before paid rooms inside a hostel', () => {
    invoiceOverview.mockReturnValue(
      of(
        overviewResponse([
          periodRoom({ roomId: 9, roomName: 'Phòng 101', status: 'PAID' }),
          periodRoom({ roomId: 10, roomName: 'Phòng 102', status: 'OVERDUE' })
        ])
      )
    );

    const fixture = createComponent();

    const names = [
      ...fixture.nativeElement.querySelectorAll('.collect-room-name')
    ].map((el: Element) => el.textContent?.trim());
    expect(names).toEqual(['Phòng 102', 'Phòng 101']);
    expect(fixture.nativeElement.textContent).toContain('1/2 phòng đã thu');
  });

  it('marks an unpaid room as paid and reloads the board', () => {
    markInvoicePaid.mockReturnValue(
      of({
        status: 200,
        code: 'SUCCESS',
        message: 'Đã đánh dấu hóa đơn là đã thanh toán',
        data: {}
      })
    );

    const fixture = createComponent();
    const component = fixture.componentInstance;

    component.markPaid(component.overview!.rooms[0]);
    fixture.detectChanges();

    expect(markInvoicePaid).toHaveBeenCalledWith(21);
    expect(toastShow).toHaveBeenCalled();
    expect(invoiceOverview).toHaveBeenCalledTimes(2);
  });

  it('opens the create-invoice dialog in place for a room without one', () => {
    invoiceOverview.mockReturnValue(
      of(overviewResponse([periodRoom({ invoiceId: null, status: 'NOT_CREATED' })]))
    );

    const fixture = createComponent();
    const component = fixture.componentInstance;

    expect(fixture.nativeElement.textContent).toContain('Chưa lập hóa đơn');
    expect(fixture.nativeElement.querySelector('app-invoice-create-dialog')).toBeNull();

    component.openCreateInvoice(component.overview!.rooms[0]);
    fixture.detectChanges();

    expect(component.createInvoiceRoom).not.toBeNull();
    expect(
      fixture.nativeElement.querySelector('app-invoice-create-dialog')
    ).toBeTruthy();
    expect(fixture.nativeElement.textContent).toContain('Tạo hóa đơn tháng');

    component.closeCreateInvoice();
    fixture.detectChanges();
    expect(
      fixture.nativeElement.querySelector('app-invoice-create-dialog')
    ).toBeNull();
  });

  it('navigates to the previous month', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;

    component.previousMonth();
    fixture.detectChanges();

    expect(invoiceOverview).toHaveBeenCalledTimes(2);
    expect(component.isCurrentMonth).toBe(false);
    expect(fixture.nativeElement.textContent).toContain('Tháng này');
  });

  it('shows a retry state when the overview fails to load', () => {
    invoiceOverview.mockReturnValue(
      throwError(
        () => new HttpErrorResponse({ status: 500, error: { message: 'Máy chủ gặp sự cố.' } })
      )
    );

    const fixture = createComponent();

    expect(fixture.nativeElement.textContent).toContain('Không thể tải bảng thu tiền');
    expect(fixture.nativeElement.textContent).toContain('Máy chủ gặp sự cố.');
  });

  it('loads the invoice list for the renter view', () => {
    mockRole('RENTER');

    const fixture = createComponent();

    expect(invoiceList).toHaveBeenCalledWith({ page: 0, size: 12, status: null });
    expect(invoiceOverview).not.toHaveBeenCalled();
    expect(fixture.nativeElement.querySelectorAll('.invoice-row').length).toBe(1);
    expect(fixture.nativeElement.textContent).toContain('Kỳ 11/2026');
    expect(fixture.nativeElement.querySelector('a[href="/invoices/21"]')).toBeTruthy();
  });

  it('hides the renter name in the renter view', () => {
    mockRole('RENTER');

    const fixture = createComponent();

    expect(fixture.nativeElement.textContent).toContain('Hạn thanh toán');
    expect(fixture.nativeElement.textContent).not.toContain('Nguyễn Văn An');
  });

  it('reloads from the first page when the renter status filter changes', () => {
    mockRole('RENTER');

    const fixture = createComponent();
    const component = fixture.componentInstance;

    component.selectStatus('PAID');
    fixture.detectChanges();

    expect(component.page).toBe(0);
    expect(invoiceList).toHaveBeenLastCalledWith({ page: 0, size: 12, status: 'PAID' });
  });

  it('requests the next page in the renter view', () => {
    mockRole('RENTER');
    invoiceList.mockReturnValue(of(page([invoice], 0, 2, 13)));

    const fixture = createComponent();
    const component = fixture.componentInstance;

    component.nextPage();
    fixture.detectChanges();

    expect(invoiceList).toHaveBeenLastCalledWith({ page: 1, size: 12, status: null });
  });
});
