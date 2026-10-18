import { HttpContextToken, HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, switchMap, throwError } from 'rxjs';

import { AuthService } from './auth.service';
import { HttpService } from './http-service';

/** Đánh dấu request đã được gọi lại sau khi refresh — tránh vòng lặp 401 vô hạn. */
export const AUTH_RETRIED = new HttpContextToken<boolean>(() => false);

/** Các endpoint auth công khai — không đính kèm access token và không kích hoạt refresh. */
const PUBLIC_AUTH_ENDPOINTS = new Set([
  'login',
  'register',
  'verify-registration-otp',
  'resend-registration-otp',
  'forgot-password',
  'verify-reset-otp',
  'resend-reset-otp',
  'reset-password',
  'refresh',
  'logout'
]);

function isPublicAuthUrl(url: string, apiOrigin: string): boolean {
  const prefix = `${apiOrigin}/api/auth/`;
  if (!url.startsWith(prefix)) return false;
  return PUBLIC_AUTH_ENDPOINTS.has(url.slice(prefix.length));
}

function getErrorCode(error: HttpErrorResponse): string | undefined {
  const body = error.error as { errorCode?: string } | null | undefined;
  return body?.errorCode;
}

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const http = inject(HttpService);
  const router = inject(Router);

  const apiOrigin = http.getApiOrigin();

  if (!req.url.startsWith(`${apiOrigin}/api/`)) {
    return next(req);
  }

  const accessToken = isPublicAuthUrl(req.url, apiOrigin) ? undefined : auth.getSession()?.accessToken;
  const authReq = accessToken
    ? req.clone({ setHeaders: { Authorization: `Bearer ${accessToken}` } })
    : req;

  return next(authReq).pipe(
    catchError((error: HttpErrorResponse) => {
      const errorCode = getErrorCode(error);

      // Token sai/không hợp lệ thì xoá phiên đang lưu.
      if (error.status === 401 && errorCode === 'AUTH_TOKEN_INVALID') {
        auth.clearSession();
      }

      const isRefreshRequest = req.url.startsWith(`${apiOrigin}/api/auth/refresh`);
      const canRefresh =
        error.status === 401 &&
        errorCode === 'AUTH_TOKEN_EXPIRED' &&
        !isRefreshRequest &&
        !req.context.get(AUTH_RETRIED);

      if (!canRefresh) {
        return throwError(() => error);
      }

      // Access token hết hạn — cấp mới bằng refresh token rồi gọi lại request gốc.
      return auth.refreshSession().pipe(
        catchError((refreshError) => {
          auth.clearSession();
          void router.navigate(['/auth/login']);
          return throwError(() => refreshError);
        }),
        switchMap(() => {
          const refreshedToken = auth.getSession()?.accessToken ?? '';
          return next(
            req.clone({
              setHeaders: { Authorization: `Bearer ${refreshedToken}` },
              context: req.context.set(AUTH_RETRIED, true)
            })
          );
        })
      );
    })
  );
};
