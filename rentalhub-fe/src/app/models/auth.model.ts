export interface RegisterRequest {
  username: string;
  password: string;
  fullName: string;
  email: string;
  phone?: string;
  role?: 'RENTER' | 'OWNER';
}

export interface VerifyOtpRequest {
  tempToken: string;
  otpCode: string;
}

export interface ResendOtpRequest {
  email: string;
}

export interface OtpChallengeData {
  tempToken: string;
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
