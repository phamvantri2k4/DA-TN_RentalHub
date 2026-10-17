export interface RegisterRequest {
  username: string;
  password: string;
  fullName: string;
  email: string;
  phone?: string;
  role?: 'RENTER' | 'OWNER';
}

export interface LoginRequest {
  identifier: string;
  password: string;
}

export interface VerifyOtpRequest {
  tempToken: string;
  otpCode: string;
}

export interface ResendOtpRequest {
  email: string;
}

export interface ForgotPasswordRequest {
  email: string;
}

export interface ResetPasswordRequest {
  tempToken: string;
  otpCode: string;
  newPassword: string;
}

export interface OtpChallengeData {
  tempToken: string;
}

export interface UserProfile {
  accountId: number;
  userId: number;
  username: string;
  email: string;
  fullName: string;
  role: 'ADMIN' | 'OWNER' | 'RENTER';
  avatarUrl: string | null;
}

export interface LoginData {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  user: UserProfile;
}

export interface ApiSuccess<T = void> {
  status: number;
  code: string;
  message: string;
  data?: T;
}

export interface ApiFieldError {
  field: string;
  message: string;
}

export interface ApiError {
  timestamp?: string;
  status: number;
  code?: string;
  errorCode?: string;
  message?: string;
  details?: ApiFieldError[];
}
