import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { ApiSuccess, UserProfile } from '../../models/auth.model';
import { Hostel } from '../../models/hostel.model';
import {
  InvoiceStatus,
  RoomInvoicePaymentHistory
} from '../../models/invoice.model';
import { PageData } from '../../models/paging.model';
import { RentalContract, RentalContractStatus } from '../../models/rental-contract.model';
import {
  RentalRequest,
  RentalRequestDecision,
  RentalRequestStatus,
  RentalRequestType,
  RentalRequestTypeSummary
} from '../../models/rental-request.model';
import { Room, RoomStatus } from '../../models/room.model';
import { AuthService } from '../../services/auth.service';
import { HttpService } from '../../services/http-service';
import { RentalRequestBadgeService } from '../../services/rental-request-badge.service';
import { ToastService } from '../../services/toast.service';
import { contractStatusClass, contractStatusLabel } from '../../utils/display/contract-display';
import { formatDateText, formatDateTimeText } from '../../utils/display/date-format';
import { invoiceStatusLabel } from '../../utils/display/invoice-display';
import { roomStatusClass, roomStatusLabel } from '../../utils/display/room-display';
import {
  RENTAL_REQUEST_STATUS_FILTER_OPTIONS,
  rentalRequestStatusClass,
  rentalRequestStatusLabel,
  rentalRequestTypeLabel
} from '../../utils/display/rental-request-display';
import { formatRoomPrice } from '../../utils/display/room-display';
import { describeLoadError } from '../../utils/http/api-error';

const PAGE_SIZE = 9;

@Component({
  selector: 'app-rental-request-list',
  imports: [RouterLink, FormsModule],
  styleUrls: ['../../renter/room-search/room-search.css', './rental-request-list.css'],
  templateUrl: './rental-request-list.html'
})
export class RentalRequestListComponent implements OnInit {
  requests: RentalRequest[] = [];
  totalElements = 0;
  totalPages = 0;
  page = 0;

  loading = false;
  errorMessage = '';
  statusFilter: RentalRequestStatus | '' = '';
  /** Lọc theo loại yêu cầu: RENT / VIEWING / MOVE_OUT; '' là tất cả. */
  typeFilter: RentalRequestType | '' = '';
  /** Số yêu cầu theo từng loại trong phạm vi đang xem, hiển thị trên tab loại. */
  typeSummary: RentalRequestTypeSummary = { total: 0, rent: 0, viewing: 0, moveOut: 0 };
  role: UserProfile['role'] = 'RENTER';

  /* ---------- Điều hướng 3 cấp của chủ trọ: trọ → phòng → yêu cầu/hóa đơn ---------- */
  /** Cấp hiện tại: danh sách trọ, phòng của một trọ, hoặc dữ liệu của một phòng. */
  ownerLevel: 'hostels' | 'rooms' | 'requests' | 'invoices' = 'hostels';
  /** Cấp hiện tại của người thuê: phòng đang thuê hoặc dữ liệu của một phòng. */
  renterLevel: 'rooms' | 'requests' | 'invoices' = 'rooms';
  hostels: Hostel[] = [];
  hostelsLoading = false;
  hostelsError = '';
  selectedHostel: Hostel | null = null;
  rooms: Room[] = [];
  roomsLoading = false;
  roomsError = '';
  /** Phòng đang mở yêu cầu thuê; null khi đang xem hóa đơn. */
  selectedRoom: Room | null = null;
  /** Đếm yêu cầu PENDING theo roomId để hiện badge ở danh sách phòng. */
  pendingByRoom = new Map<number, number>();
  /** Đếm toàn bộ yêu cầu PENDING theo hostelId để gắn badge đúng card nhà trọ. */
  pendingByHostel = new Map<number, number>();
  private pendingCountsRequestSeq = 0;
  /* ---------- Hóa đơn của một phòng ---------- */
  roomInvoices: RoomInvoicePaymentHistory[] = [];
  invoicesLoading = false;
  invoicesError = '';

  updatingRequestId: number | null = null;
  updatingDecision: RentalRequestDecision | null = null;
  confirmingRequestId: number | null = null;
  cancellingRequestId: number | null = null;
  actionErrorRequestId: number | null = null;
  actionErrorMessage = '';

  showContractDocument = false;
  loadingContract = false;
  selectedContract: RentalContract | null = null;
  contractDocumentError = '';
  /** Request vừa được xác nhận thuê — tự mở tài liệu hợp đồng sau khi tải xong danh sách. */
  autoOpenContractRequestId: number | null = null;

  /* ---------- Phòng đang thuê (renter) ---------- */
  activeContracts: RentalContract[] = [];
  activeContractsLoading = false;

  showEditContractDialog = false;
  savingContract = false;
  editContractError = '';

  /** Trạng thái hợp đồng đang được đổi (để khoá nút khi gọi API). */
  updatingContractStatus = false;
  contractStatusError = '';

  editStartDateInput = '';
  editEndDateInput = '';
  editMonthlyPriceInput: number | '' = '';
  editDepositInput: number | '' = '';
  editPaymentDueDayInput: number | '' = '';
  editTermsInput = '';

  startDateInput = '';
  endDateInput = '';
  monthlyPriceInput: number | '' = '';
  depositInput: number | '' = '';
  paymentDueDayInput: number | '' = '';
  termsInput = '';

  readonly statusOptions = RENTAL_REQUEST_STATUS_FILTER_OPTIONS;
  readonly typeOptions: ReadonlyArray<{ value: RentalRequestType | ''; label: string }> = [
    { value: '', label: 'Tất cả' },
    { value: 'RENT', label: rentalRequestTypeLabel('RENT') },
    { value: 'VIEWING', label: rentalRequestTypeLabel('VIEWING') },
    { value: 'MOVE_OUT', label: rentalRequestTypeLabel('MOVE_OUT') }
  ];
  readonly statusLabel = rentalRequestStatusLabel;
  readonly statusClass = rentalRequestStatusClass;
  readonly typeLabel = rentalRequestTypeLabel;
  readonly sentAtText = formatDateTimeText;
  readonly contractDateText = formatDateText;
  readonly formatPrice = formatRoomPrice;
  readonly contractStatusLabel = contractStatusLabel;
  readonly contractStatusClass = contractStatusClass;

  private requestSeq = 0;

  constructor(
    private http: HttpService,
    private auth: AuthService,
    private toast: ToastService,
    private cdr: ChangeDetectorRef,
    readonly rentalBadge: RentalRequestBadgeService
  ) {}

  ngOnInit(): void {
    this.role = this.auth.getSession()?.user.role ?? 'RENTER';
    if (this.isOwnerView) {
      this.loadHostels();
      // Mở trang không xóa badge: chỉ yêu cầu không còn PENDING mới giảm số.
      this.rentalBadge.refresh();
    } else {
      this.renterLevel = 'rooms';
      this.loadActiveContracts();
      this.loadRenterRoomSummaries();
    }
  }

  get isOwnerView(): boolean {
    return this.role === 'OWNER';
  }

  get isRequestListVisible(): boolean {
    return this.isOwnerView
      ? this.ownerLevel === 'requests'
      : this.renterLevel === 'requests';
  }

  /* ---------- Điều hướng 2 cấp (renter): phòng đang thuê → yêu cầu/hóa đơn ---------- */

  openRenterRoomRequests(contract: RentalContract): void {
    this.selectedRoom = this.roomFromContract(contract);
    this.renterLevel = 'requests';
    this.statusFilter = '';
    this.typeFilter = '';
    this.page = 0;
    this.loadRequests();
  }

  openRenterRoomInvoices(contract: RentalContract): void {
    this.openRoomInvoices(this.roomFromContract(contract));
  }

  /** Xem toàn bộ yêu cầu đã gửi (danh sách phẳng, không lọc theo phòng). */
  openAllRenterRequests(): void {
    this.selectedRoom = null;
    this.renterLevel = 'requests';
    this.statusFilter = '';
    this.typeFilter = '';
    this.page = 0;
    this.loadRequests();
  }

  backToRenterRooms(): void {
    this.renterLevel = 'rooms';
    this.selectedRoom = null;
    this.statusFilter = '';
    this.typeFilter = '';
    this.cdr.markForCheck();
    this.loadRenterRoomSummaries();
  }

  private roomFromContract(contract: RentalContract): Room {
    return {
      id: contract.roomId,
      hostelId: 0,
      hostelName: contract.hostelName,
      name: contract.roomName,
      description: null,
      price: contract.monthlyPrice,
      deposit: contract.deposit,
      area: null,
      status: 'RENTED',
      createdAt: contract.createdAt,
      updatedAt: contract.updatedAt
    };
  }

  /** Danh sách yêu cầu flat của renter: badge chờ theo phòng + trạng thái trả phòng. */
  private loadRenterRoomSummaries(): void {
    this.http.rentalRequests(0, 100, '', null).subscribe({
      next: (res) => {
        this.requests = res.data?.content ?? [];
        const counts = new Map<number, number>();
        for (const request of this.requests) {
          if (request.status === 'PENDING') {
            counts.set(request.roomId, (counts.get(request.roomId) ?? 0) + 1);
          }
        }
        this.pendingByRoom = counts;
        this.cdr.markForCheck();
      },
      error: () => {
        // Badge và trạng thái trả phòng là phụ; không chặn giao diện chính.
      }
    });
  }

  loadRenterInvoices(): void {
    const room = this.selectedRoom;
    if (!room) return;

    this.invoicesLoading = true;
    this.invoicesError = '';
    this.cdr.markForCheck();

    this.http.invoiceList({ page: 0, size: 50, status: null, roomId: room.id }).subscribe({
      next: (res) => {
        this.roomInvoices = (res.data?.content ?? []).map((invoice) => ({
          invoiceId: invoice.id,
          totalAmount: invoice.totalAmount ?? 0,
          paidAmount: 0,
          remainingAmount: 0,
          payments: [],
          periodMonth: invoice.periodMonth,
          periodYear: invoice.periodYear,
          status: invoice.status
        }));
        this.invoicesLoading = false;
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.invoicesLoading = false;
        this.invoicesError = describeLoadError(err, 'Không thể tải hóa đơn của phòng.');
        this.cdr.markForCheck();
      }
    });
  }

  /* ---------- Điều hướng 3 cấp (owner) ---------- */

  loadHostels(): void {
    this.hostelsLoading = true;
    this.hostelsError = '';
    this.cdr.markForCheck();

    this.http.hostelList({ page: 0, size: 100 }).subscribe({
      next: (res) => {
        this.hostelsLoading = false;
        this.hostels = res.data?.content ?? [];
        this.cdr.markForCheck();
        this.loadPendingCountsForHostels();
      },
      error: (err: HttpErrorResponse) => {
        this.hostelsLoading = false;
        this.hostelsError = describeLoadError(err, 'Không thể tải danh sách nhà trọ.');
        this.cdr.markForCheck();
      }
    });
  }

  /** Mở một trọ: tải phòng + đếm yêu cầu đang chờ của cả trọ để tô badge. */
  openHostel(hostel: Hostel): void {
    this.selectedHostel = hostel;
    this.ownerLevel = 'rooms';
    this.pendingByRoom = new Map<number, number>();
    this.roomsLoading = true;
    this.roomsError = '';
    this.cdr.markForCheck();

    this.http.hostelRooms(hostel.id).subscribe({
      next: (res) => {
        this.rooms = res.data ?? [];
        this.roomsLoading = false;
        this.cdr.markForCheck();
        this.loadPendingCounts(hostel.id);
      },
      error: (err: HttpErrorResponse) => {
        this.roomsLoading = false;
        this.roomsError = describeLoadError(err, 'Không thể tải danh sách phòng.');
        this.cdr.markForCheck();
      }
    });
  }

  /** Tải đủ các trang PENDING rồi nhóm số lượng theo nhà trọ và phòng. */
  private loadPendingCountsForHostels(): void {
    const requestSeq = ++this.pendingCountsRequestSeq;
    const hostels = this.hostels;
    const byRoom = new Map<number, number>();
    const byHostel = new Map<number, number>();

    const loadPage = (page: number): void => {
      this.http.rentalRequests(page, 100, 'PENDING', null).subscribe({
        next: (res) => {
          if (requestSeq !== this.pendingCountsRequestSeq) return;
          for (const request of res.data?.content ?? []) {
            byRoom.set(request.roomId, (byRoom.get(request.roomId) ?? 0) + 1);
            byHostel.set(request.hostelId, (byHostel.get(request.hostelId) ?? 0) + 1);
          }

          const totalPages = res.data?.totalPages ?? 0;
          if (page + 1 < totalPages) {
            loadPage(page + 1);
            return;
          }

          this.pendingByRoom = byRoom;
          this.pendingByHostel = new Map(
            hostels
              .filter((hostel) => (byHostel.get(hostel.id) ?? 0) > 0)
              .map((hostel) => [hostel.id, byHostel.get(hostel.id)!])
          );
          this.cdr.markForCheck();
        },
        error: () => {
          // Giữ UI hoạt động; tổng badge vẫn được cập nhật độc lập qua polling.
        }
      });
    };

    loadPage(0);
  }

  /** Đếm yêu cầu PENDING của phòng/trọ hiện tại để cập nhật các badge. */
  private loadPendingCounts(hostelId: number): void {
    if (this.selectedHostel?.id !== hostelId) return;
    this.loadPendingCountsForHostels();
  }

  backToHostels(): void {
    this.ownerLevel = 'hostels';
    this.selectedHostel = null;
    this.selectedRoom = null;
    this.rooms = [];
    this.pendingByRoom = new Map<number, number>();
    this.pendingByHostel = new Map<number, number>();
    this.cdr.markForCheck();
  }

  backToRooms(): void {
    this.ownerLevel = 'rooms';
    this.selectedRoom = null;
    this.statusFilter = '';
    this.typeFilter = '';
    this.cdr.markForCheck();
    // Tải lại badge số yêu cầu chờ sau khi owner vừa xử lý xong.
    if (this.selectedHostel) {
      this.loadPendingCounts(this.selectedHostel.id);
    }
  }

  /** Mở toàn bộ yêu cầu cần xử lý, không giới hạn theo nhà trọ/phòng. */
  openAllOwnerPendingRequests(): void {
    this.selectedHostel = null;
    this.selectedRoom = null;
    this.ownerLevel = 'requests';
    this.statusFilter = 'PENDING';
    this.typeFilter = '';
    this.page = 0;
    this.loadRequests();
  }

  /** Mở danh sách yêu cầu thuê của một phòng. */
  openRoomRequests(room: Room): void {
    this.selectedRoom = room;
    this.ownerLevel = 'requests';
    this.statusFilter = '';
    this.typeFilter = '';
    this.page = 0;
    this.loadRequests();
  }

  /** Mở danh sách hóa đơn của một phòng (owner dùng payment-history, renter dùng invoiceList). */
  openRoomInvoices(room: Room): void {
    this.selectedRoom = room;
    if (this.isOwnerView) {
      this.ownerLevel = 'invoices';
      this.loadRoomPaymentHistory();
    } else {
      this.renterLevel = 'invoices';
      this.loadRenterInvoices();
    }
  }

  private loadRoomPaymentHistory(): void {
    const room = this.selectedRoom;
    if (!room) return;

    this.invoicesLoading = true;
    this.invoicesError = '';
    this.cdr.markForCheck();

    this.http.roomPaymentHistory(room.id).subscribe({
      next: (res) => {
        this.roomInvoices = res.data?.invoices ?? [];
        this.invoicesLoading = false;
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.invoicesLoading = false;
        this.invoicesError = describeLoadError(err, 'Không thể tải hóa đơn của phòng.');
        this.cdr.markForCheck();
      }
    });
  }

  /** Bấm một dòng hóa đơn → mở trang chi tiết hóa đơn (giống card lịch sử chuyển tiền). */
  openInvoiceDetail(invoiceId: number): void {
    window.location.href = `/invoices/${invoiceId}`;
  }

  readonly invoiceStatusLabelFn = invoiceStatusLabel;

  /** Ngăn trùng lặp: yêu cầu hiển thị phòng dưới dạng thẻ phòng khi đã lọc theo phòng. */
  get roomStatusLabelFn(): (status: RoomStatus | string) => string {
    return roomStatusLabel;
  }

  get roomStatusClassFn(): (status: RoomStatus | string) => string {
    return roomStatusClass;
  }

  get pageLabel(): string {
    return `Trang ${this.page + 1} / ${Math.max(this.totalPages, 1)}`;
  }

  get canGoPrevious(): boolean {
    return this.page > 0 && !this.loading;
  }

  get canGoNext(): boolean {
    return this.page + 1 < this.totalPages && !this.loading;
  }

  selectStatus(status: RentalRequestStatus | ''): void {
    if (this.statusFilter === status) return;

    this.statusFilter = status;
    this.page = 0;
    this.loadRequests();
  }

  selectType(type: RentalRequestType | ''): void {
    if (this.typeFilter === type) return;

    this.typeFilter = type;
    this.page = 0;
    this.loadRequests();
  }

  /** Số lượng hiển thị trên từng tab loại yêu cầu. */
  typeCount(type: RentalRequestType | ''): number {
    switch (type) {
      case 'RENT':
        return this.typeSummary.rent;
      case 'VIEWING':
        return this.typeSummary.viewing;
      case 'MOVE_OUT':
        return this.typeSummary.moveOut;
      default:
        return this.typeSummary.total;
    }
  }

  retry(): void {
    this.loadRequests();
  }

  previousPage(): void {
    if (!this.canGoPrevious) return;
    this.page -= 1;
    this.loadRequests();
  }

  nextPage(): void {
    if (!this.canGoNext) return;
    this.page += 1;
    this.loadRequests();
  }

  /* ---------- Phòng đang thuê (renter) ---------- */

  private loadActiveContracts(): void {
    this.activeContractsLoading = true;
    this.cdr.markForCheck();

    this.http.activeContracts().subscribe({
      next: (res) => {
        this.activeContractsLoading = false;
        this.activeContracts = res.data ?? [];
        this.cdr.markForCheck();
      },
      error: () => {
        this.activeContractsLoading = false;
        this.cdr.markForCheck();
      }
    });
  }

  private replaceInList(updated: RentalRequest): void {
    this.requests = this.requests.map((item) => (item.id === updated.id ? updated : item));
  }

  loadRequests(): void {
    const requestSeq = ++this.requestSeq;
    this.loading = true;
    this.errorMessage = '';
    this.cdr.markForCheck();

    // Khi đi vào từ một phòng, cả owner và renter chỉ xem yêu cầu của phòng đó.
    const roomId = this.selectedRoom?.id ?? null;

    this.loadTypeSummary();
    this.http
      .rentalRequests(this.page, PAGE_SIZE, this.statusFilter, roomId, this.typeFilter)
      .subscribe({
      next: (res: ApiSuccess<PageData<RentalRequest>>) => {
        if (requestSeq !== this.requestSeq) return;

        this.loading = false;
        this.requests = res.data?.content ?? [];
        this.totalElements = res.data?.totalElements ?? 0;
        this.totalPages = res.data?.totalPages ?? 0;
        this.page = res.data?.page ?? this.page;
        if (this.autoOpenContractRequestId !== null) {
          this.autoOpenContractAfterConfirm(this.autoOpenContractRequestId);
        }
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        if (requestSeq !== this.requestSeq) return;

        this.loading = false;
        this.requests = [];
        this.totalElements = 0;
        this.totalPages = 0;
        this.errorMessage = describeLoadError(
          err,
          'Không thể tải danh sách yêu cầu thuê. Vui lòng thử lại.'
        );
        this.cdr.markForCheck();
      }
    });
  }

  /** Tải số yêu cầu theo từng loại cho tab phân loại (theo trạng thái đang lọc). */
  private loadTypeSummary(): void {
    const roomId = this.selectedRoom?.id ?? null;
    this.http.rentalRequestTypeSummary(this.statusFilter, roomId).subscribe({
      next: (res) => {
        this.typeSummary = res.data ?? { total: 0, rent: 0, viewing: 0, moveOut: 0 };
        this.cdr.markForCheck();
      },
      error: () => {
        // Badge tab loại là phụ; không chặn danh sách chính.
      }
    });
  }

  decide(request: RentalRequest, decision: RentalRequestDecision): void {
    if (
      !this.isOwnerView ||
      request.status !== 'PENDING' ||
      this.updatingRequestId !== null ||
      this.confirmingRequestId !== null
    ) {
      return;
    }

    this.updatingRequestId = request.id;
    this.updatingDecision = decision;
    this.actionErrorRequestId = null;
    this.actionErrorMessage = '';
    this.cdr.markForCheck();

    this.http.updateRentalRequestStatus(request.id, decision).subscribe({
      next: (res) => {
        this.updatingRequestId = null;
        this.updatingDecision = null;

        const updated = res.data;
        if (!updated) {
          this.actionErrorRequestId = request.id;
          this.actionErrorMessage =
            'Máy chủ không trả về yêu cầu đã cập nhật. Vui lòng tải lại danh sách.';
          this.cdr.markForCheck();
          return;
        }

        this.replaceInList(updated);
        this.rentalBadge.refresh();
        this.toast.show(
          res.message ||
            (decision === 'ACCEPTED'
              ? 'Đã chấp nhận yêu cầu thuê.'
              : 'Đã từ chối yêu cầu thuê.')
        );
        if (decision === 'ACCEPTED' && updated.requestType === 'RENT') {
          // Giao dịch thuê được xác nhận: hợp đồng tự sinh từ mẫu, mở luôn để xem.
          this.autoOpenContractRequestId = updated.id;
        }
        this.loadRequests();
      },
      error: (err: HttpErrorResponse) => {
        this.updatingRequestId = null;
        this.updatingDecision = null;
        this.actionErrorRequestId = request.id;
        this.actionErrorMessage = describeLoadError(
          err,
          'Không thể xử lý yêu cầu thuê. Vui lòng thử lại.'
        );
        this.cdr.markForCheck();
      }
    });
  }

  cancelRequest(request: RentalRequest): void {
    if (
      this.isOwnerView ||
      request.status !== 'PENDING' ||
      this.cancellingRequestId !== null ||
      this.updatingRequestId !== null ||
      this.confirmingRequestId !== null
    ) {
      return;
    }

    this.cancellingRequestId = request.id;
    this.actionErrorRequestId = null;
    this.actionErrorMessage = '';
    this.cdr.markForCheck();

    this.http.cancelRentalRequest(request.id).subscribe({
      next: (res) => {
        this.cancellingRequestId = null;

        const updated = res.data;
        if (!updated) {
          this.actionErrorRequestId = request.id;
          this.actionErrorMessage =
            'Máy chủ không trả về yêu cầu đã cập nhật. Vui lòng tải lại danh sách.';
          this.cdr.markForCheck();
          return;
        }

        this.replaceInList(updated);
        this.toast.show(res.message || 'Đã huỷ yêu cầu thuê phòng.');
        this.loadRequests();
      },
      error: (err: HttpErrorResponse) => {
        this.cancellingRequestId = null;
        this.actionErrorRequestId = request.id;
        this.actionErrorMessage = describeLoadError(
          err,
          'Không thể huỷ yêu cầu thuê. Vui lòng thử lại.'
        );
        this.cdr.markForCheck();
      }
    });
  }

  confirmRental(request: RentalRequest): void {
    if (
      !this.isOwnerView ||
      request.status !== 'ACCEPTED' ||
      request.requestType !== 'VIEWING' ||
      request.roomStatus !== 'AVAILABLE' ||
      this.confirmingRequestId !== null ||
      this.updatingRequestId !== null
    ) {
      return;
    }

    this.confirmingRequestId = request.id;
    this.actionErrorRequestId = null;
    this.actionErrorMessage = '';
    this.cdr.markForCheck();

    this.http.confirmRentalRequest(request.id).subscribe({
      next: (res) => {
        this.confirmingRequestId = null;

        const updated = res.data;
        if (!updated) {
          this.actionErrorRequestId = request.id;
          this.actionErrorMessage =
            'Máy chủ không trả về yêu cầu đã cập nhật. Vui lòng tải lại danh sách.';
          this.cdr.markForCheck();
          return;
        }

        this.replaceInList(updated);
        this.rentalBadge.refresh();
        this.toast.show(res.message || 'Đã xác nhận thuê phòng và ẩn tin đăng.');
        if (updated.requestType === 'VIEWING' && updated.roomStatus === 'RENTED') {
          // Giao dịch thuê được xác nhận: hợp đồng tự sinh từ mẫu, mở luôn để xem.
          this.autoOpenContractRequestId = updated.id;
        }
        this.loadRequests();
      },
      error: (err: HttpErrorResponse) => {
        this.confirmingRequestId = null;
        this.actionErrorRequestId = request.id;
        this.actionErrorMessage = describeLoadError(
          err,
          'Không thể xác nhận thuê phòng. Vui lòng thử lại.'
        );
        this.cdr.markForCheck();
      }
    });
  }

  /** Mở tài liệu hợp đồng: chưa có thì máy chủ tự sinh từ mẫu chuẩn (ensure). */
  openContract(request: RentalRequest): void {
    if (this.loadingContract) return;

    this.showContractDocument = true;
    this.loadingContract = true;
    this.selectedContract = null;
    this.contractDocumentError = '';
    this.cdr.markForCheck();

    this.http.contractByRentalRequest(request.id).subscribe({
      next: (res) => {
        this.loadingContract = false;
        this.selectedContract = res.data ?? null;
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.loadingContract = false;
        this.contractDocumentError = describeLoadError(
          err,
          'Không tải được hợp đồng. Vui lòng thử lại.'
        );
        this.cdr.markForCheck();
      }
    });
  }

  /** Sau khi xác nhận thuê, tự động mở tài liệu hợp đồng vừa được sinh từ mẫu chuẩn. */
  private autoOpenContractAfterConfirm(requestId: number): void {
    const request = this.requests.find((item) => item.id === requestId);
    if (!request) return;

    this.autoOpenContractRequestId = null;
    this.openContract(request);
  }

  closeContract(): void {
    this.showContractDocument = false;
    this.loadingContract = false;
    this.selectedContract = null;
    this.contractDocumentError = '';
    this.contractStatusError = '';
  }

  get canEditSelectedContract(): boolean {
    return this.isOwnerView && this.selectedContract?.status === 'DRAFT';
  }

  /** Mở dialog chỉnh sửa hợp đồng nháp, điền sẵn dữ liệu hiện có. */
  openEditContractDialog(): void {
    const contract = this.selectedContract;
    if (!this.canEditSelectedContract || !contract) return;

    this.editStartDateInput = contract.startDate ? contract.startDate.slice(0, 10) : '';
    this.editEndDateInput = contract.endDate ? contract.endDate.slice(0, 10) : '';
    this.editMonthlyPriceInput = contract.monthlyPrice;
    this.editDepositInput = contract.deposit;
    this.editPaymentDueDayInput = contract.paymentDueDay ?? '';
    this.editTermsInput = contract.terms ?? '';
    this.editContractError = '';
    this.showEditContractDialog = true;
    this.cdr.markForCheck();
  }

  closeEditContractDialog(): void {
    if (this.savingContract) return;
    this.showEditContractDialog = false;
    this.editContractError = '';
  }

  validateEditContractForm(): string {
    if (!this.editStartDateInput) {
      return 'Vui lòng chọn ngày bắt đầu.';
    }
    if (
      this.editEndDateInput &&
      new Date(this.editEndDateInput) < new Date(this.editStartDateInput)
    ) {
      return 'Ngày kết thúc phải sau ngày bắt đầu.';
    }
    if (this.editMonthlyPriceInput === '' || Number(this.editMonthlyPriceInput) < 0) {
      return 'Giá thuê hàng tháng phải lớn hơn hoặc bằng 0.';
    }
    if (this.editDepositInput === '' || Number(this.editDepositInput) < 0) {
      return 'Tiền cọc phải lớn hơn hoặc bằng 0.';
    }
    if (
      this.editPaymentDueDayInput !== '' &&
      this.editPaymentDueDayInput !== null &&
      this.editPaymentDueDayInput !== undefined &&
      (Number(this.editPaymentDueDayInput) < 1 ||
        Number(this.editPaymentDueDayInput) > 31)
    ) {
      return 'Ngày thanh toán phải từ 1 đến 31.';
    }
    if (this.editTermsInput.length > 10000) {
      return 'Điều khoản hợp đồng tối đa 10000 ký tự.';
    }
    return '';
  }

  submitEditContract(): void {
    const contract = this.selectedContract;
    if (!contract || this.savingContract) return;

    const validationError = this.validateEditContractForm();
    if (validationError) {
      this.editContractError = validationError;
      this.cdr.markForCheck();
      return;
    }

    this.savingContract = true;
    this.editContractError = '';
    this.cdr.markForCheck();

    this.http
      .updateContract(contract.id, {
        startDate: new Date(this.editStartDateInput).toISOString(),
        endDate: this.editEndDateInput ? new Date(this.editEndDateInput).toISOString() : null,
        monthlyPrice: Number(this.editMonthlyPriceInput),
        deposit: Number(this.editDepositInput),
        paymentDueDay:
          this.editPaymentDueDayInput === '' ? null : Number(this.editPaymentDueDayInput),
        terms: this.editTermsInput.trim() || null
      })
      .subscribe({
        next: (res) => {
          this.savingContract = false;
          this.showEditContractDialog = false;
          if (res.data) {
            this.selectedContract = res.data;
          }
          this.toast.show(res.message || 'Đã cập nhật hợp đồng thuê.');
          this.cdr.markForCheck();
        },
        error: (err: HttpErrorResponse) => {
          this.savingContract = false;
          this.editContractError = describeLoadError(
            err,
            'Không thể cập nhật hợp đồng. Vui lòng thử lại.'
          );
          this.cdr.markForCheck();
        }
      });
  }

  printContract(): void {
    window.print();
  }

  /**
   * Các trạng thái tiếp theo owner được chọn theo đúng rule transition của DB.
   * Hợp đồng tự kích hoạt ACTIVE khi chấp nhận thuê (không có bước ký/kích
   * hoạt thủ công), nên DRAFT/PENDING_SIGNATURE chỉ cho huỷ — dùng để thu hồi
   * hợp đồng đã tạo nhầm; ACTIVE cho hoàn tất/chấm dứt.
   */
  get availableContractStatusActions(): RentalContractStatus[] {
    const status = this.selectedContract?.status;
    if (!this.isOwnerView || !status) return [];

    switch (status) {
      case 'DRAFT':
      case 'PENDING_SIGNATURE':
        return ['CANCELLED'];
      case 'ACTIVE':
        return ['COMPLETED', 'TERMINATED'];
      default:
        return [];
    }
  }

  /**
   * Owner đổi trạng thái hợp đồng. Backend tự kiểm tra điều kiện trước khi ghi
   * (đủ chữ ký, phòng còn trống, yêu cầu RENT đã chấp nhận) và trigger DB
   * đồng bộ trạng thái phòng/bài đăng sau khi hợp đồng chuyển sang ACTIVE.
   */
  updateContractStatus(nextStatus: RentalContractStatus): void {
    const contract = this.selectedContract;
    if (!contract || this.updatingContractStatus) return;

    this.updatingContractStatus = true;
    this.contractStatusError = '';
    this.cdr.markForCheck();

    this.http.updateContractStatus(contract.id, nextStatus).subscribe({
      next: (res) => {
        this.updatingContractStatus = false;
        if (res.data) {
          this.selectedContract = res.data;
        }
        this.toast.show(res.message || 'Cập nhật trạng thái hợp đồng thành công.');
        // Huỷ/hoàn tất/chấm dứt có thể trả phòng và đăng lại tin — tải lại danh sách
        // để trạng thái phòng hiển thị đúng.
        this.loadRequests();
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.updatingContractStatus = false;
        this.contractStatusError = describeLoadError(
          err,
          'Không thể cập nhật trạng thái hợp đồng. Vui lòng thử lại.'
        );
        this.cdr.markForCheck();
      }
    });
  }

  resetContractStatusError(): void {
    this.contractStatusError = '';
  }

  /** Nhãn hành động đổi trạng thái hiển thị trên nút. */
  contractStatusActionLabel(next: RentalContractStatus): string {
    switch (next) {
      case 'PENDING_SIGNATURE':
        return 'Chờ ký';
      case 'ACTIVE':
        return 'Kích hoạt';
      case 'COMPLETED':
        return 'Hoàn tất';
      case 'CANCELLED':
        return 'Huỷ hợp đồng';
      case 'TERMINATED':
        return 'Chấm dứt';
      default:
        return next;
    }
  }

  /** Tách điều khoản hợp đồng thành từng dòng để hiển thị trong tài liệu. */
  getContractTerms(terms: string | null | undefined): string[] {
    if (!terms) return [];
    return terms
      .split('\n')
      .map((line) => line.trim())
      .filter((line) => line.length > 0);
  }

  /** Dòng "Điều X." hoặc tiêu đề mục được in đậm như văn bản giấy. */
  isTermHeading(term: string): boolean {
    return /^(Điều\s+\d+\.)/.test(term);
  }

  private contractDatePart(iso: string, part: 'day' | 'month' | 'year'): string {
    const date = iso ? new Date(iso) : null;
    if (!date || Number.isNaN(date.getTime())) return '....';
    const pad = (value: number): string => value.toString().padStart(2, '0');
    if (part === 'day') return pad(date.getDate());
    if (part === 'month') return pad(date.getMonth() + 1);
    return date.getFullYear().toString();
  }

  readonly contractDay = (iso: string): string => this.contractDatePart(iso, 'day');
  readonly contractMonth = (iso: string): string => this.contractDatePart(iso, 'month');
  readonly contractYear = (iso: string): string => this.contractDatePart(iso, 'year');
}
