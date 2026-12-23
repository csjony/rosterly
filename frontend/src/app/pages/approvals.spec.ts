import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Session } from '../core/session';
import { ApprovalsPage } from './approvals';

const leave = (id: number, type: string, firstDay: string, lastDay: string) => ({
  id,
  employeeId: 2,
  employeeName: 'Priya Nair',
  firstDay,
  lastDay,
  type,
  status: 'PENDING',
  reason: 'family',
  decisionNote: null,
  version: 0,
});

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

  function load(fixture: { whenStable(): Promise<unknown> }, pending: unknown[]): Promise<unknown> {
    http.expectOne('/api/teams/7/leave/pending').flush(pending);
    http
      .expectOne('/api/teams/7/employees')
      .flush([{ id: 2, name: 'Priya Nair', role: 'EMPLOYEE', position: 'reception' }]);
    return fixture.whenStable();
  }

  it('shows the shifts a request would leave empty and approves with them opened up', async () => {
    const fixture = TestBed.createComponent(ApprovalsPage);
    await load(fixture, [
      {
        leave: leave(3, 'ANNUAL', '2027-02-01', '2027-02-03'),
        workingDays: 3,
        remainingDays: 19,
        clashingShifts: [
          {
            id: 5,
            employeeId: 2,
            employeeName: 'Priya Nair',
            position: 'reception',
            startsAt: '2027-02-02T09:00:00Z',
            endsAt: '2027-02-02T17:00:00Z',
            note: null,
            version: 0,
          },
        ],
      },
    ]);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('h2')?.textContent).toContain('Priya Nair: Mon 1 Feb – Wed 3 Feb');
    expect(el.textContent).toContain('Approving leaves 1 shift empty');
    expect(el.textContent).toContain('Tue 2 Feb, 09:00–17:00');
    expect(el.textContent).toContain('19 days left after this');

    const button = el.querySelector('button.primary') as HTMLButtonElement;
    expect(button.textContent).toContain('Approve and open 1 shift');
    button.click();
    const req = http.expectOne('/api/leave/3/approve');
    expect(req.request.body).toEqual({ note: '', unassignShifts: true });
    req.flush({});
    await fixture.whenStable();
    http.expectOne('/api/teams/7/leave/pending').flush([]);
    http.expectOne('/api/teams/7/employees').flush([]);
  });

  it('asks for a note before turning a request down', async () => {
    const fixture = TestBed.createComponent(ApprovalsPage);
    await load(fixture, [
      {
        leave: leave(4, 'UNPAID', '2027-02-01', '2027-02-01'),
        workingDays: 1,
        remainingDays: 25,
        clashingShifts: [],
      },
    ]);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('No shifts are booked on these days');
    const reject = [...el.querySelectorAll('button')].find((b) =>
      b.textContent?.includes('Turn down'),
    )!;
    reject.click();
    fixture.detectChanges();
    await fixture.whenStable();
    expect(el.textContent).toContain('Add a note so Priya knows why.');
    http.expectNone('/api/leave/4/reject');
  });
});
