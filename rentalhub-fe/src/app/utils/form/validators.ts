/** Định dạng email dùng chung cho validate phía client (khớp @Email phía máy chủ). */
export const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

/** Số điện thoại 10-15 chữ số (khớp ràng buộc phía máy chủ). */
export const PHONE_PATTERN = /^[0-9]{10,15}$/;

export function isValidEmail(value: string): boolean {
  return EMAIL_PATTERN.test(value.trim());
}

export function isValidPhone(value: string): boolean {
  return PHONE_PATTERN.test(value.trim());
}
