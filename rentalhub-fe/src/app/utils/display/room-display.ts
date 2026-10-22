import { RoomStatus } from '../../models/room.model';

const PRICE_FORMATTER = new Intl.NumberFormat('vi-VN');
const AREA_FORMATTER = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 2 });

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
