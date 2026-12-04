import { Component, Input, OnChanges, SimpleChanges } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';

import { UserRole } from '../../models/user.model';
import { roleLandingRoute } from '../../utils/navigation/role-landing';
import { ChatBadgeService } from '../../services/chat-badge.service';
import { NotificationBadgeService } from '../../services/notification-badge.service';
import { RentalRequestBadgeService } from '../../services/rental-request-badge.service';

interface MenuCircle {
  cx: number;
  cy: number;
  r: number;
  filled?: boolean;
}

interface MenuItem {
  label: string;
  route: string;
  roles: UserRole[];
  paths: string[];
  circles: MenuCircle[];
  exact?: boolean;
}

const MENU_ITEMS: MenuItem[] = [
  {
    label: 'Tổng quan',
    route: '/dashboard',
    roles: ['ADMIN', 'OWNER'],
    paths: [
      'M3 3v18h18',
      'M7 15v3',
      'M12 10v8',
      'M17 6v12'
    ],
    circles: [],
    exact: true
  },
  {
    label: 'Trang chủ',
    route: '/',
    roles: ['RENTER'],
    paths: ['M3 10.5 12 3l9 7.5', 'M5 9.5V21h14V9.5', 'M10 21v-6h4v6'],
    circles: []
  },
  {
    label: 'Tìm phòng AI',
    route: '/ai-search',
    roles: ['RENTER'],
    paths: [
      'M12 3a6 6 0 0 0 6 6 6 6 0 0 0-6 6 6 6 0 0 0-6-6 6 6 0 0 0 6-6Z',
      'M19 15a2 2 0 0 0 2 2 2 2 0 0 0-2 2 2 2 0 0 0-2-2 2 2 0 0 0 2-2Z'
    ],
    circles: []
  },
  {
    label: 'Phòng thuê',
    route: '/my-rooms',
    roles: ['RENTER'],
    paths: [
      'M3 21h18',
      'M5 21V7l7-4 7 4v14',
      'M9 21v-6h6v6',
      'M9 10h.01',
      'M15 10h.01'
    ],
    circles: []
  },
  {
    label: 'Yêu cầu thuê',
    route: '/rental-requests',
    roles: ['RENTER'],
    paths: ['M9 3h6l1 2h3v16H5V5h3l1-2Z', 'M9 12h6', 'M9 16h6'],
    circles: []
  },
  {
    label: 'Quản lý trọ',
    route: '/owner/hostels',
    roles: ['OWNER'],
    paths: ['M3 21h18', 'M5 21V7l8-4v18', 'M19 21V11l-6-4', 'M9 9h.01', 'M9 13h.01', 'M9 17h.01'],
    circles: [],
    exact: true
  },
  {
    label: 'Tin đăng',
    route: '/owner/listings',
    roles: ['OWNER'],
    paths: ['M8 6h13', 'M8 12h13', 'M8 18h13', 'M3 6h.01', 'M3 12h.01', 'M3 18h.01'],
    circles: []
  },
  {
    label: 'Yêu cầu nhận được',
    route: '/rental-requests',
    roles: ['OWNER'],
    paths: ['M22 12h-6l-2 3h-4l-2-3H2', 'M5.45 5.11 2 12v6a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-6l-3.45-6.89A2 2 0 0 0 16.76 4H7.24a2 2 0 0 0-1.79 1.11Z'],
    circles: []
  },
  {
    label: 'Hóa đơn',
    route: '/invoices',
    roles: ['OWNER', 'RENTER'],
    paths: [
      'M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8Z',
      'M14 2v6h6',
      'M9 13h6',
      'M9 17h6'
    ],
    circles: []
  },
  {
    label: 'Quản lý người dùng',
    route: '/admin/users',
    roles: ['ADMIN'],
    paths: [
      'M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2',
      'M22 21v-2a4 4 0 0 0-3-3.87',
      'M16 3.13a4 4 0 0 1 0 7.75'
    ],
    circles: [{ cx: 9, cy: 7, r: 4 }]
  },
  {
    label: 'Quản lý bài đăng',
    route: '/admin/posts',
    roles: ['ADMIN'],
    paths: ['M8 6h13', 'M8 12h13', 'M8 18h13', 'M3 6h.01', 'M3 12h.01', 'M3 18h.01'],
    circles: []
  },
  {
    label: 'Tin nhắn',
    route: '/chat',
    roles: ['OWNER', 'RENTER'],
    paths: ['M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z'],
    circles: []
  },
  {
    label: 'Thông báo',
    route: '/notifications',
    roles: ['ADMIN', 'OWNER', 'RENTER'],
    paths: [
      'M18 8a6 6 0 0 0-12 0c0 7-3 9-3 9h18s-3-2-3-9',
      'M13.73 21a2 2 0 0 1-3.46 0'
    ],
    circles: []
  }
];

function menuItemsFor(userRole: UserRole): MenuItem[] {
  return MENU_ITEMS.filter((item) => item.roles.includes(userRole));
}

@Component({
  selector: 'app-sidebar',
  imports: [RouterLink, RouterLinkActive],
  templateUrl: './sidebar.html',
  styleUrl: './sidebar.css'
})
export class SidebarComponent implements OnChanges {
  @Input({ required: true }) userRole!: UserRole;

  /** Badge đọc trực tiếp signal của service — tự render lại khi số đổi (zoneless). */
  constructor(
    readonly badge: NotificationBadgeService,
    readonly chatBadge: ChatBadgeService,
    readonly rentalBadge: RentalRequestBadgeService
  ) {}

  ngOnChanges(_changes: SimpleChanges): void {
    // User đổi role → kéo số mới nhất ngay.
    this.badge.refresh();
    this.chatBadge.refresh();
    this.rentalBadge.refresh();
  }

  get items(): MenuItem[] {
    return menuItemsFor(this.userRole);
  }

  get homeRoute(): string {
    return roleLandingRoute(this.userRole);
  }
}
