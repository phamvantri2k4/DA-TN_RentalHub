import { Component, Input, OnChanges, SimpleChanges } from '@angular/core';

import { initialsOf } from '../../utils/display/user-display';

@Component({
  selector: 'app-avatar',
  templateUrl: './avatar.html',
  styleUrl: './avatar.css'
})
export class AvatarComponent implements OnChanges {
  @Input({ required: true }) name = '';

  @Input() imageUrl: string | null = null;

  @Input() size = 40;

  @Input() ring = false;

  failed = false;

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['imageUrl']) {
      this.failed = false;
    }
  }

  get src(): string | null {
    return this.imageUrl && this.imageUrl.trim() ? this.imageUrl : null;
  }

  get initials(): string {
    return initialsOf(this.name);
  }

  get fontSize(): number {
    return Math.round(this.size * 0.34);
  }

  onImageError(): void {
    this.failed = true;
  }
}
