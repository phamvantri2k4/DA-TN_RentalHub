import { UserRole, UserStatus } from '../../models/user.model';

/** Chữ cái đầu (họ + tên) — dùng cho avatar chữ. */
export function initialsOf(fullName: string): string {
  const words = fullName.trim().split(/\s+/).filter(Boolean);
  if (words.length === 0) return '';
  if (words.length === 1) return words[0].charAt(0).toUpperCase();
  return (words[0].charAt(0) + words[words.length - 1].charAt(0)).toUpperCase();
}

export function roleLabelOf(role: UserRole): string {
  switch (role) {
    case 'OWNER':
      return 'Chủ cho thuê';
    case 'ADMIN':
      return 'Quản trị viên';
    default:
      return 'Người thuê';
  }
}

export function statusLabelOf(status: UserStatus): string {
  switch (status) {
    case 'LOCKED':
      return 'Đã bị khóa';
    case 'INACTIVE':
      return 'Tạm ngưng hoạt động';
    case 'PENDING_DELETION':
      return 'Chờ xoá tài khoản';
    default:
      return 'Đang hoạt động';
  }
}
