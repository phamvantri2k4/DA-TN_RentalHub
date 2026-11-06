import { describe, expect, it } from 'vitest';

import {
  invoiceOverdueDays,
  paymentMethodLabel,
  paymentRecordStatusLabel
} from './invoice-display';

describe('invoiceOverdueDays', () => {
  it('returns null when the invoice is not overdue', () => {
    expect(invoiceOverdueDays('2020-01-01', 'UNPAID')).toBeNull();
    expect(invoiceOverdueDays('2020-01-01', 'PAID')).toBeNull();
  });

  it('returns null for a missing or invalid due date', () => {
    expect(invoiceOverdueDays(null, 'OVERDUE')).toBeNull();
    expect(invoiceOverdueDays(undefined, 'OVERDUE')).toBeNull();
    expect(invoiceOverdueDays('', 'OVERDUE')).toBeNull();
    expect(invoiceOverdueDays('not-a-date', 'OVERDUE')).toBeNull();
  });

  it('returns the number of days past due for an overdue invoice', () => {
    const days = invoiceOverdueDays('2020-01-01', 'OVERDUE');

    expect(days).not.toBeNull();
    expect(days).toBeGreaterThan(0);
  });

  it('returns null when the due date is still in the future', () => {
    const future = new Date(Date.now() + 7 * 86_400_000);
    const iso = `${future.getFullYear()}-${String(future.getMonth() + 1).padStart(2, '0')}-${String(
      future.getDate()
    ).padStart(2, '0')}`;

    expect(invoiceOverdueDays(iso, 'OVERDUE')).toBeNull();
  });
});

describe('payment labels', () => {
  it('maps payment methods to Vietnamese labels', () => {
    expect(paymentMethodLabel('CASH')).toBe('Tiền mặt');
    expect(paymentMethodLabel('BANK_TRANSFER')).toBe('Chuyển khoản');
    expect(paymentMethodLabel('UNKNOWN')).toBe('UNKNOWN');
  });

  it('maps payment record statuses to Vietnamese labels', () => {
    expect(paymentRecordStatusLabel('SUCCESS')).toBe('Thành công');
    expect(paymentRecordStatusLabel('PENDING')).toBe('Đang chờ');
    expect(paymentRecordStatusLabel('FAILED')).toBe('Thất bại');
    expect(paymentRecordStatusLabel('REFUNDED')).toBe('Đã hoàn');
  });
});
