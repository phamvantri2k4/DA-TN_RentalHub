import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';

import { roleLandingRoute } from '../utils/navigation/role-landing';
import { AuthService } from './auth.service';

/** Marketplace và phòng yêu thích chỉ dành cho tài khoản người thuê. */
export const renterGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const session = auth.getSession();

  if (!session) {
    return router.createUrlTree(['/auth/login']);
  }

  if (session.user.role === 'RENTER') {
    return true;
  }

  return router.createUrlTree([roleLandingRoute(session.user.role)]);
};
