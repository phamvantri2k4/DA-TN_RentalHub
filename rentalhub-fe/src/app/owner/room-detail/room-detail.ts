import { ChangeDetectorRef, Component, HostListener, OnDestroy, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { Subject, takeUntil } from 'rxjs';

import { DropdownComponent, DropdownOption } from '../../components/dropdown/dropdown';
import { ApiError } from '../../models/auth.model';
import { Hostel } from '../../models/hostel.model';
import { Listing } from '../../models/listing.model';
import { Room, RoomTenant, RoomTenantEntry, UtilityBill, CalculateUtilityBillRequest } from '../../models/room.model';
import { PageData } from '../../models/paging.model';
import {
  RentalContract,
  RentalContractStatus
} from '../../models/rental-contract.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { formatDate, formatDateTime } from '../../utils/display/date-format';
import { formatHostelAddress } from '../../utils/display/hostel-display';
import {
  ROOM_STATUS_OPTIONS,
  formatRoomArea,
  formatRoomPrice,
  isRoomStatus,
  roomStatusClass,
  roomStatusLabel,
} from '../../utils/display/room-display';
import {
  TenantAssignmentFormValue,
  TenantMoveOutFormValue,
  emptyTenantAssignmentForm,
  emptyTenantMoveOutForm,
  validateTenantAssignmentForm,
  validateTenantMoveOutForm,
} from '../../utils/form/tenant-assignment-form';
import { describeLoadError, sessionErrorMessage } from '../../utils/http/api-error';
import { contractStatusClass, contractStatusLabel } from '../../utils/display/contract-display';
import { formatDateText } from '../../utils/display/date-format';
import { parsePositiveId } from '../../utils/route/route-id';
import { RoomImageGalleryComponent } from './room-image-gallery/room-image-gallery';
import { RoomTenantCardComponent, RoomTenantSummary } from './room-tenant-card/room-tenant-card';
import {
  RoomTransferHistoryCardComponent,
  RoomTransferRecord,
} from './room-transfer-history-card/room-transfer-history-card';

@Component({
  selector: 'app-owner-room-detail',
  imports: [
    RouterLink,
    FormsModule,
    DropdownComponent,
    RoomImageGalleryComponent,
    RoomTenantCardComponent,
    RoomTransferHistoryCardComponent,
  ],
  templateUrl: './room-detail.html',
  styleUrls: ['./room-detail-card-shared.css', './room-detail.css', './rental-history-dialog.css'],
})
export class OwnerRoomDetailComponent implements OnInit, OnDestroy {
  room: Room | null = null;
  hostel: Hostel | null = null;
  hostelId: number | null = null;
  roomId: number | null = null;

  tenant: RoomTenantSummary | null = null;
  tenantLoading = false;
  tenantError = '';
  // Chưa có API giao dịch; giữ rỗng để card hiển thị empty state.
  transfers: RoomTransferRecord[] = [];

  showAssignDialog = false;
  assignForm: TenantAssignmentFormValue = emptyTenantAssignmentForm();
  assignFieldErrors: Record<string, string> = {};
  assignErrorMessage = '';
  assigning = false;
  removingTenant = false;

  // Move-out: hộp thoại ghi nhận ngày chuyển đi + ghi chú của người ở chung.
  showMoveOutDialog = false;
  moveOutTarget: RoomTenantEntry | null = null;
  moveOutForm: TenantMoveOutFormValue = emptyTenantMoveOutForm();
  moveOutFieldErrors: Record<string, string> = {};
  moveOutErrorMessage = '';

  loading = true;
  errorMessage = '';
  showDeleteDialog = false;
  deleting = false;
  deleteErrorMessage = '';
  updatingStatus = false;
  statusErrorMessage = '';
  statusSelection: Room['status'] = 'AVAILABLE';

  // Lịch sử thuê: hộp thoại chỉ đọc mở từ nút "Lịch sử thuê" trên hero.
  // Danh sách cuộn tải thêm: mỗi lần cuộn tới đáy tự nạp trang kế tiếp.
  readonly HISTORY_PAGE_SIZE = 9;
  readonly historyStatusOptions: ReadonlyArray<{ value: RentalContractStatus | ''; label: string }> = [
    { value: '', label: 'Tất cả' },
    { value: 'COMPLETED', label: 'Hoàn tất' },
    { value: 'TERMINATED', label: 'Đã chấm dứt' },
    { value: 'CANCELLED', label: 'Đã huỷ' }
  ];
  showRentalHistoryDialog = false;
  historyContracts: RentalContract[] = [];
  historyTotalElements = 0;
  historyTotalPages = 0;
  historyPage = 0;
  historyLoading = false;
  historyLoadingMore = false;
  historyHasMore = true;
  historyErrorMessage = '';
  historyStatusFilter: RentalContractStatus | '' = '';
  showHistoryContractDocument = false;
  historySelectedContract: RentalContract | null = null;

  // Tính điện nước: hộp thoại nhập chỉ số/đơn giá theo kỳ + lịch sử các kỳ đã lưu.
  showUtilityDialog = false;
  utilityContextLoading = false;
  utilityContextError = '';
  utilityForm = { periodMonth: 1, periodYear: new Date().getFullYear(), previousElectricityIndex: '', currentElectricityIndex: '', electricityUnitPrice: '', waterUnitPrice: '' };
  utilityLastIndex: number | null = null;
  utilityTenantCount = 0;
  utilityPreview: UtilityBill | null = null;
  utilityPreviewing = false;
  utilitySaving = false;
  utilityFieldErrors: string[] = [];
  utilityErrorMessage = '';
  showUtilityHistoryDialog = false;
  utilityHistory: UtilityBill[] = [];
  utilityHistoryLoading = false;
  utilityHistoryError = '';
  private utilityRequestSeq = 0;

  readonly roomStatusOptions: DropdownOption[] = ROOM_STATUS_OPTIONS.map((option) => ({
    value: option.value,
    label: option.label,
  }));

  private errorCode = '';

  private readonly destroy$ = new Subject<void>();
  private historyRequestSeq = 0;
  private requestSeq = 0;
  activeListing: Listing | null = null;
  activeListingLoading = false;
  activeListingError = false;

  constructor(
    private route: ActivatedRoute,
    private router: Router,
    private http: HttpService,
    private toast: ToastService,
    private cdr: ChangeDetectorRef,
  ) {}

  @HostListener('document:keydown.escape')
  handleEscape(): void {
    this.closeDeleteDialog();
    this.closeAssignDialog();
    this.closeMoveOutDialog();
    this.closeRentalHistoryDialog();
    this.closeHistoryContract();
    this.closeUtilityDialog();
    this.closeUtilityHistoryDialog();
  }

  ngOnInit(): void {
    this.route.paramMap.pipe(takeUntil(this.destroy$)).subscribe((params) => {
      const hostelId = parsePositiveId(params.get('hostelId'));
      const roomId = parsePositiveId(params.get('roomId'));

      this.hostelId = hostelId;
      this.roomId = roomId;
      this.room = null;
      this.hostel = null;
      this.tenant = null;
      this.tenantLoading = false;
      this.tenantError = '';
      this.activeListing = null;
      this.activeListingLoading = false;
      this.activeListingError = false;
      this.showAssignDialog = false;
      this.assignForm = emptyTenantAssignmentForm();
      this.assignFieldErrors = {};
      this.assignErrorMessage = '';
      this.assigning = false;
      this.removingTenant = false;
      this.showMoveOutDialog = false;
      this.moveOutTarget = null;
      this.moveOutForm = emptyTenantMoveOutForm();
      this.moveOutFieldErrors = {};
      this.moveOutErrorMessage = '';
      this.errorCode = '';
      this.showDeleteDialog = false;
      this.deleting = false;
      this.deleteErrorMessage = '';
      this.updatingStatus = false;
      this.statusErrorMessage = '';
      this.statusSelection = 'AVAILABLE';
      this.resetRentalHistoryState();
      this.resetUtilityState();

      if (hostelId === null) {
        this.requestSeq++;
        this.loading = false;
        this.errorMessage = 'Mã nhà trọ không hợp lệ.';
        this.errorCode = 'INVALID_ROUTE';
        this.cdr.markForCheck();
        return;
      }

      if (roomId === null) {
        this.requestSeq++;
        this.loading = false;
        this.errorMessage = 'Mã phòng không hợp lệ.';
        this.errorCode = 'INVALID_ROUTE';
        this.cdr.markForCheck();
        return;
      }

      this.loadRoom(hostelId, roomId);
    });
  }

  ngOnDestroy(): void {
    this.requestSeq++;
    this.destroy$.next();
    this.destroy$.complete();
  }

  retry(): void {
    if (this.hostelId === null || this.roomId === null || this.loading) return;
    this.loadRoom(this.hostelId, this.roomId);
  }

  get canRetry(): boolean {
    return (
      this.hostelId !== null &&
      this.roomId !== null &&
      this.errorCode !== 'ROOM_NOT_FOUND' &&
      this.errorCode !== 'AUTH_FORBIDDEN' &&
      this.errorCode !== 'INVALID_ROUTE'
    );
  }

  get errorTitle(): string {
    switch (this.errorCode) {
      case 'ROOM_NOT_FOUND':
        return 'Không tìm thấy phòng';
      case 'AUTH_FORBIDDEN':
        return 'Không có quyền xem phòng';
      default:
        return 'Không thể xem phòng';
    }
  }

  get backLink(): string {
    const hostelId = this.hostelId ?? this.room?.hostelId;
    return hostelId ? `/owner/hostels/${hostelId}` : '/owner/hostels';
  }

  get backLabel(): string {
    return this.hostelId !== null ? 'Về chi tiết nhà trọ' : 'Về danh sách nhà trọ';
  }

  get hostelAddress(): string {
    return this.hostel ? formatHostelAddress(this.hostel) : '';
  }

  hostelLink(hostelId: number): string {
    return `/owner/hostels/${hostelId}`;
  }

  roomPrice(room: Room): string {
    return formatRoomPrice(room.price);
  }

  roomDeposit(room: Room): string {
    return formatRoomPrice(room.deposit);
  }

  /** Định dạng phụ thu hiển thị trong dialog move-out. */
  formatMoneyForDialog(value: number | null | undefined): string {
    return value === null || value === undefined ? '' : formatRoomPrice(value);
  }

  roomArea(room: Room): string {
    return formatRoomArea(room.area);
  }

  roomStatusText(status: Room['status']): string {
    return roomStatusLabel(status);
  }

  roomStatusTone(status: Room['status']): string {
    return roomStatusClass(status);
  }

  roomCreatedAt(room: Room): string {
    return formatDate(room.createdAt) || 'Chưa cập nhật';
  }

  roomUpdatedAt(room: Room): string {
    return formatDateTime(room.updatedAt) || 'Chưa cập nhật';
  }

  description(room: Room): string {
    return room.description?.trim() || 'Phòng chưa có mô tả.';
  }

  openDeleteDialog(): void {
    if (this.deleting || !this.room) return;
    this.deleteErrorMessage = '';
    this.toast.dismiss();
    this.showDeleteDialog = true;
  }

  closeDeleteDialog(): void {
    if (this.deleting) return;
    this.showDeleteDialog = false;
  }

  deleteRoom(): void {
    const room = this.room;
    if (!room || this.deleting) return;

    this.deleting = true;
    this.deleteErrorMessage = '';

    this.http.deleteRoom(room.id).subscribe({
      next: (res) => {
        this.deleting = false;
        this.showDeleteDialog = false;
        this.toast.show(res.message || 'Xoá phòng thành công.');
        const hostelId = this.hostelId ?? room.hostelId;
        void this.router.navigate(['/owner/hostels', hostelId]);
      },
      error: (error: HttpErrorResponse) => {
        this.deleting = false;
        this.deleteErrorMessage = this.describeDeleteError(error);
        this.cdr.markForCheck();
      },
    });
  }

  changeRoomStatus(status: string): void {
    const room = this.room;
    const previousStatus = room?.status ?? this.statusSelection;

    if (!isRoomStatus(status)) {
      this.statusSelection = previousStatus;
      return;
    }

    if (!room || this.updatingStatus) {
      this.statusSelection = previousStatus;
      return;
    }

    if (status === room.status) {
      this.statusSelection = room.status;
      return;
    }

    const requestSeq = this.requestSeq;
    this.updatingStatus = true;
    this.statusErrorMessage = '';
    this.statusSelection = status;

    this.http.updateRoomStatus(room.id, { status }).subscribe({
      next: (res) => {
        if (requestSeq !== this.requestSeq) return;

        this.updatingStatus = false;

        if (!res.data) {
          this.statusSelection = previousStatus;
          this.statusErrorMessage = 'Máy chủ không trả về trạng thái mới. Vui lòng thử lại.';
          this.cdr.markForCheck();
          return;
        }

        this.room = res.data;
        this.statusSelection = res.data.status;
        this.loadTenant(res.data.id, requestSeq);
        this.toast.show(res.message || 'Đã cập nhật trạng thái phòng.');
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        if (requestSeq !== this.requestSeq) return;

        this.updatingStatus = false;
        this.statusSelection = this.room?.status ?? previousStatus;
        this.statusErrorMessage = this.describeStatusError(err);
        this.cdr.markForCheck();
      },
    });
  }

  private loadRoom(hostelId: number, roomId: number): void {
    const requestSeq = ++this.requestSeq;
    this.loading = true;
    this.errorMessage = '';
    this.errorCode = '';
    this.room = null;
    this.hostel = null;
    this.tenant = null;
    this.tenantLoading = true;
    this.tenantError = '';
    this.activeListing = null;
    this.activeListingLoading = false;
    this.activeListingError = false;

    this.http.roomDetail(roomId).subscribe({
      next: (res) => {
        if (requestSeq !== this.requestSeq) return;

        this.loading = false;

        if (!res.data) {
          this.errorMessage = 'Máy chủ không trả về thông tin phòng. Vui lòng thử lại.';
          this.cdr.markForCheck();
          return;
        }

        if (res.data.hostelId !== hostelId) {
          this.errorCode = 'ROOM_NOT_FOUND';
          this.errorMessage =
            'Phòng không thuộc nhà trọ đang mở. Vui lòng quay lại danh sách phòng.';
          this.cdr.markForCheck();
          return;
        }

        this.room = res.data;
        this.statusSelection = res.data.status;
        this.loadHostel(res.data.hostelId, requestSeq);
        this.loadActiveListing(res.data.id, requestSeq);
        this.loadTenant(res.data.id, requestSeq);
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        if (requestSeq !== this.requestSeq) return;

        this.loading = false;
        this.room = null;
        this.errorMessage = this.describeRoomError(err);
        this.cdr.markForCheck();
      },
    });
  }

  private loadHostel(hostelId: number, requestSeq: number): void {
    this.http
      .hostelDetail(hostelId)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (res) => {
          if (requestSeq !== this.requestSeq) return;
          this.hostel = res.data ?? null;
          this.cdr.markForCheck();
        },
        error: () => {
          if (requestSeq !== this.requestSeq) return;
          // Địa chỉ chỉ là thông tin bổ sung; lỗi tải nhà trọ không được chặn trang phòng.
          this.hostel = null;
          this.cdr.markForCheck();
        },
      });
  }

  private describeRoomError(error: HttpErrorResponse): string {
    const body = error.error as ApiError | undefined;
    this.errorCode = body?.errorCode ?? '';

    switch (body?.errorCode) {
      case 'ROOM_NOT_FOUND':
        return body?.message ?? 'Phòng không còn tồn tại. Vui lòng quay lại danh sách phòng.';
      case 'AUTH_FORBIDDEN':
        return body?.message ?? 'Bạn không có quyền xem phòng này.';
      default:
        return describeLoadError(error, 'Không thể tải thông tin phòng. Vui lòng thử lại.');
    }
  }

  private describeDeleteError(error: HttpErrorResponse): string {
    const body = error.error as ApiError | undefined;

    switch (body?.errorCode) {
      case 'ROOM_NOT_FOUND':
        return body?.message ?? 'Phòng không còn tồn tại. Vui lòng tải lại danh sách phòng.';
      case 'AUTH_FORBIDDEN':
        return body?.message ?? 'Bạn không có quyền xoá phòng này.';
      case 'ROOM_DELETE_CONFLICT':
        return body?.message ?? 'Không thể xoá phòng đang có dữ liệu liên quan.';
      default:
        return body?.message ?? 'Không thể xoá phòng. Vui lòng thử lại.';
    }
  }

  private describeStatusError(error: HttpErrorResponse): string {
    const body = error.error as ApiError | undefined;

    switch (body?.errorCode) {
      case 'ROOM_STATUS_UPDATE_CONFLICT':
        return (
          body?.message ??
          'Phòng đang có hợp đồng thuê hiệu lực. Vui lòng kết thúc hợp đồng trước khi đổi trạng thái.'
        );
      case 'VALIDATION_FAILED':
        return body?.message ?? 'Trạng thái phòng không hợp lệ.';
      case 'ROOM_NOT_FOUND':
        return body?.message ?? 'Phòng không còn tồn tại. Vui lòng tải lại trang.';
      case 'AUTH_FORBIDDEN':
        return body?.message ?? 'Bạn không có quyền thay đổi trạng thái phòng này.';
      default:
        return body?.message ?? 'Không thể cập nhật trạng thái phòng. Vui lòng thử lại.';
    }
  }

  retryActiveListing(): void {
    if (this.roomId === null || this.loading) return;
    this.loadActiveListing(this.roomId, this.requestSeq);
  }

  retryTenant(): void {
    if (this.roomId === null || this.loading) return;
    this.loadTenant(this.roomId, this.requestSeq);
  }

  private loadTenant(roomId: number, requestSeq: number): void {
    this.tenantLoading = true;
    this.tenantError = '';
    this.tenant = null;

    this.http
      .roomTenant(roomId)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (res) => {
          if (requestSeq !== this.requestSeq) return;
          this.tenantLoading = false;
          if (res.data) {
            this.applyTenantResponse(res.data);
          } else {
            this.tenant = null;
          }
          this.cdr.markForCheck();
        },
        error: () => {
          if (requestSeq !== this.requestSeq) return;
          this.tenantLoading = false;
          this.tenant = null;
          this.tenantError = 'Không thể tải thông tin người thuê. Vui lòng thử lại.';
          this.cdr.markForCheck();
        }
      });
  }

  private toTenantEntry(data: RoomTenantEntry): RoomTenantEntry {
    return {
      ...data,
      source: data.source === 'MANUAL' ? 'MANUAL' : 'CONTRACT',
    };
  }

  openAssignDialog(): void {
    if (this.assigning) return;
    this.assignForm = emptyTenantAssignmentForm();
    this.assignFieldErrors = {};
    this.assignErrorMessage = '';
    this.toast.dismiss();
    this.showAssignDialog = true;
    this.cdr.markForCheck();
  }

  closeAssignDialog(): void {
    if (this.assigning) return;
    this.showAssignDialog = false;
  }

  clearAssignFieldError(field: string): void {
    if (!this.assignFieldErrors[field]) return;

    const next = { ...this.assignFieldErrors };
    delete next[field];
    this.assignFieldErrors = next;
  }

  submitAssignTenant(): void {
    const room = this.room;
    if (this.assigning || !room) return;

    this.assignErrorMessage = '';
    this.assignFieldErrors = validateTenantAssignmentForm(this.assignForm);
    if (Object.keys(this.assignFieldErrors).length > 0) {
      this.cdr.markForCheck();
      return;
    }

    this.assigning = true;
    const requestSeq = this.requestSeq;
    const additionalRentRaw = this.assignForm.additionalRent.trim();
    const payload = {
      fullName: this.assignForm.fullName.trim(),
      phone: this.assignForm.phone.trim(),
      email: this.assignForm.email.trim() || undefined,
      note: this.assignForm.note.trim() || undefined,
      startDate: this.assignForm.startDate || undefined,
      additionalRent: additionalRentRaw ? Number(additionalRentRaw) : undefined
    };

    this.http.assignTenant(room.id, payload).subscribe({
      next: (res) => {
        if (requestSeq !== this.requestSeq) return;

        this.assigning = false;
        this.showAssignDialog = false;
        this.toast.show(res.message || 'Đã thêm người ở chung vào phòng.');

        // Nạp lại danh sách người thuê đầy đủ (người thuê chính + người ở chung).
        this.loadTenant(room.id, requestSeq);
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        if (requestSeq !== this.requestSeq) return;

        this.assigning = false;
        this.handleAssignError(err);
        this.cdr.markForCheck();
      },
    });
  }

  confirmRemoveTenant(tenantAssignmentId: number): void {
    // Mở hộp thoại move-out thay vì xóa ngay; người có phụ thu sẽ được trừ đúng khoản phụ thu.
    const target = this.tenant?.coTenants.find(
      (entry) => entry.assignmentId === tenantAssignmentId
    );
    if (!target || this.removingTenant) return;

    this.moveOutTarget = target;
    this.moveOutForm = emptyTenantMoveOutForm();
    this.moveOutFieldErrors = {};
    this.moveOutErrorMessage = '';
    this.toast.dismiss();
    this.showMoveOutDialog = true;
    this.cdr.markForCheck();
  }

  closeMoveOutDialog(): void {
    if (this.removingTenant) return;
    this.showMoveOutDialog = false;
    this.moveOutTarget = null;
  }

  // ---------- Lịch sử thuê (chỉ đọc, mở từ hero; danh sách cuộn tải thêm) ----------

  readonly historyStatusLabel = contractStatusLabel;
  readonly historyStatusClass = contractStatusClass;
  readonly historyDateText = formatDateText;
  readonly historyFormatPrice = formatRoomPrice;

  /** Số hợp đồng đã tải / tổng số — hiển thị gọn phía trên danh sách. */
  get historyCountLabel(): string {
    return `${this.historyContracts.length}/${this.historyTotalElements}`;
  }

  /** Mở hộp thoại lịch sử thuê: tải lô đầu tiên của danh sách cuộn. */
  openRentalHistoryDialog(): void {
    const room = this.room;
    if (!room) return;

    this.toast.dismiss();
    this.showRentalHistoryDialog = true;
    this.historyPage = 0;
    this.historyStatusFilter = '';
    this.loadRentalHistory();
  }

  closeRentalHistoryDialog(): void {
    if (this.historyLoading && this.historyContracts.length === 0) return;
    this.showRentalHistoryDialog = false;
    this.historyErrorMessage = '';
    this.historyContracts = [];
    this.historyTotalElements = 0;
    this.historyTotalPages = 0;
    this.historyPage = 0;
    this.historyHasMore = true;
    this.historyStatusFilter = '';
  }

  /** Lọc theo trạng thái hợp đồng đã kết thúc; tải lại danh sách từ đầu. */
  selectHistoryStatus(status: RentalContractStatus | ''): void {
    if (this.historyStatusFilter === status) return;
    this.historyStatusFilter = status;
    this.historyPage = 0;
    this.historyHasMore = true;
    this.loadRentalHistory();
  }

  /** Tải lại danh sách từ trang đầu (dùng khi mở hộp thoại, đổi tab, thử lại). */
  loadRentalHistory(): void {
    const room = this.room;
    if (!room || this.historyLoading) return;

    const requestSeq = ++this.historyRequestSeq;
    this.historyLoading = true;
    this.historyErrorMessage = '';
    this.cdr.markForCheck();

    this.http
      .rentalHistory({
        page: 0,
        size: this.HISTORY_PAGE_SIZE,
        roomId: room.id,
        status: this.historyStatusFilter || undefined
      })
      .subscribe({
        next: (res) => {
          if (requestSeq !== this.historyRequestSeq) return;
          this.historyLoading = false;
          this.applyHistoryPage(res.data, /* replace */ true);
          this.cdr.markForCheck();
        },
        error: (err: HttpErrorResponse) => {
          if (requestSeq !== this.historyRequestSeq) return;
          this.historyLoading = false;
          this.historyContracts = [];
          this.historyTotalElements = 0;
          this.historyTotalPages = 0;
          this.historyHasMore = false;
          this.historyErrorMessage = describeLoadError(
            err,
            'Không thể tải lịch sử thuê phòng. Vui lòng thử lại.'
          );
          this.cdr.markForCheck();
        }
      });
  }

  /**
   * Cuộn tới gần đáy danh sách thì nạp thêm trang kế tiếp và nối vào cuối.
   * Không phụ thuộc thay đổi liên tục của scrollHeight nên không lặp vô hạn.
   */
  onHistoryScroll(event: Event): void {
    const container = event.target as HTMLElement;
    if (!this.canLoadMoreHistory) return;

    const distanceToBottom =
      container.scrollHeight - container.scrollTop - container.clientHeight;
    if (distanceToBottom <= 120) {
      this.loadMoreHistory();
    }
  }

  private get canLoadMoreHistory(): boolean {
    return (
      this.showRentalHistoryDialog &&
      !this.historyLoading &&
      !this.historyLoadingMore &&
      this.historyHasMore &&
      this.historyErrorMessage === ''
    );
  }

  private loadMoreHistory(): void {
    const room = this.room;
    if (!room) return;

    this.historyLoadingMore = true;
    const requestSeq = ++this.historyRequestSeq;
    this.cdr.markForCheck();

    this.http
      .rentalHistory({
        page: this.historyPage + 1,
        size: this.HISTORY_PAGE_SIZE,
        roomId: room.id,
        status: this.historyStatusFilter || undefined
      })
      .subscribe({
        next: (res) => {
          if (requestSeq !== this.historyRequestSeq) return;
          this.historyLoadingMore = false;
          this.applyHistoryPage(res.data, /* replace */ false);
          this.cdr.markForCheck();
        },
        error: (err: HttpErrorResponse) => {
          if (requestSeq !== this.historyRequestSeq) return;
          this.historyLoadingMore = false;
          this.historyErrorMessage = describeLoadError(
            err,
            'Không tải thêm được lịch sử thuê. Vui lòng thử lại.'
          );
          this.cdr.markForCheck();
        }
      });
  }

  /** Ghi nhận một trang kết quả: thay toàn bộ danh sách hoặc nối vào cuối. */
  private applyHistoryPage(data: PageData<RentalContract> | undefined, replace: boolean): void {
    const page = data?.content ?? [];
    this.historyPage = data?.page ?? this.historyPage;
    this.historyTotalElements = data?.totalElements ?? 0;
    this.historyTotalPages = data?.totalPages ?? 0;
    this.historyContracts = replace ? page : [...this.historyContracts, ...page];
    this.historyHasMore = this.historyPage + 1 < this.historyTotalPages;
  }

  /** Mở tài liệu hợp đồng đã kết thúc — chỉ đọc, không có nút đổi trạng thái. */
  openHistoryContract(contract: RentalContract): void {
    this.showHistoryContractDocument = true;
    this.historySelectedContract = contract;
    this.cdr.markForCheck();
  }

  closeHistoryContract(): void {
    this.showHistoryContractDocument = false;
    this.historySelectedContract = null;
  }

  printHistoryContract(): void {
    window.print();
  }

  /** Tách điều khoản hợp đồng thành từng dòng để hiển thị trong tài liệu. */
  getHistoryContractTerms(terms: string | null | undefined): string[] {
    if (!terms) return [];
    return terms
      .split('\n')
      .map((line) => line.trim())
      .filter((line) => line.length > 0);
  }

  /** Dòng "Điều X." hoặc tiêu đề mục được in đậm như văn bản giấy. */
  isHistoryTermHeading(term: string): boolean {
    return /^(Điều\s+\d+\.)/.test(term);
  }

  private resetRentalHistoryState(): void {
    this.historyRequestSeq += 1;
    this.showRentalHistoryDialog = false;
    this.historyContracts = [];
    this.historyTotalElements = 0;
    this.historyTotalPages = 0;
    this.historyPage = 0;
    this.historyLoading = false;
    this.historyLoadingMore = false;
    this.historyHasMore = true;
    this.historyErrorMessage = '';
    this.historyStatusFilter = '';
    this.showHistoryContractDocument = false;
    this.historySelectedContract = null;
  }

  private historyContractDatePart(iso: string, part: 'day' | 'month' | 'year'): string {
    const date = iso ? new Date(iso) : null;
    if (!date || Number.isNaN(date.getTime())) return '....';
    const pad = (value: number): string => value.toString().padStart(2, '0');
    if (part === 'day') return pad(date.getDate());
    if (part === 'month') return pad(date.getMonth() + 1);
    return date.getFullYear().toString();
  }

  readonly historyContractDay = (iso: string): string => this.historyContractDatePart(iso, 'day');
  readonly historyContractMonth = (iso: string): string => this.historyContractDatePart(iso, 'month');
  readonly historyContractYear = (iso: string): string => this.historyContractDatePart(iso, 'year');

  // ---------- Tính điện nước (owner nhập chỉ số + đơn giá theo kỳ) ----------

  readonly utilityFormatPrice = formatRoomPrice;
  readonly utilityDateTimeText = formatDateTime;

  /** Mở hộp thoại tính điện nước: tải kỳ gần nhất + số người đang thuê. */
  openUtilityDialog(): void {
    const room = this.room;
    if (!room) return;

    this.toast.dismiss();
    this.showUtilityDialog = true;
    this.utilityContextLoading = true;
    this.utilityContextError = '';
    this.utilityPreview = null;
    this.utilityFieldErrors = [];
    this.utilityErrorMessage = '';
    this.cdr.markForCheck();

    const requestSeq = ++this.utilityRequestSeq;
    this.http.utilityBillContext(room.id).subscribe({
      next: (res) => {
        if (requestSeq !== this.utilityRequestSeq) return;
        this.utilityContextLoading = false;
        const context = res.data;
        this.utilityTenantCount = context?.currentTenantCount ?? 0;
        this.utilityLastIndex = context?.lastElectricityIndex ?? null;
        const now = new Date();
        this.utilityForm = {
          periodMonth: now.getMonth() + 1,
          periodYear: now.getFullYear(),
          previousElectricityIndex: '',
          currentElectricityIndex: '',
          electricityUnitPrice: '',
          waterUnitPrice: ''
        };
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        if (requestSeq !== this.utilityRequestSeq) return;
        this.utilityContextLoading = false;
        this.utilityContextError = describeLoadError(
          err,
          'Không thể tải dữ liệu tính điện nước. Vui lòng thử lại.'
        );
        this.cdr.markForCheck();
      }
    });
  }

  closeUtilityDialog(): void {
    if (this.utilitySaving) return;
    this.showUtilityDialog = false;
    this.utilityPreview = null;
    this.utilityFieldErrors = [];
    this.utilityErrorMessage = '';
  }

  /** Người dùng nhập tay chỉ số tháng trước → bỏ auto-fill từ kỳ trước. */
  onUtilityPreviousIndexInput(value: string | number): void {
    this.utilityForm.previousElectricityIndex = String(value ?? '');
  }

  /** Validate + trả payload; gắn lỗi vào utilityFieldErrors nếu dữ liệu chưa hợp lệ. */
  private buildUtilityPayload(): CalculateUtilityBillRequest | null {
    const errors: string[] = [];
    const month = Number(this.utilityForm.periodMonth);
    const year = Number(this.utilityForm.periodYear);
    const currentIndex = Number(this.utilityForm.currentElectricityIndex);
    const electricityPrice = Number(this.utilityForm.electricityUnitPrice);
    const waterPrice = Number(this.utilityForm.waterUnitPrice);

    if (!Number.isInteger(month) || month < 1 || month > 12) {
      errors.push('Tháng của kỳ thanh toán phải từ 1 đến 12.');
    }
    if (!Number.isInteger(year) || year < 2000 || year > 2999) {
      errors.push('Năm của kỳ thanh toán không hợp lệ.');
    }
    if (!Number.isFinite(currentIndex) || currentIndex < 0) {
      errors.push('Vui lòng nhập chỉ số điện tháng này (lớn hơn hoặc bằng 0).');
    }
    if (!Number.isFinite(electricityPrice) || electricityPrice < 0) {
      errors.push('Vui lòng nhập đơn giá điện hợp lệ.');
    }
    if (!Number.isFinite(waterPrice) || waterPrice < 0) {
      errors.push('Vui lòng nhập đơn giá nước hợp lệ.');
    }

    // Lần tính đầu tiên (chưa có kỳ lưu): bắt buộc nhập chỉ số tháng trước.
    let previousIndex: number | null = null;
    if (this.utilityForm.previousElectricityIndex.trim() !== '') {
      previousIndex = Number(this.utilityForm.previousElectricityIndex);
      if (!Number.isFinite(previousIndex) || previousIndex < 0) {
        errors.push('Chỉ số điện tháng trước phải là số lớn hơn hoặc bằng 0.');
      }
    } else if (this.utilityLastIndex === null) {
      errors.push('Đây là lần tính đầu tiên của phòng. Vui lòng nhập chỉ số điện tháng trước.');
    }

    if (errors.length > 0) {
      this.utilityFieldErrors = errors;
      return null;
    }

    return {
      periodMonth: month,
      periodYear: year,
      previousElectricityIndex: previousIndex,
      currentElectricityIndex: currentIndex,
      electricityUnitPrice: electricityPrice,
      waterUnitPrice: waterPrice
    };
  }

  /** Gọi API preview để tính thử — chủ trọ kiểm tra trước khi lưu. */
  previewUtility(): void {
    const room = this.room;
    if (!room || this.utilitySaving || this.utilityPreviewing) return;

    const payload = this.buildUtilityPayload();
    if (payload === null) {
      this.utilityPreview = null;
      this.cdr.markForCheck();
      return;
    }

    // Chỉ số cuối kỳ < đầu kỳ thì chặn luôn ở client, khớp rule của máy chủ.
    const previous = payload.previousElectricityIndex ?? this.utilityLastIndex ?? 0;
    if (payload.currentElectricityIndex < previous) {
      this.utilityFieldErrors = ['Chỉ số điện cuối kỳ không được nhỏ hơn chỉ số đầu kỳ.'];
      this.utilityPreview = null;
      this.cdr.markForCheck();
      return;
    }

    this.utilityFieldErrors = [];
    this.utilityPreviewing = true;
    this.cdr.markForCheck();

    const requestSeq = this.utilityRequestSeq;
    this.http.previewUtilityBill(room.id, payload).subscribe({
      next: (res) => {
        if (requestSeq !== this.utilityRequestSeq) return;
        this.utilityPreviewing = false;
        this.utilityPreview = res.data ?? null;
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        if (requestSeq !== this.utilityRequestSeq) return;
        this.utilityPreviewing = false;
        this.utilityPreview = null;
        this.utilityFieldErrors = [this.describeUtilityError(err, 'Không tính được điện nước. Vui lòng thử lại.')];
        this.cdr.markForCheck();
      }
    });
  }

  /** Lưu kết quả của lần preview gần nhất; mỗi phòng mỗi kỳ chỉ một bản ghi. */
  confirmSaveUtility(): void {
    const room = this.room;
    if (!room || this.utilitySaving || !this.utilityPreview) return;

    const payload = this.buildUtilityPayload();
    if (payload === null) {
      this.utilityPreview = null;
      this.cdr.markForCheck();
      return;
    }

    this.utilitySaving = true;
    this.utilityErrorMessage = '';
    this.cdr.markForCheck();

    const requestSeq = this.utilityRequestSeq;
    this.http.calculateUtilityBill(room.id, payload).subscribe({
      next: (res) => {
        if (requestSeq !== this.utilityRequestSeq) return;
        this.utilitySaving = false;
        this.showUtilityDialog = false;
        this.utilityPreview = null;
        this.toast.show(res.message || 'Đã lưu kết quả tính điện nước.');
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        if (requestSeq !== this.utilityRequestSeq) return;
        this.utilitySaving = false;
        this.utilityErrorMessage = this.describeUtilityError(err, 'Không lưu được kết quả tính điện nước. Vui lòng thử lại.');
        this.utilityFieldErrors = [this.utilityErrorMessage];
        this.cdr.markForCheck();
      }
    });
  }

  /** Lịch sử điện nước: các kỳ đã lưu của phòng, kỳ mới nhất trước. */
  openUtilityHistoryDialog(): void {
    const room = this.room;
    if (!room) return;

    this.toast.dismiss();
    this.showUtilityHistoryDialog = true;
    this.utilityHistoryLoading = true;
    this.utilityHistoryError = '';
    this.cdr.markForCheck();

    const requestSeq = ++this.utilityRequestSeq;
    this.http.utilityBillHistory(room.id).subscribe({
      next: (res) => {
        if (requestSeq !== this.utilityRequestSeq) return;
        this.utilityHistoryLoading = false;
        this.utilityHistory = res.data ?? [];
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        if (requestSeq !== this.utilityRequestSeq) return;
        this.utilityHistoryLoading = false;
        this.utilityHistory = [];
        this.utilityHistoryError = describeLoadError(
          err,
          'Không thể tải lịch sử điện nước. Vui lòng thử lại.'
        );
        this.cdr.markForCheck();
      }
    });
  }

  closeUtilityHistoryDialog(): void {
    this.showUtilityHistoryDialog = false;
    this.utilityHistoryError = '';
  }

  private describeUtilityError(error: HttpErrorResponse, fallback: string): string {
    const body = error.error as ApiError | undefined;
    switch (body?.errorCode) {
      case 'UTILITY_BILL_PERIOD_EXISTS':
        return body?.message ?? 'Kỳ này đã có bản ghi tính điện nước.';
      case 'UTILITY_BILL_INDEX_CONFLICT':
        return body?.message ?? 'Chỉ số điện cuối kỳ không được nhỏ hơn chỉ số đầu kỳ.';
      case 'UTILITY_BILL_PREVIOUS_INDEX_REQUIRED':
        return body?.message ?? 'Vui lòng nhập chỉ số điện tháng trước.';
      case 'UTILITY_BILL_NO_ACTIVE_TENANT':
        return body?.message ?? 'Phòng chưa có người thuê đang ở.';
      default:
        return describeLoadError(error, fallback);
    }
  }

  private resetUtilityState(): void {
    this.utilityRequestSeq += 1;
    this.showUtilityDialog = false;
    this.utilityContextLoading = false;
    this.utilityContextError = '';
    this.utilityForm = { periodMonth: 1, periodYear: new Date().getFullYear(), previousElectricityIndex: '', currentElectricityIndex: '', electricityUnitPrice: '', waterUnitPrice: '' };
    this.utilityLastIndex = null;
    this.utilityTenantCount = 0;
    this.utilityPreview = null;
    this.utilityPreviewing = false;
    this.utilitySaving = false;
    this.utilityFieldErrors = [];
    this.utilityErrorMessage = '';
    this.showUtilityHistoryDialog = false;
    this.utilityHistory = [];
    this.utilityHistoryLoading = false;
    this.utilityHistoryError = '';
  }

  clearMoveOutFieldError(field: string): void {
    if (!this.moveOutFieldErrors[field]) return;

    const next = { ...this.moveOutFieldErrors };
    delete next[field];
    this.moveOutFieldErrors = next;
  }

  submitMoveOutTenant(): void {
    const room = this.room;
    const target = this.moveOutTarget;
    if (this.removingTenant || !room || !target?.assignmentId) return;

    this.moveOutErrorMessage = '';
    this.moveOutFieldErrors = validateTenantMoveOutForm(this.moveOutForm);
    if (Object.keys(this.moveOutFieldErrors).length > 0) {
      this.cdr.markForCheck();
      return;
    }

    this.removingTenant = true;
    this.tenantError = '';
    const requestSeq = this.requestSeq;
    const payload = {
      moveOutDate: this.moveOutForm.moveOutDate,
      note: this.moveOutForm.note.trim() || undefined
    };

    this.http.moveOutTenant(room.id, target.assignmentId, payload).subscribe({
      next: (res) => {
        if (requestSeq !== this.requestSeq) return;

        this.removingTenant = false;
        this.showMoveOutDialog = false;
        this.moveOutTarget = null;
        this.toast.show(res.message || 'Đã ghi nhận người ở chung chuyển đi.');

        // Nạp lại danh sách; trạng thái phòng không đổi vì do hợp đồng quyết định.
        this.loadTenant(room.id, requestSeq);
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        if (requestSeq !== this.requestSeq) return;

        this.removingTenant = false;
        this.moveOutErrorMessage = this.describeTenantError(
          err,
          'Không thể ghi nhận chuyển đi. Vui lòng thử lại.'
        );
        this.cdr.markForCheck();
      },
    });
  }

  private applyTenantResponse(data: RoomTenant | null): void {
    if (!data || (!data.primaryTenant && data.coTenants.length === 0)) {
      this.tenant = null;
      return;
    }

    this.tenant = {
      primaryTenant: data.primaryTenant ? this.toTenantEntry(data.primaryTenant) : null,
      coTenants: data.coTenants.map((entry) => this.toTenantEntry(entry)),
    };
  }

  private handleAssignError(err: HttpErrorResponse): void {
    if ((err.name as string) === 'TimeoutError') {
      this.assignErrorMessage = 'Máy chủ không phản hồi.';
      return;
    }

    const body = err.error as ApiError | undefined;

    switch (body?.errorCode) {
      case 'VALIDATION_FAILED':
        for (const detail of body?.details ?? []) {
          this.assignFieldErrors[detail.field] = detail.message;
        }
        if (!body?.details?.length) {
          this.assignErrorMessage = body?.message ?? 'Dữ liệu không hợp lệ';
        }
        break;
      case 'ROOM_TENANT_NO_PRIMARY_TENANT':
        this.showAssignDialog = false;
        this.tenantError =
          body?.message ??
          'Phòng chưa có người thuê. Chỉ có thể thêm người ở chung khi phòng đang có hợp đồng thuê.';
        break;
      case 'ROOM_NOT_FOUND':
        this.assignErrorMessage = body?.message ?? 'Không tìm thấy phòng.';
        break;
      case 'AUTH_FORBIDDEN':
        this.assignErrorMessage =
          body?.message ?? 'Bạn không có quyền thêm người ở chung cho phòng này.';
        break;
      default:
        this.assignErrorMessage =
          sessionErrorMessage(body) ??
          body?.message ??
          'Không thể thêm người ở chung. Vui lòng thử lại.';
    }
  }

  private describeTenantError(error: HttpErrorResponse, fallback: string): string {
    const body = error.error as ApiError | undefined;

    switch (body?.errorCode) {
      case 'ROOM_TENANT_NOT_FOUND':
        return body?.message ?? 'Không tìm thấy người ở chung của phòng này.';
      case 'ROOM_TENANT_MOVE_OUT_CONFLICT':
        return body?.message ?? 'Người này đã chuyển đi trước đó.';
      case 'VALIDATION_FAILED':
        return body?.message ?? 'Ngày chuyển đi không hợp lệ.';
      case 'ROOM_NOT_FOUND':
        return body?.message ?? 'Không tìm thấy phòng.';
      case 'AUTH_FORBIDDEN':
        return body?.message ?? 'Bạn không có quyền ghi nhận chuyển đi của người ở chung này.';
      default:
        return body?.message ?? fallback;
    }
  }

  private loadActiveListing(roomId: number, requestSeq: number): void {
    this.activeListingLoading = true;
    this.activeListingError = false;

    this.http
      .activeListingForRoom(roomId)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (res) => {
          if (requestSeq !== this.requestSeq) return;
          this.activeListingLoading = false;
          this.activeListing = res.data ?? null;
          this.activeListingError = false;
          this.cdr.markForCheck();
        },
        error: () => {
          if (requestSeq !== this.requestSeq) return;
          // Không suy ra "chưa có tin" từ lỗi tải dữ liệu: giữ CTA trung tính.
          this.activeListingLoading = false;
          this.activeListing = null;
          this.activeListingError = true;
          this.cdr.markForCheck();
        },
      });
  }
}
