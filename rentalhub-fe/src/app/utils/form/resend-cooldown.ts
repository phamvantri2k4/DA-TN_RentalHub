/**
 * Đếm ngược thời gian chờ gửi lại OTP — dùng chung cho các luồng OTP.
 * Truyền callback onTick để component cập nhật giao diện khi đồng hồ chạy.
 */
export class ResendCooldown {
  seconds = 0;

  private timer?: ReturnType<typeof setInterval>;

  constructor(
    private readonly totalSeconds: number,
    private readonly onTick: () => void
  ) {}

  get active(): boolean {
    return this.seconds > 0;
  }

  start(): void {
    this.stop();
    this.seconds = this.totalSeconds;
    this.onTick();
    this.timer = setInterval(() => {
      this.seconds -= 1;
      if (this.seconds <= 0) {
        this.stop();
      }
      this.onTick();
    }, 1000);
  }

  stop(): void {
    if (this.timer) {
      clearInterval(this.timer);
      this.timer = undefined;
    }
    this.seconds = 0;
  }
}
