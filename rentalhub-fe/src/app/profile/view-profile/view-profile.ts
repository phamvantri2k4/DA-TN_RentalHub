import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';

import { AvatarComponent } from '../../components/avatar/avatar';
import { ApiError, UserProfile } from '../../models/auth.model';
import { BankAccount, UserProfileDetail } from '../../models/user.model';
import { AuthService } from '../../services/auth.service';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { describeLoadError } from '../../utils/http/api-error';
import { formatDate, formatDateTime } from '../../utils/display/date-format';
import { roleLabelOf, statusLabelOf } from '../../utils/display/user-display';
import { DeleteAccountComponent } from '../delete-account/delete-account';

/** Ngân hàng hỗ trợ VietQR (transferSupported=1 theo api.vietqr.io) — để chọn dropdown.
 *  code là mã VietQR dùng làm bankId (img.vietqr.io/image/{code}-{stk}); name là tên hiển thị. */
const BANK_OPTIONS: { code: string; name: string }[] = [
  { code: 'ICB', name: 'VietinBank' },
  { code: 'VCB', name: 'Vietcombank' },
  { code: 'BIDV', name: 'BIDV' },
  { code: 'VBA', name: 'Agribank' },
  { code: 'OCB', name: 'OCB' },
  { code: 'MB', name: 'MBBank' },
  { code: 'TCB', name: 'Techcombank' },
  { code: 'ACB', name: 'ACB' },
  { code: 'VPB', name: 'VPBank' },
  { code: 'TPB', name: 'TPBank' },
  { code: 'STB', name: 'Sacombank' },
  { code: 'HDB', name: 'HDBank' },
  { code: 'VCCB', name: 'VietCapitalBank' },
  { code: 'SCB', name: 'SCB' },
  { code: 'VIB', name: 'VIB' },
  { code: 'SHB', name: 'SHB' },
  { code: 'EIB', name: 'Eximbank' },
  { code: 'MSB', name: 'MSB' },
  { code: 'SGICB', name: 'SaigonBank' },
  { code: 'BAB', name: 'BacABank' },
  { code: 'PVCB', name: 'PVcomBank' },
  { code: 'NCB', name: 'NCB' },
  { code: 'SHBVN', name: 'ShinhanBank' },
  { code: 'ABB', name: 'ABBANK' },
  { code: 'VAB', name: 'VietABank' },
  { code: 'NAB', name: 'NamABank' },
  { code: 'PGB', name: 'PGBank' },
  { code: 'VIETBANK', name: 'VietBank' },
  { code: 'BVB', name: 'BaoVietBank' },
  { code: 'SEAB', name: 'SeABank' },
  { code: 'COOPBANK', name: 'COOPBANK' },
  { code: 'LPB', name: 'LPBank' },
  { code: 'KLB', name: 'KienLongBank' },
  { code: 'CBB', name: 'CBBank' },
  { code: 'MBV', name: 'MBV' },
  { code: 'IVB', name: 'IndovinaBank' },
  { code: 'CIMB', name: 'CIMB' },
  { code: 'WVN', name: 'Woori Bank' },
  { code: 'KBank', name: 'KBank' },
  { code: 'CAKE', name: 'CAKE by VPBank' },
  { code: 'Ubank', name: 'Ubank by VPBank' },
  { code: 'TIMO', name: 'Timo' }
];

@Component({
  selector: 'app-view-profile',
  imports: [RouterLink, AvatarComponent, DeleteAccountComponent, FormsModule],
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

  /** Tài khoản ngân hàng mặc định của chủ trọ + form cấu hình. */
  isOwner = false;
  bankAccount: BankAccount | null = null;
  bankLoaded = false;
  showBankForm = false;
  bankSaving = false;
  bankError = '';
  bankFormBankId = '';
  bankFormBankName = '';
  bankFormBankAccountNo = '';
  bankFormBankAccountName = '';
  /** Mã ngân hàng cũ lưu trước khi có dropdown — hiện thành option giữ dữ liệu. */
  legacyBankCode = '';
  readonly bankOptions = BANK_OPTIONS;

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
    this.isOwner = this.sessionUser.role === 'OWNER';

    this.loadProfile();
    if (this.isOwner) {
      this.loadBankAccount();
    }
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

  /** Tải tài khoản ngân hàng mặc định của chủ trọ (404 = chưa cấu hình, không lỗi). */
  loadBankAccount(): void {
    if (this.bankLoaded || this.bankSaving) return;

    this.http.myBankAccount().subscribe({
      next: (res) => {
        this.bankLoaded = true;
        this.bankAccount = res.data ?? null;
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.bankLoaded = true;
        const body = err.error as ApiError | undefined;
        // Chưa cấu hình tài khoản là trạng thái bình thường, không phải lỗi.
        if (body?.errorCode === 'BANK_ACCOUNT_NOT_FOUND' || err.status === 404) {
          this.bankAccount = null;
        } else {
          this.bankError = describeLoadError(
            err, 'Không tải được tài khoản ngân hàng. Vui lòng thử lại.');
        }
        this.cdr.markForCheck();
      }
    });
  }

  openBankForm(): void {
    this.showBankForm = true;
    this.bankError = '';
    this.bankFormBankId = this.bankAccount?.bankId ?? '';
    this.bankFormBankName = this.bankAccount?.bankName ?? '';
    this.bankFormBankAccountNo = this.bankAccount?.bankAccountNo ?? '';
    this.bankFormBankAccountName = this.bankAccount?.bankAccountName ?? '';
    // Nếu bankId cũ không nằm trong danh sách dropdown (đã lưu từ trước khi có
    // dropdown), tự thêm option giữ nguyên mã cũ để việc sửa không mất dữ liệu.
    this.legacyBankCode = this.bankFormBankId && !this.bankOptions.some(
      (bank) => bank.code === this.bankFormBankId) ? this.bankFormBankId : '';
    this.cdr.markForCheck();
  }

  /** Chọn ngân hàng từ dropdown → tự điền mã (BIN) và tên ngân hàng. */
  selectBankOption(code: string): void {
    this.bankError = '';
    if (code === this.legacyBankCode) {
      // Giữ nguyên ngân hàng cũ không nằm trong danh sách.
      return;
    }
    this.legacyBankCode = '';
    if (!code) {
      this.bankFormBankId = '';
      this.bankFormBankName = '';
      this.cdr.markForCheck();
      return;
    }
    const option = this.bankOptions.find((bank) => bank.code === code);
    this.bankFormBankId = option?.code ?? code;
    this.bankFormBankName = option?.name ?? '';
    this.cdr.markForCheck();
  }

  closeBankForm(): void {
    this.showBankForm = false;
    this.bankError = '';
    this.cdr.markForCheck();
  }

  saveBankAccount(): void {
    if (this.bankSaving) return;

    const bankId = this.bankFormBankId.trim();
    const bankAccountNo = this.bankFormBankAccountNo.trim();
    if (!bankId || !bankAccountNo) {
      this.bankError = 'Vui lòng nhập mã ngân hàng (BIN) và số tài khoản.';
      this.cdr.markForCheck();
      return;
    }
    if (bankAccountNo.length < 6) {
      this.bankError = 'Số tài khoản phải có ít nhất 6 ký tự.';
      this.cdr.markForCheck();
      return;
    }

    this.bankSaving = true;
    this.bankError = '';
    this.cdr.markForCheck();

    this.http
      .saveMyBankAccount({
        bankId,
        bankName: this.bankFormBankName.trim() || null,
        bankAccountNo,
        bankAccountName: this.bankFormBankAccountName.trim() || null
      })
      .subscribe({
        next: (res) => {
          this.bankSaving = false;
          this.bankAccount = res.data ?? null;
          this.showBankForm = false;
          this.toast.show(res.message || 'Đã lưu tài khoản ngân hàng.');
          this.cdr.markForCheck();
        },
        error: (err: HttpErrorResponse) => {
          this.bankSaving = false;
          this.bankError = describeLoadError(
            err, 'Không lưu được tài khoản ngân hàng. Vui lòng thử lại.');
          this.cdr.markForCheck();
        }
      });
  }

  deleteBankAccount(): void {
    if (this.bankSaving || !this.bankAccount) return;
    if (!window.confirm('Xoá tài khoản ngân hàng nhận tiền này?')) return;

    this.bankSaving = true;
    this.bankError = '';
    this.cdr.markForCheck();

    this.http.deleteMyBankAccount().subscribe({
      next: (res) => {
        this.bankSaving = false;
        this.bankAccount = null;
        this.showBankForm = false;
        this.toast.show(res.message || 'Đã xoá tài khoản ngân hàng.');
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.bankSaving = false;
        this.bankError = describeLoadError(
          err, 'Không xoá được tài khoản ngân hàng. Vui lòng thử lại.');
        this.cdr.markForCheck();
      }
    });
  }
}
