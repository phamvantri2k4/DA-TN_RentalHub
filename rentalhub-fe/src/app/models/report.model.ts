/** Trạng thái xử lý báo cáo — khớp BE (PostReports.Status). */
export type ReportStatus = 'PENDING' | 'REVIEWING' | 'ACCEPTED' | 'REJECTED' | 'CLOSED';

/** Báo cáo vi phạm một tin đăng. */
export interface Report {
  id: number;
  postId: number;
  postTitle: string;
  roomId: number;
  roomName: string;
  hostelName: string;
  ownerId: number;
  ownerName: string;
  reporterId: number;
  reporterName: string;
  reason: string;
  description: string | null;
  status: ReportStatus;
  reviewedById: number | null;
  reviewedByName: string | null;
  reviewNote: string | null;
  createdAt: string;
  reviewedAt: string | null;
}

export interface CreateReportPayload {
  reason: string;
  description?: string;
}

export interface ReviewReportPayload {
  reviewNote?: string;
}
