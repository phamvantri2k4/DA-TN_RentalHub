import { ChangeDetectorRef, Component, ElementRef, OnDestroy, OnInit, ViewChild } from '@angular/core';
import { HttpErrorResponse, HttpEvent, HttpEventType } from '@angular/common/http';
import { Router, RouterLink } from '@angular/router';

import { AvatarComponent } from '../../components/avatar/avatar';
import { TopbarComponent } from '../../components/topbar/topbar';
import { ApiError, ApiSuccess, UserProfile } from '../../models/auth.model';
import { UserProfileDetail } from '../../models/user.model';
import { AuthService } from '../../services/auth.service';
import { HttpService } from '../../services/http-service';
import { describeLoadError, sessionErrorMessage } from '../../utils/http/api-error';

const MAX_FILE_BYTES = 32 * 1024 * 1024;
const COMPRESS_THRESHOLD_BYTES = 1024 * 1024;
const MAX_UPLOAD_EDGE = 1280;
const UPLOAD_JPEG_QUALITY = 0.85;
const SUPPORTED_TYPES = ['image/jpeg', 'image/png'];
const SUPPORTED_EXTENSIONS = ['.jpg', '.jpeg', '.png'];

@Component({
  selector: 'app-update-avatar',
  imports: [RouterLink, AvatarComponent, TopbarComponent],
  templateUrl: './update-avatar.html',
  styleUrl: './update-avatar.css'
})
export class UpdateAvatarComponent implements OnInit, OnDestroy {
  sessionUser: UserProfile | null = null;
  profile: UserProfileDetail | null = null;

  loading = false;
  loadError = '';

  errorMessage = '';
  fileError = '';

  selectedFile: File | null = null;
  previewUrl: string | null = null;

  saving = false;
  progress = 0;
  removing = false;
  confirmRemove = false;

  private prepared: { file: File; payload: Promise<File> } | null = null;

  @ViewChild('fileInput') private fileInput?: ElementRef<HTMLInputElement>;

  constructor(
    private auth: AuthService,
    private http: HttpService,
    private router: Router,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    this.sessionUser = this.auth.getSession()?.user ?? null;

    if (!this.sessionUser) {
      void this.router.navigate(['/auth/login']);
      return;
    }

    this.loadProfile();
  }

  ngOnDestroy(): void {
    this.releasePreview();
  }

  get currentAvatarUrl(): string | null {
    return this.previewUrl ?? this.profile?.avatarUrl ?? null;
  }

  get displayName(): string {
    return this.profile?.fullName ?? this.sessionUser?.fullName ?? '';
  }

  get hasAvatar(): boolean {
    return !!this.profile?.avatarUrl;
  }

  get busy(): boolean {
    return this.saving || this.removing;
  }

  get selectedSizeLabel(): string {
    return this.selectedFile ? formatFileSize(this.selectedFile.size) : '';
  }

  get saveLabel(): string {
    if (this.progress >= 100) return 'Đang xử lý ảnh...';
    if (this.progress > 0) return 'Đang tải lên ' + this.progress + '%';
    return 'Đang lưu...';
  }

  loadProfile(): void {
    if (this.loading) return;

    this.loading = true;
    this.loadError = '';

    this.http.myProfile().subscribe({
      next: (res) => {
        this.loading = false;

        if (!res.data) {
          this.loadError = 'Máy chủ không trả về thông tin cá nhân. Vui lòng thử lại.';
          this.cdr.markForCheck();
          return;
        }

        this.profile = res.data;
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.loading = false;
        this.loadError = describeLoadError(err, 'Có lỗi xảy ra khi tải thông tin cá nhân.');
        this.cdr.markForCheck();
      }
    });
  }

  openFilePicker(): void {
    if (this.busy) return;
    this.fileInput?.nativeElement.click();
  }

  onFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0] ?? null;
    input.value = '';

    this.fileError = '';
    this.errorMessage = '';

    if (!file) return;

    const problem = validateAvatarFile(file);
    if (problem) {
      this.fileError = problem;
      this.cdr.markForCheck();
      return;
    }

    this.releasePreview();
    this.selectedFile = file;
    this.previewUrl = URL.createObjectURL(file);
    this.prepared = { file, payload: prepareUploadFile(file) };
    this.prewarmImgbb();
    this.cdr.markForCheck();
  }

  clearSelection(): void {
    if (this.busy) return;

    this.releasePreview();
    this.selectedFile = null;
    this.prepared = null;
    this.fileError = '';
    this.cdr.markForCheck();
  }

  save(): void {
    if (this.busy || this.loading) return;

    if (!this.selectedFile) {
      this.fileError = 'Vui lòng chọn ảnh trước khi lưu.';
      return;
    }

    this.fileError = '';
    this.errorMessage = '';
    this.saving = true;
    this.progress = 0;

    this.prewarmImgbb();
    void this.uploadSelectedFile();
  }

  askRemoveAvatar(): void {
    if (this.busy) return;
    this.errorMessage = '';
    this.confirmRemove = true;
  }

  cancelRemove(): void {
    if (this.busy) return;
    this.confirmRemove = false;
  }

  removeAvatar(): void {
    if (this.busy) return;

    this.confirmRemove = false;
    this.removing = true;
    this.errorMessage = '';

    this.http.removeAvatar().subscribe({
      next: (res) => {
        this.removing = false;
        this.releasePreview();
        this.selectedFile = null;
        if (res.data) this.syncSessionUser(res.data);
        void this.router.navigate(['/profile'], { queryParams: { avatar: 'removed' } });
      },
      error: (err: HttpErrorResponse) => {
        this.removing = false;
        this.errorMessage = describeRemoveError(err);
        this.cdr.markForCheck();
      }
    });
  }

  cancel(): void {
    if (this.busy) return;
    void this.router.navigate(['/profile']);
  }

  private async uploadSelectedFile(): Promise<void> {
    const file = this.selectedFile;
    if (!file) return;

    const payload = await (this.prepared?.file === file ? this.prepared.payload : prepareUploadFile(file));

    this.http.uploadAvatar(payload).subscribe({
      next: (event: HttpEvent<ApiSuccess<UserProfileDetail>>) => {
        if (event.type === HttpEventType.UploadProgress) {
          const total = event.total ?? 0;
          this.progress = total > 0 ? Math.round((event.loaded / total) * 100) : 0;
          this.cdr.markForCheck();
          return;
        }

        if (event.type === HttpEventType.Response) {
          this.saving = false;
          this.prepared = null;
          const profile = event.body?.data;
          if (profile) this.syncSessionUser(profile);
          void this.router.navigate(['/profile'], { queryParams: { avatar: 1 } });
        }
      },
      error: (err: HttpErrorResponse) => {
        this.saving = false;
        this.handleSaveError(err);
        this.cdr.markForCheck();
      }
    });
  }

  private prewarmImgbb(): void {
    this.http.prewarmAvatarUpload().subscribe({ error: () => undefined });
  }

  private releasePreview(): void {
    if (this.previewUrl) {
      URL.revokeObjectURL(this.previewUrl);
      this.previewUrl = null;
    }
  }

  private handleSaveError(err: HttpErrorResponse): void {
    if ((err.name as string) === 'TimeoutError') {
      this.errorMessage = 'Máy chủ không phản hồi. Vui lòng kiểm tra backend rồi thử lại.';
      return;
    }

    const body = err.error as ApiError | undefined;

    switch (body?.errorCode) {
      case 'AVATAR_FILE_EMPTY':
      case 'AVATAR_FILE_TOO_LARGE':
      case 'AVATAR_FILE_UNSUPPORTED':
      case 'AVATAR_IMAGE_INVALID':
        this.fileError = body?.message ?? 'Ảnh không hợp lệ. Vui lòng chọn ảnh khác.';
        break;
      case 'AVATAR_STORAGE_UNAVAILABLE':
      case 'AVATAR_STORAGE_FAILED':
        this.errorMessage = body?.message ?? 'Không tải được ảnh lên. Vui lòng thử lại sau.';
        break;
      default:
        this.errorMessage =
          sessionErrorMessage(body) ?? body?.message ?? 'Có lỗi xảy ra khi cập nhật ảnh đại diện.';
    }
  }

  private syncSessionUser(profile: UserProfileDetail): void {
    this.auth.updateSessionUser({
      accountId: profile.accountId,
      userId: profile.userId,
      username: profile.username,
      email: profile.email,
      fullName: profile.fullName,
      role: profile.role,
      avatarUrl: profile.avatarUrl
    });
  }
}

function validateAvatarFile(file: File): string | null {
  const name = file.name.toLowerCase();
  const typeOk =
    SUPPORTED_TYPES.includes(file.type.toLowerCase()) || SUPPORTED_EXTENSIONS.some((ext) => name.endsWith(ext));
  if (!typeOk) {
    return 'Chỉ hỗ trợ ảnh định dạng JPG hoặc PNG';
  }
  if (file.size > MAX_FILE_BYTES) {
    return 'Ảnh vượt quá dung lượng cho phép (tối đa 32MB)';
  }
  return null;
}

async function prepareUploadFile(file: File): Promise<File> {
  if (file.size <= COMPRESS_THRESHOLD_BYTES) {
    return file;
  }

  try {
    const bitmap = await decodeImage(file);
    const scale = Math.min(1, MAX_UPLOAD_EDGE / Math.max(bitmap.width, bitmap.height));
    const width = Math.max(1, Math.round(bitmap.width * scale));
    const height = Math.max(1, Math.round(bitmap.height * scale));

    const canvas = document.createElement('canvas');
    canvas.width = width;
    canvas.height = height;

    const context = canvas.getContext('2d');
    if (!context) {
      bitmap.close();
      return file;
    }

    context.fillStyle = '#ffffff';
    context.fillRect(0, 0, width, height);
    context.imageSmoothingEnabled = true;
    context.imageSmoothingQuality = 'high';
    context.drawImage(bitmap, 0, 0, width, height);
    bitmap.close();

    const blob = await new Promise<Blob | null>((resolve) =>
      canvas.toBlob(resolve, 'image/jpeg', UPLOAD_JPEG_QUALITY)
    );
    if (!blob) {
      return file;
    }
    return new File([blob], jpegFileName(file.name), { type: 'image/jpeg' });
  } catch {
    return file;
  }
}

async function decodeImage(file: File): Promise<ImageBitmap> {
  try {
    return await createImageBitmap(file, { imageOrientation: 'from-image' });
  } catch {
    return await createImageBitmap(file);
  }
}

function jpegFileName(name: string): string {
  const base = name.replace(/\.[^.]+$/, '').trim();
  return `${base || 'avatar'}.jpg`;
}

function formatFileSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${Math.round(bytes / 1024)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

function describeRemoveError(err: HttpErrorResponse): string {
  if ((err.name as string) === 'TimeoutError') {
    return 'Máy chủ không phản hồi. Vui lòng thử lại sau.';
  }

  const body = err.error as ApiError | undefined;
  return sessionErrorMessage(body) ?? body?.message ?? 'Có lỗi xảy ra khi xoá ảnh đại diện.';
}
