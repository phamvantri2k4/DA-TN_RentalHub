/** Thông báo trong ứng dụng — khớp BE (Notifications). */
export interface Notification {
  id: number;
  type: string;
  message: string;
  relatedType: string | null;
  relatedId: number | null;
  read: boolean;
  createdAt: string;
}
