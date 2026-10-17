import { Injectable } from '@angular/core';
import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Observable, timeout } from 'rxjs';

import {
  ApiSuccess,
  LoginData,
  LoginRequest,
  OtpChallengeData,
  RegisterRequest,
  ResendOtpRequest,
  VerifyOtpRequest
} from '../models/auth.model';

@Injectable({
  providedIn: 'root'
})
export class HttpService {
  private readonly API_ORIGIN = 'http://localhost:8080';
  private readonly API_BASE = `${this.API_ORIGIN}/api`;
  private readonly REQUEST_TIMEOUT_MS = 30000;

  constructor(private http: HttpClient) {}

  getApiOrigin(): string {
    return this.API_ORIGIN;
  }

  private get jsonOptions() {
    return { headers: new HttpHeaders({ 'Content-Type': 'application/json' }) };
  }

  register(payload: RegisterRequest): Observable<ApiSuccess<OtpChallengeData>> {
    return this.http
      .post<ApiSuccess<OtpChallengeData>>(`${this.API_BASE}/auth/register`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  login(payload: LoginRequest): Observable<ApiSuccess<LoginData>> {
    return this.http
      .post<ApiSuccess<LoginData>>(`${this.API_BASE}/auth/login`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  verifyRegistrationOtp(payload: VerifyOtpRequest): Observable<ApiSuccess<void>> {
    return this.http
      .post<ApiSuccess<void>>(`${this.API_BASE}/auth/verify-registration-otp`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  resendRegistrationOtp(payload: ResendOtpRequest): Observable<ApiSuccess<OtpChallengeData>> {
    return this.http
      .post<ApiSuccess<OtpChallengeData>>(`${this.API_BASE}/auth/resend-registration-otp`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }
}
