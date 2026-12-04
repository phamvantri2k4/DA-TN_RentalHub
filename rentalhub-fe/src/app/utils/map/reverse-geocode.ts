import type { AddressParts } from '../address/address';
import { reverseGeocodeAddress as photonReverseGeocode } from './photon';

/**
 * Lấy địa chỉ thực tế từ tọa độ người dùng đã xác nhận trên bản đồ.
 * Trả về null khi không đủ dữ liệu để thay thế địa chỉ đang nhập.
 *
 * Dùng Photon thay Nominatim vì `nominatim.openstreetmap.org` không phân giải
 * được ở một số mạng.
 */
export async function reverseGeocodeAddress(
  latitude: number,
  longitude: number,
  signal?: AbortSignal
): Promise<AddressParts | null> {
  return photonReverseGeocode(latitude, longitude, signal);
}