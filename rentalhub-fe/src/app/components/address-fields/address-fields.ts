import { ChangeDetectorRef, Component, EventEmitter, Input, OnChanges, OnInit, Output, SimpleChanges } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { AddressParts, findAddressByName } from '../../utils/address/address';
import { AddressProvince, AddressWard } from '../../utils/address/address.model';
import { AddressService } from '../../utils/address/address.service';
import { DropdownComponent, DropdownOption } from '../dropdown/dropdown';

/**
 * Bộ trường địa chỉ liên hệ dùng chung theo mô hình 2 cấp sau sáp nhập 07/2025:
 * Tỉnh/Thành phố → Phường/Xã/Đặc khu (danh mục provinces.open-api.vn/api/v2,
 * cache RAM theo cấp) + số nhà, tên đường.
 * Địa chỉ cũ 3 cấp vẫn được giữ nguyên để không làm mất dữ liệu đã lưu.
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
  /** Quận/huyện của dữ liệu cũ; không còn hiển thị trong mô hình 2 cấp. */
  @Input() district = '';
  @Input() province = '';
  /** Khóa các dropdown khi form cha đang lưu. */
  @Input() disabled = false;
  /** Bố cục rộng: các cấp hành chính trên một hàng, số nhà/tên đường chiếm trọn hàng dưới. */
  @Input() wide = false;

  @Output() valueChange = new EventEmitter<AddressParts>();
  /** Chỉ phát khi người dùng thực sự sửa địa chỉ, không phát khi cha đồng bộ lại dữ liệu. */
  @Output() userValueChange = new EventEmitter<AddressParts>();

  parts: AddressParts = { street: '', ward: '', district: '', province: '' };

  provinces: AddressProvince[] = [];
  wards: AddressWard[] = [];

  provincesLoading = false;
  wardsLoading = false;
  addressError = '';

  /** Mã tỉnh đã nạp xong danh mục phường/xã — tránh gọi lại API khi giá trị không đổi. */
  private syncedProvinceCode: number | null = null;

  /** Hủy kết quả tra cứu cũ khi người dùng đổi tỉnh/phường trong lúc request đang chạy. */
  private legacyLookupToken = 0;
  private readonly legacyLookupPending = new Set<string>();
  private readonly legacyLookupMisses = new Set<string>();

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

  get wardPlaceholder(): string {
    if (this.wardsLoading) return 'Đang tải danh sách...';
    if (!this.parts.province) return 'Chọn Tỉnh/Thành phố trước';
    return 'Chọn Phường/Xã/Đặc khu';
  }

  /** Giá trị cũ (hoặc không khớp danh mục) được hiển thị như một lựa chọn riêng, không làm mất dữ liệu. */
  get unmatchedProvince(): boolean {
    return !!this.parts.province.trim() && !findAddressByName(this.provinces, this.parts.province);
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
    this.emitChange(true);
  }

  onWardSelect(ward: string): void {
    this.legacyLookupToken++;
    this.parts.ward = ward;
    this.parts.district = '';
    this.emitChange(true);
  }

  onProvinceSelect(province: string): void {
    this.legacyLookupToken++;
    this.parts.province = province;
    this.parts.ward = '';
    this.parts.district = '';
    this.wards = [];
    this.syncedProvinceCode = null;

    const found = findAddressByName(this.provinces, province);
    if (found) {
      this.parts.province = found.name;
      this.loadWards(found.code);
    } else {
      this.wardsLoading = false;
    }

    this.emitChange(true);
  }

  retryAddressLoad(): void {
    if (this.disabled) return;

    if (this.provinces.length === 0) {
      this.loadProvinces();
      return;
    }

    this.addressError = '';
    this.syncedProvinceCode = null;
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

  private loadWards(provinceCode: number, afterLoad?: (wards: AddressWard[]) => void): void {
    this.wardsLoading = true;

    this.addressService.getWards(provinceCode).subscribe({
      next: (wards) => {
        if (!this.isCurrentProvince(provinceCode)) {
          this.cdr.markForCheck();
          return;
        }

        this.wards = wards;
        this.syncedProvinceCode = provinceCode;
        this.wardsLoading = false;
        this.addressError = '';
        afterLoad?.(wards);
        this.cdr.markForCheck();
      },
      error: () => {
        if (!this.isCurrentProvince(provinceCode)) {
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
      this.syncWard();
      return;
    }

    this.loadWards(province.code, () => this.syncWard());
  }

  /** Khớp phường/xã đã lưu với danh mục 2 cấp vừa tải (nếu có). */
  private syncWard(): void {
    const ward = findAddressByName(this.wards, this.parts.ward);
    if (ward) {
      let changed = false;

      if (this.parts.ward !== ward.name) {
        this.parts.ward = ward.name;
        changed = true;
      }

      // Địa chỉ 3 cấp cũ: khi phường/xã đã khớp danh mục mới thì quận/huyện
      // không còn ý nghĩa, bỏ đi để lưu đúng mô hình 2 cấp.
      if (this.parts.district.trim()) {
        this.parts.district = '';
        changed = true;
      }

      if (changed) this.emitChange();
      return;
    }

    // Địa chỉ cũ có thể chỉ lưu quận/huyện ở trường ward; nếu trùng tên một
    // phường/xã mới thì chuyển sang cấp phường/xã và bỏ quận/huyện cũ.
    if (!this.parts.ward.trim()) {
      const legacyAsWard = findAddressByName(this.wards, this.parts.district);
      if (legacyAsWard) {
        this.parts.ward = legacyAsWard.name;
        this.parts.district = '';
        this.emitChange();
        return;
      }
    }

    const province = findAddressByName(this.provinces, this.parts.province);
    if (!province) return;

    const legacyName = (this.parts.ward || this.parts.district).trim();
    if (!legacyName) return;

    this.resolveLegacyWard(legacyName, province.code);
  }

  /**
   * Tên phường/xã do Nominatim hoặc dữ liệu cũ trả về chưa theo danh mục sau
   * sáp nhập. Tra cứu từ API v2 và thay bằng đơn vị mới cùng tỉnh.
   *
   * Một phường cũ có thể được chia về nhiều phường mới; API trả theo độ liên
   * quan và không kèm ranh giới nên chọn kết quả đầu tiên. Nếu không có kết
   * quả, giữ nguyên tên cũ (unmatched) để không làm mất địa chỉ.
   */
  private resolveLegacyWard(legacyName: string, provinceCode: number): void {
    const key = `${provinceCode}|${legacyName.toLocaleLowerCase()}`;
    if (this.legacyLookupPending.has(key) || this.legacyLookupMisses.has(key)) return;

    const token = ++this.legacyLookupToken;
    this.legacyLookupPending.add(key);

    this.addressService.getWardsFromLegacy(legacyName, provinceCode).subscribe({
      next: (wards) => {
        this.legacyLookupPending.delete(key);
        if (token !== this.legacyLookupToken || !this.isCurrentProvince(provinceCode)) return;

        const currentName = (this.parts.ward || this.parts.district).trim();
        if (currentName !== legacyName) return;

        const resolved = wards[0];
        if (!resolved) {
          this.legacyLookupMisses.add(key);
          return;
        }

        this.parts.ward = resolved.name;
        this.parts.district = '';
        this.emitChange();
        this.cdr.markForCheck();
      },
      error: () => {
        this.legacyLookupPending.delete(key);
        // Lỗi mạng tạm thời: không ghi nhớ là "không tìm thấy" để lần mở
        // form sau còn thử lại.
      }
    });
  }

  private emitChange(userInitiated = false): void {
    const parts = { ...this.parts };
    this.valueChange.emit(parts);
    if (userInitiated) {
      this.userValueChange.emit(parts);
    }
  }
}
