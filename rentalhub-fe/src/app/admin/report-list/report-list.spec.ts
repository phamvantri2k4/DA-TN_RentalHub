import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiSuccess } from '../../models/auth.model';
import { Report } from '../../models/report.model';
import { PageData } from '../../models/paging.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { AdminReportListComponent } from './report-list';

describe('AdminReportListComponent', () => {
  const report: Report = {
    id: 33,
    postId: 11,
    postTitle: 'Phòng cho thuê giá tốt',
    roomId: 9,
    roomName: 'Phòng 101',
    hostelName: 'Nhà trọ An',
    ownerId: 7,
    ownerName: 'Chủ trọ Test',
    reporterId: 3,
    reporterName: 'Người thuê Test',
    reason: 'Spam / lừa đảo',
    description: 'Tin lừa đảo',
    status: 'PENDING',
    reviewedById: null,
    reviewedByName: null,
    reviewNote: null,
    createdAt: '2026-11-07T09:00:00',
    reviewedAt: null
  };

  let reportsFn: ReturnType<typeof vi.fn>;
  let startReportReviewFn: ReturnType<typeof vi.fn>;
  let acceptReportFn: ReturnType<typeof vi.fn>;
  let rejectReportFn: ReturnType<typeof vi.fn>;
  let moderateListingFn: ReturnType<typeof vi.fn>;
  let toastShow: ReturnType<typeof vi.fn>;

  function page(content: Report[]): ApiSuccess<PageData<Report>> {
    return {
      status: 200,
      code: 'SUCCESS',
      message: 'OK',
      data: { content, page: 0, size: 20, totalElements: content.length, totalPages: 1 }
    };
  }

  function updated(status: Report['status']): ApiSuccess<Report> {
    return { status: 200, code: 'SUCCESS', message: 'OK', data: { ...report, status } };
  }

  function createComponent(): ComponentFixture<AdminReportListComponent> {
    const fixture = TestBed.createComponent(AdminReportListComponent);
    fixture.detectChanges();
    return fixture;
  }

  beforeEach(() => {
    reportsFn = vi.fn(() => of(page([report])));
    startReportReviewFn = vi.fn(() => of(updated('REVIEWING')));
    acceptReportFn = vi.fn(() => of(updated('ACCEPTED')));
    rejectReportFn = vi.fn(() => of(updated('REJECTED')));
    moderateListingFn = vi.fn(() => of({ status: 200, code: 'SUCCESS', message: 'OK', data: null }));
    toastShow = vi.fn();
    TestBed.configureTestingModule({
      imports: [AdminReportListComponent],
      providers: [
        provideZonelessChangeDetection(),
        { provide: HttpService, useValue: {
          reports: reportsFn,
          startReportReview: startReportReviewFn,
          acceptReport: acceptReportFn,
          rejectReport: rejectReportFn,
          moderateListing: moderateListingFn
        } },
        { provide: ToastService, useValue: { show: toastShow } }
      ]
    });
  });

  afterEach(() => {
    TestBed.resetTestingModule();
    vi.restoreAllMocks();
  });

  it('loads reports with status label', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;

    expect(component.reports.length).toBe(1);
    expect(component.statusLabel(component.reports[0].status)).toBe('Chờ xử lý');
    expect(reportsFn).toHaveBeenCalledWith('', 0, 20);
  });

  it('starts review on a pending report', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;

    component.openReview(report);
    component.startReview();

    expect(startReportReviewFn).toHaveBeenCalledWith(33);
    expect(component.reports[0].status).toBe('REVIEWING');
  });

  it('accepts a report then hides the listing', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;

    component.openReview({ ...report, status: 'REVIEWING' });
    component.reviewNote = 'Vi phạm thật';
    component.resolve(true);

    expect(acceptReportFn).toHaveBeenCalledWith(expect.any(Number), { reviewNote: 'Vi phạm thật' });
    expect(moderateListingFn).toHaveBeenCalledWith(11, 'HIDDEN');
  });

  it('rejects a report without moderating the listing', () => {
    const fixture = createComponent();
    const component = fixture.componentInstance;

    component.openReview({ ...report, status: 'REVIEWING' });
    component.resolve(false);

    expect(rejectReportFn).toHaveBeenCalled();
    expect(moderateListingFn).not.toHaveBeenCalled();
  });

  it('shows error state when reports fail to load', () => {
    reportsFn = vi.fn(() => throwError(() => new Error('boom')));
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      imports: [AdminReportListComponent],
      providers: [
        provideZonelessChangeDetection(),
        { provide: HttpService, useValue: { reports: reportsFn } },
        { provide: ToastService, useValue: { show: toastShow } }
      ]
    });

    const fixture = createComponent();
    expect(fixture.componentInstance.errorMessage).toBeTruthy();
  });
});
