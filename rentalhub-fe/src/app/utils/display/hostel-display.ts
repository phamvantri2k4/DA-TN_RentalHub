import { Hostel, HostelStatus } from '../../models/hostel.model';

export function hostelStatusLabel(status: HostelStatus | string): string {
  switch (status) {
    case 'ACTIVE':
      return 'Đang hoạt động';
    case 'INACTIVE':
      return 'Tạm ngừng';
    case 'SUSPENDED':
      return 'Tạm khóa';
    default:
      return status;
  }
}

export function hostelStatusClass(status: HostelStatus | string): string {
  switch (status) {
    case 'ACTIVE':
      return 'status-active';
    case 'INACTIVE':
      return 'status-inactive';
    case 'SUSPENDED':
      return 'status-suspended';
    default:
      return '';
  }
}

export function formatHostelAddress(hostel: Pick<Hostel, 'address' | 'ward' | 'province'>): string {
  return [hostel.address, hostel.ward, hostel.province].filter(Boolean).join(', ');
}
