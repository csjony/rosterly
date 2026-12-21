-- Made-up demo team, loaded only with the "dev" profile.
INSERT INTO teams (id, name, time_zone) VALUES (1, 'Harbour Street Clinic', 'Europe/London');
SELECT setval('teams_id_seq', 1);

INSERT INTO employees (id, team_id, name, email, role) VALUES
    (1, 1, 'Morgan Reyes', 'morgan@rosterly.test', 'MANAGER'),
    (2, 1, 'Priya Nair',   'priya@rosterly.test',  'EMPLOYEE'),
    (3, 1, 'Tom Becker',   'tom@rosterly.test',    'EMPLOYEE'),
    (4, 1, 'Ana Lima',     'ana@rosterly.test',    'EMPLOYEE'),
    (5, 1, 'Kwame Owusu',  'kwame@rosterly.test',  'EMPLOYEE');
SELECT setval('employees_id_seq', 5);

INSERT INTO coverage_rules (team_id, day_of_week, position, headcount)
SELECT 1, d, 'reception', CASE WHEN d <= 5 THEN 2 ELSE 1 END FROM generate_series(1, 7) AS d
UNION ALL
SELECT 1, d, 'nurse', 1 FROM generate_series(1, 6) AS d;
