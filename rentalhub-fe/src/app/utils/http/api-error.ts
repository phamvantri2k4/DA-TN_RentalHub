import { HttpErrorResponse } from '@angular/common/http';

import { ApiError } from '../../models/auth.model';

const SESSION_INVALID_CODES = new Set(['AUTH_TOKEN_INVALID', 'AUTH_UNAUTHORIZED']);

const SESSION_EXPIRED_CODES = new Set([
  'AUTH_REFRESH_TOKEN_NOT_FOUND',
  'AUTH_REFRESH_TOKEN_EXPIRED',
  'AUTH_REFRESH_TOKEN_REVOKED'
]);

/** Thông báo chuẩn cho lỗi liên quan phiên đăng nhập; trả về null nếu không phải lỗi phiên. */
export function sessionErrorMessage(body: ApiError | undefined): string | null {
  const code = body?.errorCode;
  if (!code) return null;
  if (SESSION_INVALID_CODES.has(code)) return 'Phiên đăng nhập không hợp lệ. Vui lòng đăng nhập lại.';
  if (SESSION_EXPIRED_CODES.has(code)) return 'Phiên đăng nhập đã hết hiệu lực. Vui lòng đăng nhập lại.';
  return null;
}

/** Mô tả lỗi khi tải dữ liệu: ưu tiên timeout, lỗi phiên rồi tới message từ máy chủ. */
export function describeLoadError(err: HttpErrorResponse, fallback: string): string {
  if ((err.name as string) === 'TimeoutError') {
    return 'Máy chủ không phản hồi. Vui lòng kiểm tra backend rồi thử lại.';
  }

  const body = err.error as ApiError | undefined;
  return sessionErrorMessage(body) ?? body?.message ?? fallback;
}
