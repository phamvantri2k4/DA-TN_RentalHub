import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { beforeEach, describe, expect, it } from 'vitest';

import { AmenityOption } from '../../../models/room.model';
import { RoomAmenityPickerComponent } from './room-amenity-picker';

describe('RoomAmenityPickerComponent', () => {
  const options: AmenityOption[] = [
    { id: 2, code: 'AIR_CONDITIONER', name: 'Máy lạnh', category: 'APPLIANCE', selected: true },
    { id: 1, code: 'MEZZANINE', name: 'Gác lửng', category: 'ROOM_FEATURE', selected: false },
    { id: 5, code: 'PARKING', name: 'Chỗ để xe', category: 'FACILITY', selected: false },
  ];

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection()],
    });
  });

  function create(inputs?: {
    options?: AmenityOption[];
    selected?: ReadonlySet<string>;
    loading?: boolean;
    error?: string;
    disabled?: boolean;
  }): ComponentFixture<RoomAmenityPickerComponent> {
    const fixture = TestBed.createComponent(RoomAmenityPickerComponent);
    fixture.componentRef.setInput('options', inputs?.options ?? options);
    fixture.componentRef.setInput('selected', inputs?.selected ?? new Set(['AIR_CONDITIONER']));
    fixture.componentRef.setInput('loading', inputs?.loading ?? false);
    fixture.componentRef.setInput('error', inputs?.error ?? '');
    fixture.componentRef.setInput('disabled', inputs?.disabled ?? false);
    fixture.detectChanges();
    return fixture;
  }

  it('renders the catalog grouped with Vietnamese category labels', () => {
    const fixture = create();
    const text = fixture.nativeElement.textContent as string;

    expect(text).toContain('Máy lạnh');
    expect(text).toContain('Gác lửng');
    expect(text).toContain('Chỗ để xe');
    expect(text).toContain('Thiết bị');
    expect(text).toContain('Đặc điểm phòng');
    expect(text).toContain('Tiện ích chung');
    expect(text).toContain('1/3 đã chọn');
    expect(text).not.toContain('APPLIANCE');
  });

  it('marks the saved amenities as checked', () => {
    const fixture = create();
    const checkboxes = fixture.nativeElement.querySelectorAll(
      'input[type="checkbox"]',
    ) as NodeListOf<HTMLInputElement>;

    expect(checkboxes[0].checked).toBe(true);
    expect(checkboxes[1].checked).toBe(false);
    expect(checkboxes[2].checked).toBe(false);
  });

  it('emits the toggled code when an amenity is clicked', () => {
    const fixture = create();
    const toggled: string[] = [];
    fixture.componentInstance.toggled.subscribe((code) => toggled.push(code));

    const parking = fixture.nativeElement.querySelectorAll(
      'input[type="checkbox"]',
    )[2] as HTMLInputElement;
    parking.click();

    expect(toggled).toEqual(['PARKING']);
  });

  it('does not emit while the form is saving', () => {
    const fixture = create({ disabled: true });
    const toggled: string[] = [];
    fixture.componentInstance.toggled.subscribe((code) => toggled.push(code));

    const parking = fixture.nativeElement.querySelectorAll(
      'input[type="checkbox"]',
    )[2] as HTMLInputElement;
    parking.click();

    expect(toggled).toEqual([]);
  });

  it('shows a loading state', () => {
    const fixture = create({ loading: true });
    expect(fixture.nativeElement.textContent as string).toContain('Đang tải tiện ích');
  });

  it('shows an error state and emits retry', () => {
    const fixture = create({ error: 'Không thể tải tiện ích phòng.' });
    let retried = 0;
    fixture.componentInstance.retryRequested.subscribe(() => retried++);

    const button = fixture.nativeElement.querySelector('.amenity-retry') as HTMLButtonElement;
    expect(button).toBeTruthy();
    button.click();

    expect(retried).toBe(1);
  });

  it('shows an empty state when the catalog has no amenities', () => {
    const fixture = create({ options: [], selected: new Set() });
    expect(fixture.nativeElement.textContent as string).toContain(
      'Hệ thống chưa có danh mục tiện ích nào',
    );
  });
});
