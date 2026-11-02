import type { RentalContractStatus } from './rental-contract.model';

export type RoomStatus = 'AVAILABLE' | 'RENTED' | 'UNAVAILABLE';

export interface CreateRoomRequest {
  hostelId: number;
  name: string;
  description?: string;
  price: number;
  deposit?: number;
  area?: number | null;
}

export interface UpdateRoomRequest {
  name: string;
  description?: string;
  price: number;
  deposit?: number;
  area?: number | null;
}

export interface UpdateRoomStatusRequest {
  status: RoomStatus;
}

export interface RoomImage {
  id: number;
  roomId: number;
  imageUrl: string;
  sortOrder: number;
  createdAt: string;
}

export interface ReorderRoomImagesRequest {
  imageIds: number[];
}

export interface Room {
  id: number;
  hostelId: number;
  hostelName: string;
  name: string;
  description: string | null;
  price: number;
  deposit: number;
  area: number | null;
  status: RoomStatus;
  createdAt: string;
  updatedAt: string | null;
}

export type RoomSearchSort = 'newest' | 'price-asc' | 'price-desc' | 'area-asc' | 'area-desc';

export interface RoomSearchResult {
  id: number;
  hostelId: number;
  hostelName: string;
  hostelAddress: string;
  hostelWard: string | null;
  hostelProvince: string;
  name: string;
  description: string | null;
  price: number;
  deposit: number;
  area: number | null;
  status: RoomStatus;
  createdAt: string;
  updatedAt: string | null;
}

export interface RoomTenant {
  contractId: number;
  rentalRequestId: number;
  renterId: number;
  fullName: string;
  phone: string | null;
  email: string;
  avatarUrl: string | null;
  contractStatus: RentalContractStatus;
  startDate: string | null;
  endDate: string | null;
  monthlyPrice: number;
  deposit: number;
  paymentDueDay: number | null;
}

export interface RoomSearchQuery {
  keyword?: string;
  province?: string;
  minPrice?: number | null;
  maxPrice?: number | null;
  minArea?: number | null;
  maxArea?: number | null;
  sort?: RoomSearchSort;
  page: number;
  size: number;
}

export interface HostelRoomSearchQuery {
  keyword?: string;
  status?: RoomStatus | '';
  sort?: RoomSearchSort;
  page: number;
  size: number;
}
