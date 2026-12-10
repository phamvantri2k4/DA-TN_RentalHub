import { RoomImage, RoomStatus } from './room.model';

export type ListingStatus =
  | 'DRAFT'
  | 'PENDING_REVIEW'
  | 'PUBLISHED'
  | 'RENTED'
  | 'HIDDEN'
  | 'REJECTED'
  | 'ARCHIVED';

export interface CreateListingRequest {
  roomId: number;
  title: string;
  description: string;
}

export interface UpdateListingRequest {
  title: string;
  description: string;
}

export interface Listing {
  id: number;
  roomId: number;
  hostelId: number;
  hostelName: string;
  roomName: string;
  title: string;
  description: string;
  status: ListingStatus;
  createdAt: string;
  updatedAt: string | null;
}

export interface ListingDetail {
  id: number;
  roomId: number;
  hostelId: number;
  hostelName: string;
  hostelAddress: string;
  hostelWard: string | null;
  hostelProvince: string;
  hostelLatitude?: number | null;
  hostelLongitude?: number | null;
  roomName: string;
  price: number;
  deposit: number;
  area: number | null;
  roomStatus: RoomStatus;
  title: string;
  description: string;
  status: ListingStatus;
  images: RoomImage[];
  createdAt: string;
  updatedAt: string | null;
}

export interface PostFeedItem {
  id: number;
  roomId: number;
  hostelId: number;
  hostelName: string;
  hostelAddress: string;
  hostelWard: string | null;
  hostelProvince: string;
  hostelLatitude?: number | null;
  hostelLongitude?: number | null;
  roomName: string;
  price: number;
  deposit: number;
  area: number | null;
  title: string;
  description: string;
  coverImageUrl: string | null;
  /** Danh sách ảnh phòng theo thứ tự hiển thị (chỉ có ở endpoint xem chi tiết). */
  images?: RoomImage[];
  createdAt: string;
  updatedAt: string | null;
}

export type ListingVisibilityStatus = Extract<ListingStatus, 'PUBLISHED' | 'HIDDEN'>;

export interface UpdateListingStatusRequest {
  status: ListingVisibilityStatus;
}

/** Tin đăng hiện tại của một phòng trong màn quản lý theo phòng. */
export interface RoomListingSummary {
  id: number;
  title: string;
  status: ListingStatus;
  coverImageUrl: string | null;
  updatedAt: string | null;
}

/** Một phòng kèm tin đăng hiện tại (hoặc null khi phòng chưa đăng tin). */
export interface RoomListingManagement {
  roomId: number;
  roomName: string;
  roomStatus: RoomStatus;
  price: number;
  deposit: number;
  area: number | null;
  hostelId: number;
  hostelName: string;
  listing: RoomListingSummary | null;
}

export type ListingStatusFilter = ListingStatus | 'NONE';

