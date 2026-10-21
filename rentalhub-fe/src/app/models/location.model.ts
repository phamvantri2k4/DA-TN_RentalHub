export type LocationSelectionSource = 'address' | 'manual' | 'current';

/** Tọa độ địa lý dùng chung cho bản đồ chọn vị trí và minimap. */
export interface SelectedLocation {
  latitude: number;
  longitude: number;
  /** Nguồn chọn vị trí: địa chỉ tự geocode, người dùng chọn, hoặc vị trí hiện tại. */
  source?: LocationSelectionSource;
}
