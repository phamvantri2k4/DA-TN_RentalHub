import { inject, Injectable } from '@angular/core';
import { Router } from '@angular/router';

/**
 * Cơ chế điều hướng dùng chung toàn website:
 * "MỞ TỪ ĐÂU → ĐÓNG QUAY VỀ ĐÓ".
 *
 * Cách hoạt động:
 *  1. Nút/link mở một chức năng (tạo, sửa, chi tiết, dialog trang khác...) đánh dấu
 *     bằng directive `appCaptureOrigin` — ghi lại URL của trang nguồn (kèm query,
 *     filter, phân trang) vào sessionStorage.
 *  2. Trang chức năng khi cần đóng/back gọi `returnToOrigin(fallback)`:
 *     - Nếu có nguồn hợp lệ (đúng đích mà nguồn đã mở) → điều hướng về nguồn,
 *       giữ nguyên query/filter/phân trang của trang nguồn.
 *     - Nếu không (truy cập trực tiếp URL) → dùng fallback do trang cung cấp.
 *
 * Ghi chú chống lỗi:
 *  - Origin được xác thực bằng target path: entry chỉ áp dụng nếu path của đích
 *    lúc capture khớp path hiện tại, tránh dùng lại origin cũ của phiên trước.
 *  - returnToOrigin không navigate nếu nguồn chính là trang hiện tại (chống vòng lặp).
 */

interface OriginEntry {
  /** URL đích (path + query) lúc capture — dùng để xác thực entry còn hiệu lực. */
  target: string;
  /** URL đầy đủ của trang nguồn (path + query + filter + phân trang). */
  origin: string;
}

const ORIGIN_STORAGE_KEY = 'rh.origin.entry';

@Injectable({ providedIn: 'root' })
export class OriginNavigationService {
  private readonly router = inject(Router);

  /** Ghi nhận trang hiện tại là nguồn cho lần điều hướng tới `targetUrl`. */
  captureOrigin(targetUrl: string): void {
    this.write({ target: targetUrl, origin: this.currentUrl() });
  }

  /**
   * URL nguồn nếu có entry còn hiệu lực cho trang hiện tại, ngược lại null.
   * Không xóa entry — người dùng có thể refresh trang giữa chừng mà back vẫn đúng.
   */
  peekOrigin(): string | null {
    const entry = this.read();
    if (!entry) return null;
    if (this.pathOf(entry.target) !== this.pathOf(this.currentUrl())) return null;
    if (this.pathOf(entry.origin) === this.pathOf(this.currentUrl())) return null;
    return entry.origin;
  }

  /**
   * Về trang nguồn. Trả về true nếu đã điều hướng, false nếu không có nguồn
   * hợp lệ (component cần tự dùng fallback).
   */
  async returnToOrigin(): Promise<boolean> {
    const origin = this.peekOrigin();
    if (!origin) return false;
    await this.router.navigateByUrl(origin);
    return true;
  }

  private currentUrl(): string {
    return this.router.url || '/';
  }

  private read(): OriginEntry | null {
    try {
      const raw = sessionStorage.getItem(ORIGIN_STORAGE_KEY);
      return raw ? (JSON.parse(raw) as OriginEntry) : null;
    } catch {
      return null;
    }
  }

  private write(entry: OriginEntry): void {
    try {
      sessionStorage.setItem(ORIGIN_STORAGE_KEY, JSON.stringify(entry));
    } catch {
      // sessionStorage không khả dụng (private mode) — bỏ qua, fallback vẫn hoạt động.
    }
  }

  private pathOf(url: string): string {
    const withoutQuery = url.split('?')[0] ?? url;
    return withoutQuery.length > 1 ? withoutQuery.replace(/\/+$/, '') : withoutQuery;
  }
}
