import { afterEach, describe, expect, it, vi } from 'vitest';

import { photonFeatureToAddress, reverseGeocodeAddress } from './photon';

describe('photon address mapping', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('maps merged ward and province fields from a forward geocode feature', () => {
    const result = photonFeatureToAddress({
      geometry: { coordinates: [106.7052, 10.7729] },
      properties: {
        name: 'Cà Phê Thanh',
        housenumber: '13',
        street: 'Nguyen Hue Boulevard',
        locality: 'Khu phố 9',
        district: 'Saigon',
        city: 'Ho Chi Minh City',
        state: 'Ho Chi Minh City',
        country: 'Vietnam',
        osm_id: 42
      }
    });

    expect(result).not.toBeNull();
    expect(result?.address['ward']).toBe('Saigon');
    expect(result?.address['state']).toBe('Ho Chi Minh City');
    expect(result?.display_name).toContain('Saigon');
  });

  it('prefers the new ward field over the neighbourhood when reverse geocoding', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue({
        ok: true,
        json: async () => ({
          features: [
            {
              properties: {
                housenumber: '1',
                street: 'Nguyễn Huệ',
                locality: 'Tổ dân phố 17',
                district: 'Quy Nhơn',
                city: 'Quy Nhon',
                state: 'Gia Lai province'
              }
            }
          ]
        })
      })
    );

    const parts = await reverseGeocodeAddress(13.782, 109.219);

    expect(parts).toEqual({
      street: '1 Nguyễn Huệ',
      ward: 'Quy Nhơn',
      district: '',
      province: 'Gia Lai province'
    });
  });
});
