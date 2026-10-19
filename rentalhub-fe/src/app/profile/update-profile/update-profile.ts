import { ChangeDetectorRef, Component, OnDestroy, OnInit, ViewChild } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';

import { AvatarComponent } from '../../components/avatar/avatar';
import { DropdownComponent, DropdownOption } from '../../components/dropdown/dropdown';
import { OtpVerifyComponent } from '../../components/otp-verify/otp-verify';
import { ApiError, UserProfile } from '../../models/auth.model';
import { EmailChangeChallenge, PatchProfileRequest, UserProfileDetail } from '../../models/user.model';
import { AuthService } from '../../services/auth.service';
import { HttpService } from '../../services/http-service';
import { findAddressByName, joinAddress, parseAddress } from '../../utils/address/address';
import { AddressDistrict, AddressProvince, AddressWard } from '../../utils/address/address.model';
import { AddressService } from '../../utils/address/address.service';
import { formatDate } from '../../utils/display/date-format';
import { roleLabelOf } from '../../utils/display/user-display';
import { ResendCooldown } from '../../utils/form/resend-cooldown';
import { isValidEmail, isValidPhone } from '../../utils/form/validators';
import { describeLoadError, sessionErrorMessage } from '../../utils/http/api-error';

type UpdateStep = 'form' | 'otp';

@Component({
  selector: 'app-update-profile',
  imports: [FormsModule, RouterLink, AvatarComponent, DropdownComponent, OtpVerifyComponent],
  templateUrl: './update-profile.html',
  styleUrl: './update-profile.css'
})
export class UpdateProfileComponent implements OnInit, OnDestroy {
  private static readonly RESEND_COOLDOWN_SECONDS = 45;
  private static readonly ADDRESS_LOAD_ERROR =
    'Không tải được danh mục địa chỉ. Bạn vẫn có thể lưu các thay đổi khác.';

  step: UpdateStep = 'form';
  sessionUser: UserProfile | null = null;
  profile: UserProfileDetail | null = null;

  loading = false;
  saving = false;

  loadError = '';
  errorMessage = '';
  infoMessage = '';
  fieldErrors: Record<string, string> = {};

  roleLabel = '';
  createdLabel = '';

  form = {
    fullName: '',
    email: '',
    phone: '',
    addressStreet: '',
    addressWard: '',
    addressDistrict: '',
    addressProvince: ''
  };

  provinces: AddressProvince[] = [];
  districts: AddressDistrict[] = [];
  wards: AddressWard[] = [];

  provincesLoading = false;
  districtsLoading = false;
  wardsLoading = false;
  addressError = '';

  @ViewChild(OtpVerifyComponent) private otpPanel?: OtpVerifyComponent;
  private readonly cooldown = new ResendCooldown(
    UpdateProfileComponent.RESEND_COOLDOWN_SECONDS,
    () => this.cdr.markForCheck()
  );
  tempToken = '';
  pendingEmail = '';
  otpError = '';
  otpNotice = '';
  sessionDead = false;
  private otherFieldsSaved = false;

  constructor(
    private auth: AuthService,
    private http: HttpService,
    private addressService: AddressService,
    private router: Router,
    private cdr: ChangeDetectorRef
  ) {}

  get resendCooldown(): number {
    return this.cooldown.seconds;
  }

  ngOnInit(): void {
    this.sessionUser = this.auth.getSession()?.user ?? null;

    if (!this.sessionUser) {
      void this.router.navigate(['/auth/login']);
      return;
    }

    this.roleLabel = roleLabelOf(this.sessionUser.role);

    this.loadProfile();
    this.loadProvinces();
  }

  ngOnDestroy(): void {
    this.cooldown.stop();
  }

  loadProfile(): void {
    if (this.loading) return;

    this.loading = true;
    this.loadError = '';
    this.errorMessage = '';
    this.fieldErrors = {};

    this.http.myProfile().subscribe({
      next: (res) => {
        this.loading = false;

        if (!res.data) {
          this.loadError = 'Máy chủ không trả về thông tin cá nhân. Vui lòng thử lại.';
          this.cdr.markForCheck();
          return;
        }

        this.applyProfile(res.data);
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.loading = false;
        this.loadError = describeLoadError(err, 'Có lỗi xảy ra khi tải thông tin cá nhân.');
        this.cdr.markForCheck();
      }
    });
  }

  cancel(): void {
    if (this.saving) return;
    void this.router.navigate(['/profile']);
  }

  submit(): void {
    if (this.loading || this.saving || !this.profile) return;

    this.errorMessage = '';
    this.infoMessage = '';
    this.fieldErrors = {};

    if (!this.validateForm()) return;

    const payload = this.buildPatchPayload();
    if (Object.keys(payload).length === 0) {
      this.infoMessage = 'Bạn chưa thay đổi thông tin nào để lưu.';
      return;
    }

    this.saving = true;
    this.http.updateMyProfile(payload).subscribe({
      next: (res) => {
        this.saving = false;

        const data = res.data;
        if (data?.profile) {
          this.applyProfile(data.profile);
          this.syncSessionUser(data.profile);
        }

        if (data?.emailChange) {
          this.otherFieldsSaved = Object.keys(payload).some((key) => key !== 'email');
          this.openOtpStep(data.emailChange);
          this.cdr.markForCheck();
          return;
        }

        void this.router.navigate(['/profile'], { queryParams: { updated: 1 } });
      },
      error: (err: HttpErrorResponse) => {
        this.saving = false;
        this.handleSaveError(err);
        this.cdr.markForCheck();
      }
    });
  }

  verifyOtp(otpCode: string): void {
    if (this.saving) return;

    this.saving = true;
    this.otpError = '';
    this.otpNotice = '';

    this.http.verifyEmailChange({ tempToken: this.tempToken, otpCode }).subscribe({
      next: (res) => {
        this.saving = false;
        this.cooldown.stop();
        this.otherFieldsSaved = false;
        if (res.data) this.syncSessionUser(res.data);
        void this.router.navigate(['/profile'], { queryParams: { updated: 1 } });
      },
      error: (err: HttpErrorResponse) => {
        this.saving = false;
        this.handleVerifyError(err);
        this.cdr.markForCheck();
      }
    });
  }

  backToForm(): void {
    this.cooldown.stop();
    this.step = 'form';
    this.otpError = '';
    this.otpNotice = '';
    this.sessionDead = false;
    this.infoMessage = this.otherFieldsSaved
      ? 'Các thay đổi khác đã được lưu. Email mới chưa được xác thực nên chưa cập nhật.'
      : 'Email mới chưa được xác thực nên chưa cập nhật. Bạn có thể thực hiện lại.';
    this.loadProfile();
  }

  resendOtp(): void {
    if (this.saving || this.cooldown.active || this.sessionDead) return;

    this.saving = true;
    this.otpError = '';
    this.otpNotice = '';

    this.http.resendEmailChangeOtp({ email: this.pendingEmail }).subscribe({
      next: (res) => {
        this.saving = false;
        this.tempToken = res.data?.tempToken ?? this.tempToken;
        this.otpNotice = 'Mã xác thực mới đã được gửi đến email mới của bạn.';
        this.cooldown.start();
        this.otpPanel?.clearInput(true);
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.saving = false;
        this.handleResendError(err);
        this.cdr.markForCheck();
      }
    });
  }

  get addressProvincePlaceholder(): string {
    return this.provincesLoading ? 'Đang tải danh sách...' : 'Chọn Tỉnh/Thành phố';
  }

  get addressDistrictPlaceholder(): string {
    if (this.districtsLoading) return 'Đang tải danh sách...';
    if (!this.form.addressProvince) return 'Chọn Tỉnh/Thành phố trước';
    return 'Chọn Quận/Huyện';
  }

  get addressWardPlaceholder(): string {
    if (this.wardsLoading) return 'Đang tải danh sách...';
    if (!this.form.addressDistrict) return 'Chọn Quận/Huyện trước';
    return 'Chọn Phường/Xã';
  }

  /** Giá trị cũ (hoặc không khớp danh mục) được hiển thị như một lựa chọn riêng, không làm mất dữ liệu. */
  get unmatchedProvince(): boolean {
    return !!this.form.addressProvince.trim() && !findAddressByName(this.provinces, this.form.addressProvince);
  }

  get unmatchedDistrict(): boolean {
    return !!this.form.addressDistrict.trim() && !findAddressByName(this.districts, this.form.addressDistrict);
  }

  get unmatchedWard(): boolean {
    return !!this.form.addressWard.trim() && !findAddressByName(this.wards, this.form.addressWard);
  }

  get provinceOptions(): DropdownOption[] {
    const options: DropdownOption[] = [{ value: '', label: this.addressProvincePlaceholder }];

    if (this.unmatchedProvince) {
      options.push({ value: this.form.addressProvince, label: this.form.addressProvince });
    }

    for (const province of this.provinces) {
      options.push({ value: province.name, label: province.name });
    }

    return options;
  }

  get districtOptions(): DropdownOption[] {
    const options: DropdownOption[] = [{ value: '', label: this.addressDistrictPlaceholder }];

    if (this.unmatchedDistrict) {
      options.push({ value: this.form.addressDistrict, label: this.form.addressDistrict });
    }

    for (const district of this.districts) {
      options.push({ value: district.name, label: district.name });
    }

    return options;
  }

  get wardOptions(): DropdownOption[] {
    const options: DropdownOption[] = [{ value: '', label: this.addressWardPlaceholder }];

    if (this.unmatchedWard) {
      options.push({ value: this.form.addressWard, label: this.form.addressWard });
    }

    for (const ward of this.wards) {
      options.push({ value: ward.name, label: ward.name });
    }

    return options;
  }

  loadProvinces(): void {
    if (this.provincesLoading || this.provinces.length > 0) return;

    this.provincesLoading = true;
    this.addressError = '';

    this.addressService.getProvinces().subscribe({
      next: (provinces) => {
        this.provinces = provinces;
        this.provincesLoading = false;
        this.syncAddressSelection();
        this.cdr.markForCheck();
      },
      error: () => {
        this.provincesLoading = false;
        this.addressError = UpdateProfileComponent.ADDRESS_LOAD_ERROR;
        this.cdr.markForCheck();
      }
    });
  }

  retryAddressLoad(): void {
    if (this.saving) return;

    if (this.provinces.length === 0) {
      this.loadProvinces();
      return;
    }

    this.addressError = '';
    this.syncAddressSelection();
  }

  onProvinceChange(): void {
    this.form.addressDistrict = '';
    this.form.addressWard = '';
    this.districts = [];
    this.wards = [];

    const province = findAddressByName(this.provinces, this.form.addressProvince);
    if (!province) {
      this.districtsLoading = false;
      return;
    }

    this.form.addressProvince = province.name;
    this.loadDistricts(province.code);
  }

  onDistrictChange(): void {
    this.form.addressWard = '';
    this.wards = [];

    const district = findAddressByName(this.districts, this.form.addressDistrict);
    if (!district) {
      this.wardsLoading = false;
      return;
    }

    this.form.addressDistrict = district.name;
    this.loadWards(district.code);
  }

  onProvinceSelect(name: string): void {
    this.form.addressProvince = name;
    this.onProvinceChange();
  }

  onDistrictSelect(name: string): void {
    this.form.addressDistrict = name;
    this.onDistrictChange();
  }

  private loadDistricts(provinceCode: number, afterLoad?: (districts: AddressDistrict[]) => void): void {
    this.districtsLoading = true;

    this.addressService.getDistricts(provinceCode).subscribe({
      next: (districts) => {
        if (!this.isCurrentProvince(provinceCode)) {
          this.cdr.markForCheck();
          return;
        }
        this.districts = districts;
        this.districtsLoading = false;
        this.addressError = '';
        afterLoad?.(districts);
        this.cdr.markForCheck();
      },
      error: () => {
        if (!this.isCurrentProvince(provinceCode)) {
          this.cdr.markForCheck();
          return;
        }
        this.districtsLoading = false;
        this.addressError = UpdateProfileComponent.ADDRESS_LOAD_ERROR;
        this.cdr.markForCheck();
      }
    });
  }

  private loadWards(districtCode: number, afterLoad?: (wards: AddressWard[]) => void): void {
    this.wardsLoading = true;

    this.addressService.getWards(districtCode).subscribe({
      next: (wards) => {
        if (!this.isCurrentDistrict(districtCode)) {
          this.cdr.markForCheck();
          return;
        }
        this.wards = wards;
        this.wardsLoading = false;
        this.addressError = '';
        afterLoad?.(wards);
        this.cdr.markForCheck();
      },
      error: () => {
        if (!this.isCurrentDistrict(districtCode)) {
          this.cdr.markForCheck();
          return;
        }
        this.wardsLoading = false;
        this.addressError = UpdateProfileComponent.ADDRESS_LOAD_ERROR;
        this.cdr.markForCheck();
      }
    });
  }

  private isCurrentProvince(provinceCode: number): boolean {
    return findAddressByName(this.provinces, this.form.addressProvince)?.code === provinceCode;
  }

  private isCurrentDistrict(districtCode: number): boolean {
    return findAddressByName(this.districts, this.form.addressDistrict)?.code === districtCode;
  }

  /** Khớp địa chỉ đã lưu vào các dropdown sau khi có đủ thông tin cá nhân + danh mục tỉnh. */
  private syncAddressSelection(): void {
    if (!this.profile || this.provinces.length === 0 || !this.form.addressProvince.trim()) return;

    const province = findAddressByName(this.provinces, this.form.addressProvince);
    if (!province) return;

    this.form.addressProvince = province.name;
    this.loadDistricts(province.code, (districts) => {
      const district = findAddressByName(districts, this.form.addressDistrict);
      if (!district) return;

      this.form.addressDistrict = district.name;
      this.loadWards(district.code);
    });
  }

  private applyProfile(profile: UserProfileDetail): void {
    const address = parseAddress(profile.address);

    this.profile = profile;
    this.form = {
      fullName: profile.fullName ?? '',
      email: profile.email ?? '',
      phone: profile.phone ?? '',
      addressStreet: address.street,
      addressWard: address.ward,
      addressDistrict: address.district,
      addressProvince: address.province
    };
    this.roleLabel = roleLabelOf(profile.role);
    this.createdLabel = formatDate(profile.createdAt);

    this.syncAddressSelection();
  }

  private openOtpStep(challenge: EmailChangeChallenge): void {
    this.step = 'otp';
    this.tempToken = challenge.tempToken;
    this.pendingEmail = challenge.pendingEmail;
    this.otpError = '';
    this.otpNotice = '';
    this.sessionDead = false;
    this.infoMessage = '';
    this.cooldown.start();
  }

  private validateForm(): boolean {
    const errors: Record<string, string> = {};
    const fullName = this.form.fullName.trim();
    const email = this.form.email.trim();
    const phone = this.form.phone.trim();
    const address = joinAddress(this.addressParts());

    if (!fullName) errors['fullName'] = 'Vui lòng nhập họ và tên';
    else if (fullName.length > 150) errors['fullName'] = 'Họ và tên không được vượt quá 150 ký tự';

    if (!email) errors['email'] = 'Vui lòng nhập email';
    else if (!isValidEmail(email)) errors['email'] = 'Email không đúng định dạng';
    else if (email.length > 254) errors['email'] = 'Email không được vượt quá 254 ký tự';

    if (phone && !isValidPhone(phone)) errors['phone'] = 'Số điện thoại phải gồm 10 đến 15 chữ số';

    if (address.length > 500) errors['address'] = 'Địa chỉ không được vượt quá 500 ký tự';

    this.fieldErrors = errors;
    return Object.keys(errors).length === 0;
  }

  private buildPatchPayload(): PatchProfileRequest {
    const payload: PatchProfileRequest = {};
    const profile = this.profile;
    if (!profile) return payload;

    const fullName = this.form.fullName.trim();
    const email = this.form.email.trim();
    const phone = this.form.phone.trim();
    const address = joinAddress(this.addressParts());

    if (fullName !== (profile.fullName ?? '')) payload.fullName = fullName;
    if (email !== (profile.email ?? '')) payload.email = email;
    if (phone !== (profile.phone ?? '')) payload.phone = phone;
    if (address !== (profile.address ?? '')) payload.address = address;
    return payload;
  }

  private addressParts() {
    return {
      street: this.form.addressStreet,
      ward: this.form.addressWard,
      district: this.form.addressDistrict,
      province: this.form.addressProvince
    };
  }

  private handleSaveError(err: HttpErrorResponse): void {
    if ((err.name as string) === 'TimeoutError') {
      this.errorMessage = 'Máy chủ không phản hồi. Vui lòng kiểm tra backend rồi thử lại.';
      return;
    }

    const body = err.error as ApiError | undefined;

    switch (body?.errorCode) {
      case 'VALIDATION_FAILED':
        for (const detail of body?.details ?? []) {
          this.fieldErrors[detail.field] = detail.message;
        }
        if (!body?.details?.length) {
          this.errorMessage = body?.message ?? 'Dữ liệu đầu vào không hợp lệ';
        }
        break;
      case 'AUTH_EMAIL_EXISTS':
        this.fieldErrors['email'] = body?.message ?? 'Email đã được sử dụng';
        break;
      case 'AUTH_PHONE_EXISTS':
        this.fieldErrors['phone'] = body?.message ?? 'Số điện thoại đã được sử dụng';
        break;
      case 'AUTH_EMAIL_UNDELIVERABLE':
        this.fieldErrors['email'] =
          body?.message ?? 'Email không tồn tại hoặc không thể nhận thư. Vui lòng kiểm tra lại địa chỉ email.';
        break;
      case 'AUTH_EMAIL_SEND_FAILED':
      case 'AUTH_OTP_GENERATION_FAILED':
        this.errorMessage = body?.message ?? 'Không gửi được email xác thực. Vui lòng thử lại sau.';
        break;
      default:
        this.errorMessage = sessionErrorMessage(body) ?? body?.message ?? 'Có lỗi xảy ra khi cập nhật hồ sơ.';
    }
  }

  private handleVerifyError(err: HttpErrorResponse): void {
    if ((err.name as string) === 'TimeoutError') {
      this.otpError = 'Máy chủ không phản hồi. Vui lòng thử lại sau.';
      return;
    }

    const body = err.error as ApiError | undefined;
    const sessionMessage = sessionErrorMessage(body);
    if (sessionMessage) {
      this.otpError = sessionMessage;
      this.sessionDead = true;
      this.cooldown.stop();
      return;
    }

    switch (body?.errorCode) {
      case 'AUTH_OTP_INCORRECT':
        this.otpError = body?.message ?? 'Mã xác thực không đúng. Vui lòng thử lại.';
        this.otpPanel?.clearInput(true);
        break;
      case 'AUTH_OTP_EXPIRED':
        this.otpError = body?.message ?? 'Mã xác thực đã hết hạn.';
        this.otpNotice = 'Bạn có thể bấm "Gửi lại" để nhận mã mới.';
        this.cooldown.stop();
        break;
      case 'AUTH_OTP_MAX_ATTEMPTS':
      case 'AUTH_OTP_SESSION_INVALID':
        this.otpError = body?.message ?? 'Phiên xác thực đã hết hiệu lực. Vui lòng thực hiện lại thao tác đổi email.';
        this.sessionDead = true;
        this.cooldown.stop();
        break;
      case 'AUTH_EMAIL_EXISTS':
        this.otpError = body?.message ?? 'Email đã được sử dụng bởi tài khoản khác.';
        this.sessionDead = true;
        this.cooldown.stop();
        break;
      case 'VALIDATION_FAILED':
        this.otpError =
          (body?.details ?? []).map((detail) => detail.message).join(' ') ||
          body?.message ||
          'Dữ liệu không hợp lệ';
        break;
      default:
        this.otpError = body?.message ?? 'Có lỗi xảy ra, vui lòng thử lại';
    }
  }

  private handleResendError(err: HttpErrorResponse): void {
    if ((err.name as string) === 'TimeoutError') {
      this.otpError = 'Máy chủ không phản hồi. Vui lòng thử lại sau.';
      return;
    }

    const body = err.error as ApiError | undefined;

    switch (body?.errorCode) {
      case 'AUTH_OTP_SESSION_NOT_FOUND':
        this.otpError = body?.message ?? 'Không tìm thấy phiên đổi email. Vui lòng thực hiện lại thao tác đổi email.';
        this.sessionDead = true;
        this.cooldown.stop();
        break;
      case 'AUTH_EMAIL_SEND_FAILED':
      case 'AUTH_OTP_GENERATION_FAILED':
        this.otpError = body?.message ?? 'Không gửi được email xác thực. Vui lòng thử lại sau.';
        break;
      default:
        this.otpError = sessionErrorMessage(body) ?? body?.message ?? 'Có lỗi xảy ra, vui lòng thử lại';
    }
  }

  /** Cập nhật lại user trong phiên để topbar hiển thị đúng thông tin sau khi lưu. */
  private syncSessionUser(profile: UserProfileDetail): void {
    this.auth.updateSessionUser({
      accountId: profile.accountId,
      userId: profile.userId,
      username: profile.username,
      email: profile.email,
      fullName: profile.fullName,
      role: profile.role,
      avatarUrl: profile.avatarUrl
    });
  }
}
