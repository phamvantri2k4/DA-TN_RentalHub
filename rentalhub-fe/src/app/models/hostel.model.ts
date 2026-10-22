export type HostelStatus = 'ACTIVE' | 'INACTIVE' | 'SUSPENDED';

export interface CreateHostelRequest {
  name: string;
  address: string;
  ward?: string;
  province: string;
  latitude?: number | null;
  longitude?: number | null;
  description?: string;
}

export interface UpdateHostelLocationRequest {
  latitude: number | null;
  longitude: number | null;
  /** Địa chỉ lấy từ vị trí đã xác nhận trên bản đồ; bỏ trống để giữ nguyên địa chỉ cũ. */
  address?: string;
  ward?: string;
  province?: string;
}

export interface UpdateHostelRequest {
  name: string;
  address: string;
  ward?: string | null;
  province: string;
  latitude?: number | null;
  longitude?: number | null;
  description?: string | null;
}

export interface UpdateHostelStatusRequest {
  status: 'ACTIVE' | 'INACTIVE';
}

export interface Hostel {
  id: number;
  ownerId: number;
  name: string;
  address: string;
  ward: string | null;
  province: string;
  latitude: number | null;
  longitude: number | null;
  description: string | null;
  status: HostelStatus;
  createdAt: string;
  updatedAt: string | null;
  roomCount: number;
}

export interface HostelListQuery {
  page: number;
  size: number;
  keyword?: string;
}
