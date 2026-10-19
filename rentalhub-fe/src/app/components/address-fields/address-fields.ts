import { ChangeDetectorRef, Component, EventEmitter, Input, OnChanges, OnInit, Output, SimpleChanges } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { AddressParts, findAddressByName } from '../../utils/address/address';
import { AddressDistrict, AddressProvince, AddressWard } from '../../utils/address/address.model';
import { AddressService } from '../../utils/address/address.service';
import { DropdownComponent, DropdownOption } from '../dropdown/dropdown';

/**
 * Bộ trường địa chỉ liên hệ dùng chung: Tỉnh/Thành phố → Quận/Huyện → Phường/Xã
 * (danh mục tải từ provinces.open-api.vn qua AddressService, cache RAM theo cấp) + số nhà, tên đường.
 * Địa chỉ đã lưu (một chuỗi) được khớp lại vào danh mục; tên không khớp hiển thị như
 * một lựa chọn riêng để không làm mất dữ liệu.
 */
@Component({
  selector: 'app-address-fields',
  imports: [FormsModule, DropdownComponent],
  templateUrl: './address-fields.html',
  styleUrl: './address-fields.css'
})
export class AddressFieldsComponent implements OnInit, OnChanges {
  private static readonly ADDRESS_LOAD_ERROR =
    'Không tải được danh mục địa chỉ. Bạn vẫn có thể lưu các thay đổi khác.';

  @Input() street = '';
  @Input() ward = '';
  @Input() district = '';
  @Input() province = '';
  /** Khóa các dropdown khi form cha đang lưu. */
  @Input() disabled = false;

  @Output() valueChange = new EventEmitter<AddressParts>();

  parts: AddressParts = { street: '', ward: '', district: '', province: '' };

  provinces: AddressProvince[] = [];
  districts: AddressDistrict[] = [];
  wards: AddressWard[] = [];

  provincesLoading = false;
  districtsLoading = false;
  wardsLoading = false;
  addressError = '';

  /** Mã tỉnh/quận đã nạp xong danh mục tương ứng — tránh gọi lại API khi giá trị không đổi. */
  private syncedProvinceCode: number | null = null;
  private syncedDistrictCode: number | null = null;

  constructor(
    private addressService: AddressService,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    this.loadProvinces();
  }

  /** Nhận địa chỉ cha truyền vào (nạp hồ sơ/mở modal) và khớp lại vào danh mục. */
  ngOnChanges(changes: SimpleChanges): void {
    const keys: (keyof AddressParts)[] = ['street', 'ward', 'district', 'province'];
    if (!keys.some((key) => changes[key])) return;

    const next: AddressParts = {
      street: this.street,
      ward: this.ward,
      district: this.district,
      province: this.province
    };

    if (!keys.some((key) => next[key] !== this.parts[key])) return;

    this.parts = next;
    this.syncSelection();
  }

  get provincePlaceholder(): string {
    return this.provincesLoading ? 'Đang tải danh sách...' : 'Chọn Tỉnh/Thành phố';
  }

  get districtPlaceholder(): string {
    if (this.districtsLoading) return 'Đang tải danh sách...';
    if (!this.parts.province) return 'Chọn Tỉnh/Thành phố trước';
    return 'Chọn Quận/Huyện';
  }

  get wardPlaceholder(): string {
    if (this.wardsLoading) return 'Đang tải danh sách...';
    if (!this.parts.district) return 'Chọn Quận/Huyện trước';
    return 'Chọn Phường/Xã';
  }

  /** Giá trị cũ (hoặc không khớp danh mục) được hiển thị như một lựa chọn riêng, không làm mất dữ liệu. */
  get unmatchedProvince(): boolean {
    return !!this.parts.province.trim() && !findAddressByName(this.provinces, this.parts.province);
  }

  get unmatchedDistrict(): boolean {
    return !!this.parts.district.trim() && !findAddressByName(this.districts, this.parts.district);
  }

  get unmatchedWard(): boolean {
    return !!this.parts.ward.trim() && !findAddressByName(this.wards, this.parts.ward);
  }

  get provinceOptions(): DropdownOption[] {
    const options: DropdownOption[] = [{ value: '', label: this.provincePlaceholder }];

    if (this.unmatchedProvince) {
      options.push({ value: this.parts.province, label: this.parts.province });
    }

    for (const province of this.provinces) {
      options.push({ value: province.name, label: province.name });
    }

    return options;
  }

  get districtOptions(): DropdownOption[] {
    const options: DropdownOption[] = [{ value: '', label: this.districtPlaceholder }];

    if (this.unmatchedDistrict) {
      options.push({ value: this.parts.district, label: this.parts.district });
    }

    for (const district of this.districts) {
      options.push({ value: district.name, label: district.name });
    }

    return options;
  }

  get wardOptions(): DropdownOption[] {
    const options: DropdownOption[] = [{ value: '', label: this.wardPlaceholder }];

    if (this.unmatchedWard) {
      options.push({ value: this.parts.ward, label: this.parts.ward });
    }

    for (const ward of this.wards) {
      options.push({ value: ward.name, label: ward.name });
    }

    return options;
  }

  onStreetChange(street: string): void {
    this.parts.street = street;
    this.emitChange();
  }

  onWardSelect(ward: string): void {
    this.parts.ward = ward;
    this.emitChange();
  }

  onDistrictSelect(district: string): void {
    this.parts.district = district;
    this.parts.ward = '';
    this.wards = [];
    this.syncedDistrictCode = null;

    const found = findAddressByName(this.districts, district);
    if (found) {
      this.parts.district = found.name;
      this.loadWards(found.code);
    } else {
      this.wardsLoading = false;
    }

    this.emitChange();
  }

  onProvinceSelect(province: string): void {
    this.parts.province = province;
    this.parts.district = '';
    this.parts.ward = '';
    this.districts = [];
    this.wards = [];
    this.syncedProvinceCode = null;
    this.syncedDistrictCode = null;

    const found = findAddressByName(this.provinces, province);
    if (found) {
      this.parts.province = found.name;
      this.loadDistricts(found.code);
    } else {
      this.districtsLoading = false;
    }

    this.emitChange();
  }

  retryAddressLoad(): void {
    if (this.disabled) return;

    if (this.provinces.length === 0) {
      this.loadProvinces();
      return;
    }

    this.addressError = '';
    this.syncSelection();
  }

  private loadProvinces(): void {
    if (this.provincesLoading || this.provinces.length > 0) return;

    this.provincesLoading = true;
    this.addressError = '';

    this.addressService.getProvinces().subscribe({
      next: (provinces) => {
        this.provinces = provinces;
        this.provincesLoading = false;
        this.syncSelection();
        this.cdr.markForCheck();
      },
      error: () => {
        this.provincesLoading = false;
        this.addressError = AddressFieldsComponent.ADDRESS_LOAD_ERROR;
        this.cdr.markForCheck();
      }
    });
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
        this.syncedProvinceCode = provinceCode;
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
        this.addressError = AddressFieldsComponent.ADDRESS_LOAD_ERROR;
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
        this.syncedDistrictCode = districtCode;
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
        this.addressError = AddressFieldsComponent.ADDRESS_LOAD_ERROR;
        this.cdr.markForCheck();
      }
    });
  }

  private isCurrentProvince(provinceCode: number): boolean {
    return findAddressByName(this.provinces, this.parts.province)?.code === provinceCode;
  }

  private isCurrentDistrict(districtCode: number): boolean {
    return findAddressByName(this.districts, this.parts.district)?.code === districtCode;
  }

  /** Khớp địa chỉ cha truyền vào với danh mục sau khi đã có danh sách tỉnh. */
  private syncSelection(): void {
    if (this.provinces.length === 0 || !this.parts.province.trim()) return;

    const province = findAddressByName(this.provinces, this.parts.province);
    if (!province) return;

    if (this.parts.province !== province.name) {
      this.parts.province = province.name;
      this.emitChange();
    }

    if (this.syncedProvinceCode === province.code) {
      this.syncDistrict();
      return;
    }

    this.loadDistricts(province.code, () => this.syncDistrict());
  }

  /** Khớp tiếp quận/huyện, phường/xã đã lưu với danh mục vừa tải (nếu có). */
  private syncDistrict(): void {
    const district = findAddressByName(this.districts, this.parts.district);
    if (!district) return;

    if (this.parts.district !== district.name) {
      this.parts.district = district.name;
      this.emitChange();
    }

    if (this.syncedDistrictCode === district.code) return;

    this.loadWards(district.code, (wards) => {
      const ward = findAddressByName(wards, this.parts.ward);
      if (!ward || this.parts.ward === ward.name) return;

      this.parts.ward = ward.name;
      this.emitChange();
    });
  }

  private emitChange(): void {
    this.valueChange.emit({ ...this.parts });
  }
}
