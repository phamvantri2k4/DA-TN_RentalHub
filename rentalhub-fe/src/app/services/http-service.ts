import { Injectable } from '@angular/core';
import { HttpClient, HttpEvent, HttpHeaders, HttpParams } from '@angular/common/http';
import { Observable, timeout } from 'rxjs';

import {
  ApiSuccess,
  ChangePasswordRequest,
  ForgotPasswordRequest,
  LoginData,
  LoginRequest,
  OtpChallengeData,
  RefreshData,
  RefreshTokenRequest,
  RegisterRequest,
  ResendOtpRequest,
  ResetPasswordRequest,
  UserProfile,
  VerifyOtpRequest
} from '../models/auth.model';
import { CreateHostelRequest, Hostel, UpdateHostelLocationRequest, UpdateHostelRequest, UpdateHostelStatusRequest } from '../models/hostel.model';
import { CreateListingRequest, Listing, ListingDetail, PostFeedItem, RoomListingManagement, UpdateListingRequest, UpdateListingStatusRequest } from '../models/listing.model';
import {
  CreateRentalRequest,
  RentalRequest,
  RentalRequestDecision,
  RentalRequestPendingSummary,
  RentalRequestStatus,
  RentalRequestType,
  RentalRequestTypeSummary
} from '../models/rental-request.model';
import { ContractReviewEligibility, CreateReviewPayload, OwnerReviewSummary, Review, RoomReviewSummary, UpdateReviewPayload } from '../models/review.model';
import { CreateContractRequest, RentalContract, RentalContractStatus, RentalHistoryQuery, UpdateContractRequest } from '../models/rental-contract.model';
import { AmenityOption, CreateRoomRequest, HostelRoomSearchQuery, ReorderRoomImagesRequest, Room, RoomAmenities, RoomImage, RoomSearchQuery, RoomSearchResult, RoomSearchSort, AssignTenantRequest, MoveOutTenantRequest, RoomTenant, UpdateRoomAmenitiesRequest, UpdateRoomRequest, UpdateRoomStatusRequest, UtilityBill, UtilityBillCalculationContext, CalculateUtilityBillRequest } from '../models/room.model';
import { ChatMessage, Conversation, CreateConversationPayload, SendMessagePayload } from '../models/chat.model';
import { Notification } from '../models/notification.model';
import { DashboardStats, OwnerStats } from '../models/stats.model';
import { ConfirmNoChargeRequest, ConfirmNoChargeResult, CreateInvoiceRequest, Invoice, InvoiceContext, InvoiceDebtSummary, InvoiceDetail, InvoiceListQuery, InvoicePaymentHistory, InvoicePeriodOverview, PaymentQr, RecordPaymentRequest, RoomPaymentHistory } from '../models/invoice.model';
import { PageData, PageListQuery } from '../models/paging.model';
import { FilterCriteria, SearchRequest, SortCriteria } from '../models/search.model';
import { BankAccount, PatchProfileRequest, CreateUserRequest, ResetUserPasswordRequest, SaveBankAccountRequest, UpdateProfileResponse, UpdateUserRequest, UpdateUserStatusRequest, UserListQuery, UserProfileDetail, UserSummary } from '../models/user.model';
import { AiRoomSearchRequest, AiRoomSearchResponse, AiSearchConversationHistory, AiSearchConversationSummary, AiSearchOptions } from '../models/ai-search.model';
import { AdminPost, AdminPostHostelOption, AdminPostOwnerOption } from '../models/admin-post.model';

@Injectable({
  providedIn: 'root'
})
export class HttpService {
  private readonly API_ORIGIN = 'http://localhost:8080';
  private readonly API_BASE = `${this.API_ORIGIN}/api`;
  private readonly REQUEST_TIMEOUT_MS = 30000;
  private readonly UPLOAD_TIMEOUT_MS = 60000;
  private readonly BATCH_UPLOAD_TIMEOUT_MS = 180000;
  private readonly PREWARM_TIMEOUT_MS = 5000;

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

  refresh(payload: RefreshTokenRequest): Observable<ApiSuccess<RefreshData>> {
    return this.http
      .post<ApiSuccess<RefreshData>>(`${this.API_BASE}/auth/refresh`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  logout(payload: RefreshTokenRequest): Observable<ApiSuccess<void>> {
    return this.http
      .post<ApiSuccess<void>>(`${this.API_BASE}/auth/logout`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  me(): Observable<ApiSuccess<UserProfile>> {
    return this.http
      .get<ApiSuccess<UserProfile>>(`${this.API_BASE}/auth/me`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  myProfile(): Observable<ApiSuccess<UserProfileDetail>> {
    return this.http
      .get<ApiSuccess<UserProfileDetail>>(`${this.API_BASE}/users/me`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  requestAccountDeletion(): Observable<ApiSuccess<void>> {
    return this.http
      .delete<ApiSuccess<void>>(`${this.API_BASE}/users/me`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  updateMyProfile(payload: PatchProfileRequest): Observable<ApiSuccess<UpdateProfileResponse>> {
    return this.http
      .patch<ApiSuccess<UpdateProfileResponse>>(`${this.API_BASE}/users/me`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Tài khoản ngân hàng mặc định của chủ trọ (dùng nhận tiền hóa đơn). */
  myBankAccount(): Observable<ApiSuccess<BankAccount>> {
    return this.http
      .get<ApiSuccess<BankAccount>>(`${this.API_BASE}/users/me/bank-account`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Tạo hoặc cập nhật tài khoản ngân hàng mặc định (UPSERT). */
  saveMyBankAccount(payload: SaveBankAccountRequest): Observable<ApiSuccess<BankAccount>> {
    return this.http
      .put<ApiSuccess<BankAccount>>(
        `${this.API_BASE}/users/me/bank-account`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Xoá tài khoản ngân hàng mặc định của chủ trọ. */
  deleteMyBankAccount(): Observable<ApiSuccess<never>> {
    return this.http
      .delete<ApiSuccess<never>>(`${this.API_BASE}/users/me/bank-account`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  uploadAvatar(file: File): Observable<HttpEvent<ApiSuccess<UserProfileDetail>>> {
    const formData = new FormData();
    formData.append('file', file, file.name);

    return this.http
      .post<ApiSuccess<UserProfileDetail>>(`${this.API_BASE}/users/me/avatar`, formData, {
        reportProgress: true,
        observe: 'events'
      })
      .pipe(timeout(this.UPLOAD_TIMEOUT_MS));
  }

  removeAvatar(): Observable<ApiSuccess<UserProfileDetail>> {
    return this.http
      .delete<ApiSuccess<UserProfileDetail>>(`${this.API_BASE}/users/me/avatar`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  prewarmAvatarUpload(): Observable<ApiSuccess<void>> {
    return this.http
      .post<ApiSuccess<void>>(`${this.API_BASE}/users/me/avatar/prewarm`, null)
      .pipe(timeout(this.PREWARM_TIMEOUT_MS));
  }

  verifyEmailChange(payload: VerifyOtpRequest): Observable<ApiSuccess<UserProfileDetail>> {
    return this.http
      .post<ApiSuccess<UserProfileDetail>>(`${this.API_BASE}/users/me/email-change/verify`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  resendEmailChangeOtp(payload: ResendOtpRequest): Observable<ApiSuccess<OtpChallengeData>> {
    return this.http
      .post<ApiSuccess<OtpChallengeData>>(`${this.API_BASE}/users/me/email-change/resend`, payload, this.jsonOptions)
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

  forgotPassword(payload: ForgotPasswordRequest): Observable<ApiSuccess<OtpChallengeData>> {
    return this.http
      .post<ApiSuccess<OtpChallengeData>>(`${this.API_BASE}/auth/forgot-password`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  verifyResetOtp(payload: VerifyOtpRequest): Observable<ApiSuccess<void>> {
    return this.http
      .post<ApiSuccess<void>>(`${this.API_BASE}/auth/verify-reset-otp`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  resendResetOtp(payload: ResendOtpRequest): Observable<ApiSuccess<OtpChallengeData>> {
    return this.http
      .post<ApiSuccess<OtpChallengeData>>(`${this.API_BASE}/auth/resend-reset-otp`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  resetPassword(payload: ResetPasswordRequest): Observable<ApiSuccess<void>> {
    return this.http
      .post<ApiSuccess<void>>(`${this.API_BASE}/auth/reset-password`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  changePassword(payload: ChangePasswordRequest): Observable<ApiSuccess<OtpChallengeData>> {
    return this.http
      .post<ApiSuccess<OtpChallengeData>>(`${this.API_BASE}/auth/change-password`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  verifyChangePasswordOtp(payload: VerifyOtpRequest): Observable<ApiSuccess<void>> {
    return this.http
      .post<ApiSuccess<void>>(`${this.API_BASE}/auth/change-password/verify`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  resendChangePasswordOtp(): Observable<ApiSuccess<OtpChallengeData>> {
    return this.http
      .post<ApiSuccess<OtpChallengeData>>(`${this.API_BASE}/auth/change-password/resend`, null, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  userList(query: UserListQuery): Observable<ApiSuccess<PageData<UserSummary>>> {
    const filters: FilterCriteria[] = [];

    if (query.keyword) {
      filters.push({ field: 'keyword', operation: 'LIKE', value: query.keyword });
    }
    if (query.role) {
      filters.push({ field: 'account.role', operation: 'EQ', value: query.role });
    }
    if (query.status) {
      filters.push({ field: 'account.status', operation: 'EQ', value: query.status });
    }

    const payload: SearchRequest = { filters };
    const params = new HttpParams().set('page', query.page).set('size', query.size);

    return this.http
      .post<ApiSuccess<PageData<UserSummary>>>(`${this.API_BASE}/users/search`, payload, {
        ...this.jsonOptions,
        params
      })
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  createUser(payload: CreateUserRequest): Observable<ApiSuccess<OtpChallengeData>> {
    return this.http
      .post<ApiSuccess<OtpChallengeData>>(`${this.API_BASE}/users`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  verifyUserCreation(payload: VerifyOtpRequest): Observable<ApiSuccess<UserSummary>> {
    return this.http
      .post<ApiSuccess<UserSummary>>(`${this.API_BASE}/users/creation/verify`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  resendUserCreationOtp(payload: ResendOtpRequest): Observable<ApiSuccess<OtpChallengeData>> {
    return this.http
      .post<ApiSuccess<OtpChallengeData>>(`${this.API_BASE}/users/creation/resend`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  hostelList(query: PageListQuery): Observable<ApiSuccess<PageData<Hostel>>> {
    return this.http
      .get<ApiSuccess<PageData<Hostel>>>(`${this.API_BASE}/hostels`, {
        params: this.pageParams(query)
      })
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  hostelDetail(hostelId: number): Observable<ApiSuccess<Hostel>> {
    return this.http
      .get<ApiSuccess<Hostel>>(`${this.API_BASE}/hostels/${hostelId}`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  createHostel(payload: CreateHostelRequest): Observable<ApiSuccess<Hostel>> {
    return this.http
      .post<ApiSuccess<Hostel>>(`${this.API_BASE}/hostels`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  updateHostel(hostelId: number, payload: UpdateHostelRequest): Observable<ApiSuccess<Hostel>> {
    return this.http
      .put<ApiSuccess<Hostel>>(`${this.API_BASE}/hostels/${hostelId}`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  deleteHostel(hostelId: number): Observable<ApiSuccess<void>> {
    return this.http
      .delete<ApiSuccess<void>>(`${this.API_BASE}/hostels/${hostelId}`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  updateHostelStatus(hostelId: number, payload: UpdateHostelStatusRequest): Observable<ApiSuccess<Hostel>> {
    return this.http
      .patch<ApiSuccess<Hostel>>(`${this.API_BASE}/hostels/${hostelId}/status`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  updateHostelLocation(hostelId: number, payload: UpdateHostelLocationRequest): Observable<ApiSuccess<Hostel>> {
    return this.http
      .patch<ApiSuccess<Hostel>>(`${this.API_BASE}/hostels/${hostelId}/location`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  createRoom(payload: CreateRoomRequest): Observable<ApiSuccess<Room>> {
    return this.http
      .post<ApiSuccess<Room>>(`${this.API_BASE}/rooms`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  createListing(payload: CreateListingRequest): Observable<ApiSuccess<Listing>> {
    return this.http
      .post<ApiSuccess<Listing>>(`${this.API_BASE}/posts`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  updateListing(listingId: number, payload: UpdateListingRequest): Observable<ApiSuccess<Listing>> {
    return this.http
      .put<ApiSuccess<Listing>>(`${this.API_BASE}/posts/${listingId}`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  activeListingRoomIds(hostelId: number): Observable<ApiSuccess<number[]>> {
    return this.http
      .get<ApiSuccess<number[]>>(`${this.API_BASE}/posts/active-room-ids`, {
        params: new HttpParams().set('hostelId', hostelId)
      })
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  updateRoom(roomId: number, payload: UpdateRoomRequest): Observable<ApiSuccess<Room>> {
    return this.http
      .put<ApiSuccess<Room>>(`${this.API_BASE}/rooms/${roomId}`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  hostelRooms(hostelId: number): Observable<ApiSuccess<Room[]>> {
    return this.http
      .get<ApiSuccess<Room[]>>(`${this.API_BASE}/rooms`, {
        params: new HttpParams().set('hostelId', hostelId)
      })
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  roomDetail(roomId: number): Observable<ApiSuccess<Room>> {
    return this.http
      .get<ApiSuccess<Room>>(`${this.API_BASE}/rooms/${roomId}`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Danh mục tiện ích đang hoạt động, dùng cho biểu mẫu tạo phòng. */
  amenities(): Observable<ApiSuccess<AmenityOption[]>> {
    return this.http
      .get<ApiSuccess<AmenityOption[]>>(`${this.API_BASE}/amenities`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Danh mục tiện ích của phòng (toàn bộ danh mục + cờ đã chọn). */
  roomAmenities(roomId: number): Observable<ApiSuccess<RoomAmenities>> {
    return this.http
      .get<ApiSuccess<RoomAmenities>>(`${this.API_BASE}/rooms/${roomId}/amenities`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Thay thế tập tiện ích của phòng bằng danh sách mã tiện ích. */
  updateRoomAmenities(roomId: number, codes: string[]): Observable<ApiSuccess<RoomAmenities>> {
    const payload: UpdateRoomAmenitiesRequest = { amenities: codes };
    return this.http
      .put<ApiSuccess<RoomAmenities>>(
        `${this.API_BASE}/rooms/${roomId}/amenities`,
        payload,
        this.jsonOptions
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  roomTenant(roomId: number): Observable<ApiSuccess<RoomTenant | null>> {
    return this.http
      .get<ApiSuccess<RoomTenant | null>>(`${this.API_BASE}/rooms/${roomId}/tenant`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  assignTenant(roomId: number, payload: AssignTenantRequest): Observable<ApiSuccess<RoomTenant>> {
    return this.http
      .post<ApiSuccess<RoomTenant>>(`${this.API_BASE}/rooms/${roomId}/tenant`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  moveOutTenant(
    roomId: number,
    tenantAssignmentId: number,
    payload: MoveOutTenantRequest
  ): Observable<ApiSuccess<RoomTenant>> {
    return this.http
      .patch<ApiSuccess<RoomTenant>>(
        `${this.API_BASE}/rooms/${roomId}/tenant/${tenantAssignmentId}/move-out`,
        payload,
        this.jsonOptions
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Dữ liệu mở form tính điện nước: kỳ gần nhất (chỉ số cuối kỳ) + số người đang thuê. */
  utilityBillContext(roomId: number): Observable<ApiSuccess<UtilityBillCalculationContext>> {
    return this.http
      .get<ApiSuccess<UtilityBillCalculationContext>>(
        `${this.API_BASE}/rooms/${roomId}/utility-bills/context`
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Lịch sử điện nước đã lưu của phòng, kỳ mới nhất trước. */
  utilityBillHistory(roomId: number): Observable<ApiSuccess<UtilityBill[]>> {
    return this.http
      .get<ApiSuccess<UtilityBill[]>>(`${this.API_BASE}/rooms/${roomId}/utility-bills`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Xem trước kết quả tính điện nước chưa lưu để chủ trọ kiểm tra. */
  previewUtilityBill(
    roomId: number,
    payload: CalculateUtilityBillRequest
  ): Observable<ApiSuccess<UtilityBill>> {
    return this.http
      .post<ApiSuccess<UtilityBill>>(
        `${this.API_BASE}/rooms/${roomId}/utility-bills/preview`,
        payload,
        this.jsonOptions
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Tính và lưu bản ghi điện nước của một kỳ; mỗi phòng mỗi kỳ chỉ một bản ghi. */
  calculateUtilityBill(
    roomId: number,
    payload: CalculateUtilityBillRequest
  ): Observable<ApiSuccess<UtilityBill>> {
    return this.http
      .post<ApiSuccess<UtilityBill>>(
        `${this.API_BASE}/rooms/${roomId}/utility-bills`,
        payload,
        this.jsonOptions
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Bản ghi điện nước đã lưu của một kỳ (null khi kỳ chưa có bản ghi). */
  utilityBillForPeriod(
    roomId: number,
    periodMonth: number,
    periodYear: number
  ): Observable<ApiSuccess<UtilityBill | null>> {
    const params = new HttpParams()
      .set('periodMonth', periodMonth)
      .set('periodYear', periodYear);
    return this.http
      .get<ApiSuccess<UtilityBill | null>>(
        `${this.API_BASE}/rooms/${roomId}/utility-bills/period`,
        { params }
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Xác nhận kỳ không phát sinh điện nước; hóa đơn chờ sẽ được phát hành. */
  confirmNoCharge(
    roomId: number,
    payload: ConfirmNoChargeRequest
  ): Observable<ApiSuccess<ConfirmNoChargeResult>> {
    return this.http
      .post<ApiSuccess<ConfirmNoChargeResult>>(
        `${this.API_BASE}/rooms/${roomId}/utility-bills/confirm-no-charge`,
        payload,
        this.jsonOptions
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Dữ liệu mở form tạo hóa đơn của phòng cho một kỳ. */
  invoiceContext(
    roomId: number,
    periodMonth: number,
    periodYear: number
  ): Observable<ApiSuccess<InvoiceContext>> {
    const params = new HttpParams()
      .set('periodMonth', periodMonth)
      .set('periodYear', periodYear);
    return this.http
      .get<ApiSuccess<InvoiceContext>>(
        `${this.API_BASE}/rooms/${roomId}/invoices/context`,
        { params }
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Tạo hóa đơn của kỳ; hóa đơn đã tồn tại thì backend trả CONFLICT. */
  createInvoice(
    roomId: number,
    payload: CreateInvoiceRequest
  ): Observable<ApiSuccess<Invoice>> {
    return this.http
      .post<ApiSuccess<Invoice>>(
        `${this.API_BASE}/rooms/${roomId}/invoices`,
        payload,
        this.jsonOptions
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Chi tiết hóa đơn cho cả chủ trọ và người thuê của hợp đồng. */
  invoiceDetail(invoiceId: number): Observable<ApiSuccess<InvoiceDetail>> {
    return this.http
      .get<ApiSuccess<InvoiceDetail>>(`${this.API_BASE}/invoices/${invoiceId}`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Danh sách hóa đơn của người dùng hiện tại (chủ trọ hoặc người thuê). */
  invoiceList(query: InvoiceListQuery): Observable<ApiSuccess<PageData<Invoice>>> {
    let params = new HttpParams().set('page', query.page).set('size', query.size);
    if (query.status) {
      params = params.set('status', query.status);
    }
    if (query.roomId) {
      params = params.set('roomId', query.roomId);
    }
    return this.http
      .get<ApiSuccess<PageData<Invoice>>>(`${this.API_BASE}/invoices`, { params })
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Chủ trọ: bảng thu tiền một tháng, mỗi phòng kèm trạng thái hóa đơn của kỳ. */
  invoiceOverview(
    month: number,
    year: number
  ): Observable<ApiSuccess<InvoicePeriodOverview>> {
    const params = new HttpParams().set('month', month).set('year', year);
    return this.http
      .get<ApiSuccess<InvoicePeriodOverview>>(
        `${this.API_BASE}/invoices/overview`,
        { params }
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Chủ trọ: danh sách phòng đang nợ tiền chưa trả (hóa đơn quá hạn). */
  invoiceDebts(): Observable<ApiSuccess<InvoiceDebtSummary[]>> {
    return this.http
      .get<ApiSuccess<InvoiceDebtSummary[]>>(`${this.API_BASE}/invoices/debts`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Chủ trọ đánh dấu hóa đơn đã thanh toán. */
  markInvoicePaid(invoiceId: number): Observable<ApiSuccess<InvoiceDetail>> {
    return this.http
      .post<ApiSuccess<InvoiceDetail>>(
        `${this.API_BASE}/invoices/${invoiceId}/pay`,
        {},
        this.jsonOptions
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Chủ trọ huỷ hóa đơn chưa thanh toán. */
  cancelInvoice(invoiceId: number): Observable<ApiSuccess<InvoiceDetail>> {
    return this.http
      .post<ApiSuccess<InvoiceDetail>>(
        `${this.API_BASE}/invoices/${invoiceId}/cancel`,
        {},
        this.jsonOptions
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Chủ trọ ghi nhận thanh toán cho hóa đơn (số tiền, phương thức, ngày, ghi chú). */
  recordPayment(
    invoiceId: number,
    request: RecordPaymentRequest
  ): Observable<ApiSuccess<InvoicePaymentHistory>> {
    return this.http
      .post<ApiSuccess<InvoicePaymentHistory>>(
        `${this.API_BASE}/invoices/${invoiceId}/payments`,
        request,
        this.jsonOptions
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Lịch sử thanh toán của hóa đơn (chủ trọ sở hữu hoặc người thuê hợp đồng). */
  invoicePaymentHistory(
    invoiceId: number
  ): Observable<ApiSuccess<InvoicePaymentHistory>> {
    return this.http
      .get<ApiSuccess<InvoicePaymentHistory>>(
        `${this.API_BASE}/invoices/${invoiceId}/payments`
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Lịch sử thanh toán tiền phòng của một phòng (mọi kỳ, mới nhất trước). */
  roomPaymentHistory(roomId: number): Observable<ApiSuccess<RoomPaymentHistory>> {
    const params = new HttpParams().set('roomId', roomId);
    return this.http
      .get<ApiSuccess<RoomPaymentHistory>>(
        `${this.API_BASE}/invoices/room-payment-history`,
        { params }
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Mã QR thanh toán của hóa đơn (VietQR từ tài khoản nhận của chủ trọ). */
  invoicePaymentQr(invoiceId: number): Observable<ApiSuccess<PaymentQr>> {
    return this.http
      .get<ApiSuccess<PaymentQr>>(
        `${this.API_BASE}/invoices/${invoiceId}/payment-qr`
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  deleteRoom(roomId: number): Observable<ApiSuccess<void>> {
    return this.http
      .delete<ApiSuccess<void>>(`${this.API_BASE}/rooms/${roomId}`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  updateRoomStatus(roomId: number, payload: UpdateRoomStatusRequest): Observable<ApiSuccess<Room>> {
    return this.http
      .patch<ApiSuccess<Room>>(`${this.API_BASE}/rooms/${roomId}/status`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  roomImages(roomId: number): Observable<ApiSuccess<RoomImage[]>> {
    return this.http
      .get<ApiSuccess<RoomImage[]>>(`${this.API_BASE}/rooms/${roomId}/images`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  uploadRoomImages(roomId: number, files: File[]): Observable<HttpEvent<ApiSuccess<RoomImage[]>>> {
    const formData = new FormData();
    files.forEach((file) => formData.append('files', file, file.name));

    return this.http
      .post<ApiSuccess<RoomImage[]>>(`${this.API_BASE}/rooms/${roomId}/images`, formData, {
        reportProgress: true,
        observe: 'events'
      })
      .pipe(timeout(this.BATCH_UPLOAD_TIMEOUT_MS));
  }

  deleteRoomImage(roomId: number, imageId: number): Observable<ApiSuccess<void>> {
    return this.http
      .delete<ApiSuccess<void>>(`${this.API_BASE}/rooms/${roomId}/images/${imageId}`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  reorderRoomImages(roomId: number, payload: ReorderRoomImagesRequest): Observable<ApiSuccess<RoomImage[]>> {
    return this.http
      .patch<ApiSuccess<RoomImage[]>>(`${this.API_BASE}/rooms/${roomId}/images/order`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  getUserDetail(accountId: number): Observable<ApiSuccess<UserProfileDetail>> {
    return this.http
      .get<ApiSuccess<UserProfileDetail>>(`${this.API_BASE}/users/${accountId}`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  updateUser(accountId: number, payload: UpdateUserRequest): Observable<ApiSuccess<UserProfileDetail>> {
    return this.http
      .patch<ApiSuccess<UserProfileDetail>>(`${this.API_BASE}/users/${accountId}`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  updateUserStatus(accountId: number, payload: UpdateUserStatusRequest): Observable<ApiSuccess<UserProfileDetail>> {
    return this.http
      .patch<ApiSuccess<UserProfileDetail>>(`${this.API_BASE}/users/${accountId}/status`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  resetUserPassword(accountId: number, payload: ResetUserPasswordRequest): Observable<ApiSuccess<UserProfileDetail>> {
    return this.http
      .patch<ApiSuccess<UserProfileDetail>>(`${this.API_BASE}/users/${accountId}/password`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  deleteUser(accountId: number): Observable<ApiSuccess<void>> {
    return this.http
      .delete<ApiSuccess<void>>(`${this.API_BASE}/users/${accountId}`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  listingDetail(listingId: number): Observable<ApiSuccess<ListingDetail>> {
    return this.http
      .get<ApiSuccess<ListingDetail>>(`${this.API_BASE}/posts/${listingId}`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  activeListingForRoom(roomId: number): Observable<ApiSuccess<Listing>> {
    return this.http
      .get<ApiSuccess<Listing>>(`${this.API_BASE}/posts/active`, {
        params: new HttpParams().set('roomId', roomId)
      })
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  postList(query: PageListQuery): Observable<ApiSuccess<PageData<Listing>>> {
    return this.http
      .get<ApiSuccess<PageData<Listing>>>(`${this.API_BASE}/posts`, {
        params: this.pageParams(query)
      })
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Quản lý tin đăng theo phòng: mỗi phòng kèm tin hiện tại, lọc theo trạng thái tin. */
  listingManagement(query: PageListQuery & { status?: string }): Observable<ApiSuccess<PageData<RoomListingManagement>>> {
    let params = this.pageParams(query);
    const status = query.status?.trim();
    if (status) {
      params = params.set('status', status);
    }

    return this.http
      .get<ApiSuccess<PageData<RoomListingManagement>>>(`${this.API_BASE}/posts/management`, { params })
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  postFeed(query: PageListQuery): Observable<ApiSuccess<PageData<PostFeedItem>>> {
    return this.http
      .get<ApiSuccess<PageData<PostFeedItem>>>(`${this.API_BASE}/posts/feed`, {
        params: this.pageParams(query)
      })
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Xem chi tiết một bài đăng đã xuất bản (mọi người dùng đã đăng nhập). */
  postView(postId: number): Observable<ApiSuccess<PostFeedItem>> {
    return this.http
      .get<ApiSuccess<PostFeedItem>>(`${this.API_BASE}/posts/${postId}/view`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  private pageParams(query: PageListQuery): HttpParams {
    let params = new HttpParams().set('page', query.page).set('size', query.size);
    const keyword = query.keyword?.trim();

    return keyword ? params.set('keyword', keyword) : params;
  }

  deleteListing(listingId: number): Observable<ApiSuccess<void>> {
    return this.http
      .delete<ApiSuccess<void>>(`${this.API_BASE}/posts/${listingId}`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  updateListingStatus(listingId: number, payload: UpdateListingStatusRequest): Observable<ApiSuccess<Listing>> {
    return this.http
      .patch<ApiSuccess<Listing>>(`${this.API_BASE}/posts/${listingId}/status`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  searchRooms(query: RoomSearchQuery): Observable<ApiSuccess<PageData<RoomSearchResult>>> {
    const filters: FilterCriteria[] = [];

    const keyword = query.keyword?.trim();
    if (keyword) {
      filters.push({ field: 'keyword', operation: 'LIKE', value: keyword });
    }

    const province = query.province?.trim();
    if (province) {
      filters.push({ field: 'hostel.province', operation: 'LIKE', value: province });
    }
    if (query.minPrice != null) {
      filters.push({ field: 'price', operation: 'GTE', value: query.minPrice });
    }
    if (query.maxPrice != null) {
      filters.push({ field: 'price', operation: 'LTE', value: query.maxPrice });
    }
    if (query.minArea != null) {
      filters.push({ field: 'area', operation: 'GTE', value: query.minArea });
    }
    if (query.maxArea != null) {
      filters.push({ field: 'area', operation: 'LTE', value: query.maxArea });
    }

    const payload: SearchRequest = { filters, sorts: this.roomSearchSorts(query.sort) };
    const params = new HttpParams().set('page', query.page).set('size', query.size);

    return this.http
      .post<ApiSuccess<PageData<RoomSearchResult>>>(`${this.API_BASE}/rooms/search`, payload, {
        ...this.jsonOptions,
        params
      })
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  favoriteRooms(page: number, size: number): Observable<ApiSuccess<PageData<RoomSearchResult>>> {
    const params = new HttpParams().set('page', page).set('size', size);

    return this.http
      .get<ApiSuccess<PageData<RoomSearchResult>>>(`${this.API_BASE}/favorites/rooms`, { params })
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  favoriteRoomIds(): Observable<ApiSuccess<number[]>> {
    return this.http
      .get<ApiSuccess<number[]>>(`${this.API_BASE}/favorites/rooms/ids`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  addFavoriteRoom(roomId: number): Observable<ApiSuccess<void>> {
    return this.http
      .post<ApiSuccess<void>>(`${this.API_BASE}/favorites/rooms/${roomId}`, null, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  removeFavoriteRoom(roomId: number): Observable<ApiSuccess<void>> {
    return this.http
      .delete<ApiSuccess<void>>(`${this.API_BASE}/favorites/rooms/${roomId}`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  searchHostelRooms(hostelId: number, query: HostelRoomSearchQuery): Observable<ApiSuccess<PageData<Room>>> {
    const filters: FilterCriteria[] = [];

    const keyword = query.keyword?.trim();
    if (keyword) {
      filters.push({ field: 'keyword', operation: 'LIKE', value: keyword });
    }
    if (query.status) {
      filters.push({ field: 'status', operation: 'EQ', value: query.status });
    }

    const payload: SearchRequest = { filters, sorts: this.roomSearchSorts(query.sort) };
    const params = new HttpParams().set('page', query.page).set('size', query.size);

    return this.http
      .post<ApiSuccess<PageData<Room>>>(`${this.API_BASE}/rooms/hostel/${hostelId}/search`, payload, {
        ...this.jsonOptions,
        params
      })
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  private roomSearchSorts(sort?: RoomSearchSort): SortCriteria[] {
    const sorts: SortCriteria[] = [];

    switch (sort) {
      case 'price-asc':
        sorts.push({ field: 'price', direction: 'ASC' });
        break;
      case 'price-desc':
        sorts.push({ field: 'price', direction: 'DESC' });
        break;
      case 'area-asc':
        sorts.push({ field: 'area', direction: 'ASC' });
        break;
      case 'area-desc':
        sorts.push({ field: 'area', direction: 'DESC' });
        break;
      default:
        sorts.push({ field: 'createdAt', direction: 'DESC' });
        break;
    }
    sorts.push({ field: 'id', direction: 'DESC' });

    return sorts;
  }

  createRentalRequest(payload: CreateRentalRequest): Observable<ApiSuccess<RentalRequest>> {
    return this.http
      .post<ApiSuccess<RentalRequest>>(`${this.API_BASE}/rental-requests`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  rentalRequests(
    page: number,
    size: number,
    status?: RentalRequestStatus | '',
    roomId?: number | null,
    requestType?: RentalRequestType | ''
  ): Observable<ApiSuccess<PageData<RentalRequest>>> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (status) {
      params = params.set('status', status);
    }
    if (requestType) {
      params = params.set('type', requestType);
    }
    if (roomId) {
      params = params.set('roomId', roomId);
    }

    return this.http
      .get<ApiSuccess<PageData<RentalRequest>>>(`${this.API_BASE}/rental-requests`, { params })
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  updateRentalRequestStatus(
    requestId: number,
    status: RentalRequestDecision
  ): Observable<ApiSuccess<RentalRequest>> {
    return this.http
      .patch<ApiSuccess<RentalRequest>>(
        `${this.API_BASE}/rental-requests/${requestId}/status`,
        { status },
        this.jsonOptions
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  confirmRentalRequest(requestId: number): Observable<ApiSuccess<RentalRequest>> {
    return this.http
      .patch<ApiSuccess<RentalRequest>>(
        `${this.API_BASE}/rental-requests/${requestId}/confirm-rental`,
        {},
        this.jsonOptions
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  cancelRentalRequest(requestId: number): Observable<ApiSuccess<RentalRequest>> {
    return this.http
      .patch<ApiSuccess<RentalRequest>>(
        `${this.API_BASE}/rental-requests/${requestId}/cancel`,
        {},
        this.jsonOptions
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Số yêu cầu PENDING hiện tại: tổng và riêng yêu cầu trả trọ — badge điều hướng. */
  rentalRequestPendingSummary(): Observable<ApiSuccess<RentalRequestPendingSummary>> {
    return this.http
      .get<ApiSuccess<RentalRequestPendingSummary>>(
        `${this.API_BASE}/rental-requests/pending-summary`
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Số yêu cầu theo từng loại trong phạm vi đang xem (tab phân loại). */
  rentalRequestTypeSummary(
    status?: RentalRequestStatus | '',
    roomId?: number | null
  ): Observable<ApiSuccess<RentalRequestTypeSummary>> {
    let params = new HttpParams();
    if (status) {
      params = params.set('status', status);
    }
    if (roomId) {
      params = params.set('roomId', roomId);
    }

    return this.http
      .get<ApiSuccess<RentalRequestTypeSummary>>(
        `${this.API_BASE}/rental-requests/type-summary`,
        { params }
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Legacy read-tracking endpoint; badge PENDING không phụ thuộc trạng thái đã đọc. */
  markAllRentalRequestsRead(): Observable<ApiSuccess<number>> {
    return this.http
      .patch<ApiSuccess<number>>(
        `${this.API_BASE}/rental-requests/read-all`,
        {},
        this.jsonOptions
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  createContract(payload: CreateContractRequest): Observable<ApiSuccess<RentalContract>> {
    return this.http
      .post<ApiSuccess<RentalContract>>(`${this.API_BASE}/contracts`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  contractByRentalRequest(requestId: number): Observable<ApiSuccess<RentalContract>> {
    return this.http
      .get<ApiSuccess<RentalContract>>(
        `${this.API_BASE}/contracts/rental-requests/${requestId}`
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  updateContract(
    contractId: number,
    payload: UpdateContractRequest
  ): Observable<ApiSuccess<RentalContract>> {
    return this.http
      .patch<ApiSuccess<RentalContract>>(
        `${this.API_BASE}/contracts/${contractId}`,
        payload,
        this.jsonOptions
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  updateContractStatus(
    contractId: number,
    status: RentalContractStatus
  ): Observable<ApiSuccess<RentalContract>> {
    return this.http
      .patch<ApiSuccess<RentalContract>>(
        `${this.API_BASE}/contracts/${contractId}/status`,
        { status },
        this.jsonOptions
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /**
   * Lịch sử thuê của một phòng: hợp đồng đã kết thúc, có lọc từ khoá /
   * trạng thái / thời gian. `roomId` bắt buộc — luồng duy nhất là mở từ
   * hộp thoại "Lịch sử thuê" trên trang chi tiết phòng.
   */
  rentalHistory(query: RentalHistoryQuery): Observable<ApiSuccess<PageData<RentalContract>>> {
    let params = new HttpParams()
      .set('page', query.page)
      .set('size', query.size)
      .set('roomId', query.roomId);
    const keyword = query.keyword?.trim();
    if (keyword) {
      params = params.set('keyword', keyword);
    }
    if (query.status) {
      params = params.set('status', query.status);
    }
    if (query.fromDate) {
      params = params.set('fromDate', query.fromDate);
    }
    if (query.toDate) {
      params = params.set('toDate', query.toDate);
    }
    return this.http
      .get<ApiSuccess<PageData<RentalContract>>>(`${this.API_BASE}/contracts/history`, { params })
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /* ================= Đánh giá uy tín chủ trọ ================= */

  createReview(payload: CreateReviewPayload): Observable<ApiSuccess<Review>> {
    return this.http
      .post<ApiSuccess<Review>>(`${this.API_BASE}/reviews`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  updateReview(
    reviewId: number,
    payload: UpdateReviewPayload
  ): Observable<ApiSuccess<Review>> {
    return this.http
      .patch<ApiSuccess<Review>>(`${this.API_BASE}/reviews/${reviewId}`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  myReviews(page: number, size: number): Observable<ApiSuccess<PageData<Review>>> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http
      .get<ApiSuccess<PageData<Review>>>(`${this.API_BASE}/reviews/mine`, { params })
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  ownerReviews(
    ownerId: number,
    page: number,
    size: number
  ): Observable<ApiSuccess<PageData<Review>>> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http
      .get<ApiSuccess<PageData<Review>>>(`${this.API_BASE}/owners/${ownerId}/reviews`, { params })
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  ownerReviewSummary(ownerId: number): Observable<ApiSuccess<OwnerReviewSummary>> {
    return this.http
      .get<ApiSuccess<OwnerReviewSummary>>(
        `${this.API_BASE}/owners/${ownerId}/reviews/summary`
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  roomReviewSummary(roomId: number): Observable<ApiSuccess<RoomReviewSummary>> {
    return this.http
      .get<ApiSuccess<RoomReviewSummary>>(`${this.API_BASE}/reviews/rooms/${roomId}/summary`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  refreshRoomReviewSummary(roomId: number): Observable<ApiSuccess<RoomReviewSummary>> {
    return this.http
      .post<ApiSuccess<RoomReviewSummary>>(
        `${this.API_BASE}/reviews/rooms/${roomId}/summary/refresh`, {}
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  contractReviewEligibility(
    contractId: number
  ): Observable<ApiSuccess<ContractReviewEligibility>> {
    return this.http
      .get<ApiSuccess<ContractReviewEligibility>>(
        `${this.API_BASE}/contracts/${contractId}/review-eligibility`
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  reviewableContracts(): Observable<ApiSuccess<ContractReviewEligibility[]>> {
    return this.http
      .get<ApiSuccess<ContractReviewEligibility[]>>(`${this.API_BASE}/contracts/reviewable`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Hợp đồng ACTIVE của người thuê hiện tại — các phòng đang ở. */
  activeContracts(): Observable<ApiSuccess<RentalContract[]>> {
    return this.http
      .get<ApiSuccess<RentalContract[]>>(`${this.API_BASE}/contracts/active`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Toàn bộ hợp đồng thuê của người thuê — trang "Phòng của tôi". */
  myContracts(): Observable<ApiSuccess<RentalContract[]>> {
    return this.http
      .get<ApiSuccess<RentalContract[]>>(`${this.API_BASE}/contracts/my`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Mở (hoặc mở lại) hội thoại chat cho một tin đăng — chỉ người thuê. */
  createConversation(payload: CreateConversationPayload): Observable<ApiSuccess<Conversation>> {
    return this.http
      .post<ApiSuccess<Conversation>>(`${this.API_BASE}/chat/conversations`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Danh sách hội thoại của người dùng hiện tại (mới hoạt động trước). */
  conversations(page: number, size: number): Observable<ApiSuccess<PageData<Conversation>>> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http
      .get<ApiSuccess<PageData<Conversation>>>(`${this.API_BASE}/chat/conversations`, { params })
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Lịch sử tin nhắn của một hội thoại (mới nhất trước). */
  chatMessages(conversationId: number, page: number, size: number): Observable<ApiSuccess<PageData<ChatMessage>>> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http
      .get<ApiSuccess<PageData<ChatMessage>>>(`${this.API_BASE}/chat/conversations/${conversationId}/messages`, { params })
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Gửi một tin nhắn vào hội thoại. */
  sendChatMessage(conversationId: number, payload: SendMessagePayload): Observable<ApiSuccess<ChatMessage>> {
    return this.http
      .post<ApiSuccess<ChatMessage>>(
        `${this.API_BASE}/chat/conversations/${conversationId}/messages`,
        payload,
        this.jsonOptions
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Đánh dấu hội thoại đã đọc cho phía hiện tại. */
  markConversationRead(conversationId: number): Observable<ApiSuccess<Conversation>> {
    return this.http
      .patch<ApiSuccess<Conversation>>(
        `${this.API_BASE}/chat/conversations/${conversationId}/read`,
        {},
        this.jsonOptions
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Tổng số tin nhắn chưa đọc trên mọi hội thoại — badge mục "Tin nhắn" của menu. */
  chatUnreadCount(): Observable<ApiSuccess<number>> {
    return this.http
      .get<ApiSuccess<number>>(`${this.API_BASE}/chat/unread-count`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Danh sách thông báo của người dùng hiện tại, mới trước. */
  notifications(page: number, size: number): Observable<ApiSuccess<PageData<Notification>>> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http
      .get<ApiSuccess<PageData<Notification>>>(`${this.API_BASE}/notifications`, { params })
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Số thông báo chưa đọc — polling định kỳ để cập nhật badge không cần reload. */
  notificationUnreadCount(): Observable<ApiSuccess<number>> {
    return this.http
      .get<ApiSuccess<number>>(`${this.API_BASE}/notifications/unread-count`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Đánh dấu một thông báo đã đọc. */
  markNotificationRead(notificationId: number): Observable<ApiSuccess<Notification>> {
    return this.http
      .patch<ApiSuccess<Notification>>(
        `${this.API_BASE}/notifications/${notificationId}/read`,
        {},
        this.jsonOptions
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Đánh dấu tất cả thông báo đã đọc. */
  markAllNotificationsRead(): Observable<ApiSuccess<number>> {
    return this.http
      .patch<ApiSuccess<number>>(`${this.API_BASE}/notifications/read-all`, {}, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Thống kê toàn hệ thống — dashboard admin. Kỳ mặc định: tháng hiện tại. */
  adminStats(from?: string, to?: string): Observable<ApiSuccess<DashboardStats>> {
    return this.http
      .get<ApiSuccess<DashboardStats>>(`${this.API_BASE}/stats/admin`, {
        params: this.statsPeriodParams(from, to)
      })
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Lấy danh sách bài đăng cho Admin kèm lọc chủ trọ, nhà trọ, trạng thái */
  getAdminPosts(query: {
    page?: number;
    size?: number;
    ownerId?: number;
    hostelId?: number;
    status?: string;
    keyword?: string;
  }): Observable<ApiSuccess<PageData<AdminPost>>> {
    let params = new HttpParams();
    if (query.page != null) params = params.set('page', query.page);
    if (query.size != null) params = params.set('size', query.size);
    if (query.ownerId != null) params = params.set('ownerId', query.ownerId);
    if (query.hostelId != null) params = params.set('hostelId', query.hostelId);
    if (query.status) params = params.set('status', query.status);
    if (query.keyword) params = params.set('keyword', query.keyword);

    return this.http
      .get<ApiSuccess<PageData<AdminPost>>>(`${this.API_BASE}/posts/admin`, { params })
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Cập nhật trạng thái bài đăng bởi Admin (PUBLISHED, HIDDEN, REJECTED) */
  updateAdminPostStatus(postId: number, status: string): Observable<ApiSuccess<AdminPost>> {
    return this.http
      .patch<ApiSuccess<AdminPost>>(`${this.API_BASE}/posts/admin/${postId}/status`, { status }, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Admin duyệt bài đăng đang chờ → công khai trên sàn. */
  approveAdminPost(postId: number): Observable<ApiSuccess<AdminPost>> {
    return this.http
      .patch<ApiSuccess<AdminPost>>(`${this.API_BASE}/posts/admin/${postId}/approve`, {}, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Admin từ chối bài đăng → không công khai. */
  rejectAdminPost(postId: number): Observable<ApiSuccess<AdminPost>> {
    return this.http
      .patch<ApiSuccess<AdminPost>>(`${this.API_BASE}/posts/admin/${postId}/reject`, {}, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Danh sách chủ trọ có bài đăng cho Admin lọc */
  getAdminPostOwners(): Observable<ApiSuccess<AdminPostOwnerOption[]>> {
    return this.http
      .get<ApiSuccess<AdminPostOwnerOption[]>>(`${this.API_BASE}/posts/admin/owners`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Danh sách khu trọ cho Admin lọc (có thể kèm theo ownerId) */
  getAdminPostHostels(ownerId?: number): Observable<ApiSuccess<AdminPostHostelOption[]>> {
    let params = new HttpParams();
    if (ownerId != null) params = params.set('ownerId', ownerId);
    return this.http
      .get<ApiSuccess<AdminPostHostelOption[]>>(`${this.API_BASE}/posts/admin/hostels`, { params })
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Thống kê của riêng chủ trọ — dashboard owner. Kỳ mặc định: tháng hiện tại. */
  ownerStats(from?: string, to?: string): Observable<ApiSuccess<OwnerStats>> {
    return this.http
      .get<ApiSuccess<OwnerStats>>(`${this.API_BASE}/stats/owner`, {
        params: this.statsPeriodParams(from, to)
      })
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  private statsPeriodParams(from?: string, to?: string): HttpParams {
    let params = new HttpParams();
    if (from) params = params.set('from', from);
    if (to) params = params.set('to', to);
    return params;
  }

  /**
   * Tìm phòng bằng ngôn ngữ tự nhiên (chatbot AI riêng, không phải chat chủ trọ–người thuê).
   * Backend trích xuất tiêu chí, tìm trong DB thật và trả về danh sách phòng kèm phản hồi.
   */
  aiRoomSearch(payload: AiRoomSearchRequest): Observable<ApiSuccess<AiRoomSearchResponse>> {
    return this.http
      .post<ApiSuccess<AiRoomSearchResponse>>(`${this.API_BASE}/ai/room-search`, payload, this.jsonOptions)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Tuỳ chọn cho giao diện AI Search: tiện ích có thật, cách sắp xếp và câu mẫu. */
  aiSearchOptions(): Observable<ApiSuccess<AiSearchOptions>> {
    return this.http
      .get<ApiSuccess<AiSearchOptions>>(`${this.API_BASE}/ai/room-search/options`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  /** Tái tạo chỉ mục tìm kiếm phòng AI (dành cho Admin). */
  reindexAiSearch(): Observable<ApiSuccess<number>> {
    return this.http
      .post<ApiSuccess<number>>(`${this.API_BASE}/ai/room-search/reindex`, {}, this.jsonOptions)
      .pipe(timeout(60000));
  }

  aiSearchHistory(page: number, size: number): Observable<ApiSuccess<PageData<AiSearchConversationSummary>>> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http
      .get<ApiSuccess<PageData<AiSearchConversationSummary>>>(`${this.API_BASE}/ai/room-search/history`, { params })
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  aiSearchConversationHistory(conversationId: number): Observable<ApiSuccess<AiSearchConversationHistory>> {
    return this.http
      .get<ApiSuccess<AiSearchConversationHistory>>(
        `${this.API_BASE}/ai/room-search/history/${conversationId}`
      )
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }

  deleteAiSearchHistory(): Observable<ApiSuccess<void>> {
    return this.http
      .delete<ApiSuccess<void>>(`${this.API_BASE}/ai/room-search/history`)
      .pipe(timeout(this.REQUEST_TIMEOUT_MS));
  }
}
