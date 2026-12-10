import { Component, ElementRef, effect, inject, viewChild } from '@angular/core';
import { StatusFeedbackService } from '../../services/status-feedback.service';

@Component({
  selector: 'app-status-feedback',
  templateUrl: './status-feedback.html',
  styleUrl: './status-feedback.css'
})
export class StatusFeedbackComponent {
  readonly feedback = inject(StatusFeedbackService);

  private readonly actionButton = viewChild<ElementRef<HTMLButtonElement>>('actionButton');

  constructor() {
    // Khi card lỗi hiện ra, focus ngay nút "Thử lại": người dùng đang giữ Enter
    // (vừa submit login thất bại) chỉ cần nhấn Enter lần nữa là retry, thay vì
    // Enter rơi xuống nút Đăng nhập phía sau backdrop.
    effect(() => {
      const button = this.actionButton();
      const state = this.feedback.state();
      if (state.visible && state.type === 'error' && button) {
        queueMicrotask(() => button.nativeElement.focus());
      }
    });
  }
}

