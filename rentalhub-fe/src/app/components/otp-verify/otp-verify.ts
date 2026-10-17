import { Component, ElementRef, EventEmitter, Input, OnInit, Output, QueryList, ViewChildren, afterNextRender } from '@angular/core';
import { FormsModule } from '@angular/forms';

@Component({
  selector: 'app-otp-verify',
  imports: [FormsModule],
  templateUrl: './otp-verify.html',
  styleUrl: './otp-verify.css'
})
export class OtpVerifyComponent implements OnInit {
  @Input() length = 6;
  @Input() email = '';
  @Input() title = 'Kiểm tra email của bạn';
  @Input() submitLabel = 'Xác thực email';
  @Input() loading = false;
  @Input() error = '';
  @Input() notice = '';
  @Input() sessionDead = false;
  @Input() resendCooldown = 0;
  @Input() changeEmailLabel = 'Đổi email';
  @Input() retryLabel = 'Đăng ký lại';
  @Input() backLabel = 'Quay lại thông tin đăng ký';

  @Output() verify = new EventEmitter<string>();
  @Output() resend = new EventEmitter<void>();
  @Output() back = new EventEmitter<void>();

  digits: string[] = [];
  localError = '';

  @ViewChildren('otpBox') private otpBoxes?: QueryList<ElementRef<HTMLInputElement>>;

  constructor() {
    afterNextRender(() => this.focus(0));
  }

  ngOnInit(): void {
    this.digits = new Array(this.length).fill('');
  }

  get displayError(): string {
    return this.error || this.localError;
  }

  get maskedEmail(): string {
    const [local, domain] = this.email.trim().split('@');
    if (!domain) return this.email;
    return `${local.slice(0, Math.min(2, local.length))}***@${domain}`;
  }

  get cooldownLabel(): string {
    const minutes = Math.floor(this.resendCooldown / 60);
    const seconds = this.resendCooldown % 60;
    return `${String(minutes).padStart(2, '0')}:${String(seconds).padStart(2, '0')}`;
  }

  clearInput(focus = true): void {
    this.digits = new Array(this.length).fill('');
    this.localError = '';
    if (focus) this.focus(0);
  }

  submit(): void {
    if (this.loading || this.sessionDead) return;

    const code = this.digits.join('');
    if (code.length !== this.length) {
      this.localError = `Vui lòng nhập đủ ${this.length} chữ số của mã xác thực`;
      return;
    }

    this.localError = '';
    this.verify.emit(code);
  }

  requestResend(): void {
    if (this.loading || this.resendCooldown > 0 || this.sessionDead) return;
    this.resend.emit();
  }

  goBack(): void {
    this.back.emit();
  }

  onInput(index: number, event: Event): void {
    this.localError = '';
    const value = (event.target as HTMLInputElement).value.replace(/\D/g, '');

    if (value.length > 1) {
      this.distribute(value, index);
      return;
    }

    this.digits[index] = value;
    if (value && index < this.length - 1) this.focus(index + 1);
  }

  onKeydown(index: number, event: KeyboardEvent): void {
    if (event.key === 'Backspace') {
      event.preventDefault();
      if (this.digits[index]) {
        this.digits[index] = '';
      } else if (index > 0) {
        this.digits[index - 1] = '';
        this.focus(index - 1);
      }
    } else if (event.key === 'ArrowLeft' && index > 0) {
      this.focus(index - 1);
    } else if (event.key === 'ArrowRight' && index < this.length - 1) {
      this.focus(index + 1);
    }
  }

  onPaste(index: number, event: ClipboardEvent): void {
    const digits = (event.clipboardData?.getData('text') ?? '').replace(/\D/g, '');
    if (!digits) return;
    event.preventDefault();
    this.distribute(digits, index);
  }

  private distribute(digits: string, from: number): void {
    const chars = digits.split('').slice(0, this.length - from);
    chars.forEach((char, offset) => (this.digits[from + offset] = char));
    this.focus(Math.min(from + chars.length, this.length - 1));
  }

  private focus(index: number): void {
    setTimeout(() => {
      const box = this.otpBoxes?.toArray()[index]?.nativeElement;
      box?.focus();
      box?.select();
    });
  }
}
