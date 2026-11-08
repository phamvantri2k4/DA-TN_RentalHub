import { TestBed } from '@angular/core/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ChatBadgeService } from './chat-badge.service';
import { HttpService } from './http-service';

describe('ChatBadgeService', () => {
  let chatUnreadCountFn: ReturnType<typeof vi.fn>;

  beforeEach(() => {
    chatUnreadCountFn = vi.fn(() => of({ status: 200, code: 'SUCCESS', message: 'OK', data: 2 }));
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        { provide: HttpService, useValue: { chatUnreadCount: chatUnreadCountFn } }
      ]
    });
  });

  afterEach(() => {
    TestBed.resetTestingModule();
    vi.restoreAllMocks();
  });

  it('starts at zero and refreshes from the API', () => {
    const service = TestBed.inject(ChatBadgeService);

    expect(service.current).toBe(0);

    service.refresh();

    expect(chatUnreadCountFn).toHaveBeenCalled();
    expect(service.current).toBe(2);
    // BehaviorSubject phát giá trị mới cho subscriber.
    let emitted = -1;
    service.count$.subscribe((count) => (emitted = count));
    expect(emitted).toBe(2);
  });

  it('set() and reset() update the badge immediately', () => {
    const service = TestBed.inject(ChatBadgeService);

    service.set(5);
    expect(service.current).toBe(5);

    service.reset();
    expect(service.current).toBe(0);
  });

  it('keeps polling errors silent and preserves the last count', () => {
    chatUnreadCountFn = vi.fn(() => throwError(() => new Error('boom')));
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        { provide: HttpService, useValue: { chatUnreadCount: chatUnreadCountFn } }
      ]
    });
    const service = TestBed.inject(ChatBadgeService);

    service.set(4);
    service.refresh();

    expect(service.current).toBe(4);
  });
});
