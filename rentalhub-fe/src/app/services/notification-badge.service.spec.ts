import { TestBed } from '@angular/core/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { NotificationBadgeService } from './notification-badge.service';
import { HttpService } from './http-service';

describe('NotificationBadgeService', () => {
  let unreadCountFn: ReturnType<typeof vi.fn>;

  beforeEach(() => {
    unreadCountFn = vi.fn(() => of({ status: 200, code: 'SUCCESS', message: 'OK', data: 3 }));
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        { provide: HttpService, useValue: { notificationUnreadCount: unreadCountFn } }
      ]
    });
  });

  afterEach(() => {
    TestBed.resetTestingModule();
    vi.restoreAllMocks();
  });

  it('starts at zero and refreshes from the API', () => {
    const service = TestBed.inject(NotificationBadgeService);

    expect(service.current).toBe(0);

    service.refresh();

    expect(unreadCountFn).toHaveBeenCalled();
    expect(service.current).toBe(3);
    // BehaviorSubject phát giá trị mới cho subscriber.
    let emitted = -1;
    service.count$.subscribe((count) => (emitted = count));
    expect(emitted).toBe(3);
  });

  it('set() updates the badge immediately', () => {
    const service = TestBed.inject(NotificationBadgeService);

    service.set(5);
    expect(service.current).toBe(5);

    service.set(0);
    expect(service.current).toBe(0);
  });

  it('reset() clears the badge', () => {
    const service = TestBed.inject(NotificationBadgeService);

    service.set(7);
    service.reset();

    expect(service.current).toBe(0);
  });

  it('keeps polling errors silent and preserves the last count', () => {
    unreadCountFn = vi.fn(() => throwError(() => new Error('boom')));
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        { provide: HttpService, useValue: { notificationUnreadCount: unreadCountFn } }
      ]
    });
    const service = TestBed.inject(NotificationBadgeService);

    service.set(4);
    service.refresh();

    expect(service.current).toBe(4);
  });
});
