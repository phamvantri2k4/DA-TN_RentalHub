import { Component, Input } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';

import { UserRole } from '../../models/user.model';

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
    label: 'Trang chủ',
    route: '/',
    roles: ['ADMIN', 'OWNER', 'RENTER'],
    paths: ['M3 10.5 12 3l9 7.5', 'M5 9.5V21h14V9.5', 'M10 21v-6h4v6'],
    circles: []
  },
  {
    label: 'Tìm phòng',
    route: '/rooms/search',
    roles: ['RENTER'],
    paths: ['M20 20l-3.5-3.5'],
    circles: [{ cx: 11, cy: 11, r: 7 }]
  },
  {
    label: 'Phòng yêu thích',
    route: '/rooms/favorites',
    roles: ['RENTER'],
    paths: ['M20.84 4.61a5.5 5.5 0 0 0-7.78 0L12 5.67l-1.06-1.06a5.5 5.5 0 0 0-7.78 7.78l1.06 1.06L12 21.23l7.78-7.78 1.06-1.06a5.5 5.5 0 0 0 0-7.78Z'],
    circles: []
  },
  {
    label: 'Nhà trọ của tôi',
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
    label: 'Quản lý người dùng',
    route: '/admin/users',
    roles: ['ADMIN'],
    paths: [
      'M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2',
      'M22 21v-2a4 4 0 0 0-3-3.87',
      'M16 3.13a4 4 0 0 1 0 7.75'
    ],
    circles: [{ cx: 9, cy: 7, r: 4 }]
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
export class SidebarComponent {
  @Input({ required: true }) userRole!: UserRole;

  get items(): MenuItem[] {
    return menuItemsFor(this.userRole);
  }
}
