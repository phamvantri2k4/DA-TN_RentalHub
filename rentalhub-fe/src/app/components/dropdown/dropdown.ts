import { Component, ElementRef, EventEmitter, HostListener, Input, Output } from '@angular/core';

export interface DropdownOption {
  value: string;
  label: string;
  /** Lựa chọn hiển thị nhưng không cho phép chọn (ví dụ phòng đã có bài đăng). */
  disabled?: boolean;
}

@Component({
  selector: 'app-dropdown',
  templateUrl: './dropdown.html',
  styleUrl: './dropdown.css'
})
export class DropdownComponent {
  @Input() options: DropdownOption[] = [];
  @Input() value = '';
  @Input() ariaLabel = '';
  @Input() controlId = '';
  @Input() disabled = false;
  /** Cho phép gõ để lọc nhanh danh sách lựa chọn. */
  @Input() searchable = false;
  @Input() searchPlaceholder = '';

  @Output() valueChange = new EventEmitter<string>();

  open = false;
  activeIndex = -1;
  /** Panel mở ngược lên trên khi bên dưới không đủ chỗ. */
  openUp = false;
  /** Từ khóa đang gõ khi dropdown ở chế độ tìm kiếm. */
  query = '';

  constructor(private readonly host: ElementRef<HTMLElement>) {}

  get selectedLabel(): string {
    return this.options.find((option) => option.value === this.value)?.label ?? '';
  }

  /** Giá trị hiển thị trên ô nhập: lúc mở panel hiển thị từ khóa, lúc đóng hiển thị lựa chọn. */
  get displayValue(): string {
    return this.searchable && this.open ? this.query : this.selectedLabel;
  }

  get filteredOptions(): DropdownOption[] {
    if (!this.searchable) return this.options;

    const keyword = this.normalize(this.query);
    if (!keyword) return this.options;

    return this.options.filter((option) => this.normalize(option.label).includes(keyword));
  }

  optionId(index: number): string | null {
    return this.controlId ? `${this.controlId}-option-${index}` : null;
  }

  toggle(): void {
    if (this.disabled) return;

    if (this.open) {
      this.close();
      return;
    }

    this.openPanel();
  }

  choose(option: DropdownOption): void {
    if (option.disabled) return;

    this.open = false;
    this.query = '';
    this.value = option.value;
    this.valueChange.emit(option.value);
  }

  onSearchFocus(): void {
    if (this.disabled || this.open) return;
    this.openSearchPanel();
  }

  onSearchClick(event: MouseEvent): void {
    if (this.disabled || this.open) return;

    const input = this.host.nativeElement.querySelector<HTMLInputElement>('.dropdown-search');
    if (input && event.target !== input) {
      input.focus();
    }

    this.openSearchPanel();
  }

  onSearchInput(event: Event): void {
    const input = event.target as HTMLInputElement;
    const wasOpen = this.open;
    const selected = this.selectedLabel;

    let next = input.value;
    if (!wasOpen && selected && next !== selected && next.startsWith(selected)) {
      next = next.slice(selected.length);
    }

    this.query = next;
    if (!wasOpen) {
      this.openUp = this.shouldOpenUp();
    }
    this.open = true;
    this.syncActive();
    this.scrollActiveIntoView();
  }

  onTriggerKeydown(event: KeyboardEvent): void {
    if (this.disabled) return;

    switch (event.key) {
      case 'ArrowDown':
      case 'ArrowUp': {
        event.preventDefault();

        if (!this.open) {
          this.openPanel();
          return;
        }

        this.moveActive(event.key === 'ArrowDown' ? 1 : -1);
        return;
      }
      case 'Enter': {
        event.preventDefault();

        if (!this.open) {
          this.openPanel();
          return;
        }

        const option = this.visibleOptions[this.activeIndex];
        if (option && !option.disabled) {
          this.choose(option);
        }
        return;
      }
      case ' ': {
        if (this.searchable) return;

        event.preventDefault();

        if (!this.open) {
          this.openPanel();
          return;
        }

        const option = this.visibleOptions[this.activeIndex];
        if (option && !option.disabled) {
          this.choose(option);
        }
        return;
      }
      case 'Escape':
        if (this.open) {
          event.stopPropagation();
          this.close();
        }
        return;
      case 'Tab':
        this.close();
        return;
      default:
        return;
    }
  }

  @HostListener('document:click', ['$event'])
  onDocumentClick(event: MouseEvent): void {
    if (!this.open) return;

    const target = event.target as Node;
    if (this.host.nativeElement.contains(target)) return;

    // Bấm vào label của chính dropdown này vẫn được coi như bấm vào ô nhập.
    const element = target instanceof Element ? target : null;
    const label = element?.closest('label[for]');
    if (label && this.controlId && label.getAttribute('for') === this.controlId) return;

    this.close();
  }

  private get visibleOptions(): DropdownOption[] {
    return this.filteredOptions;
  }

  private openPanel(): void {
    if (this.searchable) {
      this.openSearchPanel();
      return;
    }

    this.open = true;
    this.openUp = this.shouldOpenUp();
    this.syncActive();
    this.scrollActiveIntoView();
  }

  private openSearchPanel(): void {
    this.open = true;
    this.query = '';
    this.openUp = this.shouldOpenUp();
    this.syncActive();
    this.scrollActiveIntoView();
  }

  private close(): void {
    this.open = false;
    this.query = '';
    this.activeIndex = -1;
  }

  /**
   * Chọn hướng mở panel trước khi panel được vẽ (dựa trên chiều cao ước lượng),
   * tránh vẽ ở dưới rồi lật lên gây nhảy/rung giao diện:
   * panel lật lên khi bên dưới không đủ chỗ hiển thị.
   */
  private shouldOpenUp(): boolean {
    const rect = this.host.nativeElement.getBoundingClientRect();
    const spaceBelow = window.innerHeight - rect.bottom - 10;
    const spaceAbove = rect.top - 10;

    return spaceBelow < this.estimatedPanelHeight() && spaceAbove > spaceBelow;
  }

  /** Chiều cao gần đúng của panel trước khi render (kích thước gốc xem trong dropdown.css). */
  private estimatedPanelHeight(): number {
    const configured = Number.parseFloat(
      getComputedStyle(this.host.nativeElement).getPropertyValue('--dropdown-panel-max-height')
    );
    const maxHeight = Number.isFinite(configured) ? configured : 280;

    return Math.min(this.visibleOptions.length * 38 + 14, maxHeight);
  }

  /** Di chuyển lựa chọn đang xét, bỏ qua các lựa chọn bị khoá. */
  private moveActive(step: number): void {
    const options = this.visibleOptions;
    const count = options.length;
    if (count === 0) return;

    let index = this.activeIndex;
    for (let attempt = 0; attempt < count; attempt++) {
      index = (index + step + count) % count;
      if (!options[index]?.disabled) {
        this.activeIndex = index;
        this.scrollActiveIntoView();
        return;
      }
    }
  }

  private syncActive(): void {
    const options = this.visibleOptions;
    const selectedIndex = options.findIndex(
      (option) => option.value === this.value && !option.disabled
    );
    const firstEnabledIndex = options.findIndex((option) => !option.disabled);
    this.activeIndex = selectedIndex >= 0 ? selectedIndex : firstEnabledIndex;
  }

  /** Cuộn lựa chọn đang xét vào tầm nhìn — chỉ chỉnh scrollTop của panel, không đụng tới scroll của trang. */
  private scrollActiveIntoView(): void {
    setTimeout(() => {
      if (this.activeIndex < 0) return;

      const panel = this.host.nativeElement.querySelector<HTMLElement>('.dropdown-panel');
      const option = panel?.querySelectorAll<HTMLElement>('.dropdown-option')[this.activeIndex];
      if (!panel || !option) return;

      const top = option.offsetTop;
      const bottom = top + option.offsetHeight;

      if (top < panel.scrollTop) {
        panel.scrollTop = top;
      } else if (bottom > panel.scrollTop + panel.clientHeight) {
        panel.scrollTop = bottom - panel.clientHeight;
      }
    });
  }

  /** Bỏ dấu tiếng Việt để gõ không dấu vẫn tìm được. */
  private normalize(text: string): string {
    return text
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '')
      .replace(/đ/g, 'd')
      .replace(/Đ/g, 'D')
      .toLowerCase()
      .trim();
  }
}
