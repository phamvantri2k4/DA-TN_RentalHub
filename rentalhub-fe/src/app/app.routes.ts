import { Routes } from '@angular/router';

import { authGuard } from './services/auth.guard';

export const routes: Routes = [
  {
    path: '',
    canActivate: [authGuard],
    loadComponent: () => import('./home/home').then((m) => m.HomeComponent),
    title: 'RentalHub — Trang chủ'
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
    path: 'profile',
    canActivate: [authGuard],
    loadComponent: () => import('./profile/view-profile/view-profile').then((m) => m.ViewProfileComponent),
    title: 'RentalHub — Thông tin cá nhân'
  },
  {
    path: 'profile/update',
    canActivate: [authGuard],
    loadComponent: () => import('./profile/update-profile/update-profile').then((m) => m.UpdateProfileComponent),
    title: 'RentalHub — Chỉnh sửa hồ sơ'
  },
  {
    path: 'profile/avatar',
    canActivate: [authGuard],
    loadComponent: () => import('./profile/update-avatar/update-avatar').then((m) => m.UpdateAvatarComponent),
    title: 'RentalHub — Cập nhật ảnh đại diện'
  },
  {
    path: 'profile/change-password',
    canActivate: [authGuard],
    loadComponent: () => import('./profile/change-password/change-password').then((m) => m.ChangePasswordComponent),
    title: 'RentalHub — Đổi mật khẩu'
  },
  { path: '**', redirectTo: 'auth/login' }
];
