import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { LandingPageComponent } from './landing';
import { AuthService } from '../services/auth.service';
import { LoginData } from '../models/auth.model';

describe('LandingPageComponent', () => {
  let fixture: ComponentFixture<LandingPageComponent>;
  let component: LandingPageComponent;
  let getSessionMock: ReturnType<typeof vi.fn>;

  const mockSession: LoginData = {
    accessToken: 'test-token',
    refreshToken: 'refresh-token',
    tokenType: 'Bearer',
    expiresIn: 3600,
    refreshExpiresIn: 86400,
    user: {
      accountId: 1,
      userId: 1,
      username: 'owner1',
      email: 'owner@example.com',
      fullName: 'Chủ nhà Test',
      role: 'OWNER',
      avatarUrl: null
    }
  };

  beforeEach(() => {
    getSessionMock = vi.fn(() => null);

    TestBed.configureTestingModule({
      imports: [LandingPageComponent],
      providers: [
        provideRouter([]),
        {
          provide: AuthService,
          useValue: {
            getSession: getSessionMock
          }
        }
      ]
    });

    fixture = TestBed.createComponent(LandingPageComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('renders brand logo and title in header and footer', () => {
    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('RentalHub');
  });

  it('renders navigation links to sections', () => {
    const navItems = fixture.nativeElement.querySelectorAll('.bottom-nav .pill-nav .pill-item');
    expect(navItems.length).toBe(5);
    const labels = Array.from(navItems).map((el) => (el as HTMLElement).textContent?.trim());
    expect(labels).toContain('Trang chủ');
    expect(labels).toContain('Tính năng');
    expect(labels).toContain('Quy trình');
    expect(labels).toContain('Lợi ích');
    expect(labels).toContain('Liên hệ');
    expect(component.activeSection()).toBe('hero');
  });

  it('renders the hero section with heading, subtitle and CTAs for unauthenticated visitors', () => {
    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('Quản lý nhà trọ');
    expect(text).toContain('dễ dàng hơn.');
    expect(text).toContain('Phòng trọ, hợp đồng, hóa đơn — tất cả trong một nền tảng.');

    const startBtn = fixture.nativeElement.querySelector('.cta-primary-btn');
    expect(startBtn).toBeTruthy();
    expect(startBtn.textContent).toContain('Bắt đầu ngay');

    const exploreBtn = fixture.nativeElement.querySelector('.cta-secondary-btn');
    expect(exploreBtn).toBeTruthy();
    expect(exploreBtn.textContent).toContain('Khám phá tính năng');
  });

  it('renders the realistic dashboard preview glass card with metrics', () => {
    const preview = fixture.nativeElement.querySelector('.dashboard-preview-card');
    expect(preview).toBeTruthy();
    const text = preview.textContent as string;
    expect(text).toContain('Tổng số phòng');
    expect(text).toContain('Đang cho thuê');
    expect(text).toContain('Doanh thu tháng');
    expect(text).toContain('Hóa đơn chờ thu');
  });

  it('renders all 6 core feature cards in the feature section', () => {
    const featureCards = fixture.nativeElement.querySelectorAll('.feature-card');
    expect(featureCards.length).toBe(6);

    const titles = Array.from(featureCards).map(
      (card) => (card as HTMLElement).querySelector('.feature-title')?.textContent?.trim()
    );
    expect(titles).toContain('Quản lý phòng trọ');
    expect(titles).toContain('Quản lý hợp đồng');
    expect(titles).toContain('Quản lý hóa đơn');
    expect(titles).toContain('Thanh toán trực tuyến');
    expect(titles).toContain('Quản lý người thuê');
    expect(titles).toContain('Thông báo & trao đổi');
  });

  it('renders the 4 steps in the how it works section', () => {
    const stepCards = fixture.nativeElement.querySelectorAll('.step-card');
    expect(stepCards.length).toBe(4);

    const stepTitles = Array.from(stepCards).map(
      (card) => (card as HTMLElement).querySelector('.step-title')?.textContent?.trim()
    );
    expect(stepTitles).toContain('Đăng ký tài khoản');
    expect(stepTitles).toContain('Thêm thông tin nhà trọ & phòng');
    expect(stepTitles).toContain('Quản lý người thuê & hợp đồng');
    expect(stepTitles).toContain('Theo dõi hóa đơn & thanh toán');
  });

  it('renders benefits section and before/after comparison card', () => {
    const benefitsList = fixture.nativeElement.querySelector('.benefits-list');
    expect(benefitsList).toBeTruthy();
    expect(benefitsList.querySelectorAll('.benefit-item').length).toBe(5);

    const compCard = fixture.nativeElement.querySelector('.comparison-card');
    expect(compCard).toBeTruthy();
    expect(compCard.textContent).toContain('Cách quản lý truyền thống');
    expect(compCard.textContent).toContain('Với nền tảng RentalHub');
  });

  it('renders the call to action section with register and login actions', () => {
    const ctaCard = fixture.nativeElement.querySelector('.cta-card');
    expect(ctaCard).toBeTruthy();
    expect(ctaCard.textContent).toContain('Sẵn sàng quản lý nhà trọ hiệu quả hơn?');

    const mainBtn = ctaCard.querySelector('.cta-main-btn');
    expect(mainBtn).toBeTruthy();
    expect(mainBtn.textContent).toContain('Đăng ký miễn phí');

    const outlineBtn = ctaCard.querySelector('.cta-outline-btn');
    expect(outlineBtn).toBeTruthy();
    expect(outlineBtn.textContent).toContain('Đăng nhập');
  });

  it('toggles mobile menu and closes it on item click', () => {
    expect(component.mobileMenuOpen()).toBe(false);

    component.toggleMobileMenu();
    fixture.detectChanges();
    expect(component.mobileMenuOpen()).toBe(true);
    expect(fixture.nativeElement.querySelector('.mobile-menu')).toBeTruthy();

    component.closeMobileMenu();
    fixture.detectChanges();
    expect(component.mobileMenuOpen()).toBe(false);
    expect(fixture.nativeElement.querySelector('.mobile-menu')).toBeFalsy();
  });

  it('scrolls to section smoothly and closes mobile menu', () => {
    const scrollIntoViewSpy = vi.fn();
    window.HTMLElement.prototype.scrollIntoView = scrollIntoViewSpy;

    component.mobileMenuOpen.set(true);
    component.scrollTo('features');

    expect(component.mobileMenuOpen()).toBe(false);
    expect(scrollIntoViewSpy).toHaveBeenCalledWith({ behavior: 'smooth', block: 'start' });
  });

  it('renders dashboard redirect button when user is already logged in', () => {
    getSessionMock.mockReturnValue(mockSession);

    const authedFixture = TestBed.createComponent(LandingPageComponent);
    authedFixture.detectChanges();

    const text = authedFixture.nativeElement.textContent as string;
    expect(text).toContain('Vào trang quản lý');
    expect(authedFixture.componentInstance.dashboardUrl).toBe('/owner/hostels');
  });
});
