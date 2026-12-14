import type { AddressParts } from '../address/address';

/**
 * Lớp gọi dịch vụ geocoding Photon (komoot).
 *
 * Trước đây ứng dụng gọi Nominatim của OpenStreetMap, nhưng tên miền
 * `nominatim.openstreetmap.org` không phân giải được ở một số mạng, khiến
 * việc tra toạ độ từ địa chỉ thất bại và nhà trọ bị lưu thiếu `lat/lon`.
 * Photon trả về dữ liệu tương đương và truy cập được, nên được dùng thay thế.
 */

const PHOTON_BASE_URL = 'https://photon.komoot.io/api/';
const PHOTON_REVERSE_URL = 'https://photon.komoot.io/reverse';
/** Khung bao Việt Nam để tránh khớp nhầm địa danh trùng tên ở nước khác. */
const VIETNAM_BBOX = '102.1,8.2,109.5,23.4';

interface PhotonProperties {
  name?: string;
  housenumber?: string;
  street?: string;
  postcode?: string;
  locality?: string;
  suburb?: string;
  district?: string;
  county?: string;
  city?: string;
  state?: string;
  country?: string;
  countrycode?: string;
  type?: string;
  osm_id?: number;
}

interface PhotonFeature {
  geometry?: { coordinates?: [number, number] };
  properties?: PhotonProperties;
}

interface PhotonCollection {
  features?: PhotonFeature[];
}

/**
 * Kết quả geocode đã chuẩn hoá, giữ đúng hình dạng mà các component cũ đang
 * dùng (giống Nominatim) để phần còn lại không phải sửa nhiều.
 */
export interface GeocodeAddress {
  place_id: number | string;
  lat: string;
  lon: string;
  display_name: string;
  importance?: number;
  type?: string;
  address: Record<string, string>;
}

export function photonFeatureToAddress(feature: PhotonFeature): GeocodeAddress | null {
  const coordinates = feature.geometry?.coordinates;
  if (!coordinates || coordinates.length < 2) return null;

  const [longitude, latitude] = coordinates;
  if (!Number.isFinite(latitude) || !Number.isFinite(longitude)) return null;

  const properties = feature.properties ?? {};
  const street = firstValue(properties.street, properties.name);
  // Sau sáp nhập, OSM/Photon thường đặt tên phường/xã mới ở `district`
  // (ví dụ "Saigon", "Hoan Kiem Ward", "Quy Nhơn"); `locality` có thể chỉ là
  // tổ dân phố/khu phố nên chỉ dùng làm phương án cuối.
  const ward = firstValue(properties.district, properties.suburb, properties.locality, properties.county);
  const province = firstValue(properties.state, properties.city, properties.county);

  const address: Record<string, string> = {
    road: street,
    house_number: firstValue(properties.housenumber),
    ward,
    suburb: ward,
    city_district: ward,
    city: province,
    state: province
  };

  const displayName = [
    firstValue(properties.name),
    [properties.housenumber, properties.street].filter(Boolean).join(' '),
    ward,
    province,
    firstValue(properties.country)
  ]
    .filter((part) => !!part && part.trim().length > 0)
    .join(', ');

  return {
    place_id: properties.osm_id ?? `${latitude},${longitude}`,
    lat: String(latitude),
    lon: String(longitude),
    display_name: displayName,
    type: properties.type,
    address
  };
}

/** Tìm toạ độ từ địa chỉ dạng văn bản. */
export async function searchAddresses(
  query: string,
  signal?: AbortSignal,
  limit = 10
): Promise<GeocodeAddress[]> {
  const trimmed = query.trim();
  if (!trimmed) return [];

  const url = new URL(PHOTON_BASE_URL);
  url.searchParams.set('q', trimmed);
  url.searchParams.set('limit', String(limit));
  url.searchParams.set('bbox', VIETNAM_BBOX);

  const response = await fetch(url, {
    headers: { Accept: 'application/json' },
    signal
  });

  if (!response.ok) {
    throw new Error(`Geocoding failed: ${response.status}`);
  }

  const data = (await response.json()) as PhotonCollection;
  return (data.features ?? [])
    .map((feature) => photonFeatureToAddress(feature))
    .filter((address): address is GeocodeAddress => address !== null);
}

/** Lấy địa chỉ thực tế từ toạ độ (dùng sau khi người dùng kéo ghim bản đồ). */
export async function reverseGeocodeAddress(
  latitude: number,
  longitude: number,
  signal?: AbortSignal
): Promise<AddressParts | null> {
  if (!Number.isFinite(latitude) || !Number.isFinite(longitude)) return null;

  const url = new URL(PHOTON_REVERSE_URL);
  url.searchParams.set('lat', String(latitude));
  url.searchParams.set('lon', String(longitude));

  try {
    const response = await fetch(url, {
      headers: { Accept: 'application/json' },
      signal
    });

    if (!response.ok) return null;

    const data = (await response.json()) as PhotonCollection;
    const properties = data.features?.[0]?.properties;
    if (!properties) return null;

    const road = firstValue(properties.street, properties.name);
    const street = [properties.housenumber, road].filter(Boolean).join(' ').trim();
    // Ưu tiên `district` (phường/xã mới trong OSM) trước `locality` (thường là
    // tổ dân phố/khu phố), tránh đưa "Tổ dân phố 17" vào ô Phường/Xã.
    const ward = firstValue(properties.district, properties.suburb, properties.locality);
    const province = firstValue(properties.state, properties.city, properties.county);

    if (!street || !province) return null;

    return { street, ward, district: '', province };
  } catch {
    return null;
  }
}

function firstValue(...values: Array<string | undefined>): string {
  return values.find((value) => !!value?.trim())?.trim() ?? '';
}