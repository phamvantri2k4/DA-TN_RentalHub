import { Component, EventEmitter, Input, Output } from '@angular/core';

import { AvatarComponent } from '../../../components/avatar/avatar';
import { formatDate } from '../../../utils/display/date-format';

/** Dữ liệu người thuê tối thiểu để card có thể dùng lại khi API hợp đồng được bổ sung. */
export interface RoomTenantSummary {
  fullName: string;
  avatarUrl?: string | null;
  rentalStatusLabel: string;
  phone?: string | null;
  email?: string | null;
  startDate?: string | null;
  endDate?: string | null;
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
}
