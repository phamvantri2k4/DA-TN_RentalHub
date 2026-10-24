/** Định dạng ngày/giờ dùng chung cho các trang hồ sơ. */
export function formatDate(iso: string | null): string {
  const date = iso ? new Date(iso) : null;
  if (!date || Number.isNaN(date.getTime())) return '';

  const pad = (value: number): string => value.toString().padStart(2, '0');
  return `${pad(date.getDate())}/${pad(date.getMonth() + 1)}/${date.getFullYear()}`;
}

export function formatDateTime(iso: string | null): string {
  const date = iso ? new Date(iso) : null;
  if (!date || Number.isNaN(date.getTime())) return '';

  const pad = (value: number): string => value.toString().padStart(2, '0');
  return `${pad(date.getDate())}/${pad(date.getMonth() + 1)}/${date.getFullYear()} ${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

export function formatDateText(iso: string | null, fallback = 'Chưa cập nhật'): string {
  return formatDate(iso) || fallback;
}

export function formatDateTimeText(iso: string | null, fallback = 'Chưa cập nhật'): string {
  return formatDateTime(iso) || fallback;
}
