import { Injectable } from '@angular/core';
import { BehaviorSubject, Observable, catchError, finalize, firstValueFrom, map, of, shareReplay, tap, throwError } from 'rxjs';

import {
  ApiSuccess,
  ChangePasswordRequest,
  ForgotPasswordRequest,
  LoginData,
  LoginRequest,
  OtpChallengeData,
  RegisterRequest,
  ResendOtpRequest,
  ResetPasswordRequest,
  UserProfile,
  VerifyOtpRequest
} from '../models/auth.model';
import { HttpService } from './http-service';

/** Phần còn lại của phiên (không gồm token) — lưu chung một key JSON. */
interface SessionMeta {
  tokenType: string;
  expiresIn: number;
  refreshExpiresIn: number;
  user: UserProfile;
}

@Injectable({
  providedIn: 'root'
})
export class AuthService {
  private static readonly ACCESS_TOKEN_KEY = 'rentalhub.auth.accessToken';
  private static readonly REFRESH_TOKEN_KEY = 'rentalhub.auth.refreshToken';
  private static readonly META_KEY = 'rentalhub.auth.meta';

  /** Key định dạng cũ (một JSON tổng) — chỉ còn dùng để dọn dẹp khi clearSession. */
  private static readonly LEGACY_SESSION_KEY = 'rentalhub.auth.session';

  /** Gộp các yêu cầu refresh đồng thời thành một lần gọi API duy nhất. */
  private refreshInFlight$: Observable<LoginData> | null = null;

  private readonly userSubject = new BehaviorSubject<UserProfile | null>(null);

  readonly user$ = this.userSubject.asObservable();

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

  changePassword(payload: ChangePasswordRequest): Observable<ApiSuccess<OtpChallengeData>> {
    return this.http.changePassword(payload);
  }

  verifyChangePasswordOtp(payload: VerifyOtpRequest): Observable<ApiSuccess<void>> {
    return this.http.verifyChangePasswordOtp(payload);
  }

  resendChangePasswordOtp(): Observable<ApiSuccess<OtpChallengeData>> {
    return this.http.resendChangePasswordOtp();
  }

  /**
   * Đăng xuất: xoá phiên cục bộ ngay lập tức, đồng thời thu hồi refresh token trên server
   * (best-effort — dù server lỗi thì người dùng vẫn được coi là đã đăng xuất).
   */
  logout(): Observable<void> {
    const refreshToken = this.getSession()?.refreshToken;
    this.clearSession();

    if (!refreshToken) {
      return of(void 0);
    }

    return this.http.logout({ refreshToken }).pipe(
      map(() => void 0),
      catchError(() => of(void 0))
    );
  }

  /**
   * Dùng refresh token để lấy access token mới và cập nhật lại phiên đang lưu.
   * Thất bại thì xoá phiên và báo lỗi cho phía gọi (interceptor/component).
   */
  refreshSession(): Observable<LoginData> {
    if (this.refreshInFlight$) {
      return this.refreshInFlight$;
    }

    const session = this.getSession();
    const refreshToken = session?.refreshToken;

    if (!session || !refreshToken) {
      return throwError(() => new Error('Phiên đăng nhập không có refresh token. Vui lòng đăng nhập lại.'));
    }

    this.refreshInFlight$ = this.http.refresh({ refreshToken }).pipe(
      map((res) => {
        if (!res.data) {
          throw new Error('Máy chủ không trả về access token mới.');
        }

        const refreshed: LoginData = {
          ...session,
          accessToken: res.data.accessToken,
          tokenType: res.data.tokenType,
          expiresIn: res.data.expiresIn
        };
        this.saveSession(refreshed);
        return refreshed;
      }),
      catchError((error) => {
        this.clearSession();
        return throwError(() => error);
      }),
      finalize(() => {
        this.refreshInFlight$ = null;
      }),
      shareReplay({ bufferSize: 1, refCount: false })
    );

    return this.refreshInFlight$;
  }

  /**
   * Phiên được lưu tách key cho dễ quan sát trong DevTools:
   * - accessToken / refreshToken: giá trị thô, copy trực tiếp được
   * - meta: phần còn lại của phiên (tokenType, hạn token, thông tin user)
   */
  getSession(): LoginData | null {
    const accessToken = sessionStorage.getItem(AuthService.ACCESS_TOKEN_KEY);
    const refreshToken = sessionStorage.getItem(AuthService.REFRESH_TOKEN_KEY);
    const rawMeta = sessionStorage.getItem(AuthService.META_KEY);

    if (!accessToken || !refreshToken || !rawMeta) {
      return null;
    }

    try {
      const meta = JSON.parse(rawMeta) as SessionMeta;
      return { accessToken, refreshToken, ...meta };
    } catch {
      this.clearSession();
      return null;
    }
  }

  clearSession(): void {
    sessionStorage.removeItem(AuthService.ACCESS_TOKEN_KEY);
    sessionStorage.removeItem(AuthService.REFRESH_TOKEN_KEY);
    sessionStorage.removeItem(AuthService.META_KEY);
    sessionStorage.removeItem(AuthService.LEGACY_SESSION_KEY);
    this.userSubject.next(null);
  }

  /** Đồng bộ lại thông tin user trong phiên sau khi hồ sơ được cập nhật. */
  updateSessionUser(user: UserProfile): void {
    const session = this.getSession();
    if (!session) return;
    this.saveSession({ ...session, user });
  }

  syncSessionFromServer(): Promise<void> {
    const session = this.getSession();
    if (!session) return Promise.resolve();

    return firstValueFrom(this.http.me().pipe(catchError(() => of(null)))).then((res) => {
      const current = this.getSession();
      if (res?.data && current) {
        this.updateSessionUser({ ...current.user, ...res.data });
      }
    });
  }

  private saveSession(session: LoginData): void {
    const meta: SessionMeta = {
      tokenType: session.tokenType,
      expiresIn: session.expiresIn,
      refreshExpiresIn: session.refreshExpiresIn,
      user: session.user
    };

    sessionStorage.setItem(AuthService.ACCESS_TOKEN_KEY, session.accessToken);
    sessionStorage.setItem(AuthService.REFRESH_TOKEN_KEY, session.refreshToken);
    sessionStorage.setItem(AuthService.META_KEY, JSON.stringify(meta));
    this.userSubject.next(session.user);
  }
}
