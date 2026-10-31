import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';

import { roleLandingRoute } from '../utils/navigation/role-landing';
import { AuthService } from './auth.service';

/** Trang yêu cầu thuê dùng chung cho người thuê gửi và chủ trọ nhận yêu cầu. */
export const rentalRequestGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const session = auth.getSession();

  if (!session) {
    return router.createUrlTree(['/auth/login']);
  }

  if (session.user.role === 'RENTER' || session.user.role === 'OWNER') {
    return true;
  }

  return router.createUrlTree([roleLandingRoute(session.user.role)]);
};
