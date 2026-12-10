import { TestBed } from '@angular/core/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { Component } from '@angular/core';
import { Router, RouterLink, provideRouter, Routes } from '@angular/router';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { CaptureOriginDirective } from './capture-origin.directive';
import { OriginNavigationService } from './origin-navigation.service';

describe('OriginNavigationService', () => {
  let navigateByUrl: ReturnType<typeof vi.fn>;

  function setup(currentUrl: string): OriginNavigationService {
    TestBed.resetTestingModule();
    navigateByUrl = vi.fn().mockResolvedValue(true);
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        { provide: Router, useValue: { url: currentUrl, navigateByUrl } }
      ]
    });
    return TestBed.inject(OriginNavigationService);
  }

  beforeEach(() => {
    sessionStorage.clear();
  });

  it('captures the current url as origin for a target', () => {
    setup('/invoices?month=11&year=2026&page=2').captureOrigin('/owner/hostels/5/rooms/9');

    // peekOrigin được gọi trên trang đích (trang chức năng), không phải trang nguồn.
    const onTarget = setup('/owner/hostels/5/rooms/9');
    expect(onTarget.peekOrigin()).toBe('/invoices?month=11&year=2026&page=2');
  });

  it('returns null when no entry exists (direct URL access)', () => {
    const svc = setup('/owner/hostels/5/rooms/9');
    expect(svc.peekOrigin()).toBeNull();
  });

  it('returns null when the entry targets a different page (stale)', () => {
    const svc = setup('/owner/hostels/5/rooms/9');
    svc.captureOrigin('/owner/hostels/5/rooms/9');

    // Người dùng điều hướng sang trang khác rồi mở lại: entry cũ không còn hiệu lực.
    const other = setup('/owner/listings');
    expect(other.peekOrigin()).toBeNull();
  });

  it('returns null when origin equals the current page (no loop)', () => {
    const svc = setup('/invoices');
    svc.captureOrigin('/invoices');

    expect(svc.peekOrigin()).toBeNull();
  });

  it('navigates back to the origin on returnToOrigin', async () => {
    setup('/invoices?month=11').captureOrigin('/owner/hostels/5/rooms/9');

    // Trang chức năng (target) gọi returnToOrigin.
    const onTarget = setup('/owner/hostels/5/rooms/9');
    const handled = await onTarget.returnToOrigin();
    expect(handled).toBe(true);
    expect(navigateByUrl).toHaveBeenCalledWith('/invoices?month=11');
    // Chờ microtask pending của navigateByUrl hoàn tất trước khi TestBed teardown.
    await Promise.resolve();
  });

  it('does not navigate when no valid origin exists', async () => {
    const svc = setup('/owner/hostels/5/rooms/9');
    const handled = await svc.returnToOrigin();

    expect(handled).toBe(false);
    expect(navigateByUrl).not.toHaveBeenCalled();
  });

  it('ignores trailing slashes when comparing paths', () => {
    const svc = setup('/invoices');
    svc.captureOrigin('/invoices/');
    // target path /invoices/ khớp trang /invoices → origin hợp lệ (chính là trang này)
    // nhưng origin === current → peek trả null vì tránh vòng lặp
    expect(svc.peekOrigin()).toBeNull();
  });
});

describe('CaptureOriginDirective', () => {
  @Component({
    standalone: true,
    imports: [RouterLink, CaptureOriginDirective],
    template: `
      <a
        id="capture-link"
        appCaptureOrigin
        routerLink="/owner/hostels/5/rooms/9"
        [queryParams]="{ tab: 'invoice' }"
        >Mở</a
      >
    `
  })
  class DirectiveHostComponent {}

  it('captures the routerLink target url on click', () => {
    TestBed.resetTestingModule();
    sessionStorage.clear();
    const captureOrigin = vi.fn();
    TestBed.configureTestingModule({
      imports: [DirectiveHostComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([{ path: 'owner/hostels/5/rooms/9', children: [] }] as Routes),
        { provide: OriginNavigationService, useValue: { captureOrigin } }
      ]
    });
    const fixture = TestBed.createComponent(DirectiveHostComponent);
    fixture.detectChanges();

    const anchor = fixture.nativeElement.querySelector('#capture-link') as HTMLAnchorElement;
    anchor.dispatchEvent(new MouseEvent('click', { bubbles: true }));

    expect(captureOrigin).toHaveBeenCalledWith('/owner/hostels/5/rooms/9?tab=invoice');
  });
});
