import { HttpErrorResponse } from '@angular/common/http';

import { ApiError } from '../../models/auth.model';
import { sessionErrorMessage } from './api-error';

export const ROOM_IMAGE_MAX_COUNT = 10;
export const ROOM_IMAGE_MAX_BYTES = 32 * 1024 * 1024;

const SUPPORTED_TYPES = new Set(['image/jpeg', 'image/png']);
const SUPPORTED_EXTENSIONS = ['.jpg', '.jpeg', '.png'];

/** Kiểm tra một ảnh trước khi gửi lên API phòng. */
export function validateRoomImageFile(file: File): string | null {
  const name = file.name.toLowerCase();
  const type = file.type.toLowerCase();
  const supported =
    SUPPORTED_TYPES.has(type) || SUPPORTED_EXTENSIONS.some((extension) => name.endsWith(extension));

  if (!supported) {
    return 'Chỉ hỗ trợ ảnh định dạng JPG hoặc PNG.';
  }
  if (file.size === 0) {
    return 'Tệp ảnh rỗng. Vui lòng chọn ảnh khác.';
  }
  if (file.size > ROOM_IMAGE_MAX_BYTES) {
    return 'Ảnh vượt quá dung lượng cho phép (tối đa 32MB).';
  }
  return null;
}

/** Trả về lỗi đầu tiên trong danh sách ảnh, kèm tên tệp để người dùng dễ nhận biết. */
export function validateRoomImageFiles(files: File[]): string | null {
  for (const file of files) {
    const error = validateRoomImageFile(file);
    if (error) {
      return `${file.name}: ${error}`;
    }
  }
  return null;
}

/** Thông báo thống nhất khi số ảnh đã chọn vượt quá sức chứa còn lại. */
export function roomImageLimitError(
  remaining: number,
  maxImages = ROOM_IMAGE_MAX_COUNT
): string {
  return remaining > 0
    ? `Bạn chỉ có thể thêm ${remaining} ảnh nữa. Vui lòng chọn lại.`
    : `Phòng đã có tối đa ${maxImages} ảnh. Vui lòng xoá bớt ảnh trước khi thêm.`;
}

/** Thông báo thống nhất cho lỗi tải/xoá/sắp xếp ảnh phòng. */
export function describeRoomImageError(error: HttpErrorResponse, fallback: string): string {
  const body = error.error as ApiError | undefined;
  const sessionMessage = sessionErrorMessage(body);
  if (sessionMessage) return sessionMessage;

  if ((error.name as string) === 'TimeoutError') {
    return 'Yêu cầu mất quá nhiều thời gian. Vui lòng kiểm tra kết nối và thử lại.';
  }

  switch (body?.errorCode) {
    case 'ROOM_IMAGE_LIMIT_REACHED':
      return `Phòng đã có tối đa ${ROOM_IMAGE_MAX_COUNT} ảnh. Vui lòng xoá bớt ảnh trước khi thêm.`;
    case 'ROOM_IMAGE_FILE_TOO_LARGE':
      return 'Ảnh vượt quá dung lượng cho phép (tối đa 32MB).';
    case 'ROOM_IMAGE_FILE_UNSUPPORTED':
      return 'Chỉ hỗ trợ ảnh định dạng JPG hoặc PNG.';
    case 'ROOM_IMAGE_FILE_EMPTY':
      return 'Vui lòng chọn ít nhất một ảnh để tải lên.';
    case 'ROOM_IMAGE_INVALID':
      return 'Tệp đã chọn không phải ảnh hợp lệ hoặc có kích thước quá lớn.';
    case 'ROOM_IMAGE_STORAGE_UNAVAILABLE':
      return 'Dịch vụ lưu ảnh chưa được cấu hình. Vui lòng thử lại sau.';
    case 'ROOM_IMAGE_STORAGE_FAILED':
      return 'Không tải được ảnh lên. Vui lòng thử lại sau.';
    case 'ROOM_IMAGE_NOT_FOUND':
      return 'Ảnh không còn tồn tại. Danh sách ảnh sẽ được tải lại.';
    case 'ROOM_IMAGE_ORDER_INVALID':
      return 'Thứ tự ảnh đã thay đổi. Vui lòng tải lại danh sách ảnh.';
    case 'AUTH_FORBIDDEN':
      return 'Bạn không có quyền quản lý ảnh của phòng này.';
    default:
      return body?.message || fallback;
  }
}
