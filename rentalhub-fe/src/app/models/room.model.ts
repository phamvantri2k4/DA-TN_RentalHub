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

/** Nguồn dữ liệu người thuê: từ hợp đồng hiện tại hoặc nhập tay bởi chủ trọ. */
export type RoomTenantSource = 'CONTRACT' | 'MANUAL';

/** Một người trong phòng: người thuê chính (hợp đồng) hoặc người ở chung (nhập tay). */
export interface RoomTenantEntry {
  contractId: number | null;
  rentalRequestId: number | null;
  renterId: number | null;
  assignmentId: number | null;
  fullName: string;
  phone: string | null;
  email: string | null;
  avatarUrl: string | null;
  contractStatus: RentalContractStatus;
  source: RoomTenantSource;
  note: string | null;
  startDate: string | null;
  endDate: string | null;
  monthlyPrice: number | null;
  deposit: number | null;
  paymentDueDay: number | null;
}

/** Người thuê của phòng: người thuê chính + các người ở chung cùng phòng. */
export interface RoomTenant {
  primaryTenant: RoomTenantEntry | null;
  coTenants: RoomTenantEntry[];
}

/** Thông tin người ở chung nhập tay khi người thuê không có tài khoản trên hệ thống. */
export interface AssignTenantRequest {
  fullName: string;
  phone: string;
  email?: string;
  note?: string;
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
