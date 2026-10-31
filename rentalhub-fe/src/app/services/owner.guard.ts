import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';

import { roleLandingRoute } from '../utils/navigation/role-landing';
import { AuthService } from './auth.service';

export const ownerGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const session = auth.getSession();

  if (!session) {
    return router.createUrlTree(['/auth/login']);
  }

  if (session.user.role === 'OWNER') {
    return true;
  }

  return router.createUrlTree([roleLandingRoute(session.user.role)]);
};
