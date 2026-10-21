import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';

import { AddressFieldsComponent } from '../../components/address-fields/address-fields';
import { LocationMapComponent } from '../../components/location-map/location-map';
import { ApiError } from '../../models/auth.model';
import { Hostel } from '../../models/hostel.model';
import type { SelectedLocation } from '../../models/location.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { AddressParts } from '../../utils/address/address';
import { describeLoadError, sessionErrorMessage } from '../../utils/http/api-error';

@Component({
  selector: 'app-owner-hostel-edit',
  imports: [FormsModule, RouterLink, AddressFieldsComponent, LocationMapComponent],
  templateUrl: './hostel-edit.html',
  styleUrl: './hostel-edit.css'
})
export class OwnerHostelEditComponent implements OnInit {
  hostelId: number | null = null;
  form = { name: '', addressStreet: '', addressWard: '', addressProvince: '', description: '', latitude: null as number | null, longitude: null as number | null };
  formAddress = '';
  mapAddress = '';
  loading = true;
  saving = false;
  errorMessage = '';
  fieldErrors: Record<string, string> = {};

  constructor(
    private route: ActivatedRoute,
    private router: Router,
    private http: HttpService,
    private toast: ToastService,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    const id = Number(this.route.snapshot.paramMap.get('hostelId'));
    if (!Number.isInteger(id) || id <= 0) {
      this.loading = false;
      this.errorMessage = 'Mã nhà trọ không hợp lệ.';
      return;
    }
    this.hostelId = id;
    this.loadHostel();
  }

  onAddressChange(parts: AddressParts): void {
    this.form.addressStreet = parts.street;
    this.form.addressWard = parts.ward;
    this.form.addressProvince = parts.province;
    this.formAddress = this.addressString(parts);
  }

  onUserAddressChange(parts: AddressParts): void {
    this.mapAddress = this.addressString(parts);
  }

  onLocationChange(location: SelectedLocation | null): void {
    this.form.latitude = location?.latitude ?? null;
    this.form.longitude = location?.longitude ?? null;
  }

  save(): void {
    if (this.saving || this.hostelId === null || !this.validate()) return;
    this.saving = true;
    this.errorMessage = '';
    this.http.updateHostel(this.hostelId, {
      name: this.form.name.trim(),
      address: this.form.addressStreet.trim(),
      ward: this.form.addressWard.trim() || null,
      province: this.form.addressProvince.trim(),
      latitude: this.form.latitude,
      longitude: this.form.longitude,
      description: this.form.description.trim() || null
    }).subscribe({
      next: () => {
        this.saving = false;
        const hostelId = this.hostelId;
        this.toast.show('Cập nhật thông tin nhà trọ thành công.');
        if (hostelId !== null) void this.router.navigate(['/owner/hostels', hostelId]);
        this.cdr.markForCheck();
      },
      error: (error: HttpErrorResponse) => {
        this.saving = false;
        this.errorMessage = this.errorFromResponse(error);
        this.cdr.markForCheck();
      }
    });
  }

  private loadHostel(): void {
    if (this.hostelId === null) return;
    this.http.hostelDetail(this.hostelId).subscribe({
      next: (response) => {
        this.loading = false;
        const hostel = response.data;
        if (!hostel) {
          this.errorMessage = 'Máy chủ không trả về thông tin nhà trọ.';
          this.cdr.markForCheck();
          return;
        }
        this.populateForm(hostel);
        this.cdr.markForCheck();
      },
      error: (error: HttpErrorResponse) => {
        this.loading = false;
        this.errorMessage = describeLoadError(error, 'Không thể tải thông tin nhà trọ.');
        this.cdr.markForCheck();
      }
    });
  }

  private populateForm(hostel: Hostel): void {
    this.form = {
      name: hostel.name,
      addressStreet: hostel.address,
      addressWard: hostel.ward ?? '',
      addressProvince: hostel.province,
      description: hostel.description ?? '',
      latitude: hostel.latitude,
      longitude: hostel.longitude
    };
    this.formAddress = this.addressString({
      street: hostel.address,
      ward: hostel.ward ?? '',
      district: '',
      province: hostel.province
    });
    // Keep the saved coordinates as the source of truth on initial load;
    // only geocode again after the owner changes address fields.
    this.mapAddress = '';
  }

  private validate(): boolean {
    this.fieldErrors = {};
    if (!this.form.name.trim()) this.fieldErrors['name'] = 'Vui lòng nhập tên nhà trọ.';
    else if (this.form.name.trim().length > 150) this.fieldErrors['name'] = 'Tên nhà trọ tối đa 150 ký tự.';
    if (!this.form.addressStreet.trim()) this.fieldErrors['address'] = 'Vui lòng nhập địa chỉ.';
    if (!this.form.addressProvince.trim()) this.fieldErrors['province'] = 'Vui lòng chọn tỉnh/thành phố.';
    if ((this.form.latitude === null) !== (this.form.longitude === null)) {
      this.fieldErrors['coordinates'] = 'Vĩ độ và kinh độ phải được cập nhật cùng nhau.';
    }
    if (this.form.description.trim().length > 2000) {
      this.fieldErrors['description'] = 'Mô tả tối đa 2000 ký tự.';
    }
    return Object.keys(this.fieldErrors).length === 0;
  }

  private addressString(parts: AddressParts): string {
    return [parts.street, parts.ward, parts.province].map((part) => part.trim()).filter(Boolean).join(', ');
  }

  private errorFromResponse(error: HttpErrorResponse): string {
    const body = error.error as ApiError | undefined;
    if (body?.errorCode === 'VALIDATION_FAILED' && body.details?.length) {
      for (const detail of body.details) this.fieldErrors[detail.field] = detail.message;
      return 'Vui lòng kiểm tra lại thông tin đã nhập.';
    }
    if (body?.errorCode === 'AUTH_FORBIDDEN') return body.message ?? 'Bạn không có quyền cập nhật nhà trọ này.';
    return sessionErrorMessage(body) ?? body?.message ?? 'Không thể cập nhật nhà trọ. Vui lòng thử lại.';
  }
}
