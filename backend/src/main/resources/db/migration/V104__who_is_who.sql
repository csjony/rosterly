-- The Entra ID object id of the account that is this person. Names and e-mail addresses in a token can
-- be changed by people; this id can't, so it decides who someone is from their first sign-in on.
ALTER TABLE employees ADD COLUMN entra_object_id TEXT UNIQUE;

-- The activity feed is read by the whole team. That someone is away is the team's business; that they
-- are ill is not.
UPDATE roster_events SET summary = regexp_replace(summary, '\m(annual|sick|unpaid) leave', 'leave');
