CREATE TABLE teams (
    id                 BIGSERIAL PRIMARY KEY,
    name               TEXT NOT NULL,
    time_zone          TEXT NOT NULL,
    min_rest_minutes   INT  NOT NULL DEFAULT 660 CHECK (min_rest_minutes >= 0),
    max_weekly_minutes INT  NOT NULL DEFAULT 2880 CHECK (max_weekly_minutes > 0),
    max_shift_minutes  INT  NOT NULL DEFAULT 720 CHECK (max_shift_minutes > 0)
);

CREATE TABLE employees (
    id                BIGSERIAL PRIMARY KEY,
    team_id           BIGINT NOT NULL REFERENCES teams (id),
    name              TEXT   NOT NULL,
    email             TEXT   NOT NULL UNIQUE,
    role              TEXT   NOT NULL CHECK (role IN ('EMPLOYEE', 'MANAGER')),
    annual_leave_days INT    NOT NULL DEFAULT 25 CHECK (annual_leave_days >= 0),
    active            BOOLEAN NOT NULL DEFAULT TRUE
);
CREATE INDEX employees_team ON employees (team_id);

CREATE TABLE shifts (
    id          BIGSERIAL PRIMARY KEY,
    team_id     BIGINT      NOT NULL REFERENCES teams (id),
    employee_id BIGINT      REFERENCES employees (id),
    position    TEXT        NOT NULL,
    starts_at   TIMESTAMPTZ NOT NULL,
    ends_at     TIMESTAMPTZ NOT NULL,
    note        TEXT,
    version     INT         NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (ends_at > starts_at)
);
CREATE INDEX shifts_team_time ON shifts (team_id, starts_at);
CREATE INDEX shifts_employee_time ON shifts (employee_id, starts_at) WHERE employee_id IS NOT NULL;

CREATE TABLE leave_requests (
    id            BIGSERIAL PRIMARY KEY,
    employee_id   BIGINT      NOT NULL REFERENCES employees (id),
    first_day     DATE        NOT NULL,
    last_day      DATE        NOT NULL,
    type          TEXT        NOT NULL CHECK (type IN ('ANNUAL', 'SICK', 'UNPAID')),
    status        TEXT        NOT NULL CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED')),
    reason        TEXT,
    decided_by    BIGINT      REFERENCES employees (id),
    decided_at    TIMESTAMPTZ,
    decision_note TEXT,
    version       INT         NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (last_day >= first_day)
);
CREATE INDEX leave_employee_days ON leave_requests (employee_id, first_day);

CREATE TABLE coverage_rules (
    id          BIGSERIAL PRIMARY KEY,
    team_id     BIGINT NOT NULL REFERENCES teams (id),
    day_of_week SMALLINT NOT NULL CHECK (day_of_week BETWEEN 1 AND 7),
    position    TEXT NOT NULL,
    headcount   INT  NOT NULL CHECK (headcount > 0),
    UNIQUE (team_id, day_of_week, position)
);
