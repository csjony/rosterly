import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  Activity,
  Balance,
  CopyResult,
  Dashboard,
  MyOverview,
  PendingLeave,
  WeekHours,
  DayCoverage,
  Employee,
  Leave,
  LeaveType,
  Me,
  Problem,
  Roster,
  Shift,
  Violation,
} from './models';

export interface ShiftDraft {
  employeeId: number | null;
  position: string;
  startsAt: string;
  endsAt: string;
  note?: string | null;
}

@Injectable({ providedIn: 'root' })
export class RosterApi {
  private readonly http = inject(HttpClient);

  me(): Observable<Me> {
    return this.http.get<Me>('/api/me');
  }

  employees(teamId: number): Observable<Employee[]> {
    return this.http.get<Employee[]>(`/api/teams/${teamId}/employees`);
  }

  roster(teamId: number, from: string, days = 7): Observable<Roster> {
    return this.http.get<Roster>(`/api/teams/${teamId}/roster`, { params: { from, days } });
  }

  createShift(teamId: number, draft: ShiftDraft): Observable<Shift> {
    return this.http.post<Shift>(`/api/teams/${teamId}/shifts`, draft);
  }

  updateShift(shift: Shift, draft: ShiftDraft): Observable<Shift> {
    return this.http.put<Shift>(`/api/shifts/${shift.id}`, draft, {
      headers: { 'If-Match': `"${shift.version}"` },
    });
  }

  deleteShift(shift: Shift): Observable<void> {
    return this.http.delete<void>(`/api/shifts/${shift.id}`, {
      headers: { 'If-Match': `"${shift.version}"` },
    });
  }

  checkShift(
    teamId: number,
    employeeId: number,
    startsAt: string,
    endsAt: string,
    shiftId?: number,
  ): Observable<Violation[]> {
    return this.http.post<Violation[]>(`/api/teams/${teamId}/shifts/check`, {
      employeeId,
      startsAt,
      endsAt,
      shiftId,
    });
  }

  coverage(teamId: number, week: string): Observable<DayCoverage[]> {
    return this.http.get<DayCoverage[]>(`/api/teams/${teamId}/coverage`, { params: { week } });
  }

  myLeave(): Observable<Leave[]> {
    return this.http.get<Leave[]>('/api/leave/mine');
  }

  balance(year: number): Observable<Balance> {
    return this.http.get<Balance>('/api/leave/balance', { params: { year } });
  }

  requestLeave(
    firstDay: string,
    lastDay: string,
    type: LeaveType,
    reason: string,
  ): Observable<Leave> {
    return this.http.post<Leave>('/api/leave', { firstDay, lastDay, type, reason });
  }

  cancelLeave(id: number): Observable<Leave> {
    return this.http.post<Leave>(`/api/leave/${id}/cancel`, {});
  }

  pendingLeave(teamId: number): Observable<PendingLeave[]> {
    return this.http.get<PendingLeave[]>(`/api/teams/${teamId}/leave/pending`);
  }

  dashboard(teamId: number): Observable<Dashboard> {
    return this.http.get<Dashboard>(`/api/teams/${teamId}/dashboard`);
  }

  myOverview(): Observable<MyOverview> {
    return this.http.get<MyOverview>('/api/me/overview');
  }

  hours(teamId: number, week: string): Observable<WeekHours> {
    return this.http.get<WeekHours>(`/api/teams/${teamId}/hours`, { params: { week } });
  }

  activity(teamId: number, limit = 60): Observable<Activity[]> {
    return this.http.get<Activity[]>(`/api/teams/${teamId}/activity`, { params: { limit } });
  }

  copyWeek(teamId: number, from: string, to: string): Observable<CopyResult> {
    return this.http.post<CopyResult>(`/api/teams/${teamId}/roster/copy`, { from, to });
  }

  claim(shiftId: number): Observable<Shift> {
    return this.http.post<Shift>(`/api/shifts/${shiftId}/claim`, {});
  }

  approveLeave(id: number, note: string, unassignShifts: boolean): Observable<Leave> {
    return this.http.post<Leave>(`/api/leave/${id}/approve`, { note, unassignShifts });
  }

  rejectLeave(id: number, note: string): Observable<Leave> {
    return this.http.post<Leave>(`/api/leave/${id}/reject`, { note });
  }
}

/** Turns an HTTP error into the API's problem details, or a plain message. */
export function problemOf(err: unknown): Problem {
  if (err instanceof HttpErrorResponse && err.error && typeof err.error === 'object') {
    return { status: err.status, ...(err.error as Omit<Problem, 'status'>) };
  }
  return {
    status: err instanceof HttpErrorResponse ? err.status : 0,
    detail: 'Something went wrong. Try again.',
  };
}
