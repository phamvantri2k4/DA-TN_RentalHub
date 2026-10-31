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
    note: 'Muốn thuê',
    sentAt: '2026-10-31T09:00:00',
    updatedAt: null
  };

  let rentalRequests: ReturnType<typeof vi.fn>;
  let authGetSession: ReturnType<typeof vi.fn>;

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

  function createComponent(): ComponentFixture<RentalRequestListComponent> {
    const fixture = TestBed.createComponent(RentalRequestListComponent);
    fixture.detectChanges();
    return fixture;
  }

  beforeEach(() => {
    rentalRequests = vi.fn(() => of(page([rentalRequest])));
    authGetSession = vi.fn(() => ({ user: { role: 'RENTER' } }));
    TestBed.configureTestingModule({
      imports: [RentalRequestListComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        { provide: HttpService, useValue: { rentalRequests } },
        { provide: AuthService, useValue: { getSession: authGetSession } }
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
});
