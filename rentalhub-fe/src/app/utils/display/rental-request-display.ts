import { RentalRequestStatus, RentalRequestType } from '../../models/rental-request.model';

export const RENTAL_REQUEST_STATUS_FILTER_OPTIONS: ReadonlyArray<{
  value: RentalRequestStatus | '';
  label: string;
}> = [
  { value: '', label: 'Tất cả' },
  { value: 'PENDING', label: rentalRequestStatusLabel('PENDING') },
  { value: 'ACCEPTED', label: rentalRequestStatusLabel('ACCEPTED') },
  { value: 'REJECTED', label: rentalRequestStatusLabel('REJECTED') },
  { value: 'CANCELLED', label: rentalRequestStatusLabel('CANCELLED') },
  { value: 'WITHDRAWN', label: rentalRequestStatusLabel('WITHDRAWN') }
];

export function rentalRequestStatusLabel(status: RentalRequestStatus | string): string {
  switch (status) {
    case 'PENDING':
      return 'Chờ xử lý';
    case 'ACCEPTED':
      return 'Đã chấp nhận';
    case 'REJECTED':
      return 'Đã từ chối';
    case 'CANCELLED':
      return 'Đã huỷ';
    case 'WITHDRAWN':
      return 'Đã rút';
    default:
      return status;
  }
}

export function rentalRequestStatusClass(status: RentalRequestStatus | string): string {
  switch (status) {
    case 'PENDING':
      return 'rental-status-pending';
    case 'ACCEPTED':
      return 'rental-status-accepted';
    case 'REJECTED':
      return 'rental-status-rejected';
    case 'CANCELLED':
      return 'rental-status-cancelled';
    case 'WITHDRAWN':
      return 'rental-status-withdrawn';
    default:
      return '';
  }
}

export function rentalRequestTypeLabel(type: RentalRequestType | string): string {
  switch (type) {
    case 'RENT':
      return 'Thuê phòng';
    case 'VIEWING':
      return 'Xem phòng';
    case 'MOVE_OUT':
      return 'Trả phòng';
    default:
      return type;
  }
}
