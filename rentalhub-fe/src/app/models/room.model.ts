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

/** Một tiện ích trong danh mục thật của hệ thống (bảng Amenities). */
export interface AmenityOption {
  id: number;
  code: string;
  name: string;
  category: string | null;
  selected: boolean;
}

/** Tiện ích của một phòng: toàn bộ danh mục kèm cờ đã chọn. */
export interface RoomAmenities {
  roomId: number;
  amenities: AmenityOption[];
}

/** Thay thế tập tiện ích của phòng bằng danh sách mã gửi lên. */
export interface UpdateRoomAmenitiesRequest {
  amenities: string[];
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
  hostelLatitude?: number | null;
  hostelLongitude?: number | null;
  ownerId: number;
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
  /** Phí phụ thu thỏa thuận/tháng áp dụng cho người này (null = không có). */
  additionalRent: number | null;
}

/** Người thuê của phòng: người thuê chính + các người ở chung cùng phòng. */
export interface RoomTenant {
  primaryTenant: RoomTenantEntry | null;
  coTenants: RoomTenantEntry[];
}

/** Thêm người ở mới vào phòng đang có hợp đồng hiệu lực (move-in). */
export interface AssignTenantRequest {
  fullName: string;
  phone: string;
  email?: string;
  note?: string;
  /** Ngày bắt đầu ở; bỏ trống thì tính từ hiện tại. */
  startDate?: string;
  /** Phí phụ thu thỏa thuận/tháng; không bắt buộc, có thể bằng 0. */
  additionalRent?: number | null;
}

/** Ghi nhận người ở chung chuyển đi (move-out) mà không kết thúc hợp đồng. */
export interface MoveOutTenantRequest {
  moveOutDate: string;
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

/** Một bản ghi tính điện nước đã lưu của phòng cho một kỳ thanh toán. */
export interface UtilityBill {
  id: number;
  roomId: number;
  roomName: string;
  hostelName: string;
  periodMonth: number;
  periodYear: number;
  previousElectricityIndex: number;
  currentElectricityIndex: number;
  electricityUnitPrice: number;
  waterUnitPrice: number;
  tenantCount: number;
  electricityAmount: number;
  waterAmount: number;
  totalAmount: number;
  noChargeConfirmed: boolean;
  createdAt: string;
  updatedAt: string | null;
}

/** Dữ liệu mở form tính điện nước: kỳ gần nhất + số người đang thuê. */
export interface UtilityBillCalculationContext {
  lastPeriodYear: number | null;
  lastPeriodMonth: number | null;
  lastElectricityIndex: number | null;
  currentTenantCount: number;
}

/** Nhập liệu tính điện nước một kỳ; kỳ đầu tiên phải nhập cả previousElectricityIndex. */
export interface CalculateUtilityBillRequest {
  periodMonth: number;
  periodYear: number;
  previousElectricityIndex?: number | null;
  currentElectricityIndex: number;
  electricityUnitPrice: number;
  waterUnitPrice: number;
}
