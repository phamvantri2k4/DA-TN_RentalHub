export type FilterOperation = 'EQ' | 'NE' | 'GT' | 'GTE' | 'LT' | 'LTE' | 'LIKE' | 'IN';

export interface FilterCriteria {
  field: string;
  operation: FilterOperation;
  value: unknown;
}

export interface SearchRequest {
  filters: FilterCriteria[];
}
