import { Injectable, signal } from '@angular/core';

export type FeedbackType = 'loading' | 'success' | 'error';

export interface FeedbackOptions {
  type: FeedbackType;
  title?: string;
  message?: string;
  autoDismissMs?: number;
  retryLabel?: string;
  onRetry?: () => void;
  onDismiss?: () => void;
}

export interface FeedbackState extends FeedbackOptions {
  visible: boolean;
}

@Injectable({
  providedIn: 'root'
})
export class StatusFeedbackService {
  readonly state = signal<FeedbackState>({
    visible: false,
    type: 'loading',
    title: '',
    message: ''
  });

  private autoTimer?: ReturnType<typeof setTimeout>;

  showLoading(message = 'Đang xử lý thông tin...'): void {
    this.clearTimer();
    this.state.set({
      visible: true,
      type: 'loading',
      title: 'Vui lòng chờ',
      message
    });
  }

  showSuccess(title = 'Thành công!', message = '', autoDismissMs = 1200): void {
    this.clearTimer();
    this.state.set({
      visible: true,
      type: 'success',
      title,
      message,
      autoDismissMs
    });

    if (autoDismissMs > 0) {
      this.autoTimer = setTimeout(() => {
        this.dismiss();
      }, autoDismissMs);
    }
  }

  showError(title = 'Thất bại', message = '', onRetry?: () => void): void {
    this.clearTimer();
    this.state.set({
      visible: true,
      type: 'error',
      title,
      message,
      retryLabel: 'Thử lại',
      onRetry
    });
  }

  dismiss(): void {
    this.clearTimer();
    const currentState = this.state();
    if (currentState.onDismiss) {
      currentState.onDismiss();
    }
    this.state.set({
      visible: false,
      type: 'loading',
      title: '',
      message: ''
    });
  }

  retry(): void {
    const currentState = this.state();
    const retryFn = currentState.onRetry;
    this.dismiss();
    if (retryFn) {
      retryFn();
    }
  }

  private clearTimer(): void {
    if (this.autoTimer) {
      clearTimeout(this.autoTimer);
      this.autoTimer = undefined;
    }
  }
}

