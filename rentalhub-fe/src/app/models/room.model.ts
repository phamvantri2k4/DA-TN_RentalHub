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
