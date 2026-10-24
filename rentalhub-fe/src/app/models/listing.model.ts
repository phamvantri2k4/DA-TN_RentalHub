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
