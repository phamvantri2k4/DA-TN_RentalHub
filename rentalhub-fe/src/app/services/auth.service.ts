import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import {
  ApiSuccess,
  OtpChallengeData,
  RegisterRequest,
  ResendOtpRequest,
  VerifyOtpRequest
} from '../models/auth.model';
import { HttpService } from './http-service';

@Injectable({
  providedIn: 'root'
})
export class AuthService {
  constructor(private http: HttpService) {}

  register(payload: RegisterRequest): Observable<ApiSuccess<OtpChallengeData>> {
    return this.http.register(payload);
  }

  verifyRegistrationOtp(payload: VerifyOtpRequest): Observable<ApiSuccess<void>> {
    return this.http.verifyRegistrationOtp(payload);
  }

  resendRegistrationOtp(payload: ResendOtpRequest): Observable<ApiSuccess<OtpChallengeData>> {
    return this.http.resendRegistrationOtp(payload);
  }
}
