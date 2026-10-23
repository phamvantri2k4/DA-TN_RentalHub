import {
  Component,
  ElementRef,
  EventEmitter,
  Input,
  Output,
  ViewChild,
} from '@angular/core';

import {
  ROOM_IMAGE_MAX_COUNT,
  roomImageLimitError,
  validateRoomImageFiles,
} from '../../../utils/http/room-image';

export type RoomImageUploadVariant = 'primary' | 'tile' | 'dropzone';

/** Control chọn ảnh dùng chung cho luồng tạo phòng và thư viện ảnh phòng. */
@Component({
  selector: 'app-room-image-upload-control',
  imports: [],
  templateUrl: './room-image-upload-control.html',
  styleUrl: './room-image-upload-control.css',
})
export class RoomImageUploadControlComponent {
  @Input() variant: RoomImageUploadVariant = 'primary';
  @Input() label = 'Thêm ảnh';
  @Input() title = '';
  @Input() maxImages = ROOM_IMAGE_MAX_COUNT;
  @Input() currentCount = 0;
  @Input() disabled = false;
  @Input() busy = false;
  @Input() progress: number | null = null;
  @Input() dropzoneTitle = 'Chọn ảnh cho phòng';
  @Input() dropzoneText = '';

  @Output() filesSelected = new EventEmitter<File[]>();
  @Output() validationError = new EventEmitter<string>();

  @ViewChild('fileInput') private fileInput?: ElementRef<HTMLInputElement>;

  get remaining(): number {
    return Math.max(0, this.maxImages - this.currentCount);
  }

  get full(): boolean {
    return this.remaining === 0;
  }

  get canSelect(): boolean {
    return !this.disabled && !this.busy && !this.full;
  }

  get computedTitle(): string {
    if (this.full) return 'Đã đủ ảnh';
    return this.title || this.label;
  }

  get busyLabel(): string {
    return this.progress === null ? 'Đang tải...' : `Đang tải ${this.progress}%`;
  }

  get dropzoneDescription(): string {
    return (
      this.dropzoneText ||
      `Có thể chọn nhiều ảnh JPG/PNG cùng lúc, tối đa ${this.maxImages} ảnh. Ảnh đầu tiên là ảnh bìa.`
    );
  }

  openPicker(): void {
    if (!this.canSelect) return;
    this.fileInput?.nativeElement.click();
  }

  onFilesSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const files = Array.from(input.files ?? []);
    input.value = '';

    if (!files.length || !this.canSelect) return;

    if (files.length > this.remaining) {
      this.validationError.emit(roomImageLimitError(this.remaining, this.maxImages));
      return;
    }

    const validationMessage = validateRoomImageFiles(files);
    if (validationMessage) {
      this.validationError.emit(validationMessage);
      return;
    }

    this.filesSelected.emit(files);
  }
}
