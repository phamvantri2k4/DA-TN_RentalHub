import { RentalContractStatus } from '../../models/rental-contract.model';

export function contractStatusLabel(status: RentalContractStatus | string): string {
  switch (status) {
    case 'DRAFT':
      return 'Nháp';
    case 'PENDING_SIGNATURE':
      return 'Chờ ký';
    case 'ACTIVE':
      return 'Đang hiệu lực';
    case 'COMPLETED':
      return 'Hoàn tất';
    case 'CANCELLED':
      return 'Đã huỷ';
    case 'TERMINATED':
      return 'Đã chấm dứt';
    default:
      return status;
  }
}

export function contractStatusClass(status: RentalContractStatus | string): string {
  switch (status) {
    case 'DRAFT':
      return 'contract-status-draft';
    case 'PENDING_SIGNATURE':
      return 'contract-status-pending';
    case 'ACTIVE':
      return 'contract-status-active';
    case 'COMPLETED':
      return 'contract-status-completed';
    case 'CANCELLED':
      return 'contract-status-cancelled';
    case 'TERMINATED':
      return 'contract-status-terminated';
    default:
      return '';
  }
}
