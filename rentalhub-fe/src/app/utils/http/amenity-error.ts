import { HttpErrorResponse } from '@angular/common/http';

import { ApiError } from '../../models/auth.model';
import { sessionErrorMessage } from './api-error';

/** Lỗi khi tải danh mục tiện ích của phòng. */
export function describeAmenityLoadError(error: HttpErrorResponse): string {
  if ((error.name as string) === 'TimeoutError') {
    return 'Máy chủ không phản hồi khi tải tiện ích. Vui lòng thử lại.';
  }

  const body = error.error as ApiError | undefined;
  return (
    sessionErrorMessage(body) ??
    body?.message ??
    'Không thể tải tiện ích phòng. Vui lòng thử lại.'
  );
}

/** Lỗi khi lưu tiện ích; trang gọi tự thêm ngữ cảnh phòng đã được tạo/cập nhật hay chưa. */
export function describeAmenitySaveError(error: HttpErrorResponse): string {
  if ((error.name as string) === 'TimeoutError') {
    return 'Máy chủ không phản hồi khi lưu tiện ích.';
  }

  const body = error.error as ApiError | undefined;
  return (
    sessionErrorMessage(body) ??
    body?.message ??
    'Không thể lưu tiện ích phòng. Vui lòng thử lại.'
  );
}
