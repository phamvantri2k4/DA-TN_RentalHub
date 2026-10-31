import {
  ChangeDetectorRef,
  Component,
  EventEmitter,
  HostListener,
  Input,
  OnChanges,
  Output,
  SimpleChanges
} from '@angular/core';
import { RouterLink } from '@angular/router';

import { AvatarComponent } from '../avatar/avatar';
import { UserMenuComponent } from '../user-menu/user-menu';
import { UserProfile } from '../../models/auth.model';
import { RentalRequest } from '../../models/rental-request.model';
import { HttpService } from '../../services/http-service';
import { formatRelativeTime } from '../../utils/display/date-format';
import { roleLabelOf } from '../../utils/display/user-display';

@Component({
  selector: 'app-topbar',
  imports: [AvatarComponent, RouterLink, UserMenuComponent],
  templateUrl: './topbar.html',
  styleUrl: './topbar.css'
})
export class TopbarComponent implements OnChanges {
  @Input() user: UserProfile | null = null;

  @Output() sidebarToggle = new EventEmitter<void>();

  userMenuOpen = false;
  notificationOpen = false;

  pendingRequests: RentalRequest[] = [];
  pendingCount = 0;
  notificationLoading = false;
  notificationError = '';

  readonly relativeTime = formatRelativeTime;

  constructor(
    private http: HttpService,
    private cdr: ChangeDetectorRef
  ) {}

  get roleLabel(): string {
    return this.user ? roleLabelOf(this.user.role) : '';
  }

  get notificationTitle(): string {
    return this.user?.role === 'OWNER' ? 'Yêu cầu gửi đến bạn' : 'Yêu cầu bạn đã gửi';
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (!changes['user']) return;

    this.pendingRequests = [];
    this.pendingCount = 0;
    this.notificationError = '';

    if (this.user && (this.user.role === 'RENTER' || this.user.role === 'OWNER')) {
      this.loadNotifications();
    }
  }

  loadNotifications(): void {
    if (!this.user || (this.user.role !== 'RENTER' && this.user.role !== 'OWNER')) return;

    this.notificationLoading = true;
    this.notificationError = '';
    this.cdr.markForCheck();

    this.http.rentalRequests(0, 3, 'PENDING').subscribe({
      next: (res) => {
        this.notificationLoading = false;
        this.pendingRequests = res.data?.content ?? [];
        this.pendingCount = res.data?.totalElements ?? 0;
        this.cdr.markForCheck();
      },
      error: () => {
        this.notificationLoading = false;
        this.notificationError = 'Không thể tải thông báo. Vui lòng thử lại.';
        this.cdr.markForCheck();
      }
    });
  }

  toggleUserMenu(): void {
    this.userMenuOpen = !this.userMenuOpen;
    if (this.userMenuOpen) {
      this.notificationOpen = false;
    }
  }

  closeUserMenu(): void {
    this.userMenuOpen = false;
  }

  toggleNotifications(): void {
    this.notificationOpen = !this.notificationOpen;
    if (this.notificationOpen) {
      this.userMenuOpen = false;
      this.loadNotifications();
    }
  }

  closeNotifications(): void {
    this.notificationOpen = false;
  }

  @HostListener('document:click', ['$event'])
  onDocumentClick(event: MouseEvent): void {
    const target = event.target as Element | null;
    if (!target?.closest('.topbar-user')) {
      this.closeUserMenu();
    }
    if (!target?.closest('.topbar-notifications')) {
      this.closeNotifications();
    }
  }

  @HostListener('document:keydown.escape')
  onEscape(): void {
    this.closeUserMenu();
    this.closeNotifications();
  }
}
