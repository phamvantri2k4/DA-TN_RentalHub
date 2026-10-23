import { Component, Input } from '@angular/core';

import { formatDateTime } from '../../../utils/display/date-format';
import { formatRoomPrice } from '../../../utils/display/room-display';

export type RoomTransferStatusTone = 'success' | 'pending' | 'failed' | 'neutral';

/** Dữ liệu giao dịch tối thiểu để card có thể dùng lại khi API thanh toán được bổ sung. */
export interface RoomTransferRecord {
  id: number;
  occurredAt: string;
  amount: number;
  description?: string | null;
  statusLabel: string;
  statusTone?: RoomTransferStatusTone;
}

@Component({
  selector: 'app-room-transfer-history-card',
  imports: [],
  templateUrl: './room-transfer-history-card.html',
  styleUrls: ['../room-detail-card-shared.css', './room-transfer-history-card.css'],
})
export class RoomTransferHistoryCardComponent {
  @Input() transfers: RoomTransferRecord[] = [];

  formatAmount(amount: number): string {
    return formatRoomPrice(amount);
  }

  formatDateValue(value: string): string {
    return formatDateTime(value) || 'Chưa cập nhật';
  }

  statusToneClass(transfer: RoomTransferRecord): string {
    return `status-${transfer.statusTone ?? 'neutral'}`;
  }
}
