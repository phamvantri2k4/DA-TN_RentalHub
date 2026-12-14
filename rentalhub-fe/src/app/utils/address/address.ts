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
const ADDRESS_UNIT_PREFIXES = [
  'thành phố',
  'thị trấn',
  'thị xã',
  'đặc khu',
  'tỉnh',
  'quận',
  'huyện',
  'phường',
  'xã',
  'tp.',
  'tp'
];
/** Hậu tố tiếng Anh do geocoder (Photon/OSM) trả về, ví dụ "Hoan Kiem Ward". */
const ADDRESS_UNIT_SUFFIXES = ['province', 'city', 'ward', 'commune', 'town'];

/**
 * Bỏ tiền tố/hậu tố loại đơn vị nhưng giữ nguyên chữ hoa/dấu của tên gốc.
 * Dùng cho câu truy vấn geocode để địa chỉ gửi đi vẫn tự nhiên.
 */
export function stripAddressUnitLabel(value: string): string {
  let text = value.trim().replace(/\s+/g, ' ');
  const lower = text.toLowerCase();
  const prefix = ADDRESS_UNIT_PREFIXES.find((item) => lower.startsWith(`${item} `));
  if (prefix) text = text.slice(prefix.length).trim();

  const lowerAfterPrefix = text.toLowerCase();
  const suffix = ADDRESS_UNIT_SUFFIXES.find((item) => lowerAfterPrefix.endsWith(` ${item}`));
  if (suffix) text = text.slice(0, -(suffix.length + 1)).trim();

  return text;
}

/**
 * Bỏ tiền tố/hậu tố loại đơn vị, chuẩn hoá chữ thường và khoảng trắng
 * để so khớp tên giữa danh mục API (tiếng Việt) và geocoder (có thể tiếng Anh).
 */
export function stripAddressUnitPrefix(value: string): string {
  return stripAddressUnitLabel(value).toLowerCase();
}

/** Bỏ dấu tiếng Việt ("đ" xử lý riêng vì NFD không tách được). */
function removeDiacritics(value: string): string {
  return value
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/đ/g, 'd');
}

/**
 * Từ chỉ hướng Việt–Anh để khớp tên hành chính do OSM/Photon dịch:
 * "Phường Quy Nhơn Nam" ~ "South Quy Nhon".
 */
const ADDRESS_DIRECTION_ALIASES: Record<string, string> = {
  nam: 'south',
  bac: 'north',
  dong: 'east',
  tay: 'west',
  trung: 'central',
  south: 'south',
  north: 'north',
  east: 'east',
  west: 'west',
  central: 'central'
};

/**
 * Chuẩn hoá tên hành chính thành tập từ đã sắp xếp, bỏ trùng, để so khớp
 * không phụ thuộc thứ tự từ và cách dịch hướng của geocoder.
 */
function canonicalAddressName(value: string): string {
  const words = removeDiacritics(stripAddressUnitPrefix(value))
    .replace(/[^a-z0-9\s]/g, ' ')
    .split(/\s+/)
    .filter(Boolean)
    .map((word) => ADDRESS_DIRECTION_ALIASES[word] ?? word);

  return [...new Set(words)].sort().join(' ');
}

/**
 * So khớp tên đơn vị hành chính giữa danh mục API và geocoder:
 * bỏ tiền tố/hậu tố, bỏ dấu, chấp nhận viết liền/khác thứ tự từ và
 * tên hướng tiếng Anh ("South Quy Nhon" ~ "Phường Quy Nhơn Nam").
 */
export function addressNamesMatch(left: string, right: string): boolean {
  const leftName = stripAddressUnitPrefix(left);
  const rightName = stripAddressUnitPrefix(right);
  if (!leftName || !rightName) return false;

  const compactLeft = removeDiacritics(leftName).replace(/[^a-z0-9]/g, '');
  const compactRight = removeDiacritics(rightName).replace(/[^a-z0-9]/g, '');
  if (compactLeft && compactRight && (compactLeft.includes(compactRight) || compactRight.includes(compactLeft))) {
    return true;
  }

  const canonicalLeft = canonicalAddressName(leftName);
  return !!canonicalLeft && canonicalLeft === canonicalAddressName(rightName);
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
  const loose = options.find(
    (option) => removeDiacritics(stripAddressUnitPrefix(option.name)) === looseTarget
  );
  if (loose) return loose;

  // Geocoder có thể trả tên không dấu cách ("Saigon" ~ "Sài Gòn") hoặc tên
  // tiếng Anh ("Ho Chi Minh City" ~ "Thành phố Hồ Chí Minh").
  const compactTarget = looseTarget.replace(/\s+/g, '');
  const compact = options.find(
    (option) =>
      removeDiacritics(stripAddressUnitPrefix(option.name)).replace(/\s+/g, '') === compactTarget
  );
  if (compact) return compact;

  // Tên mới có thể bị OSM dịch/đảo thứ tự từ: "South Quy Nhon" ~
  // "Phường Quy Nhơn Nam", "Quy Nhon" ~ "Phường Quy Nhơn".
  const canonicalTarget = canonicalAddressName(target);
  if (!canonicalTarget) return undefined;
  return options.find((option) => canonicalAddressName(option.name) === canonicalTarget);
}
