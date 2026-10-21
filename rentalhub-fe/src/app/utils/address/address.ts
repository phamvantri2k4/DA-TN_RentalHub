/** Các phần của địa chỉ liên hệ — ghép/tách từ một cột Address duy nhất trong DB. */
export interface AddressParts {
  street: string;
  ward: string;
  district: string;
  province: string;
}

/**
 * Tách chuỗi địa chỉ (ngăn bởi dấu phẩy) thành các phần để hiển thị lại trong form.
 * Địa chỉ mới 2 cấp: số nhà/đường, phường/xã, tỉnh/thành.
 * Địa chỉ cũ 3 cấp (có quận/huyện) vẫn được tách để giữ dữ liệu đã lưu.
 */
export function parseAddress(address: string | null): AddressParts {
  const parts: AddressParts = { street: '', ward: '', district: '', province: '' };
  const segments = (address ?? '')
    .split(',')
    .map((segment) => segment.trim())
    .filter(Boolean);

  if (segments.length === 0) return parts;
  if (segments.length === 1) {
    parts.street = segments[0];
    return parts;
  }
  if (segments.length === 2) {
    parts.street = segments[0];
    parts.province = segments[1];
    return parts;
  }
  if (segments.length === 3) {
    parts.street = segments[0];
    parts.ward = segments[1];
    parts.province = segments[2];
    return parts;
  }

  parts.street = segments.slice(0, segments.length - 3).join(', ');
  parts.ward = segments[segments.length - 3];
  parts.district = segments[segments.length - 2];
  parts.province = segments[segments.length - 1];
  return parts;
}

/** Ghép các phần địa chỉ thành một chuỗi để lưu xuống cột Address. */
export function joinAddress(parts: AddressParts): string {
  return [parts.street, parts.ward, parts.district, parts.province]
    .map((part) => part.trim())
    .filter(Boolean)
    .join(', ');
}

/** Tiền tố loại đơn vị hành chính cần bỏ khi so khớp tên (dài trước, ngắn sau). */
const ADDRESS_UNIT_PREFIXES = ['thành phố', 'thị trấn', 'thị xã', 'tỉnh', 'quận', 'huyện', 'phường', 'xã', 'tp.', 'tp'];

/** Bỏ tiền tố loại đơn vị, chuẩn hoá chữ thường và khoảng trắng để so khớp tên. */
export function stripAddressUnitPrefix(value: string): string {
  const lower = value.trim().toLowerCase().replace(/\s+/g, ' ');
  const prefix = ADDRESS_UNIT_PREFIXES.find((item) => lower.startsWith(`${item} `));
  return prefix ? lower.slice(prefix.length).trim() : lower;
}

/** Bỏ dấu tiếng Việt ("đ" xử lý riêng vì NFD không tách được). */
function removeDiacritics(value: string): string {
  return value
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/đ/g, 'd');
}

/**
 * Tìm mục trong danh mục địa chỉ khớp với tên đã lưu hoặc người dùng chọn:
 * ưu tiên khớp đúng sau khi bỏ tiền tố đơn vị ("Tỉnh Bình Định" ~ "Bình Định"),
 * nếu không có thì khớp bỏ dấu để chịu sai lệch nhỏ ("Ngô Mày" ~ "Ngô Mây").
 */
export function findAddressByName<T extends { name: string }>(options: T[], value: string): T | undefined {
  const target = stripAddressUnitPrefix(value);
  if (!target) return undefined;

  const exact = options.find(
    (option) => stripAddressUnitPrefix(option.name).normalize('NFC') === target.normalize('NFC')
  );
  if (exact) return exact;

  const looseTarget = removeDiacritics(target);
  return options.find((option) => removeDiacritics(stripAddressUnitPrefix(option.name)) === looseTarget);
}
