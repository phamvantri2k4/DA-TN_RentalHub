import { Routes } from '@angular/router';

import { RegisterComponent } from './auth/register/register';

export const routes: Routes = [
  { path: '', redirectTo: 'auth/register', pathMatch: 'full' },
  { path: 'auth/register', component: RegisterComponent },

  { path: '**', redirectTo: 'auth/register' }
];
