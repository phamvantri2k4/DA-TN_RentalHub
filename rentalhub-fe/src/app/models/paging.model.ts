export interface PageData<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface PageListQuery {
  page: number;
  size: number;
  keyword?: string;
}
