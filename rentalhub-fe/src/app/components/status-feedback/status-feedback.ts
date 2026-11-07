import { Component, inject } from '@angular/core';
import { StatusFeedbackService } from '../../services/status-feedback.service';

@Component({
  selector: 'app-status-feedback',
  templateUrl: './status-feedback.html',
  styleUrl: './status-feedback.css'
})
export class StatusFeedbackComponent {
  readonly feedback = inject(StatusFeedbackService);
}

