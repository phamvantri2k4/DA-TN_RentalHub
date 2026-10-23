import {
  ChangeDetectorRef,
  Component,
  HostListener,
  Input,
  OnChanges,
  OnDestroy,
  SimpleChanges,
} from '@angular/core';
import { HttpErrorResponse, HttpEvent, HttpEventType } from '@angular/common/http';
import { Subject, takeUntil } from 'rxjs';

import { ApiSuccess } from '../../../models/auth.model';
import { RoomImage } from '../../../models/room.model';
import { HttpService } from '../../../services/http-service';
import { ToastService } from '../../../services/toast.service';
import { describeLoadError } from '../../../utils/http/api-error';
import { prepareRoomImagesForUpload } from '../../../utils/image/room-image-compress';
import {
  describeRoomImageError,
  ROOM_IMAGE_MAX_COUNT,
} from '../../../utils/http/room-image';
import { RoomImageUploadControlComponent } from '../../shared/room-image-upload-control/room-image-upload-control';

@Component({
  selector: 'app-room-image-gallery',
  imports: [RoomImageUploadControlComponent],
  templateUrl: './room-image-gallery.html',
  styleUrls: ['../room-detail-card-shared.css', './room-image-gallery.css']
})
export class RoomImageGalleryComponent implements OnChanges, OnDestroy {
  @Input({ required: true }) roomId!: number;

  readonly maxImages = ROOM_IMAGE_MAX_COUNT;
  images: RoomImage[] = [];
  loading = true;
  loadError = '';
  uploading = false;
  uploadProgress = 0;
  uploadingCount = 0;
  uploadError = '';
  fileError = '';
  deleteError = '';
  orderError = '';
  deletingImageId: number | null = null;
  pendingDelete: RoomImage | null = null;
  reordering = false;
  viewerIndex: number | null = null;

  private readonly destroy$ = new Subject<void>();
  private loadSequence = 0;

  constructor(
    private http: HttpService,
    private toast: ToastService,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['roomId'] && this.roomId) {
      this.viewerIndex = null;
      this.loadImages();
    }
  }

  ngOnDestroy(): void {
    this.loadSequence++;
    this.destroy$.next();
    this.destroy$.complete();
  }

  get canUpload(): boolean {
    return !this.loading && !this.loadError && !this.busy && this.images.length < this.maxImages;
  }

  get busy(): boolean {
    return (
      this.uploading ||
      this.reordering ||
      this.deletingImageId !== null ||
      this.pendingDelete !== null
    );
  }

  get showcaseImages(): RoomImage[] {
    return this.images.slice(0, 4);
  }

  get hiddenImageCount(): number {
    return Math.max(0, this.images.length - 4);
  }

  get viewerImage(): RoomImage | null {
    return this.viewerIndex === null ? null : this.images[this.viewerIndex] ?? null;
  }

  get viewerPosition(): number {
    return this.viewerIndex === null ? 0 : this.viewerIndex + 1;
  }

  loadImages(): void {
    if (!this.roomId) return;

    const sequence = ++this.loadSequence;
    this.loading = true;
    this.loadError = '';
    this.viewerIndex = null;

    this.http
      .roomImages(this.roomId)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (response) => {
          if (sequence !== this.loadSequence) return;
          this.images = response.data ?? [];
          this.loading = false;
          this.cdr.markForCheck();
        },
        error: (error: HttpErrorResponse) => {
          if (sequence !== this.loadSequence) return;
          this.loading = false;
          this.loadError = describeLoadError(error, 'Không thể tải thư viện ảnh của phòng.');
          this.cdr.markForCheck();
        }
      });
  }

  handleFiles(files: File[]): void {
    if (!files.length || !this.canUpload) return;
    this.fileError = '';
    this.uploadError = '';
    void this.uploadFiles(files);
  }

  handleValidationError(message: string): void {
    this.fileError = message;
    this.cdr.markForCheck();
  }

  openViewer(index: number): void {
    if (index < 0 || index >= this.images.length) return;
    this.viewerIndex = index;
    this.cdr.markForCheck();
  }

  closeViewer(): void {
    if (this.viewerIndex === null) return;
    this.viewerIndex = null;
    this.cdr.markForCheck();
  }

  showPrevious(): void {
    if (this.viewerIndex === null || this.images.length < 2) return;
    this.viewerIndex = (this.viewerIndex - 1 + this.images.length) % this.images.length;
    this.cdr.markForCheck();
  }

  showNext(): void {
    if (this.viewerIndex === null || this.images.length < 2) return;
    this.viewerIndex = (this.viewerIndex + 1) % this.images.length;
    this.cdr.markForCheck();
  }

  setCoverFromViewer(): void {
    const image = this.viewerImage;
    if (!image || this.busy || this.viewerIndex === 0) return;

    this.viewerIndex = null;
    this.setCover(image);
    this.cdr.markForCheck();
  }

  moveViewer(offset: number): void {
    const image = this.viewerImage;
    if (!image || this.busy || this.viewerIndex === null) return;

    const target = this.viewerIndex + offset;
    if (target < 0 || target >= this.images.length) return;

    this.viewerIndex = null;
    this.move(image, offset);
    this.cdr.markForCheck();
  }

  deleteViewerImage(): void {
    const image = this.viewerImage;
    if (!image || this.busy) return;
    this.requestDelete(image);
    this.cdr.markForCheck();
  }

  @HostListener('document:keydown', ['$event'])
  onDocumentKeydown(event: KeyboardEvent): void {
    if (this.viewerIndex === null) return;

    switch (event.key) {
      case 'Escape':
        event.preventDefault();
        this.closeViewer();
        break;
      case 'ArrowLeft':
        event.preventDefault();
        this.showPrevious();
        break;
      case 'ArrowRight':
        event.preventDefault();
        this.showNext();
        break;
      default:
        break;
    }
  }

  requestDelete(image: RoomImage): void {
    if (this.busy) return;
    this.viewerIndex = null;
    this.deleteError = '';
    this.pendingDelete = image;
  }

  cancelDelete(): void {
    if (this.deletingImageId !== null) return;
    this.pendingDelete = null;
    this.deleteError = '';
  }

  confirmDelete(): void {
    const image = this.pendingDelete;
    if (!image || this.deletingImageId !== null) return;

    this.deletingImageId = image.id;
    this.deleteError = '';

    this.http
      .deleteRoomImage(this.roomId, image.id)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: () => {
          this.images = this.images.filter((item) => item.id !== image.id);
          this.deletingImageId = null;
          this.pendingDelete = null;
          this.toast.show('Đã xoá ảnh phòng.');
          this.cdr.markForCheck();
        },
        error: (error: HttpErrorResponse) => {
          this.deletingImageId = null;
          if (error.status === 404) {
            this.pendingDelete = null;
            this.loadImages();
          } else {
            this.deleteError = describeRoomImageError(
              error,
              'Không thể xoá ảnh. Vui lòng thử lại.'
            );
          }
          this.cdr.markForCheck();
        }
      });
  }

  setCover(image: RoomImage): void {
    if (this.busy) return;
    const index = this.images.findIndex((item) => item.id === image.id);
    if (index <= 0) return;

    const ids = this.images.map((item) => item.id);
    ids.splice(index, 1);
    ids.unshift(image.id);
    this.reorder(ids);
  }

  move(image: RoomImage, offset: number): void {
    if (this.busy) return;
    const index = this.images.findIndex((item) => item.id === image.id);
    const target = index + offset;
    if (index < 0 || target < 0 || target >= this.images.length) return;

    const ids = this.images.map((item) => item.id);
    [ids[index], ids[target]] = [ids[target], ids[index]];
    this.reorder(ids);
  }

  private async uploadFiles(files: File[]): Promise<void> {
    this.uploading = true;
    this.uploadingCount = files.length;
    this.uploadProgress = 0;
    this.uploadError = '';
    this.cdr.markForCheck();

    // Nén ảnh lớn trước khi gửi để giảm dung lượng và tăng tốc tải lên.
    let preparedFiles = files;
    try {
      preparedFiles = await prepareRoomImagesForUpload(files);
    } catch {
      preparedFiles = files;
    }

    if (this.destroy$.isStopped) return;

    this.http
      .uploadRoomImages(this.roomId, preparedFiles)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (event: HttpEvent<ApiSuccess<RoomImage[]>>) => {
          if (event.type === HttpEventType.UploadProgress) {
            const total = event.total ?? 0;
            this.uploadProgress = total > 0 ? Math.round((event.loaded / total) * 100) : 0;
            this.cdr.markForCheck();
            return;
          }

          if (event.type === HttpEventType.Response) {
            this.uploading = false;
            this.uploadingCount = 0;
            const added = event.body?.data ?? [];
            if (added.length > 0) {
              this.images = [...this.images, ...added].sort(
                (left, right) => left.sortOrder - right.sortOrder || left.id - right.id
              );
              this.toast.show(`Đã thêm ${added.length} ảnh phòng.`);
            } else {
              this.loadImages();
            }
            this.cdr.markForCheck();
          }
        },
        error: (error: HttpErrorResponse) => {
          this.uploading = false;
          this.uploadingCount = 0;
          this.uploadError = describeRoomImageError(
            error,
            'Không thể thêm ảnh. Vui lòng thử lại.'
          );
          this.cdr.markForCheck();
        }
      });
  }

  private reorder(ids: number[]): void {
    if (this.reordering) return;

    this.reordering = true;
    this.orderError = '';

    this.http
      .reorderRoomImages(this.roomId, { imageIds: ids })
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (response) => {
          this.images = response.data ?? [];
          this.reordering = false;
          this.toast.show('Đã cập nhật thứ tự ảnh phòng.');
          this.cdr.markForCheck();
        },
        error: (error: HttpErrorResponse) => {
          this.reordering = false;
          this.orderError = describeRoomImageError(
            error,
            'Không thể cập nhật thứ tự ảnh. Vui lòng thử lại.'
          );
          this.cdr.markForCheck();
        }
      });
  }
}
