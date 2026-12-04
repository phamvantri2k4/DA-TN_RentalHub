import { TestBed } from '@angular/core/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { ApiSuccess } from '../../models/auth.model';
import { InvoiceDetail } from '../../models/invoice.model';
import { AuthService } from '../../services/auth.service';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { OriginNavigationService } from '../../utils/navigation/origin-navigation.service';
import { InvoiceDetailComponent } from './invoice-detail';

describe('InvoiceDetailComponent back navigation', () => {
  const invoiceDetail: InvoiceDetail = {
    id: 21,
    contractId: 12,
    roomId: 9,
    roomName: 'Phòng 101',
    hostelId: 5,
    hostelName: 'Nhà trọ An',
    hostelAddress: 'Số 12, ngõ 45, Hà Nội',
    ownerName: 'Trần Chủ Trọ',
    renterId: 3,
    renterName: 'Nguyễn Văn An',
    periodMonth: 11,
    periodYear: 2026,
    rentAmount: 3000000,
    electricityAmount: 250000,
    waterAmount: 75000,
    totalAmount: 3325000,
    paidAmount: 0,
    remainingAmount: 3325000,
    issuedAt: '2026-11-01T09:00:00',
    dueDate: '2026-11-25',
    status: 'UNPAID',
    utilityPending: false,
    note: null,
    paymentReference: 'HD-2026-11-21',
    payment: {
      hasBankAccount: false,
      payable: false,
      notPayableReason: null,
      bankName: null,
      bankAccountNo: null,
      bankAccountName: null,
      paymentReference: 'HD-2026-11-21',
      transferInstruction: null
    },
    email: {
      status: 'SENT',
      sentAt: null,
      attemptCount: 1
    },
    paidAt: null,
    emailStatus: 'SENT',
    attemptCount: 1,
    createdAt: '2026-11-01T09:00:00',
    updatedAt: null
  } as InvoiceDetail;

  function success<T>(data: T): ApiSuccess<T> {
    return { status: 200, code: 'SUCCESS', message: 'OK', data };
  }

  function createComponent(origin: string | null): ComponentFixture<InvoiceDetailComponent> {
    TestBed.resetTestingModule();
    const originNav = { peekOrigin: vi.fn(() => origin), returnToOrigin: vi.fn() };
    TestBed.configureTestingModule({
      imports: [InvoiceDetailComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: {
            paramMap: of(convertToParamMap({ invoiceId: '21' })),
            snapshot: {
              paramMap: convertToParamMap({ invoiceId: '21' }),
              queryParamMap: convertToParamMap({})
            }
          }
        },
        { provide: HttpService, useValue: { invoiceDetail: vi.fn(() => of(success(invoiceDetail))), invoicePaymentHistory: vi.fn(() => of(success([]))), invoicePaymentQr: vi.fn(() => of(success(null))), markInvoicePaid: vi.fn(), cancelInvoice: vi.fn(), recordInvoicePayment: vi.fn() } },
        { provide: AuthService, useValue: { getSession: vi.fn(() => ({ user: { role: 'OWNER' } })) } },
        { provide: ToastService, useValue: { show: vi.fn(), dismiss: vi.fn() } },
        { provide: OriginNavigationService, useValue: originNav },
        { provide: Router, useValue: { url: '/invoices/21', navigateByUrl: vi.fn() } }
      ]
    });

    const fixture = TestBed.createComponent(InvoiceDetailComponent);
    fixture.detectChanges();
    return fixture;
  }

  afterEach(() => {
    TestBed.resetTestingModule();
  });

  it('backs to the invoice list when there is no captured origin (direct URL)', () => {
    const fixture = createComponent(null);

    expect(fixture.componentInstance.backLink).toBe('/invoices');
    expect(fixture.componentInstance.backLabel).toBe('Về danh sách hóa đơn');

    const back = fixture.nativeElement.querySelector('.invoice-back') as HTMLAnchorElement;
    expect(back).toBeTruthy();
    expect(back.textContent).toContain('Về danh sách hóa đơn');
  });

  it('backs to the captured origin page when opened from another page', () => {
    // Người dùng mở từ trang chi tiết phòng (kèm filter/phân trang).
    const fixture = createComponent('/owner/hostels/5/rooms/9?tab=payments');

    expect(fixture.componentInstance.backLink).toBe('/owner/hostels/5/rooms/9?tab=payments');
    expect(fixture.componentInstance.backLabel).toBe('Quay lại trang trước');

    const back = fixture.nativeElement.querySelector('.invoice-back') as HTMLAnchorElement;
    expect(back).toBeTruthy();
  });

  it('backs to the invoice board when opened from the monthly collection board', () => {
    const fixture = createComponent('/invoices?month=11&year=2026');

    expect(fixture.componentInstance.backLink).toBe('/invoices?month=11&year=2026');

    const back = fixture.nativeElement.querySelector('.invoice-back') as HTMLAnchorElement;
    expect(back).toBeTruthy();
  });
});
