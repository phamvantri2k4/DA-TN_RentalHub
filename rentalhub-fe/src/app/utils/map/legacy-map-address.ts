import { stripAddressUnitLabel, stripAddressUnitPrefix } from '../address/address';

/**
 * Chuyển địa danh hành chính MỚI (sau sáp nhập 07/2025) sang từ khoá tương
 * thích với dữ liệu bản đồ/geocoder CŨ.
 *
 * Form và database luôn dùng tên mới (ví dụ "Phường Quy Nhơn Nam",
 * "Tỉnh Gia Lai"). Tuy nhiên nền bản đồ và dữ liệu tìm kiếm của một số khu
 * vực vẫn còn tên cũ ("Quy Nhơn", "Bình Định"), nên trước khi gọi geocoder
 * cần đổi sang từ khoá cũ để tránh tìm sai hoặc không tìm thấy.
 *
 * Cấu trúc là một dictionary dễ mở rộng: thêm tỉnh mới (khoá không dấu,
 * chữ thường) rồi liệt kê các khu vực/phường cũ tương ứng. Chỉ cần khai báo
 * một lần và dùng chung cho mọi form có bản đồ.
 */
export interface LegacyMapAreaRule {
  /** Cụm từ nhận diện phường/xã mới, đã bỏ dấu và chữ thường. */
  wardIncludes: string;
  /** Từ khoá khu vực cũ gửi lên geocoder (thường là tên thành phố/thị xã cũ). */
  legacyArea: string;
  /** Tỉnh/thành cũ tương ứng. */
  legacyProvince: string;
}

export const LEGACY_MAP_AREAS: Readonly<Record<string, readonly LegacyMapAreaRule[]>> = {
  'gia lai': [
    { wardIncludes: 'quy nhon', legacyArea: 'Quy Nhơn', legacyProvince: 'Bình Định' },
    { wardIncludes: 'an nhon', legacyArea: 'An Nhơn', legacyProvince: 'Bình Định' },
    { wardIncludes: 'hoai nhon', legacyArea: 'Hoài Nhơn', legacyProvince: 'Bình Định' }
  ],
  'dak lak': [
    { wardIncludes: 'tuy hoa', legacyArea: 'Tuy Hòa', legacyProvince: 'Phú Yên' },
    { wardIncludes: 'song cau', legacyArea: 'Sông Cầu', legacyProvince: 'Phú Yên' },
    { wardIncludes: 'dong hoa', legacyArea: 'Đông Hòa', legacyProvince: 'Phú Yên' }
  ],
  'khanh hoa': [
    { wardIncludes: 'phan rang', legacyArea: 'Phan Rang - Tháp Chàm', legacyProvince: 'Ninh Thuận' }
  ],
  'lam dong': [
    { wardIncludes: 'phan thiet', legacyArea: 'Phan Thiết', legacyProvince: 'Bình Thuận' },
    { wardIncludes: 'la gi', legacyArea: 'La Gi', legacyProvince: 'Bình Thuận' },
    { wardIncludes: 'gia nghia', legacyArea: 'Gia Nghĩa', legacyProvince: 'Đắk Nông' }
  ],
  'dong nai': [
    { wardIncludes: 'dong xoai', legacyArea: 'Đồng Xoài', legacyProvince: 'Bình Phước' },
    { wardIncludes: 'binh long', legacyArea: 'Bình Long', legacyProvince: 'Bình Phước' },
    { wardIncludes: 'phuoc long', legacyArea: 'Phước Long', legacyProvince: 'Bình Phước' }
  ],
  'tay ninh': [
    { wardIncludes: 'tan an', legacyArea: 'Tân An', legacyProvince: 'Long An' },
    { wardIncludes: 'kien tuong', legacyArea: 'Kiến Tường', legacyProvince: 'Long An' }
  ],
  'ho chi minh': [
    { wardIncludes: 'thu dau mot', legacyArea: 'Thủ Dầu Một', legacyProvince: 'Bình Dương' },
    { wardIncludes: 'thuan an', legacyArea: 'Thuận An', legacyProvince: 'Bình Dương' },
    { wardIncludes: 'di an', legacyArea: 'Dĩ An', legacyProvince: 'Bình Dương' },
    { wardIncludes: 'ben cat', legacyArea: 'Bến Cát', legacyProvince: 'Bình Dương' },
    { wardIncludes: 'vung tau', legacyArea: 'Vũng Tàu', legacyProvince: 'Bà Rịa - Vũng Tàu' },
    { wardIncludes: 'ba ria', legacyArea: 'Bà Rịa', legacyProvince: 'Bà Rịa - Vũng Tàu' },
    { wardIncludes: 'phu my', legacyArea: 'Phú Mỹ', legacyProvince: 'Bà Rịa - Vũng Tàu' }
  ],
  'hai phong': [
    { wardIncludes: 'hai duong', legacyArea: 'Hải Dương', legacyProvince: 'Hải Dương' },
    { wardIncludes: 'chi linh', legacyArea: 'Chí Linh', legacyProvince: 'Hải Dương' }
  ],
  'ninh binh': [
    { wardIncludes: 'phu ly', legacyArea: 'Phủ Lý', legacyProvince: 'Hà Nam' },
    { wardIncludes: 'nam dinh', legacyArea: 'Nam Định', legacyProvince: 'Nam Định' }
  ],
  'da nang': [
    { wardIncludes: 'hoi an', legacyArea: 'Hội An', legacyProvince: 'Quảng Nam' },
    { wardIncludes: 'tam ky', legacyArea: 'Tam Kỳ', legacyProvince: 'Quảng Nam' }
  ],
  'quang ngai': [
    { wardIncludes: 'kon tum', legacyArea: 'Kon Tum', legacyProvince: 'Kon Tum' }
  ],
  'quang tri': [
    { wardIncludes: 'dong hoi', legacyArea: 'Đồng Hới', legacyProvince: 'Quảng Bình' }
  ],
  'dong thap': [
    { wardIncludes: 'my tho', legacyArea: 'Mỹ Tho', legacyProvince: 'Tiền Giang' },
    { wardIncludes: 'go cong', legacyArea: 'Gò Công', legacyProvince: 'Tiền Giang' }
  ],
  'an giang': [
    { wardIncludes: 'rach gia', legacyArea: 'Rạch Giá', legacyProvince: 'Kiên Giang' },
    { wardIncludes: 'ha tien', legacyArea: 'Hà Tiên', legacyProvince: 'Kiên Giang' },
    { wardIncludes: 'phu quoc', legacyArea: 'Phú Quốc', legacyProvince: 'Kiên Giang' }
  ],
  'can tho': [
    { wardIncludes: 'soc trang', legacyArea: 'Sóc Trăng', legacyProvince: 'Sóc Trăng' },
    { wardIncludes: 'vi thanh', legacyArea: 'Vị Thanh', legacyProvince: 'Hậu Giang' },
    { wardIncludes: 'nga bay', legacyArea: 'Ngã Bảy', legacyProvince: 'Hậu Giang' }
  ],
  'vinh long': [
    { wardIncludes: 'ben tre', legacyArea: 'Bến Tre', legacyProvince: 'Bến Tre' },
    { wardIncludes: 'tra vinh', legacyArea: 'Trà Vinh', legacyProvince: 'Trà Vinh' }
  ],
  'ca mau': [
    { wardIncludes: 'bac lieu', legacyArea: 'Bạc Liêu', legacyProvince: 'Bạc Liêu' }
  ],
  'bac ninh': [
    { wardIncludes: 'bac giang', legacyArea: 'Bắc Giang', legacyProvince: 'Bắc Giang' }
  ],
  'hung yen': [
    { wardIncludes: 'thai binh', legacyArea: 'Thái Bình', legacyProvince: 'Thái Bình' }
  ],
  'phu tho': [
    { wardIncludes: 'vinh yen', legacyArea: 'Vĩnh Yên', legacyProvince: 'Vĩnh Phúc' },
    { wardIncludes: 'hoa binh', legacyArea: 'Hòa Bình', legacyProvince: 'Hòa Bình' }
  ],
  'lao cai': [
    { wardIncludes: 'yen bai', legacyArea: 'Yên Bái', legacyProvince: 'Yên Bái' }
  ],
  'tuyen quang': [
    { wardIncludes: 'ha giang', legacyArea: 'Hà Giang', legacyProvince: 'Hà Giang' }
  ],
  'thai nguyen': [
    { wardIncludes: 'bac kan', legacyArea: 'Bắc Kạn', legacyProvince: 'Bắc Kạn' }
  ]
};

export interface LegacyMapArea {
  /** Từ khoá khu vực đưa vào geocoder. */
  area: string;
  /** Tỉnh/thành đưa vào geocoder. */
  province: string;
  /** true nếu đã áp dụng bảng chuyển đổi sang dữ liệu cũ. */
  mapped: boolean;
}

function normalizeMapText(value: string): string {
  return stripAddressUnitPrefix(value)
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/đ/g, 'd')
    .replace(/[^a-z0-9\s]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

/**
 * Tra cứu khu vực cũ tương ứng với phường/xã + tỉnh/thành mới.
 * Không khớp bảng chuyển đổi thì dùng chính tên mới (đã bỏ tiền tố đơn vị).
 */
export function resolveLegacyMapArea(newWard: string, newProvince: string): LegacyMapArea {
  const provinceKey = normalizeMapText(newProvince);
  const wardKey = normalizeMapText(newWard);

  for (const [provincePattern, rules] of Object.entries(LEGACY_MAP_AREAS)) {
    if (!provinceKey.includes(provincePattern)) continue;

    const rule = rules.find((item) => !!wardKey && wardKey.includes(item.wardIncludes));
    if (rule) {
      return {
        area: rule.legacyArea,
        province: rule.legacyProvince,
        mapped: true
      };
    }
  }

  return {
    area: stripAddressUnitLabel(newWard),
    province: stripAddressUnitLabel(newProvince),
    mapped: false
  };
}

/**
 * Tạo chuỗi geocode từ địa chỉ hiển thị MỚI nhưng dùng địa danh CŨ của bản đồ.
 *
 * Ví dụ:
 * buildLegacyMapQuery('22 Chương Dương', 'Phường Quy Nhơn Nam', 'Tỉnh Gia Lai')
 * → '22 Chương Dương, Quy Nhơn, Bình Định'
 */
export function buildLegacyMapQuery(street: string, newWard: string, newProvince: string): string {
  const { area, province } = resolveLegacyMapArea(newWard, newProvince);

  return [street.trim(), area, province]
    .filter((part) => !!part)
    .join(', ');
}

/** Bỏ số nhà ở đầu chuỗi để fallback tìm theo tuyến đường. */
export function stripHouseNumber(street: string): string {
  return street
    .trim()
    .replace(/^\s*\d+[a-zA-Z]?(?:\/\d+[a-zA-Z]?)?\s*[,.]?\s+/, '')
    .trim();
}

/**
 * Danh sách truy vấn theo thứ tự ưu tiên:
 * 1. Địa chỉ đầy đủ (số nhà + đường + khu vực cũ).
 * 2. Tên đường + khu vực cũ nếu số nhà cụ thể không ra kết quả.
 */
export function buildLegacyMapQueries(
  street: string,
  newWard: string,
  newProvince: string
): string[] {
  const queries = [buildLegacyMapQuery(street, newWard, newProvince)];
  const roadOnly = stripHouseNumber(street);

  if (roadOnly && roadOnly !== street.trim()) {
    queries.push(buildLegacyMapQuery(roadOnly, newWard, newProvince));
  }

  return [...new Set(queries)];
}
