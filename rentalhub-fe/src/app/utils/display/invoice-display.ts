import { InvoiceEmailStatus, InvoiceStatus } from '../../models/invoice.model';

/** Lựa chọn lọc danh sách hóa đơn theo trạng thái (dùng cho app-dropdown). */
export const INVOICE_STATUS_FILTER_OPTIONS: {
  value: InvoiceStatus | '';
  label: string;
}[] = [
  { value: '', label: 'Tất cả trạng thái' },
  { value: 'PENDING_UTILITY', label: 'Chờ điện nước' },
  { value: 'UNPAID', label: 'Chưa thanh toán' },
  { value: 'PAID', label: 'Đã thanh toán' },
  { value: 'OVERDUE', label: 'Quá hạn' },
  { value: 'CANCELLED', label: 'Đã huỷ' }
];

/** Nhãn tiếng Việt cho trạng thái vòng đời hóa đơn. */
export function invoiceStatusLabel(status: InvoiceStatus): string {
  switch (status) {
    case 'PENDING_UTILITY':
      return 'Chờ điện nước';
    case 'UNPAID':
      return 'Chưa thanh toán';
    case 'PAID':
      return 'Đã thanh toán';
    case 'OVERDUE':
      return 'Quá hạn';
    case 'CANCELLED':
      return 'Đã huỷ';
    default:
      return status;
  }
}

/**
 * Số ngày quá hạn (>= 1) so với hạn thanh toán; null khi hóa đơn không quá hạn
 * hoặc hạn không hợp lệ.
 */
export function invoiceOverdueDays(
  dueDate: string | null | undefined,
  status: InvoiceStatus
): number | null {
  if (status !== 'OVERDUE' || !dueDate) return null;
  const dueTime = new Date(`${dueDate}T00:00:00`).getTime();
  if (Number.isNaN(dueTime)) return null;
  const now = new Date();
  const todayStart = new Date(now.getFullYear(), now.getMonth(), now.getDate()).getTime();
  const days = Math.round((todayStart - dueTime) / 86_400_000);
  return days > 0 ? days : null;
}

/** Nhãn tiếng Việt cho trạng thái gửi email hóa đơn. */
export function invoiceEmailStatusLabel(status: InvoiceEmailStatus | string): string {
  switch (status) {
    case 'SENT':
      return 'Đã gửi email';
    case 'SENDING':
      return 'Đang gửi email';
    case 'FAILED':
      return 'Gửi email thất bại';
    case 'PENDING':
      return 'Chờ gửi email';
    case 'SKIPPED':
      return 'Bỏ qua email';
    default:
      return 'Chưa gửi email';
  }
}
