import { Component, Input, output } from '@angular/core';

import { formatDateTime } from '../../../utils/display/date-format';
import { formatRoomPrice } from '../../../utils/display/room-display';

export type RoomTransferStatusTone = 'success' | 'pending' | 'failed' | 'neutral';

/** Dữ liệu một dòng lịch sử chuyển tiền của phòng. */
export interface RoomTransferRecord {
  id: number;
  /** Hóa đơn phát sinh khoản chuyển tiền này — bấm dòng để mở chi tiết. */
  invoiceId: number;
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

  /** Bấm một dòng chuyển tiền → mở chi tiết hóa đơn tương ứng. */
  readonly transferClick = output<number>();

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
