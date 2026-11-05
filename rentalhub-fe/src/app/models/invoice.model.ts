import { UtilityBill } from './room.model';

/** Trạng thái vòng đời hóa đơn tháng (khớp backend InvoiceStatus). */
export type InvoiceStatus =
  | 'PENDING_UTILITY'
  | 'UNPAID'
  | 'PAID'
  | 'OVERDUE'
  | 'CANCELLED';

/** Trạng thái gửi email hóa đơn (NOT_SENT khi chưa phát hành/chưa có log). */
export type InvoiceEmailStatus = 'NOT_SENT' | 'PENDING' | 'SENDING' | 'SENT' | 'FAILED' | 'SKIPPED';

/** Yêu cầu tạo hóa đơn thủ công cho một phòng/kỳ. */
export interface CreateInvoiceRequest {
  periodMonth: number;
  periodYear: number;
  note?: string | null;
}

/** Truy vấn danh sách hóa đơn có phân trang và lọc theo trạng thái. */
export interface InvoiceListQuery {
  page: number;
  size: number;
  status?: InvoiceStatus | null;
}

/**
 * Tổng nợ của một phòng/hợp đồng đang có hóa đơn quá hạn (màn công nợ của
 * chủ trọ). `daysOverdue` tính theo hóa đơn quá hạn lâu nhất.
 */
export interface InvoiceDebtSummary {
  contractId: number;
  roomId: number;
  roomName: string;
  hostelId: number;
  hostelName: string;
  renterId: number;
  renterName: string;
  overdueCount: number;
  totalDue: number;
  oldestDueDate: string;
  daysOverdue: number;
}

/**
 * Dữ liệu mở form tạo hóa đơn của phòng cho một kỳ: tiền thuê, điện nước đã
 * lưu, tổng và hạn thanh toán tự tính, kèm hóa đơn đã tồn tại để khóa form.
 */
export interface InvoiceContext {
  roomId: number;
  roomName: string;
  hostelId: number;
  hostelName: string;
  contractId: number;
  contractStatus: string;
  renterId: number;
  renterName: string;
  renterPhone: string | null;
  renterEmail: string | null;
  periodMonth: number;
  periodYear: number;
  rentAmount: number;
  electricityAmount: number | null;
  waterAmount: number | null;
  utilityBillId: number | null;
  utilityCalculated: boolean;
  noChargeConfirmed: boolean;
  totalAmount: number | null;
  dueDate: string;
  dueDateSource: string;
  existingInvoiceId: number | null;
  existingInvoiceStatus: InvoiceStatus | null;
}

/** Hóa đơn trong danh sách/kết quả tạo. */
export interface Invoice {
  id: number;
  contractId: number;
  roomId: number;
  roomName: string;
  hostelId: number;
  hostelName: string;
  renterId: number;
  renterName: string;
  periodMonth: number;
  periodYear: number;
  rentAmount: number;
  electricityAmount: number | null;
  waterAmount: number | null;
  totalAmount: number | null;
  issuedAt: string | null;
  dueDate: string;
  status: InvoiceStatus;
  utilityPending: boolean;
  note: string | null;
  paymentReference: string;
  emailStatus: InvoiceEmailStatus | null;
  attemptCount: number | null;
  createdAt: string;
  updatedAt: string | null;
}

/** Thông tin chuyển khoản từ tài khoản ngân hàng mặc định của chủ trọ. */
export interface InvoicePaymentInfo {
  hasBankAccount: boolean;
  payable: boolean;
  notPayableReason: string | null;
  bankName: string | null;
  bankAccountNo: string | null;
  bankAccountName: string | null;
  paymentReference: string;
  transferInstruction: string | null;
}

/** Trạng thái email hóa đơn của kỳ. */
export interface InvoiceEmailInfo {
  status: InvoiceEmailStatus;
  sentAt: string | null;
  attemptCount: number;
}

/** Chi tiết một hóa đơn cho trang /invoices/:invoiceId. */
export interface InvoiceDetail {
  id: number;
  contractId: number;
  roomId: number;
  roomName: string;
  hostelId: number;
  hostelName: string;
  hostelAddress: string | null;
  ownerName: string;
  renterId: number;
  renterName: string;
  periodMonth: number;
  periodYear: number;
  rentAmount: number;
  electricityAmount: number | null;
  waterAmount: number | null;
  totalAmount: number | null;
  issuedAt: string | null;
  dueDate: string;
  status: InvoiceStatus;
  utilityPending: boolean;
  note: string | null;
  paymentReference: string;
  payment: InvoicePaymentInfo;
  email: InvoiceEmailInfo;
  paidAt: string | null;
  createdAt: string;
  updatedAt: string | null;
}

/** Yêu cầu xác nhận kỳ của phòng không phát sinh điện nước. */
export interface ConfirmNoChargeRequest {
  periodMonth: number;
  periodYear: number;
  note?: string | null;
}

/** Kết quả xác nhận kỳ không phát sinh điện nước. */
export interface ConfirmNoChargeResult {
  utilityBill: UtilityBill;
  invoiceId: number | null;
  invoiceStatus: InvoiceStatus | null;
}
