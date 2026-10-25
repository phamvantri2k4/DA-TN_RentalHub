export type FilterOperation = 'EQ' | 'NE' | 'GT' | 'GTE' | 'LT' | 'LTE' | 'LIKE' | 'IN';

export interface FilterCriteria {
  field: string;
  operation: FilterOperation;
  value: unknown;
}

export type SortDirection = 'ASC' | 'DESC';

export interface SortCriteria {
  field: string;
  direction: SortDirection;
}

export interface SearchRequest {
  filters: FilterCriteria[];
  sorts?: SortCriteria[];
}
