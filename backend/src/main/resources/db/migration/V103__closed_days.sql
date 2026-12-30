-- Days a team is closed, such as bank holidays: nobody is needed, whatever the weekday's rules say.
CREATE TABLE closed_days (
    team_id   BIGINT NOT NULL REFERENCES teams (id),
    closed_on DATE   NOT NULL,
    PRIMARY KEY (team_id, closed_on)
);
