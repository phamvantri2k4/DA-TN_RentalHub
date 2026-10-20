import { Component, EventEmitter, Input, OnChanges, OnDestroy, Output } from '@angular/core';

@Component({
  selector: 'app-toast',
  templateUrl: './toast.html',
  styleUrl: './toast.css'
})
export class ToastComponent implements OnChanges, OnDestroy {
  private static readonly AUTO_CLOSE_MS = 4000;

  @Input({ required: true }) message = '';

  @Output() closed = new EventEmitter<void>();

  private timer?: ReturnType<typeof setTimeout>;

  ngOnChanges(): void {
    this.scheduleClose();
  }

  ngOnDestroy(): void {
    this.clearTimer();
  }

  dismiss(): void {
    this.clearTimer();
    this.closed.emit();
  }

  private scheduleClose(): void {
    this.clearTimer();

    if (!this.message) {
      return;
    }

    this.timer = setTimeout(() => {
      this.timer = undefined;
      this.closed.emit();
    }, ToastComponent.AUTO_CLOSE_MS);
  }

  private clearTimer(): void {
    if (this.timer) {
      clearTimeout(this.timer);
      this.timer = undefined;
    }
  }
}
