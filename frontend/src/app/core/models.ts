export type Role = 'EMPLOYEE' | 'MANAGER';
export type LeaveType = 'ANNUAL' | 'SICK' | 'UNPAID';
export type LeaveStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED';

export interface Team {
  id: number;
  name: string;
  timeZone: string;
}

export interface Me {
  id: number;
  name: string;
  email: string;
  role: Role;
  team: Team;
}

export interface Employee {
  id: number;
  name: string;
  role: Role;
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

export interface Roster {
  from: string;
  to: string;
  shifts: Shift[];
  leave: Leave[];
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
