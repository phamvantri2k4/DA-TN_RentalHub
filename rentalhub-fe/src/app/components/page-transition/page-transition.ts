import { Component, Directive, HostListener, Input, inject } from '@angular/core';
import { PageTransitionService } from '../../services/page-transition.service';

@Component({
  selector: 'app-page-transition',
  templateUrl: './page-transition.html',
  styleUrl: './page-transition.css'
})
export class PageTransitionComponent {
  readonly transition = inject(PageTransitionService);
}

/**
 * Universal Directive: Add [pageTransition]="'/target/url'" to any link or button
 * for a silky smooth optical illusion dissolve between views.
 */
@Directive({
  selector: '[pageTransition]'
})
export class PageTransitionDirective {
  @Input('pageTransition') targetRoute: string | any[] = '';
  private readonly transition = inject(PageTransitionService);

  @HostListener('click', ['$event'])
  onClick(event: MouseEvent): void {
    if (this.targetRoute) {
      event.preventDefault();
      void this.transition.navigateWithTransition(this.targetRoute);
    }
  }
}
