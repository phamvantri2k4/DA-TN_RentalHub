import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiSuccess } from '../../models/auth.model';
import { PageData } from '../../models/paging.model';
import { ContractReviewEligibility, Review } from '../../models/review.model';
import { RentalContract } from '../../models/rental-contract.model';
import { RentalRequest } from '../../models/rental-request.model';
import { AuthService } from '../../services/auth.service';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { MyRoomsComponent } from './my-rooms';

describe('MyRoomsComponent', () => {
  const activeContract: RentalContract = {
    id: 1,
    rentalRequestId: 11,
    roomId: 9,
    roomName: 'Phòng 101',
    hostelName: 'Nhà trọ An',
    hostelAddress: '123 Đường Cầu Giấy',
    ownerId: 7,
    ownerName: 'Chủ trọ B',
    renterId: 3,
    renterName: 'Nguyễn Văn An',
    startDate: '2026-01-01T00:00:00',
    endDate: '2027-01-01T00:00:00',
    monthlyPrice: 3500000,
    deposit: 7000000,
    paymentDueDay: 5,
    terms: '',
    status: 'ACTIVE',
    endedAt: null,
    createdAt: '2026-01-01T00:00:00',
    updatedAt: null
  };

  const endedContract: RentalContract = {
    ...activeContract,
    id: 2,
    roomId: 10,
    roomName: 'Phòng 202',
    startDate: '2025-06-01T00:00:00',
    endDate: null,
    status: 'TERMINATED',
    endedAt: '2026-11-01T00:00:00'
  };

  const pendingMoveOut: RentalRequest = {
    id: 21,
    roomId: 9,
    roomName: 'Phòng 101',
    hostelName: 'Nhà trọ An',
    hostelId: 5,
    renterId: 3,
    renterName: 'Nguyễn Văn An',
    requestType: 'MOVE_OUT',
    status: 'PENDING',
    roomStatus: 'RENTED',
    roomPrice: 3500000,
    roomDeposit: 7000000,
    note: null,
    sentAt: '2026-11-10T09:00:00',
    updatedAt: null
  };

  const eligibility: ContractReviewEligibility = {
    contractId: 2,
    eligible: true,
    roomName: 'Phòng 202',
    hostelName: 'Nhà trọ An',
    ownerId: 7,
    ownerName: 'Chủ trọ B',
    startDate: '2025-06-01T00:00:00',
    endDate: null,
    endedAt: '2026-11-01T00:00:00',
    monthsRented: 17,
    minMonthsRequired: 3,
    alreadyReviewed: false,
    existingReviewId: null,
    reasons: []
  };

  const existingReview: Review = {
    id: 5,
    rentalContractId: 2,
    tenantId: 3,
    tenantName: 'Nguyễn Văn An',
    tenantAvatarUrl: null,
    ownerId: 7,
    roomId: 10,
    roomName: 'Phòng 202',
    rating: 4,
    comment: 'Phòng sạch sẽ, chủ trọ dễ thương.',
    status: 'VISIBLE',
    createdAt: '2026-11-02T00:00:00',
    updatedAt: null
  };

  let myContracts: ReturnType<typeof vi.fn>;
  let rentalRequests: ReturnType<typeof vi.fn>;
  let reviewableContracts: ReturnType<typeof vi.fn>;
  let myReviews: ReturnType<typeof vi.fn>;
  let createRentalRequest: ReturnType<typeof vi.fn>;
  let createReview: ReturnType<typeof vi.fn>;
  let updateReview: ReturnType<typeof vi.fn>;
  let toastShow: ReturnType<typeof vi.fn>;

  function success<T>(data: T, message = 'OK'): ApiSuccess<T> {
    return { status: 200, code: 'SUCCESS', message, data };
  }

  function page<T>(content: T[]): ApiSuccess<PageData<T>> {
    return {
      status: 200,
      code: 'SUCCESS',
      message: 'OK',
      data: {
        content,
        page: 0,
        size: 50,
        totalElements: content.length,
        totalPages: content.length > 0 ? 1 : 0
      }
    };
  }

  function createFixture(): ComponentFixture<MyRoomsComponent> {
    const fixture = TestBed.createComponent(MyRoomsComponent);
    fixture.detectChanges();
    return fixture;
  }

  function textOf(fixture: ComponentFixture<MyRoomsComponent>): string {
    return (fixture.nativeElement as HTMLElement).textContent ?? '';
  }

  function findButton(
    fixture: ComponentFixture<MyRoomsComponent>,
    label: string
  ): HTMLButtonElement | undefined {
    const buttons = Array.from(
      (fixture.nativeElement as HTMLElement).querySelectorAll('button')
    );
    return buttons.find((button) => (button.textContent ?? '').includes(label));
  }

  beforeEach(() => {
    myContracts = vi.fn(() => of(success<RentalContract[]>([activeContract])));
    rentalRequests = vi.fn(() => of(page<RentalRequest>([])));
    reviewableContracts = vi.fn(() => of(success<ContractReviewEligibility[]>([])));
    myReviews = vi.fn(() => of(page<Review>([])));
    createRentalRequest = vi.fn(() =>
      of(success({ ...pendingMoveOut }, 'Đã gửi yêu cầu trả phòng'))
    );
    createReview = vi.fn(() =>
      of(success({ ...existingReview }, 'Tạo đánh giá thành công'))
    );
    updateReview = vi.fn(() =>
      of(success({ ...existingReview }, 'Cập nhật đánh giá thành công'))
    );
    toastShow = vi.fn();

    TestBed.configureTestingModule({
      imports: [MyRoomsComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        {
          provide: HttpService,
          useValue: {
            myContracts,
            rentalRequests,
            reviewableContracts,
            myReviews,
            createRentalRequest,
            createReview,
            updateReview
          }
        },
        {
          provide: AuthService,
          useValue: { getSession: () => ({ user: { role: 'RENTER' } }) }
        },
        { provide: ToastService, useValue: { show: toastShow } }
      ]
    });
  });

  afterEach(() => {
    TestBed.resetTestingModule();
  });

  it('renders active rentals and the pending move-out state', () => {
    rentalRequests.mockReturnValue(of(page<RentalRequest>([pendingMoveOut])));

    const fixture = createFixture();
    const host = fixture.nativeElement as HTMLElement;
    const text = textOf(fixture);

    expect(text).toContain('Phòng 101');
    expect(text).toContain('Nhà trọ An');
    expect(text).toContain('Chờ trả trọ');
    expect(text).toContain('Đang chờ duyệt');
    expect(host.querySelector('.pending-banner-count')?.textContent?.trim()).toBe('1');
    expect(findButton(fixture, 'Đang chờ duyệt')?.disabled).toBe(true);
  });

  it('switches between active and ended tabs and lists the newest created rental first', () => {
    const olderActive: RentalContract = {
      ...activeContract,
      id: 3,
      roomId: 11,
      roomName: 'Phòng cũ',
      startDate: '2026-10-01T00:00:00',
      createdAt: '2025-01-01T00:00:00'
    };
    const newerActive: RentalContract = {
      ...activeContract,
      id: 4,
      roomId: 12,
      roomName: 'Phòng mới',
      startDate: '2025-01-01T00:00:00',
      createdAt: '2026-10-01T00:00:00'
    };
    myContracts.mockReturnValue(
      of(success<RentalContract[]>([olderActive, newerActive, endedContract]))
    );

    const fixture = createFixture();
    const host = fixture.nativeElement as HTMLElement;
    const roomNames = (): string[] =>
      Array.from(host.querySelectorAll('.rental-room')).map(
        (element) => (element.textContent ?? '').trim()
      );

    expect(roomNames()).toEqual(['Phòng mới', 'Phòng cũ']);

    findButton(fixture, 'Đã thuê')!.click();
    fixture.detectChanges();

    expect(roomNames()).toEqual(['Phòng 202']);
  });

  it('sends a move-out request from the confirmation dialog', () => {
    const fixture = createFixture();
    const component = fixture.componentInstance;

    findButton(fixture, 'Yêu cầu trả trọ')!.click();
    fixture.detectChanges();
    expect(textOf(fixture)).toContain('Trả trọ Phòng 101');

    component.moveOutNote = 'Tôi muốn trả phòng vào cuối tháng.';
    findButton(fixture, 'Gửi yêu cầu')!.click();
    fixture.detectChanges();

    expect(createRentalRequest).toHaveBeenCalledWith({
      roomId: 9,
      requestType: 'MOVE_OUT',
      note: 'Tôi muốn trả phòng vào cuối tháng.'
    });
    expect(toastShow).toHaveBeenCalledWith(
      'Đã gửi yêu cầu trả trọ. Chủ trọ sẽ xem xét và xác nhận cho bạn.'
    );
  });

  it('moves focus into the move-out dialog and restores focus on close', () => {
    const fixture = createFixture();
    const trigger = findButton(fixture, 'Yêu cầu trả trọ')!;
    trigger.focus();
    trigger.click();
    fixture.detectChanges();

    const dialog = (fixture.nativeElement as HTMLElement).querySelector<HTMLElement>('.dialog')!;
    expect(dialog.contains(document.activeElement)).toBe(true);

    fixture.componentInstance.closeMoveOutDialog();
    expect(document.activeElement).toBe(trigger);
  });

  it('renders the review form inline on the card once the move-out is approved', () => {
    myContracts.mockReturnValue(of(success<RentalContract[]>([endedContract])));
    reviewableContracts.mockReturnValue(
      of(success<ContractReviewEligibility[]>([eligibility]))
    );

    const fixture = createFixture();
    const host = fixture.nativeElement as HTMLElement;

    expect(textOf(fixture)).toContain('Đánh giá kỳ thuê tại Phòng 202');
    expect(host.querySelector('.rental-card .review-form')).toBeTruthy();
    expect(host.querySelector('.overlay')).toBeNull();
  });

  it('submits the inline review with stars + comment', () => {
    myContracts.mockReturnValue(of(success<RentalContract[]>([endedContract])));
    reviewableContracts.mockReturnValue(
      of(success<ContractReviewEligibility[]>([eligibility]))
    );

    const fixture = createFixture();
    const component = fixture.componentInstance;
    const draft = component.reviewDraftOf(endedContract);
    draft.rating = 4;
    draft.comment = 'Phòng sạch, chủ trọ thân thiện.';
    fixture.detectChanges();

    findButton(fixture, 'Gửi đánh giá')!.click();
    fixture.detectChanges();

    expect(createReview).toHaveBeenCalledWith({
      rentalContractId: 2,
      rating: 4,
      comment: 'Phòng sạch, chủ trọ thân thiện.'
    });
    expect(toastShow).toHaveBeenCalledWith(
      'Cảm ơn bạn đã đánh giá trải nghiệm thuê trọ!'
    );
  });

  it('shows an existing review and updates it inline', () => {
    myContracts.mockReturnValue(of(success<RentalContract[]>([endedContract])));
    myReviews.mockReturnValue(of(page<Review>([existingReview])));

    const fixture = createFixture();
    expect(textOf(fixture)).toContain('Phòng sạch sẽ, chủ trọ dễ thương.');
    expect(findButton(fixture, 'Sửa đánh giá')).toBeTruthy();
    expect(findButton(fixture, 'Gửi đánh giá')).toBeUndefined();

    findButton(fixture, 'Sửa đánh giá')!.click();
    fixture.detectChanges();
    expect(textOf(fixture)).toContain('Sửa đánh giá của bạn');

    const component = fixture.componentInstance;
    const draft = component.reviewDraftOf(endedContract);
    expect(draft.rating).toBe(4);
    draft.rating = 5;
    draft.comment = 'Cập nhật: vẫn rất hài lòng.';
    fixture.detectChanges();

    findButton(fixture, 'Cập nhật đánh giá')!.click();
    fixture.detectChanges();

    expect(updateReview).toHaveBeenCalledWith(5, {
      rating: 5,
      comment: 'Cập nhật: vẫn rất hài lòng.'
    });
    expect(toastShow).toHaveBeenCalledWith('Đã cập nhật đánh giá của bạn.');
  });

  it('explains why a short tenancy cannot be reviewed yet', () => {
    const shortStay: RentalContract = {
      ...endedContract,
      startDate: '2026-09-15T00:00:00',
      endedAt: '2026-11-01T00:00:00'
    };
    myContracts.mockReturnValue(of(success<RentalContract[]>([shortStay])));

    const fixture = createFixture();
    const text = textOf(fixture);

    expect(text).toContain('Chưa đủ điều kiện đánh giá');
    expect(text).toContain('Cần thuê thực tế tối thiểu 3 tháng');
  });
});
