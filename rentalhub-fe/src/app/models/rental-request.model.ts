import { RoomStatus } from './room.model';

export type RentalRequestType = 'RENT' | 'VIEWING' | 'MOVE_OUT';

export type RentalRequestStatus = 'PENDING' | 'ACCEPTED' | 'REJECTED' | 'CANCELLED' | 'WITHDRAWN';

export type RentalRequestDecision = Extract<RentalRequestStatus, 'ACCEPTED' | 'REJECTED'>;

export interface CreateRentalRequest {
  roomId: number;
  requestType: RentalRequestType;
  note?: string | null;
}

export interface RentalRequest {
  id: number;
  roomId: number;
  roomName: string;
  hostelName: string;
  hostelId: number;
  renterId: number;
  renterName: string;
  requestType: RentalRequestType;
  status: RentalRequestStatus;
  roomStatus: RoomStatus;
  roomPrice: number;
  roomDeposit: number;
  note: string | null;
  sentAt: string;
  updatedAt: string | null;
}

/** Số yêu cầu đang chờ xử lý của người dùng hiện tại (badge điều hướng). */
export interface RentalRequestPendingSummary {
  total: number;
  moveOut: number;
}

/** Số yêu cầu theo từng loại trong phạm vi đang xem (tab phân loại). */
export interface RentalRequestTypeSummary {
  total: number;
  rent: number;
  viewing: number;
  moveOut: number;
}
