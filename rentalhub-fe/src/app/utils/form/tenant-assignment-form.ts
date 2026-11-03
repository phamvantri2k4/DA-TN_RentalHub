import { isValidEmail, isValidPhone } from './validators';

export interface TenantAssignmentFormValue {
  fullName: string;
  phone: string;
  email: string;
  note: string;
}

export function emptyTenantAssignmentForm(): TenantAssignmentFormValue {
  return {
    fullName: '',
    phone: '',
    email: '',
    note: ''
  };
}

/** Validate form thêm người ở chung, khớp ràng buộc của AssignTenantRequest phía máy chủ. */
export function validateTenantAssignmentForm(
  form: TenantAssignmentFormValue
): Record<string, string> {
  const errors: Record<string, string> = {};
  const fullName = form.fullName.trim();
  const phone = form.phone.trim();
  const email = form.email.trim();

  if (!fullName) errors['fullName'] = 'Vui lòng nhập họ tên người ở chung';
  else if (fullName.length > 150) errors['fullName'] = 'Họ tên tối đa 150 ký tự';

  if (!phone) errors['phone'] = 'Vui lòng nhập số điện thoại';
  else if (!isValidPhone(phone)) errors['phone'] = 'Số điện thoại phải gồm 10 đến 15 chữ số';

  if (email && !isValidEmail(email)) errors['email'] = 'Email không đúng định dạng';
  else if (email.length > 254) errors['email'] = 'Email không được vượt quá 254 ký tự';

  if (form.note.trim().length > 500) errors['note'] = 'Ghi chú tối đa 500 ký tự';

  return errors;
}
