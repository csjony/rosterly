import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Session } from '../core/session';
import { ApprovalsPage } from './approvals';

describe('ApprovalsPage', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [ApprovalsPage],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    TestBed.inject(Session).me.set({
      id: 1,
      name: 'Morgan Reyes',
      email: 'morgan@rosterly.test',
      role: 'MANAGER',
      team: { id: 7, name: 'Clinic', timeZone: 'Europe/London' },
    });
  });

  afterEach(() => http.verify());

  it('shows shifts that would be left empty and approves with them opened up', async () => {
    const fixture = TestBed.createComponent(ApprovalsPage);
    http.expectOne('/api/teams/7/leave/pending').flush([
      {
        id: 3,
        employeeId: 2,
        employeeName: 'Priya Nair',
        firstDay: '2027-02-01',
        lastDay: '2027-02-03',
        type: 'ANNUAL',
        status: 'PENDING',
        reason: 'family',
        decisionNote: null,
        version: 0,
      },
    ]);
    await fixture.whenStable();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('h2')?.textContent).toContain('Priya Nair: 2027-02-01 to 2027-02-03');

    (el.querySelector('button.primary') as HTMLButtonElement).click();
    const first = http.expectOne('/api/leave/3/approve');
    expect(first.request.body).toEqual({ note: '', unassignShifts: false });
    first.flush(
      {
        status: 409,
        detail: 'conflict',
        violations: [
          { code: 'shift_conflict', message: 'Shift 5 (reception) starts 2027-02-02T09:00' },
        ],
      },
      { status: 409, statusText: 'Conflict' },
    );
    await fixture.whenStable();
    expect(el.textContent).toContain('Shift 5 (reception)');

    const button = el.querySelector('button.primary') as HTMLButtonElement;
    expect(button.textContent).toContain('open those shifts');
    button.click();
    expect(http.expectOne('/api/leave/3/approve').request.body).toEqual({
      note: '',
      unassignShifts: true,
    });
  });

  it('asks for a reason before rejecting', async () => {
    const fixture = TestBed.createComponent(ApprovalsPage);
    http.expectOne('/api/teams/7/leave/pending').flush([
      {
        id: 4,
        employeeId: 2,
        employeeName: 'Priya Nair',
        firstDay: '2027-02-01',
        lastDay: '2027-02-01',
        type: 'UNPAID',
        status: 'PENDING',
        reason: null,
        decisionNote: null,
        version: 0,
      },
    ]);
    await fixture.whenStable();
    const el = fixture.nativeElement as HTMLElement;
    const reject = [...el.querySelectorAll('button')].find((b) =>
      b.textContent?.includes('Reject'),
    )!;
    reject.click();
    await fixture.whenStable();
    expect(el.textContent).toContain('Add a note saying why');
    http.expectNone('/api/leave/4/reject');
  });
});
