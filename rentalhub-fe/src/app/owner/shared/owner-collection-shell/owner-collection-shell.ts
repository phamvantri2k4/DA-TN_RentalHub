import { Component, EventEmitter, Input, Output } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { CaptureOriginDirective } from '../../../utils/navigation/capture-origin.directive';

export type OwnerCollectionVariant = 'hostel' | 'listing';

/** Shared presentation shell for the owner hostel and listing collection pages. */
@Component({
  selector: 'app-owner-collection-shell',
  imports: [FormsModule, RouterLink, CaptureOriginDirective],
  templateUrl: './owner-collection-shell.html',
  styleUrls: ['../../hostel-list/hostel-list.css', './owner-collection-shell.css']
})
export class OwnerCollectionShellComponent {
  @Input({ required: true }) pageTitle!: string;
  @Input({ required: true }) itemNoun!: string;
  @Input({ required: true }) ctaLink!: string;
  @Input({ required: true }) ctaLabel!: string;
  @Input({ required: true }) searchPlaceholder!: string;
  @Input({ required: true }) searchAriaLabel!: string;
  @Input({ required: true }) emptyMessage!: string;
  @Input({ required: true }) emptyCtaLabel!: string;
  @Input() emptyCtaLink = '';
  @Input() variant: OwnerCollectionVariant = 'hostel';
  @Input() totalElements = 0;
  @Input() keyword = '';
  @Input() loading = true;
  @Input() loadingMore = false;
  @Input() errorMessage = '';
  @Input() isEmpty = false;
  @Input() itemCount = 0;

  /** Bộ lọc phụ trong header (ví dụ trạng thái tin đăng); ẩn khi danh sách rỗng. */
  @Input() filterOptions: ReadonlyArray<{ value: string; label: string }> = [];
  @Input() filterValue = '';
  @Input() filterAriaLabel = 'Lọc danh sách';

  @Output() searchChange = new EventEmitter<string>();
  @Output() searchClear = new EventEmitter<void>();
  @Output() retry = new EventEmitter<void>();
  @Output() scrolledToEnd = new EventEmitter<void>();
  @Output() filterChange = new EventEmitter<string>();

  /** Cuộn gần cuối khung danh sách → báo cho trang nạp thêm dữ liệu. */
  onBodyScroll(event: Event): void {
    const element = event.target as HTMLElement | null;
    if (!element || this.loadingMore) return;

    const remaining = element.scrollHeight - element.scrollTop - element.clientHeight;
    if (remaining <= 160) {
      this.scrolledToEnd.emit();
    }
  }

  get hasKeyword(): boolean {
    return this.keyword.trim().length > 0;
  }

  get hasFilter(): boolean {
    return this.filterValue.trim().length > 0;
  }

  get emptyTitle(): string {
    if (this.hasKeyword) {
      return `Không tìm thấy ${this.itemNoun} phù hợp`;
    }
    if (this.hasFilter) {
      return `Không có ${this.itemNoun} ở trạng thái này`;
    }
    return `Bạn chưa có ${this.itemNoun} nào`;
  }

  clearEmptyState(): void {
    if (this.hasKeyword) {
      this.searchClear.emit();
    }
    if (this.hasFilter) {
      this.filterChange.emit('');
    }
  }
}
