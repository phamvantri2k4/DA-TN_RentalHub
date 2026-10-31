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

/** Thời gian tương đối kiểu bảng tin: "Vừa xong", "5 phút trước", "2 ngày trước"... */
export function formatRelativeTime(iso: string | null, now: Date = new Date()): string {
  const date = iso ? new Date(iso) : null;
  if (!date || Number.isNaN(date.getTime())) return '';

  const diffMs = now.getTime() - date.getTime();
  if (diffMs < 60_000) return 'Vừa xong';

  const minutes = Math.floor(diffMs / 60_000);
  if (minutes < 60) return `${minutes} phút trước`;

  const hours = Math.floor(minutes / 60);
  if (hours < 24) return `${hours} giờ trước`;

  const days = Math.floor(hours / 24);
  if (days < 7) return `${days} ngày trước`;

  return formatDateText(iso);
}
