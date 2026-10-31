import { UserRole } from '../../models/user.model';

/** Trang đích mặc định của từng role sau khi đăng nhập hoặc khi vào sai khu vực. */
export function roleLandingRoute(role: UserRole): string {
  switch (role) {
    case 'ADMIN':
      return '/admin/users';
    case 'OWNER':
      return '/owner/hostels';
    default:
      return '/';
  }
}
