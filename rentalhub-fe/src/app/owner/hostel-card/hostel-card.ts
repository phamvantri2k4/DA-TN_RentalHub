import { Component, Input } from '@angular/core';
import { RouterLink } from '@angular/router';

import { Hostel } from '../../models/hostel.model';
import { formatDate } from '../../utils/display/date-format';
import {
  formatHostelAddress,
  hostelStatusClass,
  hostelStatusLabel
} from '../../utils/display/hostel-display';

@Component({
  selector: 'app-hostel-card',
  imports: [RouterLink],
  templateUrl: './hostel-card.html',
  styleUrl: './hostel-card.css'
})
export class HostelCardComponent {
  @Input({ required: true }) hostel!: Hostel;

  get statusLabel(): string {
    return hostelStatusLabel(this.hostel.status);
  }

  get statusClass(): string {
    return hostelStatusClass(this.hostel.status);
  }

  get address(): string {
    return formatHostelAddress(this.hostel);
  }

  get createdDate(): string {
    return formatDate(this.hostel.createdAt);
  }

}
