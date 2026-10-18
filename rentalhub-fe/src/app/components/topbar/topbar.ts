import { Component, ElementRef, EventEmitter, HostListener, Input, Output } from '@angular/core';

import { AvatarComponent } from '../avatar/avatar';
import { UserMenuComponent } from '../user-menu/user-menu';
import { UserProfile } from '../../models/auth.model';
import { roleLabelOf } from '../../utils/display/user-display';

@Component({
  selector: 'app-topbar',
  imports: [AvatarComponent, UserMenuComponent],
  templateUrl: './topbar.html',
  styleUrl: './topbar.css'
})
export class TopbarComponent {
  @Input() user: UserProfile | null = null;

  @Output() sidebarToggle = new EventEmitter<void>();

  userMenuOpen = false;

  constructor(private elementRef: ElementRef) {}

  get roleLabel(): string {
    return this.user ? roleLabelOf(this.user.role) : '';
  }

  toggleUserMenu(): void {
    this.userMenuOpen = !this.userMenuOpen;
  }

  closeUserMenu(): void {
    this.userMenuOpen = false;
  }

  @HostListener('document:click', ['$event'])
  onDocumentClick(event: MouseEvent): void {
    if (this.userMenuOpen && !this.elementRef.nativeElement.contains(event.target as Node)) {
      this.closeUserMenu();
    }
  }

  @HostListener('document:keydown.escape')
  onEscape(): void {
    this.closeUserMenu();
  }
}
