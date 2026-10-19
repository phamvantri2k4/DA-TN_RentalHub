import { Component, ElementRef, EventEmitter, HostListener, Input, Output } from '@angular/core';

export interface DropdownOption {
  value: string;
  label: string;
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

  @Output() valueChange = new EventEmitter<string>();

  open = false;
  activeIndex = -1;
  /** Panel mở ngược lên trên khi bên dưới không đủ chỗ. */
  openUp = false;

  constructor(private readonly host: ElementRef<HTMLElement>) {}

  get selectedLabel(): string {
    return this.options.find((option) => option.value === this.value)?.label ?? '';
  }

  toggle(): void {
    if (this.disabled) return;

    if (this.open) {
      this.open = false;
      return;
    }

    this.openPanel();
  }

  choose(option: DropdownOption): void {
    this.open = false;
    this.value = option.value;
    this.valueChange.emit(option.value);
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

        const count = this.options.length;
        if (count === 0) return;

        const step = event.key === 'ArrowDown' ? 1 : -1;
        this.activeIndex = (this.activeIndex + step + count) % count;
        this.scrollActiveIntoView();
        return;
      }
      case 'Enter':
      case ' ': {
        event.preventDefault();

        if (!this.open) {
          this.openPanel();
          return;
        }

        const option = this.options[this.activeIndex];
        if (option) {
          this.choose(option);
        }
        return;
      }
      case 'Escape':
        if (this.open) {
          event.stopPropagation();
          this.open = false;
        }
        return;
      case 'Tab':
        this.open = false;
        return;
      default:
        return;
    }
  }

  @HostListener('document:click', ['$event'])
  onDocumentClick(event: MouseEvent): void {
    if (this.open && !this.host.nativeElement.contains(event.target as Node)) {
      this.open = false;
    }
  }

  private openPanel(): void {
    this.open = true;
    this.openUp = this.shouldOpenUp();
    this.syncActive();
    this.scrollActiveIntoView();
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

    return Math.min(this.options.length * 38 + 14, maxHeight);
  }

  private syncActive(): void {
    const index = this.options.findIndex((option) => option.value === this.value);
    this.activeIndex = index >= 0 ? index : 0;
  }

  /** Cuộn lựa chọn đang xét vào tầm nhìn — chỉ chỉnh scrollTop của panel, không đụng tới scroll của trang. */
  private scrollActiveIntoView(): void {
    setTimeout(() => {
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
}
