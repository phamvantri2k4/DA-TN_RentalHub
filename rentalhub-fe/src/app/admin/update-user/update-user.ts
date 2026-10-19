import { ChangeDetectorRef, Component, EventEmitter, HostListener, Input, OnInit, Output } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';

import { AddressFieldsComponent } from '../../components/address-fields/address-fields';
import { DropdownComponent, DropdownOption } from '../../components/dropdown/dropdown';
import { ApiError } from '../../models/auth.model';
import { UpdateUserRequest, UserProfileDetail, UserRole } from '../../models/user.model';
import { HttpService } from '../../services/http-service';
import { AddressParts, joinAddress, parseAddress } from '../../utils/address/address';
import { roleLabelOf } from '../../utils/display/user-display';
import { isValidPhone } from '../../utils/form/validators';
import { sessionErrorMessage } from '../../utils/http/api-error';

@Component({
  selector: 'app-admin-update-user',
  imports: [FormsModule, DropdownComponent, AddressFieldsComponent],
  templateUrl: './update-user.html',
  styleUrl: './update-user.css'
})
export class AdminUpdateUserComponent implements OnInit {
  @Input({ required: true }) user!: UserProfileDetail;

  @Output() closed = new EventEmitter<void>();
  @Output() updated = new EventEmitter<UserProfileDetail>();

  form = {
    fullName: '',
    phone: '',
    role: 'RENTER' as UserRole,
    addressStreet: '',
    addressWard: '',
    addressDistrict: '',
    addressProvince: ''
  };

  saving = false;
  errorMessage = '';
  fieldErrors: Record<string, string> = {};

  constructor(
    private http: HttpService,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    const address = parseAddress(this.user.address);

    this.form = {
      fullName: this.user.fullName,
      phone: this.user.phone ?? '',
      role: this.user.role,
      addressStreet: address.street,
      addressWard: address.ward,
      addressDistrict: address.district,
      addressProvince: address.province
    };
  }

  @HostListener('document:keydown.escape')
  close(): void {
    if (this.saving) return;
    this.closed.emit();
  }

  submit(): void {
    if (this.saving) return;

    this.errorMessage = '';
    this.fieldErrors = {};

    if (!this.validateForm()) return;

    const payload: UpdateUserRequest = {
      fullName: this.form.fullName.trim(),
      phone: this.form.phone.trim(),
      address: joinAddress(this.addressParts()),
      role: this.form.role
    };

    this.saving = true;
    this.http.updateUser(this.user.accountId, payload).subscribe({
      next: (res) => {
        this.saving = false;

        if (!res.data) {
          this.errorMessage = 'Máy chủ không trả về thông tin người dùng. Vui lòng thử lại.';
          this.cdr.markForCheck();
          return;
        }

        this.updated.emit(res.data);
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.saving = false;
        this.handleSubmitError(err);
        this.cdr.markForCheck();
      }
    });
  }

  onAddressChange(parts: AddressParts): void {
    this.form.addressStreet = parts.street;
    this.form.addressWard = parts.ward;
    this.form.addressDistrict = parts.district;
    this.form.addressProvince = parts.province;
  }

  private validateForm(): boolean {
    const errors: Record<string, string> = {};
    const fullName = this.form.fullName.trim();
    const phone = this.form.phone.trim();
    const address = joinAddress(this.addressParts());

    if (!fullName) errors['fullName'] = 'Vui lòng nhập họ và tên';
    else if (fullName.length > 150) errors['fullName'] = 'Họ và tên không được vượt quá 150 ký tự';

    if (phone && !isValidPhone(phone)) errors['phone'] = 'Số điện thoại phải gồm 10 đến 15 chữ số';

    if (address.length > 500) errors['address'] = 'Địa chỉ không được vượt quá 500 ký tự';

    this.fieldErrors = errors;
    return Object.keys(errors).length === 0;
  }

  private addressParts(): AddressParts {
    return {
      street: this.form.addressStreet,
      ward: this.form.addressWard,
      district: this.form.addressDistrict,
      province: this.form.addressProvince
    };
  }

  private handleSubmitError(err: HttpErrorResponse): void {
    if ((err.name as string) === 'TimeoutError') {
      this.errorMessage = 'Máy chủ không phản hồi. Vui lòng thử lại sau.';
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
      case 'AUTH_PHONE_EXISTS':
        this.fieldErrors['phone'] = body?.message ?? 'Số điện thoại đã được sử dụng bởi tài khoản khác';
        break;
      case 'AUTH_FORBIDDEN':
        this.errorMessage = body?.message ?? 'Không thể cập nhật thông tin của quản trị viên';
        break;
      case 'USER_NOT_FOUND':
        this.errorMessage = body?.message ?? 'Không tìm thấy người dùng. Vui lòng tải lại danh sách.';
        break;
      default:
        this.errorMessage = sessionErrorMessage(body) ?? body?.message ?? 'Có lỗi xảy ra, vui lòng thử lại';
    }
  }

  onRoleChange(role: string): void {
    this.form.role = role as UserRole;
  }

  readonly roleOptions: DropdownOption[] = [
    { value: 'RENTER', label: roleLabelOf('RENTER') },
    { value: 'OWNER', label: roleLabelOf('OWNER') }
  ];
}
