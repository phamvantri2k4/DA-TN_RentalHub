import { describe, expect, it } from 'vitest';

import { addressNamesMatch, findAddressByName, stripAddressUnitPrefix } from './address';

describe('address unit matching', () => {
  it('strips Vietnamese prefixes and English geocoder suffixes', () => {
    expect(stripAddressUnitPrefix('Thành phố Hồ Chí Minh')).toBe('hồ chí minh');
    expect(stripAddressUnitPrefix('Ho Chi Minh City')).toBe('ho chi minh');
    expect(stripAddressUnitPrefix('Hoan Kiem Ward')).toBe('hoan kiem');
    expect(stripAddressUnitPrefix('Gia Lai province')).toBe('gia lai');
    expect(stripAddressUnitPrefix('Phường Sài Gòn')).toBe('sài gòn');
    expect(stripAddressUnitPrefix('Đặc khu Phú Quốc')).toBe('phú quốc');
  });

  it('matches merged province and ward names returned by the geocoder', () => {
    const provinces = [
      { code: 52, name: 'Tỉnh Gia Lai' },
      { code: 79, name: 'Thành phố Hồ Chí Minh' }
    ];
    expect(findAddressByName(provinces, 'Gia Lai province')?.code).toBe(52);
    expect(findAddressByName(provinces, 'Ho Chi Minh City')?.code).toBe(79);

    const wards = [
      { code: 1, name: 'Phường Sài Gòn' },
      { code: 2, name: 'Phường Hoàn Kiếm' }
    ];
    expect(findAddressByName(wards, 'Saigon')?.code).toBe(1);
    expect(findAddressByName(wards, 'Hoan Kiem Ward')?.code).toBe(2);
  });

  it('matches directional ward names translated by the geocoder', () => {
    const wards = [
      { code: 1, name: 'Phường Quy Nhơn Nam' },
      { code: 2, name: 'Phường Quy Nhơn Bắc' },
      { code: 3, name: 'Phường Quy Nhơn' }
    ];

    expect(findAddressByName(wards, 'South Quy Nhon')?.code).toBe(1);
    expect(findAddressByName(wards, 'North Quy Nhon')?.code).toBe(2);
    expect(findAddressByName(wards, 'Quy Nhon')?.code).toBe(3);

    expect(addressNamesMatch('South Quy Nhon', 'Phường Quy Nhơn Nam')).toBe(true);
    expect(addressNamesMatch('North Quy Nhon', 'Phường Quy Nhơn Bắc')).toBe(true);
    expect(addressNamesMatch('South Quy Nhon', 'Phường Quy Nhơn Bắc')).toBe(false);
  });
});
