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
