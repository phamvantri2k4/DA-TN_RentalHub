import { TestBed } from '@angular/core/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { RentalRequestBadgeService } from './rental-request-badge.service';
import { HttpService } from './http-service';

describe('RentalRequestBadgeService', () => {
  let pendingSummaryFn: ReturnType<typeof vi.fn>;
  let markAllReadFn: ReturnType<typeof vi.fn>;

  function configure(): void {
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        {
          provide: HttpService,
          useValue: {
            rentalRequestPendingSummary: pendingSummaryFn,
            markAllRentalRequestsRead: markAllReadFn
          }
        }
      ]
    });
  }

  beforeEach(() => {
    pendingSummaryFn = vi.fn(() =>
      of({
        status: 200,
        code: 'SUCCESS',
        message: 'OK',
        data: { total: 3, moveOut: 1 }
      })
    );
    markAllReadFn = vi.fn(() => of({ status: 200, code: 'SUCCESS', message: 'OK', data: 0 }));
    configure();
  });

  afterEach(() => {
    TestBed.resetTestingModule();
    vi.restoreAllMocks();
  });

  it('starts at zero and refreshes total and move-out counts from the API', () => {
    const service = TestBed.inject(RentalRequestBadgeService);

    expect(service.count()).toBe(0);
    expect(service.moveOutCount()).toBe(0);

    service.refresh();

    expect(pendingSummaryFn).toHaveBeenCalled();
    expect(service.count()).toBe(3);
    expect(service.moveOutCount()).toBe(1);
  });

  it('markAllRead() does not hide requests that still need processing', () => {
    const service = TestBed.inject(RentalRequestBadgeService);
    service.set(4);

    service.markAllRead();

    expect(markAllReadFn).toHaveBeenCalledTimes(1);
    expect(pendingSummaryFn).toHaveBeenCalledTimes(1);
    expect(service.count()).toBe(3);
    expect(service.moveOutCount()).toBe(1);
  });

  it('reset() clears both badges', () => {
    const service = TestBed.inject(RentalRequestBadgeService);
    service.set(7);
    service.refresh();

    service.reset();

    expect(service.count()).toBe(0);
    expect(service.moveOutCount()).toBe(0);
  });

  it('keeps polling errors silent and preserves the last counts', () => {
    const service = TestBed.inject(RentalRequestBadgeService);
    service.refresh();

    expect(service.count()).toBe(3);
    expect(service.moveOutCount()).toBe(1);

    pendingSummaryFn.mockReturnValue(throwError(() => new Error('boom')));
    service.refresh();

    expect(service.count()).toBe(3);
    expect(service.moveOutCount()).toBe(1);
  });
});
