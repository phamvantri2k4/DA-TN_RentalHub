import { TestBed } from '@angular/core/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { RentalRequestBadgeService } from './rental-request-badge.service';
import { HttpService } from './http-service';

describe('RentalRequestBadgeService', () => {
  let unreadCountFn: ReturnType<typeof vi.fn>;
  let markAllReadFn: ReturnType<typeof vi.fn>;

  function configure(): void {
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        {
          provide: HttpService,
          useValue: {
            rentalRequestUnreadCount: unreadCountFn,
            markAllRentalRequestsRead: markAllReadFn
          }
        }
      ]
    });
  }

  beforeEach(() => {
    unreadCountFn = vi.fn(() => of({ status: 200, code: 'SUCCESS', message: 'OK', data: 3 }));
    markAllReadFn = vi.fn(() => of({ status: 200, code: 'SUCCESS', message: 'OK', data: 0 }));
    configure();
  });

  afterEach(() => {
    TestBed.resetTestingModule();
    vi.restoreAllMocks();
  });

  it('starts at zero and refreshes from the API', () => {
    const service = TestBed.inject(RentalRequestBadgeService);

    expect(service.count()).toBe(0);

    service.refresh();

    expect(unreadCountFn).toHaveBeenCalled();
    expect(service.count()).toBe(3);
  });

  it('markAllRead() does not hide requests that still need processing', () => {
    const service = TestBed.inject(RentalRequestBadgeService);
    service.set(4);

    service.markAllRead();

    expect(markAllReadFn).toHaveBeenCalledTimes(1);
    expect(unreadCountFn).toHaveBeenCalledTimes(1);
    expect(service.count()).toBe(3);
  });

  it('reset() clears the badge', () => {
    const service = TestBed.inject(RentalRequestBadgeService);
    service.set(7);

    service.reset();

    expect(service.count()).toBe(0);
  });

  it('keeps polling errors silent and preserves the last count', () => {
    unreadCountFn = vi.fn(() => throwError(() => new Error('boom')));
    TestBed.resetTestingModule();
    configure();
    const service = TestBed.inject(RentalRequestBadgeService);

    service.set(4);
    service.refresh();

    expect(service.count()).toBe(4);
  });
});
