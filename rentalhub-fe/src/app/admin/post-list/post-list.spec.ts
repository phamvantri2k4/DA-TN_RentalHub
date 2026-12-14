import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiSuccess } from '../../models/auth.model';
import { AdminPost, AdminPostHostelOption, AdminPostOwnerOption } from '../../models/admin-post.model';
import { PageData } from '../../models/paging.model';
import { HttpService } from '../../services/http-service';
import { ToastService } from '../../services/toast.service';
import { AdminPostListComponent } from './post-list';

describe('AdminPostListComponent', () => {
  let fixture: ComponentFixture<AdminPostListComponent>;
  let component: AdminPostListComponent;

  const samplePost: AdminPost = {
    id: 101,
    title: 'Phòng trọ cao cấp Bình Thạnh',
    description: 'Phòng đầy đủ tiện nghi, giờ giấc tự do',
    status: 'HIDDEN',
    createdAt: '2026-11-20T08:00:00',
    updatedAt: null,
    roomId: 55,
    roomName: 'P.302',
    price: 3500000,
    deposit: 3500000,
    area: 25,
    roomStatus: 'AVAILABLE',
    hostelId: 12,
    hostelName: 'Nhà trọ Hoa Sen',
    hostelAddress: '123 Điện Biên Phủ, P.15',
    hostelProvince: 'TP. Hồ Chí Minh',
    ownerId: 7,
    ownerName: 'Trần Văn Chủ',
    ownerEmail: 'chutro@example.com',
    ownerPhone: '0901234567',
    coverImageUrl: 'https://example.com/cover.jpg',
    images: [
      { id: 1, roomId: 55, imageUrl: 'https://example.com/cover.jpg', sortOrder: 0 }
    ]
  };

  const sampleOwners: AdminPostOwnerOption[] = [
    { id: 7, fullName: 'Trần Văn Chủ', email: 'chutro@example.com', phone: '0901234567', postCount: 3 }
  ];

  const sampleHostels: AdminPostHostelOption[] = [
    { id: 12, ownerId: 7, name: 'Nhà trọ Hoa Sen', address: '123 Điện Biên Phủ', province: 'TP. Hồ Chí Minh' }
  ];

  const pageResponse: PageData<AdminPost> = {
    content: [samplePost],
    page: 0,
    size: 15,
    totalElements: 1,
    totalPages: 1
  };

  const httpServiceMock = {
    getAdminPostOwners: vi.fn(),
    getAdminPostHostels: vi.fn(),
    getAdminPosts: vi.fn(),
    updateAdminPostStatus: vi.fn(),
    approveAdminPost: vi.fn(),
    rejectAdminPost: vi.fn()
  };

  const toastServiceMock = {
    show: vi.fn(),
    dismiss: vi.fn()
  };

  beforeEach(async () => {
    vi.clearAllMocks();

    httpServiceMock.getAdminPostOwners.mockReturnValue(
      of({ status: 200, code: 'SUCCESS', message: 'OK', data: sampleOwners } as ApiSuccess<AdminPostOwnerOption[]>)
    );
    httpServiceMock.getAdminPostHostels.mockReturnValue(
      of({ status: 200, code: 'SUCCESS', message: 'OK', data: sampleHostels } as ApiSuccess<AdminPostHostelOption[]>)
    );
    httpServiceMock.getAdminPosts.mockReturnValue(
      of({ status: 200, code: 'SUCCESS', message: 'OK', data: pageResponse } as ApiSuccess<PageData<AdminPost>>)
    );
    httpServiceMock.updateAdminPostStatus.mockReturnValue(
      of({ status: 200, code: 'SUCCESS', message: 'OK', data: { ...samplePost, status: 'PUBLISHED' } } as ApiSuccess<AdminPost>)
    );
    httpServiceMock.approveAdminPost.mockReturnValue(
      of({ status: 200, code: 'SUCCESS', message: 'OK', data: { ...samplePost, status: 'PUBLISHED' } } as ApiSuccess<AdminPost>)
    );
    httpServiceMock.rejectAdminPost.mockReturnValue(
      of({ status: 200, code: 'SUCCESS', message: 'OK', data: { ...samplePost, status: 'REJECTED' } } as ApiSuccess<AdminPost>)
    );

    await TestBed.configureTestingModule({
      imports: [AdminPostListComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        { provide: HttpService, useValue: httpServiceMock },
        { provide: ToastService, useValue: toastServiceMock }
      ]
    }).compileComponents();

    fixture = TestBed.createComponent(AdminPostListComponent);
    component = fixture.componentInstance;
  });

  it('initializes and loads owners, hostels, and posts', () => {
    fixture.detectChanges();

    expect(httpServiceMock.getAdminPostOwners).toHaveBeenCalledTimes(1);
    expect(httpServiceMock.getAdminPostHostels).toHaveBeenCalledWith(undefined);
    expect(httpServiceMock.getAdminPosts).toHaveBeenCalled();

    expect(component.posts.length).toBe(1);
    expect(component.posts[0].id).toBe(101);
    expect(component.totalElements).toBe(1);
    expect(component.owners.length).toBe(1);
    expect(component.hostels.length).toBe(1);
  });

  it('filters by status when clicking status tabs', () => {
    fixture.detectChanges();

    component.filterByQuickStatus('PUBLISHED');
    expect(component.selectedStatus).toBe('PUBLISHED');
    expect(httpServiceMock.getAdminPosts).toHaveBeenCalledWith(
      expect.objectContaining({ status: 'PUBLISHED', page: 0 })
    );
  });

  it('updates post status successfully and shows toast', () => {
    fixture.detectChanges();

    component.updatePostStatus(samplePost, 'PUBLISHED');

    expect(httpServiceMock.updateAdminPostStatus).toHaveBeenCalledWith(101, 'PUBLISHED');
    expect(toastServiceMock.show).toHaveBeenCalledWith('Đã mở lại hiển thị bài đăng thành công!');
    expect(component.posts[0].status).toBe('PUBLISHED');
  });

  it('approves a pending post via the moderation endpoint', () => {
    fixture.detectChanges();

    component.updatePostStatus({ ...samplePost, status: 'PENDING_REVIEW' }, 'PUBLISHED');

    expect(httpServiceMock.approveAdminPost).toHaveBeenCalledWith(101);
    expect(toastServiceMock.show).toHaveBeenCalledWith('Đã duyệt và công khai bài đăng thành công!');
  });

  it('rejects a post via the moderation endpoint', () => {
    fixture.detectChanges();

    component.updatePostStatus({ ...samplePost, status: 'PENDING_REVIEW' }, 'REJECTED');

    expect(httpServiceMock.rejectAdminPost).toHaveBeenCalledWith(101);
    expect(toastServiceMock.show).toHaveBeenCalledWith('Đã từ chối bài đăng thành công!');
  });

  it('opens and closes post detail modal', () => {
    fixture.detectChanges();

    expect(component.selectedPost).toBeNull();
    component.openPostDetail(samplePost);
    expect(component.selectedPost).toEqual(samplePost);

    component.closePostDetail();
    expect(component.selectedPost).toBeNull();
  });

  it('resets filters correctly', () => {
    fixture.detectChanges();

    component.keyword = 'phòng';
    component.selectedOwnerId = 7;
    component.selectedStatus = 'HIDDEN';
    expect(component.hasFilters).toBe(true);

    component.resetFilters();
    expect(component.keyword).toBe('');
    expect(component.selectedOwnerId).toBe('');
    expect(component.selectedStatus).toBe('');
    expect(component.hasFilters).toBe(false);
  });
});
