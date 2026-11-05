import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiSuccess, UserProfile } from '../../models/auth.model';
import { Invoice, InvoiceDebtSummary } from '../../models/invoice.model';
import { PageData } from '../../models/paging.model';
import { AuthService } from '../../services/auth.service';
import { HttpService } from '../../services/http-service';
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

  let invoiceList: ReturnType<typeof vi.fn>;
  let invoiceDebts: ReturnType<typeof vi.fn>;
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

  function debtsResponse(content: InvoiceDebtSummary[]): ApiSuccess<InvoiceDebtSummary[]> {
    return { status: 200, code: 'SUCCESS', message: 'OK', data: content };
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
    invoiceDebts = vi.fn(() => of(debtsResponse([])));
    authGetSession = vi.fn(() => ({ user: { role: 'OWNER' } }));

    TestBed.configureTestingModule({
      imports: [InvoiceListComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        { provide: HttpService, useValue: { invoiceList, invoiceDebts } },
        { provide: AuthService, useValue: { getSession: authGetSession } }
      ]
    });
  });

  afterEach(() => {
    TestBed.resetTestingModule();
  });

  it('loads the first page and renders invoice items', () => {
    const fixture = createComponent();

    expect(invoiceList).toHaveBeenCalledWith({ page: 0, size: 12, status: null });
    expect(fixture.nativeElement.querySelectorAll('.invoice-list-item').length).toBe(1);
    expect(fixture.nativeElement.textContent).toContain('Phòng 101');
    expect(fixture.nativeElement.textContent).toContain('Kỳ 11/2026');
    expect(fixture.nativeElement.textContent).toContain('Chưa thanh toán');
    expect(fixture.nativeElement.querySelector('a[href="/invoices/21"]')).toBeTruthy();
  });

  it('shows the renter name for the owner view', () => {
    const fixture = createComponent();

    expect(fixture.nativeElement.textContent).toContain('Nguyễn Văn An');
  });

  it('shows the due date instead of the renter for the renter view', () => {
    mockRole('RENTER');

    const fixture = createComponent();

    expect(fixture.nativeElement.textContent).toContain('Hạn thanh toán');
    expect(fixture.nativeElement.textContent).not.toContain('Nguyễn Văn An');
  });

  it('reloads from the first page when the status filter changes', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;

    component.selectStatus('PAID');
    fixture.detectChanges();

    expect(component.page).toBe(0);
    expect(invoiceList).toHaveBeenLastCalledWith({ page: 0, size: 12, status: 'PAID' });
  });

  it('renders the empty state', () => {
    invoiceList.mockReturnValue(of(page([])));

    const fixture = createComponent();

    expect(fixture.nativeElement.textContent).toContain('Chưa có hóa đơn');
    expect(fixture.nativeElement.querySelector('.invoice-list-item')).toBeNull();
  });

  it('renders a retry state when loading fails', () => {
    invoiceList.mockReturnValue(
      throwError(
        () => new HttpErrorResponse({ status: 500, error: { message: 'Máy chủ gặp sự cố.' } })
      )
    );

    const fixture = createComponent();

    expect(fixture.nativeElement.textContent).toContain('Không thể tải hóa đơn');
    expect(fixture.nativeElement.textContent).toContain('Máy chủ gặp sự cố.');
  });

  it('shows the debt card for the owner view', () => {
    invoiceDebts.mockReturnValue(
      of(
        debtsResponse([
          {
            contractId: 12,
            roomId: 9,
            roomName: 'Phòng 101',
            hostelId: 5,
            hostelName: 'Nhà trọ An',
            renterId: 3,
            renterName: 'Nguyễn Văn An',
            overdueCount: 2,
            totalDue: 8325000,
            oldestDueDate: '2026-10-25',
            daysOverdue: 26
          }
        ])
      )
    );

    const fixture = createComponent();

    expect(invoiceDebts).toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('Phòng đang nợ tiền');
    expect(fixture.nativeElement.querySelectorAll('.invoice-debt-item').length).toBe(1);
    expect(fixture.nativeElement.textContent).toContain('quá hạn');
    expect(fixture.nativeElement.textContent).toContain('26');
  });

  it('hides the debt card when no room owes money', () => {
    const fixture = createComponent();

    expect(fixture.nativeElement.querySelector('.invoice-debt-card')).toBeNull();
  });

  it('does not load debts for the renter view', () => {
    mockRole('RENTER');

    createComponent();

    expect(invoiceList).toHaveBeenCalled();
    expect(invoiceDebts).not.toHaveBeenCalled();
  });

  it('requests the next page', () => {
    invoiceList.mockReturnValue(of(page([invoice], 0, 2, 13)));

    const fixture = createComponent();
    const component = fixture.componentInstance;

    component.nextPage();
    fixture.detectChanges();

    expect(invoiceList).toHaveBeenLastCalledWith({ page: 1, size: 12, status: null });
  });
});
