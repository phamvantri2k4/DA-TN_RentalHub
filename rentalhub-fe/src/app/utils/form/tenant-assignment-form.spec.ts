import { describe, expect, it } from 'vitest';

import {
  TenantAssignmentFormValue,
  emptyTenantAssignmentForm,
  validateTenantAssignmentForm
} from './tenant-assignment-form';

function validForm(
  overrides: Partial<TenantAssignmentFormValue> = {}
): TenantAssignmentFormValue {
  return {
    ...emptyTenantAssignmentForm(),
    fullName: 'Nguyễn Văn B',
    phone: '0336314908',
    email: 'bnguyen@gmail.com',
    note: 'Bạn của người thuê chính',
    ...overrides
  };
}

describe('validateTenantAssignmentForm', () => {
  it('chấp nhận form hợp lệ khi phí phụ thu là chuỗi', () => {
    expect(validateTenantAssignmentForm(validForm({ additionalRent: '200000' }))).toEqual({});
  });

  it('không ném lỗi khi phí phụ thu là number (input number cũ)', () => {
    const form = validForm();
    // Mô phỏng giá trị runtime do NumberValueAccessor sinh ra trước đây.
    (form as unknown as { additionalRent: number }).additionalRent = 200000;

    expect(() => validateTenantAssignmentForm(form)).not.toThrow();
    expect(validateTenantAssignmentForm(form)).toEqual({});
  });

  it('báo lỗi khi phí phụ thu âm', () => {
    expect(validateTenantAssignmentForm(validForm({ additionalRent: '-1' })))
      .toHaveProperty('additionalRent');
  });

  it('cho phép bỏ trống phí phụ thu', () => {
    expect(validateTenantAssignmentForm(validForm())).toEqual({});
  });
});