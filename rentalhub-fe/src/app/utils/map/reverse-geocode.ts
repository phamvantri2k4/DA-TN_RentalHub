import type { AddressParts } from '../address/address';

interface NominatimReverseResponse {
  display_name?: string;
  address?: Record<string, string>;
}

const NOMINATIM_REVERSE_URL = 'https://nominatim.openstreetmap.org/reverse';

/**
 * Lấy địa chỉ thực tế từ tọa độ người dùng đã xác nhận trên bản đồ.
 * Trả về null khi không đủ dữ liệu để thay thế địa chỉ đang nhập.
 */
export async function reverseGeocodeAddress(
  latitude: number,
  longitude: number,
  signal?: AbortSignal
): Promise<AddressParts | null> {
  const url = new URL(NOMINATIM_REVERSE_URL);
  url.searchParams.set('format', 'jsonv2');
  url.searchParams.set('lat', String(latitude));
  url.searchParams.set('lon', String(longitude));
  url.searchParams.set('zoom', '18');
  url.searchParams.set('addressdetails', '1');
  url.searchParams.set('accept-language', 'vi');

  try {
    const response = await fetch(url, {
      headers: { Accept: 'application/json' },
      signal
    });

    if (!response.ok) return null;

    const data = (await response.json()) as NominatimReverseResponse;
    const address = data.address ?? {};
    const displayParts = (data.display_name ?? '')
      .split(',')
      .map((part) => part.trim())
      .filter(Boolean);

    const road = firstValue(
      address['road'],
      address['pedestrian'],
      address['footway'],
      address['residential'],
      address['path'],
      address['place']
    );
    const houseNumber = address['house_number'] ?? '';
    const street = [houseNumber, road].filter(Boolean).join(' ').trim() || displayParts[0] || '';

    // Nominatim dùng suburb cho phường/xã và quarter/neighbourhood cho khu phố.
    // Ưu tiên cấp hành chính trước để địa chỉ lưu xuống khớp danh mục 2 cấp.
    const ward = firstValue(
      address['ward'],
      address['suburb'],
      address['village'],
      address['hamlet'],
      address['quarter'],
      address['neighbourhood']
    );

    const district = firstValue(address['city_district'], address['district'], address['county'], address['borough']);

    const province =
      firstValue(address['state'], address['province'], address['region'], address['city']) ||
      (displayParts.length >= 2 ? displayParts[displayParts.length - 2] : '');

    if (!street || !province) return null;

    return { street, ward, district, province };
  } catch {
    return null;
  }
}

function firstValue(...values: Array<string | undefined>): string {
  return values.find((value) => !!value?.trim())?.trim() ?? '';
}
