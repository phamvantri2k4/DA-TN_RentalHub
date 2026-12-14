import { describe, expect, it } from 'vitest';

import {
  buildLegacyMapQueries,
  buildLegacyMapQuery,
  resolveLegacyMapArea,
  stripHouseNumber
} from './legacy-map-address';

describe('legacy map address queries', () => {
  it('maps merged wards of Gia Lai back to Binh Dinh keywords for the map', () => {
    expect(
      buildLegacyMapQuery('22 Chương Dương', 'Phường Quy Nhơn Nam', 'Tỉnh Gia Lai')
    ).toBe('22 Chương Dương, Quy Nhơn, Bình Định');

    expect(
      buildLegacyMapQuery('15 Nguyễn Huệ', 'Phường Quy Nhơn Bắc', 'Tỉnh Gia Lai')
    ).toBe('15 Nguyễn Huệ, Quy Nhơn, Bình Định');
  });

  it('resolves wards by normalized, accent-insensitive names', () => {
    const area = resolveLegacyMapArea('phuong quy nhon nam', 'gia lai');

    expect(area).toEqual({
      area: 'Quy Nhơn',
      province: 'Bình Định',
      mapped: true
    });
  });

  it('falls back to stripped new names when no legacy rule exists', () => {
    expect(
      buildLegacyMapQuery('12 Lê Lợi', 'Phường Hàng Bài', 'Thành phố Hà Nội')
    ).toBe('12 Lê Lợi, Hàng Bài, Hà Nội');

    const area = resolveLegacyMapArea('Phường Hàng Bài', 'Thành phố Hà Nội');
    expect(area.mapped).toBe(false);
  });

  it('supports other merged provinces through the shared dictionary', () => {
    expect(
      buildLegacyMapQuery('10 Trần Hưng Đạo', 'Phường Vũng Tàu', 'Thành phố Hồ Chí Minh')
    ).toBe('10 Trần Hưng Đạo, Vũng Tàu, Bà Rịa - Vũng Tàu');

    expect(
      buildLegacyMapQuery('5 Lý Thường Kiệt', 'Phường Hải Dương', 'Thành phố Hải Phòng')
    ).toBe('5 Lý Thường Kiệt, Hải Dương, Hải Dương');
  });

  it('strips the house number to build a road-level fallback query', () => {
    expect(stripHouseNumber('22 Chương Dương')).toBe('Chương Dương');
    expect(stripHouseNumber('22/5A Nguyễn Trãi')).toBe('Nguyễn Trãi');
    expect(stripHouseNumber('Chương Dương')).toBe('Chương Dương');

    expect(
      buildLegacyMapQueries('22 Chương Dương', 'Phường Quy Nhơn Nam', 'Tỉnh Gia Lai')
    ).toEqual([
      '22 Chương Dương, Quy Nhơn, Bình Định',
      'Chương Dương, Quy Nhơn, Bình Định'
    ]);
  });
});
