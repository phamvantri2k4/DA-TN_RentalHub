import { ChangeDetectorRef, Component } from '@angular/core';
import { RouterLink } from '@angular/router';

import { Listing } from '../../models/listing.model';
import { HttpService } from '../../services/http-service';
import { formatDateTimeText } from '../../utils/display/date-format';
import { listingStatusClass, listingStatusLabel } from '../../utils/display/listing-display';
import { OwnerCollectionListBase } from '../shared/owner-collection-list-base';
import { OwnerCollectionShellComponent } from '../shared/owner-collection-shell/owner-collection-shell';

const PAGE_SIZE = 9;

@Component({
  selector: 'app-owner-listing-list',
  imports: [OwnerCollectionShellComponent, RouterLink],
  styleUrls: ['../shared/listing-status.css', './listing-list.css'],
  templateUrl: './listing-list.html'
})
export class OwnerListingListComponent extends OwnerCollectionListBase<Listing> {
  readonly listingStatusText = listingStatusLabel;
  readonly listingStatusTone = listingStatusClass;
  readonly createdAtText = formatDateTimeText;

  constructor(
    private http: HttpService,
    cdr: ChangeDetectorRef
  ) {
    super(cdr, {
      pageSize: PAGE_SIZE,
      emptyDataMessage: 'Máy chủ không trả về danh sách tin đăng.',
      loadErrorMessage: 'Không thể tải danh sách tin đăng. Vui lòng thử lại.'
    });
  }

  get listings(): Listing[] {
    return this.items;
  }

  descriptionPreview(value: string): string {
    const text = (value ?? '').replace(/\s+/g, ' ').trim();
    return text.length > 150 ? `${text.slice(0, 150)}…` : text;
  }

  protected fetchPage(keyword: string) {
    return this.http.postList({
      page: this.page,
      size: this.pageSize,
      keyword
    });
  }
}
