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
  roomName: string;
  price: number;
  deposit: number;
  area: number | null;
  title: string;
  description: string;
  coverImageUrl: string | null;
  createdAt: string;
  updatedAt: string | null;
}

export type ListingVisibilityStatus = Extract<ListingStatus, 'PUBLISHED' | 'HIDDEN'>;

export interface UpdateListingStatusRequest {
  status: ListingVisibilityStatus;
}
