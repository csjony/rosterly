-- What each person usually works and costs, so the week can be planned against contracts and budget.
ALTER TABLE employees ADD COLUMN position TEXT NOT NULL DEFAULT 'reception';
ALTER TABLE employees ADD COLUMN contract_minutes INT NOT NULL DEFAULT 2250 CHECK (contract_minutes >= 0);
ALTER TABLE employees ADD COLUMN hourly_rate_cents INT NOT NULL DEFAULT 1400 CHECK (hourly_rate_cents >= 0);
ALTER TABLE teams ADD COLUMN currency TEXT NOT NULL DEFAULT 'GBP';

-- Who changed what on the roster, for the activity feed.
CREATE TABLE roster_events (
    id          BIGSERIAL PRIMARY KEY,
    team_id     BIGINT      NOT NULL REFERENCES teams (id) ON DELETE CASCADE,
    actor_id    BIGINT      REFERENCES employees (id) ON DELETE SET NULL,
    type        TEXT        NOT NULL,
    summary     TEXT        NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX roster_events_team_time ON roster_events (team_id, occurred_at DESC);
