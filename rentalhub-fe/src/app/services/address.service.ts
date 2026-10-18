import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable, catchError, map, shareReplay, throwError, timeout } from 'rxjs';

import { AddressDistrict, AddressProvince, AddressWard } from '../models/address.model';

interface ProvincePayload {
  code: number;
  name: string;
  districts?: DistrictPayload[];
}

interface DistrictPayload {
  code: number;
  name: string;
  wards?: WardPayload[];
}

interface WardPayload {
  code: number;
  name: string;
}

/**
 * Danh mục địa chỉ hành chính Việt Nam (provinces.open-api.vn).
 * Kết quả được cache trong RAM theo từng cấp — các trang/tính năng gọi lại
 * sẽ dùng chung dữ liệu, không tạo thêm request.
 */
@Injectable({
  providedIn: 'root'
})
export class AddressService {
  private static readonly API_BASE = 'https://provinces.open-api.vn/api';
  private static readonly REQUEST_TIMEOUT_MS = 15000;

  private provinces$: Observable<AddressProvince[]> | null = null;
  private readonly districtsByProvince = new Map<number, Observable<AddressDistrict[]>>();
  private readonly wardsByDistrict = new Map<number, Observable<AddressWard[]>>();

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

  getDistricts(provinceCode: number): Observable<AddressDistrict[]> {
    let cached = this.districtsByProvince.get(provinceCode);
    if (!cached) {
      cached = this.http
        .get<ProvincePayload>(`${AddressService.API_BASE}/p/${provinceCode}?depth=2`)
        .pipe(
          timeout(AddressService.REQUEST_TIMEOUT_MS),
          map((province) => (province.districts ?? []).map((district) => ({ code: district.code, name: district.name }))),
          catchError((error: unknown) => {
            this.districtsByProvince.delete(provinceCode);
            return throwError(() => error);
          }),
          shareReplay({ bufferSize: 1, refCount: false })
        );
      this.districtsByProvince.set(provinceCode, cached);
    }
    return cached;
  }

  getWards(districtCode: number): Observable<AddressWard[]> {
    let cached = this.wardsByDistrict.get(districtCode);
    if (!cached) {
      cached = this.http
        .get<DistrictPayload>(`${AddressService.API_BASE}/d/${districtCode}?depth=2`)
        .pipe(
          timeout(AddressService.REQUEST_TIMEOUT_MS),
          map((district) => (district.wards ?? []).map((ward) => ({ code: ward.code, name: ward.name }))),
          catchError((error: unknown) => {
            this.wardsByDistrict.delete(districtCode);
            return throwError(() => error);
          }),
          shareReplay({ bufferSize: 1, refCount: false })
        );
      this.wardsByDistrict.set(districtCode, cached);
    }
    return cached;
  }
}
