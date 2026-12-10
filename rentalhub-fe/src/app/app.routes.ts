import { inject } from '@angular/core';
import { Routes } from '@angular/router';

import { AuthService } from './services/auth.service';
import { adminGuard } from './services/admin.guard';
import { authGuard } from './services/auth.guard';
import { invoiceAccessGuard } from './services/invoice-access.guard';
import { ownerGuard } from './services/owner.guard';
import { rentalRequestGuard } from './services/rental-request.guard';
import { renterGuard } from './services/renter.guard';

export const routes: Routes = [
  {
    path: 'login',
    redirectTo: 'auth/login',
    pathMatch: 'full'
  },
  {
    path: 'register',
    redirectTo: 'auth/register',
    pathMatch: 'full'
  },
  {
    path: 'forgot-password',
    redirectTo: 'auth/forgot-password',
    pathMatch: 'full'
  },
  {
    path: 'auth/reset-password',
    redirectTo: 'auth/forgot-password',
    pathMatch: 'full'
  },
  {
    path: 'reset-password',
    redirectTo: 'auth/forgot-password',
    pathMatch: 'full'
  },
  {
    path: 'auth/login',
    loadComponent: () => import('./auth/login/login').then((m) => m.LoginComponent),
    title: 'RentalHub — Đăng nhập'
  },
  {
    path: 'auth/register',
    loadComponent: () => import('./auth/register/register').then((m) => m.RegisterComponent),
    title: 'RentalHub — Đăng ký'
  },
  {
    path: 'auth/forgot-password',
    loadComponent: () => import('./auth/forgot-password/forgot-password').then((m) => m.ForgotPasswordComponent),
    title: 'RentalHub — Quên mật khẩu'
  },
  {
    path: '',
    canMatch: [() => inject(AuthService).getSession() === null],
    loadComponent: () => import('./landing/landing').then((m) => m.LandingPageComponent),
    title: 'RentalHub — Quản lý nhà trọ thông minh'
  },
  {
    path: '',
    canActivate: [authGuard],
    loadComponent: () => import('./components/layout/layout').then((m) => m.LayoutComponent),
    children: [
      {
        path: '',
        canActivate: [renterGuard],
        loadComponent: () => import('./home/home').then((m) => m.HomeComponent),
        title: 'RentalHub — Trang chủ'
      },
      {
        path: 'dashboard',
        loadComponent: () => import('./dashboard/dashboard').then((m) => m.DashboardComponent),
        title: 'RentalHub — Tổng quan'
      },
      {
        path: 'profile',
        loadComponent: () => import('./profile/view-profile/view-profile').then((m) => m.ViewProfileComponent),
        title: 'RentalHub — Thông tin cá nhân'
      },
      {
        path: 'profile/update',
        loadComponent: () => import('./profile/update-profile/update-profile').then((m) => m.UpdateProfileComponent),
        title: 'RentalHub — Chỉnh sửa hồ sơ'
      },
      {
        path: 'profile/avatar',
        loadComponent: () => import('./profile/update-avatar/update-avatar').then((m) => m.UpdateAvatarComponent),
        title: 'RentalHub — Cập nhật ảnh đại diện'
      },
      {
        path: 'profile/change-password',
        loadComponent: () => import('./profile/change-password/change-password').then((m) => m.ChangePasswordComponent),
        title: 'RentalHub — Đổi mật khẩu'
      },
      {
        path: 'rooms/search',
        redirectTo: '/',
        pathMatch: 'full'
      },
      {
        path: 'rooms/favorites',
        canActivate: [renterGuard],
        loadComponent: () => import('./renter/favorite-rooms/favorite-rooms').then((m) => m.FavoriteRoomsComponent),
        title: 'RentalHub — Phòng yêu thích'
      },
      {
        path: 'ai-search',
        canActivate: [renterGuard],
        loadComponent: () => import('./renter/ai-search/ai-search').then((m) => m.AiSearchComponent),
        title: 'RentalHub — Tìm phòng bằng AI'
      },
      {
        path: 'my-rooms',
        canActivate: [renterGuard],
        loadComponent: () => import('./renter/my-rooms/my-rooms').then((m) => m.MyRoomsComponent),
        title: 'RentalHub — Phòng thuê'
      },
      {
        path: 'rental-requests',
        canActivate: [rentalRequestGuard],
        loadComponent: () => import('./rental-requests/rental-request-list/rental-request-list').then((m) => m.RentalRequestListComponent),
        title: 'RentalHub — Yêu cầu thuê'
      },
      {
        path: 'owner/hostels',
        canActivate: [ownerGuard],
        loadComponent: () => import('./owner/hostel-list/hostel-list').then((m) => m.OwnerHostelListComponent),
        title: 'RentalHub — Quản lý trọ'
      },
      {
        path: 'owner/hostels/create',
        canActivate: [ownerGuard],
        loadComponent: () => import('./owner/create-hostel/create-hostel').then((m) => m.CreateHostelComponent),
        title: 'RentalHub — Tạo nhà trọ'
      },
      {
        path: 'owner/hostels/:hostelId/edit',
        canActivate: [ownerGuard],
        loadComponent: () => import('./owner/hostel-edit/hostel-edit').then((m) => m.OwnerHostelEditComponent),
        title: 'RentalHub — Chỉnh sửa nhà trọ'
      },
      {
        path: 'owner/hostels/:hostelId/rooms/create',
        canActivate: [ownerGuard],
        loadComponent: () => import('./owner/create-room/create-room').then((m) => m.CreateRoomComponent),
        title: 'RentalHub — Tạo phòng'
      },
      {
        path: 'owner/listings',
        canActivate: [ownerGuard],
        loadComponent: () => import('./owner/listing-list/listing-list').then((m) => m.OwnerListingListComponent),
        title: 'RentalHub — Tin đăng của tôi'
      },
      {
        path: 'owner/listings/create',
        canActivate: [ownerGuard],
        loadComponent: () => import('./owner/create-listing/create-listing').then((m) => m.CreateListingComponent),
        title: 'RentalHub — Đăng tin cho thuê'
      },
      {
        path: 'owner/listings/:listingId/edit',
        canActivate: [ownerGuard],
        loadComponent: () => import('./owner/listing-edit/listing-edit').then((m) => m.ListingEditComponent),
        title: 'RentalHub — Chỉnh sửa tin đăng'
      },
      {
        path: 'owner/listings/:listingId',
        canActivate: [ownerGuard],
        loadComponent: () => import('./owner/listing-detail/listing-detail').then((m) => m.ListingDetailComponent),
        title: 'RentalHub — Chi tiết tin đăng'
      },
      {
        path: 'owner/hostels/:hostelId/rooms/:roomId/listings/create',
        redirectTo: ({ params }) =>
          `/owner/listings/create?hostelId=${params['hostelId']}&roomId=${params['roomId']}`
      },
      {
        path: 'owner/hostels/:hostelId/rooms/:roomId/edit',
        canActivate: [ownerGuard],
        loadComponent: () => import('./owner/room-edit/room-edit').then((m) => m.OwnerRoomEditComponent),
        title: 'RentalHub — Chỉnh sửa phòng'
      },
      {
        path: 'owner/hostels/:hostelId/rooms/:roomId',
        canActivate: [ownerGuard],
        loadComponent: () => import('./owner/room-detail/room-detail').then((m) => m.OwnerRoomDetailComponent),
        title: 'RentalHub — Chi tiết phòng'
      },
      {
        path: 'owner/hostels/:hostelId',
        canActivate: [ownerGuard],
        loadComponent: () => import('./owner/hostel-detail/hostel-detail').then((m) => m.OwnerHostelDetailComponent),
        title: 'RentalHub — Chi tiết nhà trọ'
      },
      {
        path: 'admin/users',
        canActivate: [adminGuard],
        loadComponent: () => import('./admin/user-list/user-list').then((m) => m.AdminUserListComponent),
        title: 'RentalHub — Quản lý người dùng'
      },
      {
        path: 'admin/posts',
        canActivate: [adminGuard],
        loadComponent: () => import('./admin/post-list/post-list').then((m) => m.AdminPostListComponent),
        title: 'RentalHub — Quản lý bài đăng'
      },
      {
        path: 'invoices',
        canActivate: [invoiceAccessGuard],
        loadComponent: () => import('./invoices/invoice-list/invoice-list').then((m) => m.InvoiceListComponent),
        title: 'RentalHub — Danh sách hóa đơn'
      },
      {
        path: 'invoices/:invoiceId',
        canActivate: [invoiceAccessGuard],
        loadComponent: () => import('./invoices/invoice-detail/invoice-detail').then((m) => m.InvoiceDetailComponent),
        title: 'RentalHub — Chi tiết hóa đơn'
      },
      {
        path: 'posts/:postId',
        loadComponent: () => import('./posts/post-view/post-view').then((m) => m.PostViewComponent),
        title: 'RentalHub — Bài đăng'
      },
      {
        path: 'chat',
        loadComponent: () => import('./chat/chat').then((m) => m.ChatComponent),
        title: 'RentalHub — Tin nhắn'
      },
      {
        path: 'notifications',
        loadComponent: () =>
          import('./notifications/notification-list/notification-list').then(
            (m) => m.NotificationListComponent
          ),
        title: 'RentalHub — Thông báo'
      }
    ]
  },
  { path: '**', redirectTo: 'auth/login' }
];
