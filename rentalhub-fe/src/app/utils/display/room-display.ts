import { RoomSearchSort, RoomStatus } from '../../models/room.model';

const PRICE_FORMATTER = new Intl.NumberFormat('vi-VN');
const AREA_FORMATTER = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 2 });

export const ROOM_STATUS_OPTIONS: ReadonlyArray<{ value: RoomStatus; label: string }> = [
  { value: 'AVAILABLE', label: roomStatusLabel('AVAILABLE') },
  { value: 'RENTED', label: roomStatusLabel('RENTED') },
  { value: 'UNAVAILABLE', label: roomStatusLabel('UNAVAILABLE') }
];

export const ROOM_STATUS_FILTER_OPTIONS: ReadonlyArray<{ value: RoomStatus | ''; label: string }> = [
  { value: '', label: 'Tất cả trạng thái' },
  ...ROOM_STATUS_OPTIONS
];

export const ROOM_SEARCH_SORT_OPTIONS: ReadonlyArray<{ value: RoomSearchSort; label: string }> = [
  { value: 'newest', label: 'Mới nhất' },
  { value: 'price-asc', label: 'Giá thấp đến cao' },
  { value: 'price-desc', label: 'Giá cao đến thấp' },
  { value: 'area-asc', label: 'Diện tích nhỏ đến lớn' },
  { value: 'area-desc', label: 'Diện tích lớn đến nhỏ' }
];

export function roomStatusLabel(status: RoomStatus | string): string {
  switch (status) {
    case 'AVAILABLE':
      return 'Trống';
    case 'RENTED':
      return 'Đã thuê';
    case 'UNAVAILABLE':
      return 'Ngừng cho thuê';
    default:
      return status;
  }
}

export function isRoomStatus(value: string): value is RoomStatus {
  return value === 'AVAILABLE' || value === 'RENTED' || value === 'UNAVAILABLE';
}

export function roomStatusClass(status: RoomStatus | string): string {
  switch (status) {
    case 'AVAILABLE':
      return 'room-status-available';
    case 'RENTED':
      return 'room-status-rented';
    case 'UNAVAILABLE':
      return 'room-status-unavailable';
    default:
      return '';
  }
}

export function formatRoomPrice(value: number): string {
  return `${PRICE_FORMATTER.format(value)} đ`;
}

export function formatRoomArea(value: number | null | undefined): string {
  if (value === null || value === undefined) return 'Chưa cập nhật';
  return `${AREA_FORMATTER.format(value)} m²`;
}
