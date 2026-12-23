-- The demo clinic grows to a realistic size: reception, nurses, doctors and healthcare assistants.
UPDATE employees SET position = 'reception', contract_minutes = 0,    hourly_rate_cents = 0    WHERE id = 1;
UPDATE employees SET position = 'reception', contract_minutes = 2250, hourly_rate_cents = 1350 WHERE id = 2;
UPDATE employees SET position = 'nurse',     contract_minutes = 2250, hourly_rate_cents = 2150 WHERE id = 3;
UPDATE employees SET position = 'reception', contract_minutes = 1800, hourly_rate_cents = 1350 WHERE id = 4;
UPDATE employees SET position = 'nurse',     contract_minutes = 2250, hourly_rate_cents = 2150 WHERE id = 5;

INSERT INTO employees (id, team_id, name, email, role, position, contract_minutes, hourly_rate_cents, annual_leave_days) VALUES
    (6,  1, 'Leo Martin',      'leo@rosterly.test',    'EMPLOYEE', 'reception', 2250, 1350, 25),
    (7,  1, 'Sofia Rossi',     'sofia@rosterly.test',  'EMPLOYEE', 'reception', 1440, 1350, 25),
    (8,  1, 'Hannah Kim',      'hannah@rosterly.test', 'EMPLOYEE', 'nurse',     1800, 2150, 27),
    (9,  1, 'Elif Demir',      'elif@rosterly.test',   'EMPLOYEE', 'nurse',     1440, 2150, 25),
    (10, 1, 'Dr James Okafor', 'james@rosterly.test',  'EMPLOYEE', 'doctor',    2550, 6800, 30),
    (11, 1, 'Dr Mei Chen',     'mei@rosterly.test',    'EMPLOYEE', 'doctor',    2040, 6800, 30),
    (12, 1, 'Dr Sara Lindqvist', 'sara@rosterly.test', 'EMPLOYEE', 'doctor',    1530, 6800, 30),
    (13, 1, 'Ben Carter',      'ben@rosterly.test',    'EMPLOYEE', 'assistant', 2250, 1420, 25),
    (14, 1, 'Zara Ahmed',      'zara@rosterly.test',   'EMPLOYEE', 'assistant', 1440, 1420, 25);
SELECT setval('employees_id_seq', 14);

DELETE FROM coverage_rules WHERE team_id = 1;
INSERT INTO coverage_rules (team_id, day_of_week, position, headcount)
SELECT 1, d, 'reception', CASE WHEN d <= 5 THEN 3 ELSE 1 END FROM generate_series(1, 6) AS d
UNION ALL SELECT 1, d, 'nurse',     CASE WHEN d <= 5 THEN 2 ELSE 1 END FROM generate_series(1, 6) AS d
UNION ALL SELECT 1, d, 'doctor',    CASE WHEN d <= 5 THEN 2 ELSE 1 END FROM generate_series(1, 6) AS d
UNION ALL SELECT 1, d, 'assistant', 1 FROM generate_series(1, 5) AS d;
