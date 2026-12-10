export interface AdminPostImage {
  id: number;
  roomId: number;
  imageUrl: string;
  sortOrder: number;
  createdAt?: string;
}

export interface AdminPost {
  id: number;
  title: string;
  description: string;
  status: string;
  createdAt: string;
  updatedAt: string | null;
  // Room info
  roomId: number;
  roomName: string;
  price: number;
  deposit: number;
  area: number;
  roomStatus: string;
  // Hostel info
  hostelId: number;
  hostelName: string;
  hostelAddress: string;
  hostelWard?: string;
  hostelProvince: string;
  // Owner info
  ownerId: number;
  ownerName: string;
  ownerEmail: string;
  ownerPhone?: string;
  ownerAvatarUrl?: string;
  // Images
  coverImageUrl?: string;
  images: AdminPostImage[];
}

export interface AdminPostOwnerOption {
  id: number;
  fullName: string;
  phone?: string;
  email: string;
  avatarUrl?: string;
  postCount: number;
}

export interface AdminPostHostelOption {
  id: number;
  ownerId: number;
  name: string;
  address: string;
  ward?: string;
  province: string;
}
