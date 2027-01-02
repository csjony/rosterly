export type Role = 'EMPLOYEE' | 'MANAGER';
export type LeaveType = 'ANNUAL' | 'SICK' | 'UNPAID';
export type LeaveStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED';

export interface Team {
  id: number;
  name: string;
  timeZone: string;
  currency?: string;
}

export interface Me {
  id: number;
  name: string;
  email: string;
  role: Role;
  position?: string;
  contractMinutes?: number;
  team: Team;
}

export interface Employee {
  id: number;
  name: string;
  role: Role;
  position?: string;
  contractMinutes?: number;
}

export interface Shift {
  id: number;
  employeeId: number | null;
  employeeName: string | null;
  position: string;
  startsAt: string;
  endsAt: string;
  note: string | null;
  version: number;
}

export interface Leave {
  id: number;
  employeeId: number;
  employeeName: string;
  firstDay: string;
  lastDay: string;
  type: LeaveType;
  status: LeaveStatus;
  reason: string | null;
  decisionNote: string | null;
  version: number;
}

/** Leave on the team's week: for a colleague's, the kind and the reason are not sent. */
export type TeamLeave = Omit<Leave, 'type'> & { type: LeaveType | null };

export interface Roster {
  from: string;
  to: string;
  shifts: Shift[];
  leave: TeamLeave[];
}

export interface Violation {
  code: string;
  message: string;
}

export interface Balance {
  year: number;
  allowance: number;
  taken: number;
  pending: number;
  remaining: number;
}

export interface PositionCoverage {
  position: string;
  required: number;
  assigned: number;
  open: number;
  gap: number;
}

export interface DayCoverage {
  date: string;
  positions: PositionCoverage[];
  covered: boolean;
}

/** RFC 9457 problem details as the API returns them. */
export interface Problem {
  status: number;
  detail?: string;
  violations?: Violation[];
  fields?: Record<string, string>;
}

export interface PendingLeave {
  leave: Leave;
  workingDays: number;
  remainingDays: number;
  clashingShifts: Shift[];
}

export interface PersonHours {
  id: number;
  name: string;
  position: string;
  contractMinutes: number;
  scheduledMinutes: number;
  shifts: number;
  costCents: number;
}

export interface WeekHours {
  week: string;
  people: PersonHours[];
  scheduledMinutes: number;
  contractMinutes: number;
  openShifts: number;
  openMinutes: number;
  costCents: number;
  currency: string;
}

export interface Activity {
  id: number;
  actorId: number | null;
  actorName: string | null;
  type: string;
  summary: string;
  occurredAt: string;
}

export interface Dashboard {
  now: string;
  date: string;
  onNow: Shift[];
  today: Shift[];
  openShifts: Shift[];
  shortDays: DayCoverage[];
  pendingLeave: number;
  onLeave: Leave[];
  hours: WeekHours;
  activity: Activity[];
}

export interface MyOverview {
  now: string;
  myShifts: Shift[];
  openForMe: Shift[];
  weekMinutes: number;
  contractMinutes: number;
  balance: Balance;
  upcomingLeave: Leave[];
  teamToday: Shift[];
}

export interface CopyResult {
  created: number;
  assigned: number;
  leftOpen: { employeeName: string; shift: string; violations: Violation[] }[];
}
