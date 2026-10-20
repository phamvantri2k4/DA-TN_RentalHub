import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';

import { AvatarComponent } from '../../components/avatar/avatar';
import { UserProfile } from '../../models/auth.model';
import { UserProfileDetail } from '../../models/user.model';
import { AuthService } from '../../services/auth.service';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { describeLoadError } from '../../utils/http/api-error';
import { formatDate, formatDateTime } from '../../utils/display/date-format';
import { roleLabelOf, statusLabelOf } from '../../utils/display/user-display';
import { DeleteAccountComponent } from '../delete-account/delete-account';

@Component({
  selector: 'app-view-profile',
  imports: [RouterLink, AvatarComponent, DeleteAccountComponent],
  templateUrl: './view-profile.html',
  styleUrl: './view-profile.css'
})
export class ViewProfileComponent implements OnInit {
  sessionUser: UserProfile | null = null;
  profile: UserProfileDetail | null = null;

  loading = false;
  errorMessage = '';

  showDeleteDialog = false;

  roleLabel = '';
  statusLabel = '';
  createdLabel = '';
  updatedLabel = '';

  constructor(
    private auth: AuthService,
    private http: HttpService,
    private router: Router,
    private route: ActivatedRoute,
    private toast: ToastService,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    this.sessionUser = this.auth.getSession()?.user ?? null;

    if (!this.sessionUser) {
      void this.router.navigate(['/auth/login']);
      return;
    }

    if (this.route.snapshot.queryParamMap.get('updated') === '1') {
      this.toast.show('Đã cập nhật thông tin cá nhân thành công.');
    } else if (this.route.snapshot.queryParamMap.get('avatar') === '1') {
      this.toast.show('Đã cập nhật ảnh đại diện thành công.');
    } else if (this.route.snapshot.queryParamMap.get('avatar') === 'removed') {
      this.toast.show('Đã xoá ảnh đại diện.');
    }

    this.roleLabel = roleLabelOf(this.sessionUser.role);

    this.loadProfile();
  }

  loadProfile(): void {
    if (this.loading) return;

    this.loading = true;
    this.errorMessage = '';

    // API cần xác thực — nếu access token hết hạn, interceptor sẽ tự refresh rồi gọi lại.
    this.http.myProfile().subscribe({
      next: (res) => {
        this.loading = false;

        if (!res.data) {
          this.errorMessage = 'Máy chủ không trả về thông tin cá nhân. Vui lòng thử lại.';
          this.cdr.markForCheck();
          return;
        }

        this.profile = res.data;
        this.applyProfile(res.data);
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.loading = false;
        this.errorMessage = describeLoadError(err, 'Có lỗi xảy ra khi tải thông tin cá nhân.');
        this.cdr.markForCheck();
      }
    });
  }

  requestDeleteAccount(): void {
    if (!this.profile || this.profile.role === 'ADMIN') return;
    this.showDeleteDialog = true;
  }

  closeDeleteDialog(): void {
    this.showDeleteDialog = false;
  }

  onAccountDeleted(message: string): void {
    this.showDeleteDialog = false;
    this.auth.clearSession();
    this.toast.show(message
      || 'Đã gửi yêu cầu xoá tài khoản. Bạn có 30 ngày để đăng nhập lại và khôi phục.');
    void this.router.navigate(['/auth/login']);
  }

  private applyProfile(profile: UserProfileDetail): void {
    this.roleLabel = roleLabelOf(profile.role);
    this.statusLabel = statusLabelOf(profile.status);
    this.createdLabel = formatDate(profile.createdAt);
    this.updatedLabel = formatDateTime(profile.updatedAt);
  }
}
