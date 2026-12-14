import { ChangeDetectorRef, Component, OnDestroy } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';

import { AddressFieldsComponent } from '../../components/address-fields/address-fields';
import { LocationMapComponent } from '../../components/location-map/location-map';
import { ApiError } from '../../models/auth.model';
import { CreateHostelRequest } from '../../models/hostel.model';
import type { SelectedLocation } from '../../models/location.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { AddressParts } from '../../utils/address/address';
import { OriginNavigationService } from '../../utils/navigation/origin-navigation.service';
import { sessionErrorMessage } from '../../utils/http/api-error';
import { reverseGeocodeAddress } from '../../utils/map/reverse-geocode';

@Component({
  selector: 'app-create-hostel',
  imports: [
    FormsModule,
    RouterLink,
    AddressFieldsComponent,
    LocationMapComponent
  ],
  templateUrl: './create-hostel.html',
  styleUrl: './create-hostel.css'
})
export class CreateHostelComponent implements OnDestroy {
  form = {
    name: '',
    addressStreet: '',
    addressWard: '',
    addressProvince: '',
    latitude: null as number | null,
    longitude: null as number | null,
    description: ''
  };

  fieldErrors: Record<string, string> = {};
  errorMessage = '';
  saving = false;
  formAddress = '';
  mapGeocodeAddress = '';
  addressResolving = false;
  mapAddressError = '';

  private reverseGeocodeController: AbortController | null = null;
  private reverseGeocodeSerial = 0;
  private pendingAddressResolution: Promise<void> | null = null;

  constructor(
    private http: HttpService,
    private cdr: ChangeDetectorRef,
    private router: Router,
    private originNav: OriginNavigationService,
    private toast: ToastService
  ) {}

  /**
   * "Mở từ đâu → đóng quay về đó": back/huỷ về trang đã mở form tạo nhà trọ
   * (mặc định là danh sách nhà trọ nếu truy cập trực tiếp).
   */
  get backLink(): string {
    return this.originNav.peekOrigin() ?? '/owner/hostels';
  }

  ngOnDestroy(): void {
    this.reverseGeocodeController?.abort();
  }

  get addressErrors(): string[] {
    const errors = ['address', 'province', 'ward', 'latitude', 'longitude', 'coordinatePairValid']
      .map((field) => this.fieldErrors[field])
      .filter((message): message is string => !!message);

    if (this.mapAddressError) {
      errors.unshift(this.mapAddressError);
    }

    return errors;
  }

  async submit(): Promise<void> {
    if (this.saving) return;

    this.errorMessage = '';
    this.fieldErrors = {};
    this.saving = true;

    // Ghim bản đồ là nguồn xác nhận vị trí: chờ reverse geocode xong để
    // địa chỉ gửi lên API không bị lệch so với tọa độ người dùng vừa chọn.
    if (this.pendingAddressResolution) {
      await this.pendingAddressResolution;
    }

    if (this.mapAddressError) {
      this.saving = false;
      this.cdr.markForCheck();
      return;
    }

    if (!this.validateForm()) {
      this.saving = false;
      this.cdr.markForCheck();
      return;
    }

    const payload: CreateHostelRequest = {
      name: this.form.name.trim(),
      address: this.form.addressStreet.trim(),
      province: this.form.addressProvince.trim(),
      ward: this.form.addressWard.trim() || undefined,
      latitude: this.form.latitude,
      longitude: this.form.longitude,
      description: this.form.description.trim() || undefined
    };

    this.saving = true;
    this.http.createHostel(payload).subscribe({
      next: (res) => {
        this.saving = false;

        if (!res.data) {
          this.errorMessage = 'Máy chủ không trả về thông tin nhà trọ.';
          this.cdr.markForCheck();
          return;
        }

        this.toast.show('Đã tạo nhà trọ thành công.');
        // Tạo xong quay về danh sách nhà trọ thay vì màn hình xác nhận.
        void this.router.navigate(['/owner/hostels']);
      },
      error: (err: HttpErrorResponse) => {
        this.saving = false;
        this.handleSubmitError(err);
        this.cdr.markForCheck();
      }
    });
  }

  onAddressChange(parts: AddressParts): void {
    const previous = this.form;

    if (previous.addressProvince !== parts.province) {
      this.clearFieldError('province');
      this.clearFieldError('ward');
    }

    if (previous.addressWard !== parts.ward) {
      this.clearFieldError('ward');
    }

    if (previous.addressStreet !== parts.street) {
      this.clearFieldError('address');
    }

    this.form.addressStreet = parts.street;
    this.form.addressWard = parts.ward;
    this.form.addressProvince = parts.province;
    this.formAddress = this.toAddressString(parts);
  }

  /** Chỉ khi người dùng sửa địa chỉ mới để bản đồ tự geocode lại. */
  onUserAddressChange(parts: AddressParts): void {
    this.mapGeocodeAddress = this.toAddressString(parts);
  }

  onFormLocationChange(location: SelectedLocation | null): void {
    this.form.latitude = location?.latitude ?? null;
    this.form.longitude = location?.longitude ?? null;

    if (!location) {
      this.cancelPendingAddressResolution();
      return;
    }

    this.clearFieldError('latitude');
    this.clearFieldError('longitude');
    this.clearFieldError('coordinatePairValid');

    // Vị trí do người dùng chọn/kéo ghim là nguồn xác nhận mới nhất:
    // lấy địa chỉ thực tế tại tọa độ đó thay vì giữ địa chỉ cũ đã nhập.
    if (location.source !== 'address') {
      this.startAddressResolution(location);
    } else {
      this.cancelPendingAddressResolution();
    }
  }

  clearFieldError(field: string): void {
    if (!this.fieldErrors[field]) return;

    const next = { ...this.fieldErrors };
    delete next[field];
    this.fieldErrors = next;
  }

  /** Áp dụng địa chỉ lấy từ ghim bản đồ vào form tạo nhà trọ. */
  private async applyAddressFromCoordinates(location: SelectedLocation): Promise<void> {
    const rawAddress = await this.resolveAddressFromCoordinates(location.latitude, location.longitude);

    const coordinatesStillCurrent =
      this.form.latitude === location.latitude && this.form.longitude === location.longitude;
    if (!coordinatesStillCurrent) return;

    if (!rawAddress) {
      this.mapAddressError =
        'Không xác định được địa chỉ tại vị trí đã chọn trên bản đồ. Vui lòng thử lại hoặc chọn vị trí khác.';
      this.cdr.markForCheck();
      return;
    }

    if (
      this.form.latitude !== location.latitude ||
      this.form.longitude !== location.longitude
    ) {
      return;
    }

    // Chỉ lấy số nhà/tên đường tại vị trí ghim. Phường/xã và tỉnh/thành trên
    // form là lựa chọn chuẩn MỚI của người dùng — tuyệt đối không để dữ liệu
    // hành chính cũ từ API bản đồ ghi đè làm lệch dropdown/lưu DB.
    this.mapAddressError = '';
    if (rawAddress.street.trim()) {
      this.form.addressStreet = rawAddress.street.trim();
    }
    this.formAddress = this.toAddressString({
      street: this.form.addressStreet,
      ward: this.form.addressWard,
      district: '',
      province: this.form.addressProvince
    });

    this.clearFieldError('address');
    this.cdr.markForCheck();
  }

  private startAddressResolution(location: SelectedLocation): void {
    this.mapAddressError = '';
    this.addressResolving = true;

    const task = this.applyAddressFromCoordinates(location).finally(() => {
      if (this.pendingAddressResolution === task) {
        this.pendingAddressResolution = null;
        this.addressResolving = false;
        this.cdr.markForCheck();
      }
    });

    this.pendingAddressResolution = task;
  }

  private cancelPendingAddressResolution(): void {
    this.cancelReverseGeocode();
    this.pendingAddressResolution = null;
    this.addressResolving = false;
    this.mapAddressError = '';
  }

  private async resolveAddressFromCoordinates(
    latitude: number,
    longitude: number
  ): Promise<AddressParts | null> {
    this.reverseGeocodeController?.abort();

    const controller = new AbortController();
    this.reverseGeocodeController = controller;
    const serial = ++this.reverseGeocodeSerial;
    const timeout = window.setTimeout(() => controller.abort(), 8000);

    try {
      const address = await reverseGeocodeAddress(latitude, longitude, controller.signal);
      return serial === this.reverseGeocodeSerial ? address : null;
    } catch {
      return null;
    } finally {
      window.clearTimeout(timeout);
      if (this.reverseGeocodeController === controller) {
        this.reverseGeocodeController = null;
      }
    }
  }

  private cancelReverseGeocode(): void {
    this.reverseGeocodeController?.abort();
    this.reverseGeocodeController = null;
    this.reverseGeocodeSerial++;
  }

  private toAddressString(parts: AddressParts): string {
    return [parts.street, parts.ward, parts.province]
      .map((part) => part.trim())
      .filter(Boolean)
      .join(', ');
  }

  private validateForm(): boolean {
    const errors: Record<string, string> = {};
    const name = this.form.name.trim();
    const street = this.form.addressStreet.trim();
    const ward = this.form.addressWard.trim();
    const province = this.form.addressProvince.trim();
    const description = this.form.description.trim();

    if (!name) errors['name'] = 'Vui lòng nhập tên nhà trọ';
    else if (name.length > 150) errors['name'] = 'Tên nhà trọ tối đa 150 ký tự';

    if (!street) errors['address'] = 'Vui lòng nhập số nhà, tên đường';
    else if (street.length > 500) errors['address'] = 'Địa chỉ tối đa 500 ký tự';

    if (ward.length > 100) errors['ward'] = 'Phường/xã tối đa 100 ký tự';

    if (!province) errors['province'] = 'Vui lòng chọn tỉnh/thành phố';
    else if (province.length > 100) errors['province'] = 'Tỉnh/thành phố tối đa 100 ký tự';

    if (description.length > 2000) errors['description'] = 'Mô tả tối đa 2000 ký tự';

    this.fieldErrors = errors;
    return Object.keys(errors).length === 0;
  }

  private handleSubmitError(err: HttpErrorResponse): void {
    if ((err.name as string) === 'TimeoutError') {
      this.errorMessage = 'Máy chủ không phản hồi.';
      return;
    }

    const body = err.error as ApiError | undefined;

    switch (body?.errorCode) {
      case 'VALIDATION_FAILED':
        for (const detail of body?.details ?? []) {
          this.fieldErrors[detail.field] = detail.message;
        }
        if (!body?.details?.length) {
          this.errorMessage = body?.message ?? 'Dữ liệu không hợp lệ';
        }
        break;
      case 'USER_NOT_FOUND':
        this.errorMessage = body?.message ?? 'Không tìm thấy chủ nhà trọ.';
        break;
      case 'AUTH_FORBIDDEN':
        this.errorMessage = body?.message ?? 'Bạn không có quyền tạo nhà trọ.';
        break;
      default:
        this.errorMessage =
          sessionErrorMessage(body) ?? body?.message ?? 'Có lỗi xảy ra, vui lòng thử lại';
    }
  }
}
