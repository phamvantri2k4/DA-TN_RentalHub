import { ListingStatus } from '../../models/listing.model';

export function listingStatusLabel(status: ListingStatus | string): string {
  switch (status) {
    case 'DRAFT':
      return 'Bản nháp';
    case 'PENDING_REVIEW':
      return 'Chờ duyệt';
    case 'PUBLISHED':
      return 'Đang hiển thị';
    case 'RENTED':
      return 'Đã thuê';
    case 'HIDDEN':
      return 'Đã ẩn';
    case 'REJECTED':
      return 'Bị từ chối';
    case 'ARCHIVED':
      return 'Đã lưu trữ';
    default:
      return status;
  }
}

export function listingStatusClass(status: ListingStatus | string): string {
  switch (status) {
    case 'PUBLISHED':
      return 'listing-status-published';
    case 'PENDING_REVIEW':
      return 'listing-status-pending';
    case 'RENTED':
      return 'listing-status-rented';
    case 'REJECTED':
      return 'listing-status-rejected';
    case 'HIDDEN':
    case 'ARCHIVED':
      return 'listing-status-muted';
    default:
      return 'listing-status-draft';
  }
}
