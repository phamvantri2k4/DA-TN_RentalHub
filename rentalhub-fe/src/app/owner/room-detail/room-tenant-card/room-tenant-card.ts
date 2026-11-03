import { Component, EventEmitter, Input, Output } from '@angular/core';

import { RoomTenantEntry } from '../../../models/room.model';
import { AvatarComponent } from '../../../components/avatar/avatar';
import { formatDate } from '../../../utils/display/date-format';
import { formatRoomPrice } from '../../../utils/display/room-display';
import { contractStatusLabel } from '../../../utils/display/contract-display';

/** Dữ liệu người thuê của phòng: người thuê chính + các người ở chung cùng phòng. */
export interface RoomTenantSummary {
  primaryTenant: RoomTenantEntry | null;
  coTenants: RoomTenantEntry[];
}

@Component({
  selector: 'app-room-tenant-card',
  imports: [AvatarComponent],
  templateUrl: './room-tenant-card.html',
  styleUrls: ['../room-detail-card-shared.css', './room-tenant-card.css'],
})
export class RoomTenantCardComponent {
  @Input() tenant: RoomTenantSummary | null = null;
  @Input() loading = false;
  @Input() errorMessage = '';
  @Output() retry = new EventEmitter<void>();
  @Output() assign = new EventEmitter<void>();
  @Output() remove = new EventEmitter<number>();

  get hasTenant(): boolean {
    return !!this.tenant?.primaryTenant || this.coTenants.length > 0;
  }

  /** Danh sách người ở chung, luôn là mảng để template không lỗi khi API thiếu dữ liệu. */
  get coTenants(): RoomTenantEntry[] {
    return this.tenant?.coTenants ?? [];
  }

  /** Chỉ cho thêm người ở khi hợp đồng đang hiệu lực (ACTIVE) — khớp guard của máy chủ. */
  get canAssign(): boolean {
    return this.tenant?.primaryTenant?.contractStatus === 'ACTIVE';
  }

  /** Ghi nhận chuyển đi; bỏ qua nếu người ở chung không có mã phân công. */
  removeCoTenant(coTenant: RoomTenantEntry): void {
    if (coTenant.assignmentId === null || coTenant.assignmentId === undefined) return;
    this.remove.emit(coTenant.assignmentId);
  }

  statusLabel(entry: RoomTenantEntry): string {
    switch (entry.contractStatus) {
      case 'DRAFT':
        return 'Đã giữ phòng';
      case 'PENDING_SIGNATURE':
        return 'Chờ nhận phòng';
      case 'ACTIVE':
        return 'Đang thuê';
      default:
        return contractStatusLabel(entry.contractStatus);
    }
  }

  formatDateValue(value: string | null | undefined): string {
    return formatDate(value ?? null) || 'Chưa cập nhật';
  }

  formatPrice(value: number | null | undefined): string {
    return value === null || value === undefined ? 'Chưa cập nhật' : formatRoomPrice(value);
  }
}
