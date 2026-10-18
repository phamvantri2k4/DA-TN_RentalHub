export type UserRole = 'ADMIN' | 'OWNER' | 'RENTER';

export type UserStatus = 'ACTIVE' | 'INACTIVE' | 'LOCKED';

/** Hồ sơ đầy đủ của người dùng — tổng hợp từ bảng Accounts + Users. */
export interface UserProfileDetail {
  accountId: number;
  userId: number;
  username: string;
  role: UserRole;
  status: UserStatus;
  fullName: string;
  email: string;
  phone: string | null;
  address: string | null;
  avatarUrl: string | null;
  createdAt: string;
  updatedAt: string | null;
}
