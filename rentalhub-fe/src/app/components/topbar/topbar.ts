import { Component, Input } from '@angular/core';
import { Router, RouterLink } from '@angular/router';

import { UserProfile } from '../../models/auth.model';
import { AuthService } from '../../services/auth.service';
import { initialsOf, roleLabelOf } from '../../utils/display/user-display';

@Component({
  selector: 'app-topbar',
  imports: [RouterLink],
  templateUrl: './topbar.html',
  styleUrl: './topbar.css'
})
export class TopbarComponent {
  @Input() user: UserProfile | null = null;

  loggingOut = false;

  constructor(
    private auth: AuthService,
    private router: Router
  ) {}

  get initials(): string {
    return this.user ? initialsOf(this.user.fullName) : '';
  }

  get roleLabel(): string {
    return this.user ? roleLabelOf(this.user.role) : '';
  }

  logout(): void {
    if (this.loggingOut) return;

    this.loggingOut = true;

    // Phiên cục bộ được xoá đồng bộ trong auth.logout(); phần thu hồi token trên server chạy nền.
    this.auth.logout().subscribe();
    void this.router.navigate(['/auth/login']);
  }
}
