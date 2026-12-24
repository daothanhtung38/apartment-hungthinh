-- Optional migration for deployments that manage schema separately from Hibernate.
-- Unique indexes deliberately fail on conflicting historical ballots; no votes are deleted.
BEGIN;

CREATE UNIQUE INDEX IF NOT EXISTS uk_vote_voter ON vote_records (vote_id, voter_id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_vote_apartment ON vote_records (vote_id, apartment_id);

CREATE TABLE IF NOT EXISTS vote_record_options (
    vote_record_id uuid NOT NULL REFERENCES vote_records(id),
    option_id uuid NOT NULL REFERENCES vote_options(id),
    CONSTRAINT uk_vote_record_option UNIQUE (vote_record_id, option_id)
);

-- Copy only choices explicitly present in the old record and belonging to its poll.
INSERT INTO vote_record_options (vote_record_id, option_id)
SELECT r.id, r.selected_option_id
FROM vote_records r
JOIN vote_options o ON o.id = r.selected_option_id AND o.vote_id = r.vote_id
ON CONFLICT (vote_record_id, option_id) DO NOTHING;

COMMIT;

-- Review any historical ballots with no recoverable option selection separately.
SELECT r.id, r.vote_id, r.vote_value
FROM vote_records r
WHERE NOT EXISTS (
    SELECT 1 FROM vote_record_options choices WHERE choices.vote_record_id = r.id
);
