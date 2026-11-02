import { Component, EventEmitter, Input, Output } from '@angular/core';

import { AvatarComponent } from '../../../components/avatar/avatar';
import { formatDate } from '../../../utils/display/date-format';
import { formatRoomPrice } from '../../../utils/display/room-display';

/** Thông tin người thuê lấy từ hợp đồng thuê hiện tại của phòng. */
export interface RoomTenantSummary {
  fullName: string;
  avatarUrl?: string | null;
  contractStatusLabel: string;
  phone?: string | null;
  email?: string | null;
  startDate?: string | null;
  endDate?: string | null;
  monthlyPrice?: number | null;
  deposit?: number | null;
  paymentDueDay?: number | null;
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

  formatDateValue(value: string | null | undefined): string {
    return formatDate(value ?? null) || 'Chưa cập nhật';
  }

  formatPrice(value: number | null | undefined): string {
    return value === null || value === undefined ? 'Chưa cập nhật' : formatRoomPrice(value);
  }
}
