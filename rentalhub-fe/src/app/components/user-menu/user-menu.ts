import { Component } from '@angular/core';
import { Router, RouterLink } from '@angular/router';

import { AuthService } from '../../services/auth.service';

@Component({
  selector: 'app-user-menu',
  imports: [RouterLink],
  templateUrl: './user-menu.html',
  styleUrl: './user-menu.css',
  host: { role: 'menu' }
})
export class UserMenuComponent {
  loggingOut = false;

  constructor(
    private auth: AuthService,
    private router: Router
  ) {}

  logout(): void {
    if (this.loggingOut) return;

    this.loggingOut = true;

    this.auth.logout().subscribe();
    void this.router.navigate(['/auth/login']);
  }
}
