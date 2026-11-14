import { RoomReviewSummary } from '../../models/review.model';

/** UI-only sample data. Never persisted or sent to the backend. */
export const ROOM_REVIEW_DEMO: RoomReviewSummary = {
  roomId: 0,
  totalReviews: 8,
  averageRating: 4.1,
  ratingDistribution: { oneStar: 0, twoStars: 1, threeStars: 1, fourStars: 3, fiveStars: 3 },
  sentimentDistribution: { positive: 6, neutral: 1, negative: 1, mixed: 0 },
  aspectStatistics: [
    { aspect: 'Cleanliness', mentions: 5, positive: 4, neutral: 1, negative: 0 },
    { aspect: 'Location', mentions: 4, positive: 3, neutral: 0, negative: 1 },
    { aspect: 'Utilities', mentions: 3, positive: 1, neutral: 0, negative: 2 },
    { aspect: 'Landlord', mentions: 3, positive: 3, neutral: 0, negative: 0 }
  ],
  reviews: [
    { id: -1, rating: 5, comment: 'Phòng sạch sẽ, chủ trọ hỗ trợ nhanh và thân thiện.', createdAt: '2026-10-20T10:00:00' },
    { id: -2, rating: 4, comment: 'Khu vực thuận tiện, phòng thoáng; giờ cao điểm hơi ồn.', createdAt: '2026-10-18T10:00:00' },
    { id: -3, rating: 2, comment: 'Tiền điện nước hơi cao so với kỳ vọng.', createdAt: '2026-10-15T10:00:00' }
  ],
  summary: 'Người thuê thường khen phòng sạch, chủ trọ hỗ trợ tốt và vị trí thuận tiện. Một số ý kiến lưu ý tiếng ồn và chi phí điện nước.',
  positiveAspects: ['Vệ sinh', 'Cách hỗ trợ của chủ trọ'],
  negativeAspects: ['Chi phí điện nước', 'Tiếng ồn'],
  status: 'READY',
  lastSummarizedAt: '2026-10-21T10:00:00'
};
