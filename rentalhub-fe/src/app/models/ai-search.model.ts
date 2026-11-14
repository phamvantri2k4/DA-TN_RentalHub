/** Kiểu dữ liệu cho tính năng AI Natural Language Room Search (chatbot tìm phòng riêng biệt). */

export type AiRoomSearchSort =
  | 'RELEVANCE'
  | 'PRICE_ASC'
  | 'PRICE_DESC'
  | 'AREA_ASC'
  | 'AREA_DESC'
  | 'NEWEST';

/** Tiêu chí có cấu trúc đã trích xuất từ câu hỏi — hiển thị dạng chip để chỉnh lại. */
export interface AiSearchCriteria {
  keyword: string | null;
  minPrice: number | null;
  maxPrice: number | null;
  minArea: number | null;
  maxArea: number | null;
  amenities: string[];
  location: string | null;
  radiusKm: number | null;
  sort: AiRoomSearchSort;
  locationResolved: boolean;
}

/** Một kết quả phòng thật lấy từ DB (không có trường nào do AI bịa ra). */
export interface AiRoomResult {
  postId: number;
  roomId: number;
  hostelId: number;
  hostelName: string;
  hostelAddress: string | null;
  hostelWard: string | null;
  hostelProvince: string | null;
  roomName: string;
  price: number;
  deposit: number | null;
  area: number | null;
  title: string;
  description: string | null;
  coverImageUrl: string | null;
  distanceKm: number | null;
  matchScore: number;
  semanticSimilarity: number;
  hardConstraintMatch: boolean;
  matchReasons: string[];
  ownerId: number | null;
  ownerName: string | null;
  ownerAverageRating: number | null;
  ownerTotalReviews: number | null;
  createdAt: string | null;
  updatedAt: string | null;
  amenities: string[];
}

export interface AiRoomSearchResponse {
  conversationId: number;
  answer: string;
  criteria: AiSearchCriteria;
  unmetCriteria: string[];
  nearMatch: boolean;
  locationRequested: boolean;
  locationResolved: boolean;
  results: AiRoomResult[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  hasMore: boolean;
  engine: string;
  retrievedDocuments: number;
}

export interface AiRoomSearchRequest {
  message: string;
  conversationId: number | null;
  page: number;
  size: number;
}

export interface AiSearchAmenityOption {
  code: string;
  name: string;
  category: string | null;
}

export interface AiSearchOptions {
  amenities: AiSearchAmenityOption[];
  sortOptions: string[];
  exampleQueries: string[];
}

export interface AiSearchConversationSummary {
  id: number;
  title: string;
  preview: string;
  updatedAt: string;
  messageCount: number;
}

export interface AiSearchSavedMessage {
  id: number;
  role: 'USER' | 'ASSISTANT';
  content: string;
  createdAt: string;
  criteria: AiSearchCriteria | null;
  resultCount: number | null;
  response: AiRoomSearchResponse | null;
}

export interface AiSearchConversationHistory {
  id: number;
  messages: AiSearchSavedMessage[];
}
