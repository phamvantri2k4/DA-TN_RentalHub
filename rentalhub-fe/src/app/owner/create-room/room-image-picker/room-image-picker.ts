import { Component, EventEmitter, Input, OnDestroy, Output } from '@angular/core';

import { ROOM_IMAGE_MAX_COUNT } from '../../../utils/http/room-image';
import { RoomImageUploadControlComponent } from '../../shared/room-image-upload-control/room-image-upload-control';

interface SelectedRoomImage {
  file: File;
  previewUrl: string;
}

@Component({
  selector: 'app-room-image-picker',
  imports: [RoomImageUploadControlComponent],
  templateUrl: './room-image-picker.html',
  styleUrl: './room-image-picker.css'
})
export class RoomImagePickerComponent implements OnDestroy {
  @Input() maxImages = ROOM_IMAGE_MAX_COUNT;
  @Input() disabled = false;
  @Output() filesChange = new EventEmitter<File[]>();

  images: SelectedRoomImage[] = [];
  error = '';

  get canAdd(): boolean {
    return !this.disabled && this.images.length < this.maxImages;
  }

  get files(): File[] {
    return this.images.map((image) => image.file);
  }

  handleFiles(files: File[]): void {
    if (!files.length || !this.canAdd) return;

    this.error = '';
    this.images = [
      ...this.images,
      ...files.map((file) => ({ file, previewUrl: URL.createObjectURL(file) }))
    ];
    this.emitFiles();
  }

  handleValidationError(message: string): void {
    this.error = message;
  }

  remove(index: number): void {
    if (this.disabled) return;

    const image = this.images[index];
    if (!image) return;

    URL.revokeObjectURL(image.previewUrl);
    this.images = this.images.filter((_, itemIndex) => itemIndex !== index);
    this.error = '';
    this.emitFiles();
  }

  setCover(index: number): void {
    if (this.disabled || index <= 0) return;

    const image = this.images[index];
    if (!image) return;

    this.images = [image, ...this.images.filter((_, itemIndex) => itemIndex !== index)];
    this.emitFiles();
  }

  move(index: number, offset: number): void {
    if (this.disabled) return;

    const target = index + offset;
    if (index < 0 || target < 0 || target >= this.images.length) return;

    const next = [...this.images];
    [next[index], next[target]] = [next[target], next[index]];
    this.images = next;
    this.emitFiles();
  }

  clear(): void {
    this.releaseImages();
    this.error = '';
    this.emitFiles();
  }

  ngOnDestroy(): void {
    this.releaseImages();
  }

  private releaseImages(): void {
    this.images.forEach((image) => URL.revokeObjectURL(image.previewUrl));
    this.images = [];
  }

  private emitFiles(): void {
    this.filesChange.emit(this.files);
  }
}
