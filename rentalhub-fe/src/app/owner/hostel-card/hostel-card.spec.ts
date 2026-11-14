import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiSuccess } from '../../models/auth.model';
import { Hostel } from '../../models/hostel.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { HostelCardComponent } from './hostel-card';

describe('HostelCardComponent', () => {
  const hostel: Hostel = {
    id: 5,
    ownerId: 2,
    name: 'Trọ Nguyễn Văn Trỗi',
    address: '12 Nguyễn Văn Trỗi',
    ward: 'Phường Bình Dương',
    province: 'TP. Hồ Chí Minh',
    latitude: null,
    longitude: null,
    description: null,
    status: 'ACTIVE',
    createdAt: '2026-11-09T08:00:00',
    updatedAt: null,
    roomCount: 1
  };

  let deleteHostel: ReturnType<typeof vi.fn>;
  let toast: { show: ReturnType<typeof vi.fn>; dismiss: ReturnType<typeof vi.fn> };

  function createComponent(
    input: Partial<Hostel> = {},
    pendingRequestCount = 0
  ): ComponentFixture<HostelCardComponent> {
    const fixture = TestBed.createComponent(HostelCardComponent);
    fixture.componentRef.setInput('hostel', { ...hostel, ...input });
    fixture.componentRef.setInput('pendingRequestCount', pendingRequestCount);
    fixture.detectChanges();
    return fixture;
  }

  beforeEach(() => {
    deleteHostel = vi.fn(() =>
      of({ status: 200, code: 'SUCCESS', message: 'Đã xoá nhà trọ.', data: undefined } as ApiSuccess<void>)
    );
    toast = { show: vi.fn(), dismiss: vi.fn() };

    TestBed.configureTestingModule({
      imports: [HostelCardComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        { provide: HttpService, useValue: { deleteHostel } },
        { provide: ToastService, useValue: toast }
      ]
    });
  });

  afterEach(() => {
    TestBed.resetTestingModule();
  });

  it('renders the hostel identity, status and statistics', () => {
    const fixture = createComponent({}, 1);
    const text = fixture.nativeElement.textContent as string;

    expect(text).toContain('Trọ Nguyễn Văn Trỗi');
    expect(text).toContain('Đang hoạt động');
    expect(text).toContain('12 Nguyễn Văn Trỗi, Phường Bình Dương, TP. Hồ Chí Minh');
    expect(text).toContain('phòng');
    expect(text).toContain('yêu cầu chờ');
    expect(text).toContain('Tạo 09/11/2026');
    expect(fixture.nativeElement.querySelector('.hostel-stat.is-attention')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('.hostel-open').getAttribute('href')).toBe(
      '/owner/hostels/5'
    );
    expect(fixture.nativeElement.querySelector('.tool-btn').getAttribute('href')).toBe(
      '/owner/hostels/5/edit'
    );

    const order = Array.from(
      fixture.nativeElement.querySelectorAll(
        '.hostel-name, .hostel-stats, .hostel-address'
      ) as NodeListOf<Element>
    ).map((element) => element.className.split(' ')[0]);
    expect(order).toEqual(['hostel-name', 'hostel-stats', 'hostel-address']);
  });

  it('does not highlight the request stat when there is nothing pending', () => {
    const fixture = createComponent();

    expect(fixture.nativeElement.querySelector('.hostel-stat.is-attention')).toBeFalsy();
    expect(fixture.nativeElement.textContent).toContain('0');
  });

  it('opens the delete dialog and emits the deleted hostel id', () => {
    const fixture = createComponent();
    const deleted = vi.fn();
    fixture.componentInstance.deleted.subscribe(deleted);

    (fixture.nativeElement.querySelector('.tool-btn-danger') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(toast.dismiss).toHaveBeenCalled();
    expect(fixture.componentInstance.showDeleteDialog).toBe(true);
    expect(fixture.nativeElement.textContent).toContain('Xoá nhà trọ');

    const confirm = Array.from(
      fixture.nativeElement.querySelectorAll('.dialog-actions button') as NodeListOf<HTMLButtonElement>
    ).find((button) => button.textContent?.includes('Xoá vĩnh viễn'));

    confirm?.click();
    fixture.detectChanges();

    expect(deleteHostel).toHaveBeenCalledWith(5);
    expect(deleted).toHaveBeenCalledWith(5);
  });
});
