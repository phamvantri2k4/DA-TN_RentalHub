import { Component, inject } from '@angular/core';
import { RouterOutlet } from '@angular/router';

import { ToastComponent } from './components/toast/toast';
import { ToastService } from './services/toast.service';
import { PageTransitionComponent } from './components/page-transition/page-transition';
import { StatusFeedbackComponent } from './components/status-feedback/status-feedback';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, ToastComponent, PageTransitionComponent, StatusFeedbackComponent],
  templateUrl: './app.html'
})
export class App {
  readonly toast = inject(ToastService);
}
