export type UserRole = 'ADMIN' | 'OWNER' | 'RENTER';

export type UserStatus = 'ACTIVE' | 'INACTIVE' | 'LOCKED' | 'PENDING_DELETION';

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
  emailVerifiedAt: string | null;
}

/** Payload PATCH /api/users/me — chỉ gửi trường thay đổi; chuỗi rỗng để xoá phone/address. */
export interface PatchProfileRequest {
  fullName?: string;
  email?: string;
  phone?: string;
  address?: string;
}

/** Thử thách OTP khi đổi email — email mới chỉ được ghi nhận sau khi xác thực thành công. */
export interface EmailChangeChallenge {
  tempToken: string;
  pendingEmail: string;
}

export interface UpdateProfileResponse {
  profile: UserProfileDetail;
  emailChange: EmailChangeChallenge | null;
}

export interface UserSummary {
  accountId: number;
  userId: number;
  username: string;
  fullName: string;
  email: string;
  phone: string | null;
  role: UserRole;
  status: UserStatus;
  avatarUrl: string | null;
  createdAt: string;
  emailVerifiedAt: string | null;
}

export interface UserListQuery {
  page: number;
  size: number;
  keyword?: string;
  role?: UserRole | '';
  status?: UserStatus | '';
}

export interface CreateUserRequest {
  username: string;
  password: string;
  fullName: string;
  email: string;
  phone?: string;
  role: UserRole;
}

/** Payload PATCH /api/users/{accountId} — quản trị viên cập nhật thông tin cơ bản; chuỗi rỗng để xoá phone/address. */
export interface UpdateUserRequest {
  fullName: string;
  phone?: string;
  address?: string;
  role: UserRole;
}

/** Payload PATCH /api/users/{accountId}/status — chỉ cho phép kích hoạt / vô hiệu hoá tài khoản (không áp dụng cho ADMIN). */
export interface UpdateUserStatusRequest {
  status: 'ACTIVE' | 'INACTIVE';
}

/** Payload PATCH /api/users/{accountId}/password — ADMIN đặt mật khẩu mới cho người dùng. */
export interface ResetUserPasswordRequest {
  newPassword: string;
}

/** Tài khoản ngân hàng mặc định của chủ trọ (nhận tiền thanh toán hóa đơn). */
export interface BankAccount {
  id: number;
  bankId: string;
  bankName: string | null;
  bankAccountNo: string;
  bankAccountName: string | null;
  isDefault: boolean;
  createdAt: string | null;
  updatedAt: string | null;
}

/** Payload PUT /api/users/me/bank-account — tạo hoặc cập nhật tài khoản mặc định. */
export interface SaveBankAccountRequest {
  bankId: string;
  bankName?: string | null;
  bankAccountNo: string;
  bankAccountName?: string | null;
}
