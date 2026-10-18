import { Component, ElementRef, HostListener, Input } from '@angular/core';
import { Router, RouterLink } from '@angular/router';

import { AvatarComponent } from '../avatar/avatar';
import { UserProfile } from '../../models/auth.model';
import { AuthService } from '../../services/auth.service';
import { roleLabelOf } from '../../utils/display/user-display';

@Component({
  selector: 'app-topbar',
  imports: [RouterLink, AvatarComponent],
  templateUrl: './topbar.html',
  styleUrl: './topbar.css'
})
export class TopbarComponent {
  @Input() user: UserProfile | null = null;

  menuOpen = false;
  loggingOut = false;

  constructor(
    private auth: AuthService,
    private router: Router,
    private elementRef: ElementRef
  ) {}

  get roleLabel(): string {
    return this.user ? roleLabelOf(this.user.role) : '';
  }

  toggleMenu(): void {
    this.menuOpen = !this.menuOpen;
  }

  closeMenu(): void {
    this.menuOpen = false;
  }

  @HostListener('document:click', ['$event'])
  onDocumentClick(event: MouseEvent): void {
    if (this.menuOpen && !this.elementRef.nativeElement.contains(event.target as Node)) {
      this.closeMenu();
    }
  }

  @HostListener('document:keydown.escape')
  onEscape(): void {
    this.closeMenu();
  }

  logout(): void {
    if (this.loggingOut) return;

    this.loggingOut = true;
    this.closeMenu();

    this.auth.logout().subscribe();
    void this.router.navigate(['/auth/login']);
  }
}
