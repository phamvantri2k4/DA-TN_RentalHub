import { Injectable } from '@angular/core';
import { Observable, tap } from 'rxjs';

import {
  ApiSuccess,
  ForgotPasswordRequest,
  LoginData,
  LoginRequest,
  OtpChallengeData,
  RegisterRequest,
  ResendOtpRequest,
  ResetPasswordRequest,
  VerifyOtpRequest
} from '../models/auth.model';
import { HttpService } from './http-service';

@Injectable({
  providedIn: 'root'
})
export class AuthService {
  private static readonly SESSION_STORAGE_KEY = 'rentalhub.auth.session';

  constructor(private http: HttpService) {}

  register(payload: RegisterRequest): Observable<ApiSuccess<OtpChallengeData>> {
    return this.http.register(payload);
  }

  login(payload: LoginRequest): Observable<ApiSuccess<LoginData>> {
    return this.http.login(payload).pipe(
      tap((res) => {
        if (res.data) this.saveSession(res.data);
      })
    );
  }

  verifyRegistrationOtp(payload: VerifyOtpRequest): Observable<ApiSuccess<void>> {
    return this.http.verifyRegistrationOtp(payload);
  }

  resendRegistrationOtp(payload: ResendOtpRequest): Observable<ApiSuccess<OtpChallengeData>> {
    return this.http.resendRegistrationOtp(payload);
  }

  forgotPassword(payload: ForgotPasswordRequest): Observable<ApiSuccess<OtpChallengeData>> {
    return this.http.forgotPassword(payload);
  }

  verifyResetOtp(payload: VerifyOtpRequest): Observable<ApiSuccess<void>> {
    return this.http.verifyResetOtp(payload);
  }

  resendResetOtp(payload: ResendOtpRequest): Observable<ApiSuccess<OtpChallengeData>> {
    return this.http.resendResetOtp(payload);
  }

  resetPassword(payload: ResetPasswordRequest): Observable<ApiSuccess<void>> {
    return this.http.resetPassword(payload);
  }

  getSession(): LoginData | null {
    const raw = sessionStorage.getItem(AuthService.SESSION_STORAGE_KEY);
    if (!raw) return null;
    try {
      return JSON.parse(raw) as LoginData;
    } catch {
      sessionStorage.removeItem(AuthService.SESSION_STORAGE_KEY);
      return null;
    }
  }

  clearSession(): void {
    sessionStorage.removeItem(AuthService.SESSION_STORAGE_KEY);
  }

  private saveSession(session: LoginData): void {
    sessionStorage.setItem(AuthService.SESSION_STORAGE_KEY, JSON.stringify(session));
  }
}
