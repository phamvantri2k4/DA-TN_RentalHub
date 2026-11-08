import { Component } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';

import { SidebarComponent } from '../sidebar/sidebar';
import { TopbarComponent } from '../topbar/topbar';
import { ChatWidgetComponent } from '../chat-widget/chat-widget';
import { UserProfile } from '../../models/auth.model';
import { AuthService } from '../../services/auth.service';
import { ChatBadgeService } from '../../services/chat-badge.service';

@Component({
  selector: 'app-layout',
  imports: [RouterOutlet, SidebarComponent, TopbarComponent, ChatWidgetComponent],
  templateUrl: './layout.html',
  styleUrl: './layout.css'
})
export class LayoutComponent {
  user: UserProfile | null = null;
  sidebarOpen = false;

  constructor(
    private auth: AuthService,
    private router: Router,
    private chatBadge: ChatBadgeService
  ) {
    this.user = this.auth.getSession()?.user ?? null;

    this.auth.user$.pipe(takeUntilDestroyed()).subscribe((user) => {
      if (user) {
        this.user = user;
      }
    });

    // Badge "Tin nhắn" trên sidebar: polling dùng chung, chạy mọi trang.
    if (this.user) {
      this.chatBadge.startPolling();
      this.chatBadge.refresh();
    }

    this.router.events
      .pipe(filter((event) => event instanceof NavigationEnd), takeUntilDestroyed())
      .subscribe(() => this.closeSidebar());
  }

  toggleSidebar(): void {
    this.sidebarOpen = !this.sidebarOpen;
  }

  closeSidebar(): void {
    this.sidebarOpen = false;
  }
}
