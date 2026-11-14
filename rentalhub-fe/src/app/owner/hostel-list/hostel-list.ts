import { ChangeDetectorRef, Component } from '@angular/core';

import { Hostel } from '../../models/hostel.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { OwnerCollectionListBase } from '../shared/owner-collection-list-base';
import { OwnerCollectionShellComponent } from '../shared/owner-collection-shell/owner-collection-shell';
import { HostelCardComponent } from '../hostel-card/hostel-card';

const PAGE_SIZE = 9;

@Component({
  selector: 'app-owner-hostel-list',
  imports: [OwnerCollectionShellComponent, HostelCardComponent],
  templateUrl: './hostel-list.html',
  styleUrl: './hostel-list.css'
})
export class OwnerHostelListComponent extends OwnerCollectionListBase<Hostel> {
  /** Số yêu cầu PENDING theo từng nhà trọ — hiện badge cho chủ trọ biết trọ nào đang được yêu cầu. */
  pendingByHostel = new Map<number, number>();

  constructor(
    private http: HttpService,
    private toast: ToastService,
    cdr: ChangeDetectorRef
  ) {
    super(cdr, {
      pageSize: PAGE_SIZE,
      emptyDataMessage: 'Máy chủ không trả về danh sách nhà trọ.',
      loadErrorMessage: 'Không thể tải danh sách nhà trọ. Vui lòng thử lại.'
    });
  }

  override ngOnInit(): void {
    super.ngOnInit();
    this.loadPendingCounts();
  }

  /** Tally yêu cầu PENDING theo hostelId; badge phụ trợ nên lỗi bị bỏ qua. */
  private loadPendingCounts(): void {
    this.http.rentalRequests(0, 100, 'PENDING', null).subscribe({
      next: (res) => {
        const counts = new Map<number, number>();
        for (const request of res.data?.content ?? []) {
          counts.set(request.hostelId, (counts.get(request.hostelId) ?? 0) + 1);
        }
        this.pendingByHostel = counts;
        this.cdr.markForCheck();
      },
      error: () => {
        // Không chặn danh sách chính khi đếm yêu cầu thất bại.
      }
    });
  }

  get hostels(): Hostel[] {
    return this.items;
  }

  onHostelDeleted(hostelId: number): void {
    this.removeItem((hostel) => hostel.id === hostelId);
    this.toast.show(`Đã xoá nhà trọ thành công.`);
  }

  protected fetchPage(keyword: string) {
    return this.http.hostelList({
      page: this.page,
      size: this.pageSize,
      keyword
    });
  }
}
