import { Component } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterOutlet } from '@angular/router';

import { TopbarComponent } from '../topbar/topbar';
import { ChatWidgetComponent } from '../chat-widget/chat-widget';
import { UserProfile } from '../../models/auth.model';
import { AuthService } from '../../services/auth.service';
import { ChatBadgeService } from '../../services/chat-badge.service';

@Component({
  selector: 'app-layout',
  imports: [RouterOutlet, TopbarComponent, ChatWidgetComponent],
  templateUrl: './layout.html',
  styleUrl: './layout.css'
})
export class LayoutComponent {
  user: UserProfile | null = null;

  constructor(
    private auth: AuthService,
    private chatBadge: ChatBadgeService
  ) {
    this.user = this.auth.getSession()?.user ?? null;

    this.auth.user$.pipe(takeUntilDestroyed()).subscribe((user) => {
      if (user) {
        this.user = user;
      }
    });

    if (this.user) {
      this.chatBadge.startPolling();
      this.chatBadge.refresh();
    }
  }
}
