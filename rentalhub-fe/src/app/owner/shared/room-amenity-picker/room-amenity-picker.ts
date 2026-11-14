import { ChangeDetectionStrategy, Component, EventEmitter, Input, Output } from '@angular/core';

import { AmenityOption } from '../../../models/room.model';

interface AmenityGroup {
  key: string;
  label: string;
  items: AmenityOption[];
}

/** Nhãn tiếng Việt cho các nhóm tiện ích có thật trong bảng Amenities. */
const CATEGORY_LABELS: Record<string, string> = {
  ROOM_FEATURE: 'Đặc điểm phòng',
  APPLIANCE: 'Thiết bị',
  FACILITY: 'Tiện ích chung',
  POLICY: 'Quy định',
  SECURITY: 'An ninh',
};

/**
 * Phần chọn tiện ích dùng chung cho biểu mẫu tạo và sửa phòng. Component chỉ hiển thị trạng thái do
 * trang cha truyền vào và phát sự kiện khi người dùng chọn/bỏ chọn; việc tải danh mục và lưu do
 * trang cha quyết định để mỗi luồng giữ một nút lưu duy nhất.
 */
@Component({
  selector: 'app-room-amenity-picker',
  templateUrl: './room-amenity-picker.html',
  styleUrl: './room-amenity-picker.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class RoomAmenityPickerComponent {
  @Input() options: AmenityOption[] = [];
  @Input() selected: ReadonlySet<string> = new Set<string>();
  @Input() loading = false;
  @Input() error = '';
  @Input() disabled = false;
  @Input() hint = 'Tiện ích được lưu cùng thông tin phòng khi bạn bấm “Lưu thay đổi”.';

  @Output() readonly toggled = new EventEmitter<string>();
  @Output() readonly retryRequested = new EventEmitter<void>();

  get groups(): AmenityGroup[] {
    const buckets = new Map<string, AmenityGroup>();
    for (const option of this.options) {
      const raw = option.category?.trim() ?? '';
      const known = raw !== '' && CATEGORY_LABELS[raw] !== undefined;
      const key = known ? raw : 'OTHER';
      const bucket = buckets.get(key);
      if (bucket) {
        bucket.items.push(option);
      } else {
        buckets.set(key, { key, label: known ? CATEGORY_LABELS[raw] : 'Khác', items: [option] });
      }
    }
    return [...buckets.values()];
  }

  get selectedCount(): number {
    return this.selected.size;
  }

  isSelected(code: string): boolean {
    return this.selected.has(code);
  }

  onToggle(code: string): void {
    if (this.disabled) return;
    this.toggled.emit(code);
  }
}
