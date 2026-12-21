import { inject } from '@angular/core';
import { CanActivateFn, Router, Routes } from '@angular/router';
import { AuthService } from './core/auth';
import { Session } from './core/session';
import { ApprovalsPage } from './pages/approvals';
import { CoveragePage } from './pages/coverage';
import { LeavePage } from './pages/leave';
import { SignInPage } from './pages/sign-in';
import { WeekPage } from './pages/week';

const signedIn: CanActivateFn = () =>
  inject(AuthService).signedIn() || inject(Router).parseUrl('/sign-in');

const manager: CanActivateFn = async () => {
  const session = inject(Session);
  const me = session.me() ?? (await session.load());
  return me.role === 'MANAGER' || inject(Router).parseUrl('/week');
};

export const routes: Routes = [
  { path: 'sign-in', component: SignInPage, title: 'Sign in · Rosterly' },
  { path: 'week', component: WeekPage, canActivate: [signedIn], title: 'Week · Rosterly' },
  { path: 'leave', component: LeavePage, canActivate: [signedIn], title: 'My leave · Rosterly' },
  {
    path: 'approvals',
    component: ApprovalsPage,
    canActivate: [signedIn, manager],
    title: 'Approvals · Rosterly',
  },
  {
    path: 'coverage',
    component: CoveragePage,
    canActivate: [signedIn],
    title: 'Coverage · Rosterly',
  },
  { path: '', pathMatch: 'full', redirectTo: 'week' },
  { path: '**', redirectTo: 'week' },
];
