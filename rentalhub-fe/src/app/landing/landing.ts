import { Component, HostListener, inject, signal, type OnDestroy } from '@angular/core';
import { Router, RouterLink } from '@angular/router';

import { PillNavComponent, PillNavItem } from '../components/pill-nav/pill-nav';
import { AuthService } from '../services/auth.service';
import { roleLandingRoute } from '../utils/navigation/role-landing';

@Component({
  selector: 'app-landing',
  imports: [RouterLink, PillNavComponent],
  templateUrl: './landing.html',
  styleUrl: './landing.css'
})
export class LandingPageComponent implements OnDestroy {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  readonly mobileMenuOpen = signal<boolean>(false);
  readonly activeSection = signal<string>('hero');

  /** Các mục điều hướng theo section của trang Landing. */
  readonly navItems: PillNavItem[] = [
    { id: 'hero', label: 'Trang chủ', icon: 'home' },
    { id: 'features', label: 'Tính năng', icon: 'grid' },
    { id: 'how-it-works', label: 'Quy trình', icon: 'route' },
    { id: 'benefits', label: 'Lợi ích', icon: 'check' },
    { id: 'contact', label: 'Liên hệ', icon: 'mail' }
  ];

  private readonly sectionIds = ['hero', 'features', 'how-it-works', 'benefits', 'contact'];

  get currentUser() {
    return this.auth.getSession()?.user ?? null;
  }

  get dashboardUrl(): string {
    const role = this.currentUser?.role;
    return role ? roleLandingRoute(role) : '/auth/login';
  }

  private scrollFrame: number | null = null;

  @HostListener('window:scroll')
  onWindowScroll(): void {
    // Sự kiện scroll bắn ra rất dày; đọc layout cho từng sự kiện làm trang giật.
    // Gộp lại, mỗi khung hình chỉ đo đúng một lần.
    if (this.scrollFrame !== null) return;
    this.scrollFrame = requestAnimationFrame(() => {
      this.scrollFrame = null;
      this.updateActiveSection();
    });
  }

  /** Scroll-spy: xác định section đang hiển thị để làm nổi mục Active trên pill nav. */
  private updateActiveSection(): void {
    const probe = window.scrollY + 150;
    let current = 'hero';
    for (const id of this.sectionIds) {
      const el = document.getElementById(id);
      if (el && el.offsetTop <= probe) {
        current = id;
      }
    }
    const bottomReached =
      window.innerHeight + window.scrollY >= document.documentElement.scrollHeight - 60;
    if (bottomReached) {
      current = 'contact';
    }
    if (this.activeSection() !== current) {
      this.activeSection.set(current);
    }
  }

  ngOnDestroy(): void {
    if (this.scrollFrame !== null) {
      cancelAnimationFrame(this.scrollFrame);
      this.scrollFrame = null;
    }
  }

  toggleMobileMenu(): void {
    this.mobileMenuOpen.update((v) => !v);
  }

  closeMobileMenu(): void {
    this.mobileMenuOpen.set(false);
  }

  scrollTo(sectionId: string, event?: Event): void {
    if (event) {
      event.preventDefault();
    }
    this.closeMobileMenu();

    const target = document.getElementById(sectionId);
    if (target && typeof target.scrollIntoView === 'function') {
      target.scrollIntoView({ behavior: 'smooth', block: 'start' });
    }
  }

  goToDashboard(): void {
    void this.router.navigateByUrl(this.dashboardUrl);
  }
}
