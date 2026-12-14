import { afterEach, describe, expect, it, vi } from 'vitest';

import { CreateHostelComponent } from './create-hostel';

function createComponent(): CreateHostelComponent {
  const http = { createHostel: vi.fn() };
  const cdr = { markForCheck: vi.fn() };
  const router = { navigate: vi.fn() };
  const originNav = { peekOrigin: vi.fn(() => null) };
  const toast = { show: vi.fn() };

  return new CreateHostelComponent(
    http as never,
    cdr as never,
    router as never,
    originNav as never,
    toast as never
  );
}

describe('CreateHostelComponent map address handling', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('only fills the street and never overwrites the selected new ward/province', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue({
        ok: true,
        json: async () => ({
          features: [
            {
              properties: {
                housenumber: '22',
                street: 'Chương Dương',
                locality: 'Khu phố 9',
                district: 'Phường Nguyễn Văn Cừ',
                city: 'Quy Nhon',
                state: 'Bình Định'
              }
            }
          ]
        })
      })
    );

    const component = createComponent();
    component.form.addressWard = 'Phường Quy Nhơn Nam';
    component.form.addressProvince = 'Tỉnh Gia Lai';

    component.onFormLocationChange({
      latitude: 13.7546,
      longitude: 109.2124,
      source: 'manual'
    });

    await (component as unknown as { pendingAddressResolution: Promise<void> | null })
      .pendingAddressResolution;

    expect(component.form.addressStreet).toBe('22 Chương Dương');
    expect(component.form.addressWard).toBe('Phường Quy Nhơn Nam');
    expect(component.form.addressProvince).toBe('Tỉnh Gia Lai');
    expect(component.mapAddressError).toBe('');
  });
});
