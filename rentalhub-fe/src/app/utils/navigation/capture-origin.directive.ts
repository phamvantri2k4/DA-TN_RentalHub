import { Directive, ElementRef, inject, OnInit } from '@angular/core';
import { RouterLink } from '@angular/router';

import { OriginNavigationService } from './origin-navigation.service';

/**
 * Đặt trên phần tử có `routerLink` để ghi nhận trang nguồn trước khi điều hướng:
 * "MỞ TỪ ĐÂU → ĐÓNG QUAY VỀ ĐÓ".
 *
 * Ví dụ: link "Lập hóa đơn" từ bảng thu tiền mở trang chi tiết phòng:
 *   <a appCaptureOrigin routerLink="..." queryParams>...</a>
 * Khi đóng dialog tạo hóa đơn trong trang phòng, `OriginNavigationService`
 * sẽ đưa người dùng về đúng trang Hóa đơn (kèm filter/phân trang).
 *
 * URL đích được đọc từ RouterLink ngay khi render; lượt click chỉ việc ghi nhận
 * trang nguồn — bảo đảm lưu trước khi RouterLink bắt đầu điều hướng.
 */
@Directive({
  selector: '[appCaptureOrigin]',
  standalone: true
})
export class CaptureOriginDirective implements OnInit {
  private readonly element: ElementRef<HTMLElement> = inject(ElementRef);
  private readonly originNav = inject(OriginNavigationService);
  private readonly routerLink = inject(RouterLink, { optional: true });

  /** URL đích được resolve khi render (path + query của routerLink). */
  private targetUrl: string | null = null;

  ngOnInit(): void {
    this.targetUrl = this.routerLink?.urlTree?.toString() ?? null;
    this.element.nativeElement.addEventListener('click', () => {
      if (this.targetUrl) this.originNav.captureOrigin(this.targetUrl);
    });
  }
}