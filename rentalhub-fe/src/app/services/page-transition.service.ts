import { Injectable, signal } from '@angular/core';
import { NavigationExtras, Router } from '@angular/router';

@Injectable({
  providedIn: 'root'
})
export class PageTransitionService {
  /** Indicates the current view is fading/dissolving out */
  readonly isLeaving = signal<boolean>(false);
  private isNavigating = false;

  constructor(private router: Router) {}

  /**
   * Optical illusion transition ("đánh lừa thị giác mượt mà"):
   * Softly dissolves the card in place (140ms blur-fade with subtle micro-drift),
   * switches the route while background stays completely static, and smoothly blooms
   * the new card content in place.
   */
  async navigateWithTransition(
    url: string | any[],
    extras?: NavigationExtras
  ): Promise<boolean> {
    if (this.isNavigating) return false;
    this.isNavigating = true;

    // 1. Trigger micro-dissolve out
    this.isLeaving.set(true);
    await this.delay(140);

    // 2. Switch route seamlessly behind the micro-blur
    let navSuccess = false;
    try {
      if (typeof url === 'string') {
        navSuccess = await this.router.navigateByUrl(url, extras);
      } else {
        navSuccess = await this.router.navigate(url, extras);
      }
    } catch {
      navSuccess = false;
    }

    // 3. Reset leaving flag so new card blooms in place
    this.isLeaving.set(false);
    this.isNavigating = false;

    return navSuccess;
  }

  private delay(ms: number): Promise<void> {
    return new Promise((resolve) => setTimeout(resolve, ms));
  }
}
