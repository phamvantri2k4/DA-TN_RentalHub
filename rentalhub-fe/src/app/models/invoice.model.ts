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

/** Truy vấn danh sách hóa đơn có phân trang, lọc theo trạng thái và phòng. */
export interface InvoiceListQuery {
  page: number;
  size: number;
  status?: InvoiceStatus | null;
  roomId?: number | null;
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

/** Trạng thái một phòng trong bảng thu tiền tháng của chủ trọ. */
export type InvoicePeriodRoomStatus = InvoiceStatus | 'NOT_CREATED';

/** Một phòng đang thuê trong bảng thu tiền tháng. */
export interface InvoicePeriodRoom {
  roomId: number;
  roomName: string;
  hostelId: number;
  hostelName: string;
  contractId: number;
  renterId: number;
  renterName: string;
  invoiceId: number | null;
  status: InvoicePeriodRoomStatus;
  totalAmount: number | null;
  paidAmount: number;
  dueDate: string | null;
  overdueDays: number;
}

/** Bảng thu tiền một tháng: mỗi phòng một dòng kèm trạng thái hóa đơn của kỳ. */
export interface InvoicePeriodOverview {
  month: number;
  year: number;
  paidTotal: number;
  unpaidTotal: number;
  overdueTotal: number;
  paidRooms: number;
  unpaidRooms: number;
  overdueRooms: number;
  pendingRooms: number;
  emptyRooms: number;
  rooms: InvoicePeriodRoom[];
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
  paidAmount: number;
  remainingAmount: number;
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

/** Phương thức thanh toán (khớp CHECK constraint bảng UtilityBillPayments). */
export type InvoicePaymentMethod = 'CASH' | 'BANK_TRANSFER' | 'VNPAY' | 'OTHER';

/** Một dòng lịch sử thanh toán của hóa đơn. */
export interface InvoicePaymentRecord {
  id: number;
  invoiceId: number;
  paidByUserId: number;
  paidByName: string;
  amount: number;
  paymentMethod: InvoicePaymentMethod;
  status: 'PENDING' | 'SUCCESS' | 'FAILED' | 'REFUNDED';
  transactionReference: string | null;
  paidAt: string | null;
  createdAt: string;
  note: string | null;
}

/** Lịch sử thanh toán kèm tổng đã nhận và còn nợ của một hóa đơn. */
export interface InvoicePaymentHistory {
  invoiceId: number;
  totalAmount: number;
  paidAmount: number;
  remainingAmount: number;
  payments: InvoicePaymentRecord[];
}

/** Một hóa đơn trong lịch sử thanh toán của phòng (kèm kỳ và trạng thái). */
export interface RoomInvoicePaymentHistory extends InvoicePaymentHistory {
  periodMonth: number;
  periodYear: number;
  status: InvoiceStatus;
}

/** Lịch sử thanh toán tiền phòng của một phòng (mọi kỳ, mới nhất trước). */
export interface RoomPaymentHistory {
  roomId: number;
  roomName: string;
  invoices: RoomInvoicePaymentHistory[];
}

/** Yêu cầu ghi nhận thanh toán của chủ trọ cho một hóa đơn. */
export interface RecordPaymentRequest {
  amount: number;
  paymentMethod: InvoicePaymentMethod;
  transactionDate?: string | null;
  note?: string | null;
  transactionReference?: string | null;
}

/** Mã QR thanh toán của hóa đơn (VietQR từ tài khoản nhận của chủ trọ). */
export interface PaymentQr {
  qrImageUrl: string;
  bankName: string;
  bankAccountNo: string;
  bankAccountName: string;
  amount: number;
  content: string;
  instruction: string;
}
