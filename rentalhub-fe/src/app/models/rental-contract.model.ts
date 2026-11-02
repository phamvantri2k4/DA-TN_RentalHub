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
  createdAt: string;
  updatedAt: string | null;
}
