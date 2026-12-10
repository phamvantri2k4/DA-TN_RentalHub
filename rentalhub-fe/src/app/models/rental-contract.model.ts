import { RoomStatus } from './room.model';

export type RentalContractStatus =
  | 'DRAFT'
  | 'PENDING_SIGNATURE'
  | 'ACTIVE'
  | 'COMPLETED'
  | 'CANCELLED'
  | 'TERMINATED';

export interface CreateContractRequest {
  rentalRequestId: number;
  startDate: string;
  endDate?: string | null;
  monthlyPrice: number;
  deposit: number;
  paymentDueDay?: number | null;
  terms?: string | null;
}

export interface UpdateContractRequest {
  startDate?: string | null;
  endDate?: string | null;
  monthlyPrice?: number | null;
  deposit?: number | null;
  paymentDueDay?: number | null;
  terms?: string | null;
}

export interface RentalContract {
  id: number;
  rentalRequestId: number;
  roomId: number;
  roomName: string;
  hostelName: string;
  hostelAddress?: string | null;
  ownerId: number;
  ownerName: string;
  ownerPhone?: string | null;
  ownerEmail?: string | null;
  renterId: number;
  renterName: string;
  renterPhone?: string | null;
  renterEmail?: string | null;
  startDate: string;
  endDate: string | null;
  monthlyPrice: number;
  deposit: number;
  paymentDueDay: number | null;
  terms: string;
  status: RentalContractStatus;
  /** Thời điểm trả phòng thực tế (chỉ có khi hợp đồng đã kết thúc). */
  endedAt?: string | null;
  createdAt: string;
  updatedAt: string | null;
}

/**
 * Tham số truy vấn lịch sử thuê của một phòng (chỉ hợp đồng đã kết thúc).
 * `roomId` bắt buộc: luồng duy nhất là xem từ trang chi tiết phòng.
 */
export interface RentalHistoryQuery {
  page: number;
  size: number;
  roomId: number;
  keyword?: string;
  status?: RentalContractStatus | '';
  fromDate?: string;
  toDate?: string;
}
