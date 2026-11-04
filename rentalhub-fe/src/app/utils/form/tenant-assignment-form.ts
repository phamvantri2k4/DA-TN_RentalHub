import { isValidEmail, isValidPhone } from './validators';

export interface TenantAssignmentFormValue {
  fullName: string;
  phone: string;
  email: string;
  note: string;
  /** Ngày bắt đầu ở (datetime-local); bỏ trống thì tính từ hiện tại. */
  startDate: string;
  /** Phí phụ thu thỏa thuận/tháng (chuỗi nhập thô); bỏ trống hoặc 0 = không có. */
  additionalRent: string;
}

export function emptyTenantAssignmentForm(): TenantAssignmentFormValue {
  return {
    fullName: '',
    phone: '',
    email: '',
    note: '',
    startDate: '',
    additionalRent: ''
  };
}

/** Validate form thêm người ở (move-in), khớp ràng buộc của AssignTenantRequest phía máy chủ. */
export function validateTenantAssignmentForm(
  form: TenantAssignmentFormValue
): Record<string, string> {
  const errors: Record<string, string> = {};
  const fullName = form.fullName.trim();
  const phone = form.phone.trim();
  const email = form.email.trim();
  // additionalRent có thể là number khi binding input number trước đây → ép về chuỗi.
  const additionalRent = form.additionalRent == null ? '' : String(form.additionalRent).trim();

  if (!fullName) errors['fullName'] = 'Vui lòng nhập họ tên người ở chung';
  else if (fullName.length > 150) errors['fullName'] = 'Họ tên tối đa 150 ký tự';

  if (!phone) errors['phone'] = 'Vui lòng nhập số điện thoại';
  else if (!isValidPhone(phone)) errors['phone'] = 'Số điện thoại phải gồm 10 đến 15 chữ số';

  if (email && !isValidEmail(email)) errors['email'] = 'Email không đúng định dạng';
  else if (email.length > 254) errors['email'] = 'Email không được vượt quá 254 ký tự';

  if (form.note.trim().length > 500) errors['note'] = 'Ghi chú tối đa 500 ký tự';

  if (additionalRent) {
    const rent = Number(additionalRent);
    if (!Number.isFinite(rent) || rent < 0) {
      errors['additionalRent'] = 'Phí phụ thu phải là số lớn hơn hoặc bằng 0';
    } else if (rent > 0 && !/^\d+(\.\d{1,2})?$/.test(additionalRent)) {
      errors['additionalRent'] = 'Phí phụ thu tối đa 2 chữ số thập phân';
    }
  }

  return errors;
}

/** Ghi nhận người chuyển đi (move-out): ngày chuyển đi + ghi chú. */
export interface TenantMoveOutFormValue {
  moveOutDate: string;
  note: string;
}

export function emptyTenantMoveOutForm(): TenantMoveOutFormValue {
  return { moveOutDate: '', note: '' };
}

export function validateTenantMoveOutForm(form: TenantMoveOutFormValue): Record<string, string> {
  const errors: Record<string, string> = {};

  if (!form.moveOutDate) {
    errors['moveOutDate'] = 'Vui lòng chọn ngày chuyển đi';
  }

  if (form.note.trim().length > 500) errors['note'] = 'Ghi chú tối đa 500 ký tự';

  return errors;
}
