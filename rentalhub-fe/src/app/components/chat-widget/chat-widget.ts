import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { NavigationEnd, Router, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { filter } from 'rxjs';

import { AuthService } from '../../services/auth.service';
import { ChatBadgeService } from '../../services/chat-badge.service';
import { ChatComponent } from '../../chat/chat';

/**
 * Floating chat widget kiểu Shopee: nút tròn góc phải dưới có badge chưa đọc,
 * bấm mở cửa sổ chat nhỏ (danh sách hội thoại + khung chat) ngay tại trang —
 * dùng chung toàn bộ dữ liệu với trang /chat qua ChatStateService.
 */
@Component({
  selector: 'app-chat-widget',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ChatComponent, RouterLink],
  templateUrl: './chat-widget.html',
  styleUrl: './chat-widget.css'
})
export class ChatWidgetComponent {
  readonly chatBadge = inject(ChatBadgeService);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  /** Cửa sổ chat đang mở. */
  open = false;

  /** Ẩn widget khi đang ở trang /chat (tránh hai giao diện chat cùng lúc). */
  onChatRoute = false;

  constructor() {
    this.router.events
      .pipe(
        filter((event) => event instanceof NavigationEnd),
        takeUntilDestroyed()
      )
      .subscribe(() => {
        this.onChatRoute = this.router.url.split('?')[0] === '/chat';
      });
    this.onChatRoute = this.router.url.split('?')[0] === '/chat';
  }

  get visible(): boolean {
    return !!this.auth.getSession();
  }

  toggle(): void {
    this.open = !this.open;
  }

  close(): void {
    this.open = false;
  }
}
