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

  constructor(private readonly host: ElementRef<HTMLElement>) {}

  get selectedLabel(): string {
    return this.options.find((option) => option.value === this.value)?.label ?? '';
  }

  toggle(): void {
    if (this.disabled) return;

    this.open = !this.open;

    if (this.open) {
      this.syncActive();
      this.scrollActiveIntoView();
    }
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
          this.open = true;
          this.syncActive();
          this.scrollActiveIntoView();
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
          this.open = true;
          this.syncActive();
          this.scrollActiveIntoView();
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

  private syncActive(): void {
    const index = this.options.findIndex((option) => option.value === this.value);
    this.activeIndex = index >= 0 ? index : 0;
  }

  private scrollActiveIntoView(): void {
    setTimeout(() => {
      const options = this.host.nativeElement.querySelectorAll<HTMLElement>('.dropdown-option');
      options[this.activeIndex]?.scrollIntoView({ block: 'nearest' });
    });
  }
}
