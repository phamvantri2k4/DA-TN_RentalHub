import { RentalContractStatus } from './rental-contract.model';

/** Trạng thái hiển thị của review — Admin chỉ được ẩn/hiện, không xóa dữ liệu gốc. */
export type ReviewStatus = 'VISIBLE' | 'HIDDEN';

/** Một đánh giá đã xác minh qua hợp đồng — gắn với Owner, độc lập Post/Room. */
export interface Review {
  id: number;
  rentalContractId: number;
  tenantId: number;
  tenantName: string;
  tenantAvatarUrl: string | null;
  ownerId: number;
  roomId: number | null;
  roomName: string | null;
  rating: number;
  comment: string;
  status: ReviewStatus;
  createdAt: string;
  updatedAt: string | null;
}

/** Thống kê uy tín của một chủ trọ (theo OwnerId, không theo PostId). */
export interface OwnerReviewSummary {
  ownerId: number;
  totalReviews: number;
  averageRating: number;
  fiveStars: number;
  fourStars: number;
  threeStars: number;
  twoStars: number;
  oneStars: number;
}

export interface RoomReviewSummary {
  roomId: number;
  totalReviews: number;
  averageRating: number | null;
  ratingDistribution: { oneStar: number; twoStars: number; threeStars: number; fourStars: number; fiveStars: number };
  sentimentDistribution: { positive: number; neutral: number; negative: number; mixed: number };
  aspectStatistics: { aspect: string; mentions: number; positive: number; neutral: number; negative: number }[];
  reviews: { id: number; rating: number; comment: string; createdAt: string }[];
  summary: string | null;
  positiveAspects: string[];
  negativeAspects: string[];
  status: 'DIRTY' | 'READY' | 'FAILED';
  lastSummarizedAt: string | null;
}

/** Kết quả kiểm tra quyền đánh giá một hợp đồng. */
export interface ContractReviewEligibility {
  contractId: number;
  eligible: boolean;
  roomName: string;
  hostelName: string;
  ownerId: number;
  ownerName: string;
  startDate: string;
  endDate: string | null;
  endedAt: string | null;
  monthsRented: number;
  minMonthsRequired: number;
  alreadyReviewed: boolean;
  existingReviewId: number | null;
  reasons: string[];
}

export interface CreateReviewPayload {
  rentalContractId: number;
  rating: number;
  comment: string;
}

export interface UpdateReviewPayload {
  rating?: number;
  comment?: string;
}
