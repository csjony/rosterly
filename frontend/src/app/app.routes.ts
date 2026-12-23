import { inject } from '@angular/core';
import { CanActivateFn, Router, Routes } from '@angular/router';
import { AuthService } from './core/auth';
import { Session } from './core/session';
import { ActivityPage } from './pages/activity';
import { ApprovalsPage } from './pages/approvals';
import { CoveragePage } from './pages/coverage';
import { HoursPage } from './pages/hours';
import { LeavePage } from './pages/leave';
import { SignInPage } from './pages/sign-in';
import { TodayPage } from './pages/today';
import { WeekPage } from './pages/week';

const signedIn: CanActivateFn = async () => {
  if (!inject(AuthService).signedIn()) {
    return inject(Router).parseUrl('/sign-in');
  }
  const session = inject(Session);
  if (!session.me()) {
    await session.load();
  }
  return true;
};

const manager: CanActivateFn = async () => {
  const session = inject(Session);
  const me = session.me() ?? (await session.load());
  return me.role === 'MANAGER' || inject(Router).parseUrl('/today');
};

export const routes: Routes = [
  { path: 'sign-in', component: SignInPage, title: 'Sign in · Rosterly' },
  { path: 'today', component: TodayPage, canActivate: [signedIn], title: 'Today · Rosterly' },
  { path: 'week', component: WeekPage, canActivate: [signedIn], title: 'Rota · Rosterly' },
  {
    path: 'coverage',
    component: CoveragePage,
    canActivate: [signedIn],
    title: 'Coverage · Rosterly',
  },
  { path: 'leave', component: LeavePage, canActivate: [signedIn], title: 'My leave · Rosterly' },
  {
    path: 'approvals',
    component: ApprovalsPage,
    canActivate: [signedIn, manager],
    title: 'Approvals · Rosterly',
  },
  {
    path: 'hours',
    component: HoursPage,
    canActivate: [signedIn, manager],
    title: 'Hours and cost · Rosterly',
  },
  {
    path: 'activity',
    component: ActivityPage,
    canActivate: [signedIn],
    title: 'Activity · Rosterly',
  },
  { path: '', pathMatch: 'full', redirectTo: 'today' },
  { path: '**', redirectTo: 'today' },
];
