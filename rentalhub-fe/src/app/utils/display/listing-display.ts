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
