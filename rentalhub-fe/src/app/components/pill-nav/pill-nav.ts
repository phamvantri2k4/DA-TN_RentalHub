import { Component, EventEmitter, Input, Output } from '@angular/core';

export type PillNavIcon = 'home' | 'grid' | 'route' | 'check' | 'mail';

export interface PillNavItem {
  /** Định danh mục mục (section id hoặc route). */
  id: string;
  label: string;
  /** Icon có sẵn của component (bỏ qua khi dùng paths hoặc avatar). */
  icon?: PillNavIcon;
  /** SVG stroke paths tùy chỉnh — dùng chung bộ icon của app. */
  paths?: string[];
  circles?: { cx: number; cy: number; r: number; filled?: boolean }[];
  /** Avatar hình tròn thay cho icon (dùng cho mục Hồ sơ). */
  avatarUrl?: string | null;
}

/**
 * Thanh điều hướng dạng viên thuốc kính mờ (floating pill navigation).
 * Dùng chung cho desktop (trong header) và mobile (cố định đáy màn hình).
 */
@Component({
  selector: 'app-pill-nav',
  templateUrl: './pill-nav.html',
  styleUrl: './pill-nav.css'
})
export class PillNavComponent {
  @Input({ required: true }) items: PillNavItem[] = [];
  @Input() activeId = '';
  @Input() ariaLabel = 'Điều hướng';
  @Output() itemSelect = new EventEmitter<string>();

  select(id: string): void {
    this.itemSelect.emit(id);
  }
}
