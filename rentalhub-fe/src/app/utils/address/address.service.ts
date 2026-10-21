import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable, catchError, map, of, shareReplay, switchMap, throwError, timeout } from 'rxjs';

import { AddressParts, findAddressByName } from './address';
import { AddressProvince, AddressWard } from './address.model';

interface ProvincePayload {
  code: number;
  name: string;
  wards?: WardPayload[];
}

interface WardPayload {
  code: number;
  name: string;
  province_code?: number;
}

interface LegacyWardPayload {
  source_code?: number;
  ward: WardPayload;
}

/**
 * Danh mục địa chỉ hành chính Việt Nam 2 cấp sau sáp nhập 07/2025
 * (provinces.open-api.vn/api/v2): Tỉnh/Thành phố → Phường/Xã/Đặc khu.
 * Kết quả được cache trong RAM theo từng cấp — các trang/tính năng gọi lại
 * sẽ dùng chung dữ liệu, không tạo thêm request.
 */
@Injectable({
  providedIn: 'root'
})
export class AddressService {
  private static readonly API_BASE = 'https://provinces.open-api.vn/api/v2';
  private static readonly REQUEST_TIMEOUT_MS = 15000;

  private provinces$: Observable<AddressProvince[]> | null = null;
  private readonly wardsByProvince = new Map<number, Observable<AddressWard[]>>();
  private readonly legacyWardsByName = new Map<string, Observable<AddressWard[]>>();

  constructor(private http: HttpClient) {}

  getProvinces(): Observable<AddressProvince[]> {
    if (!this.provinces$) {
      this.provinces$ = this.http
        .get<ProvincePayload[]>(`${AddressService.API_BASE}/p/`)
        .pipe(
          timeout(AddressService.REQUEST_TIMEOUT_MS),
          map((provinces) => provinces.map((province) => ({ code: province.code, name: province.name }))),
          catchError((error: unknown) => {
            // Lỗi thì bỏ cache để lần gọi sau thực hiện lại.
            this.provinces$ = null;
            return throwError(() => error);
          }),
          shareReplay({ bufferSize: 1, refCount: false })
        );
    }
    return this.provinces$;
  }

  /** depth=2 trả về phường/xã/đặc khu trực thuộc tỉnh (không còn cấp quận/huyện). */
  getWards(provinceCode: number): Observable<AddressWard[]> {
    let cached = this.wardsByProvince.get(provinceCode);
    if (!cached) {
      cached = this.http
        .get<ProvincePayload>(`${AddressService.API_BASE}/p/${provinceCode}?depth=2`)
        .pipe(
          timeout(AddressService.REQUEST_TIMEOUT_MS),
          map((province) => (province.wards ?? []).map((ward) => ({ code: ward.code, name: ward.name }))),
          catchError((error: unknown) => {
            this.wardsByProvince.delete(provinceCode);
            return throwError(() => error);
          }),
          shareReplay({ bufferSize: 1, refCount: false })
        );
      this.wardsByProvince.set(provinceCode, cached);
    }
    return cached;
  }

  /**
   * Tra cứu phường/xã mới từ tên phường/xã cũ (trước sáp nhập 07/2025).
   * Có thể truyền mã tỉnh để chỉ lấy các đơn vị mới thuộc đúng tỉnh đang chọn.
   * Dùng để chuyển địa chỉ đã lưu sang danh mục 2 cấp mà không làm mất dữ liệu.
   */
  getWardsFromLegacy(legacyName: string, provinceCode?: number): Observable<AddressWard[]> {
    const key = `${provinceCode ?? ''}|${legacyName.trim().toLowerCase()}`;
    let cached = this.legacyWardsByName.get(key);
    if (!cached) {
      let params = new HttpParams().set('legacy_name', legacyName.trim());
      if (provinceCode != null) {
        params = params.set('province_code', String(provinceCode));
      }

      cached = this.http
        .get<LegacyWardPayload[]>(`${AddressService.API_BASE}/w/from-legacy/`, { params })
        .pipe(
          timeout(AddressService.REQUEST_TIMEOUT_MS),
          map((items) =>
            items
              .map((item) => item.ward)
              .filter(
                (ward): ward is WardPayload =>
                  !!ward && (provinceCode == null || ward.province_code === provinceCode)
              )
              .map((ward) => ({ code: ward.code, name: ward.name }))
          ),
          catchError((error: unknown) => {
            this.legacyWardsByName.delete(key);
            return throwError(() => error);
          }),
          shareReplay({ bufferSize: 1, refCount: false })
        );
      this.legacyWardsByName.set(key, cached);
    }
    return cached;
  }

  /**
   * Chuẩn hoá địa chỉ lấy từ reverse geocode sang danh mục 2 cấp hiện hành:
   * khớp tên tỉnh, khớp phường/xã mới hoặc chuyển tên phường/xã cũ sang đơn vị
   * mới. Luôn bỏ quận/huyện cũ. Nếu API lỗi/không khớp, trả lại dữ liệu gốc
   * (trừ district) để không chặn việc tạo nhà trọ.
   */
  normalizeAddress(parts: AddressParts): Observable<AddressParts> {
    const base: AddressParts = { ...parts, district: '' };

    return this.getProvinces().pipe(
      switchMap((provinces) => {
        const province = findAddressByName(provinces, parts.province);
        if (!province) return of(base);

        return this.getWards(province.code).pipe(
          switchMap((wards) => {
            const matchedWard = findAddressByName(wards, parts.ward);
            if (matchedWard) {
              return of({ ...base, province: province.name, ward: matchedWard.name });
            }

            const legacyName = (parts.ward || parts.district).trim();
            if (!legacyName) {
              return of({ ...base, province: province.name });
            }

            return this.getWardsFromLegacy(legacyName, province.code).pipe(
              map((items) => ({
                ...base,
                province: province.name,
                ward: items[0]?.name ?? parts.ward
              })),
              catchError(() => of({ ...base, province: province.name }))
            );
          }),
          catchError(() => of({ ...base, province: province.name }))
        );
      }),
      catchError(() => of(base))
    );
  }
}
