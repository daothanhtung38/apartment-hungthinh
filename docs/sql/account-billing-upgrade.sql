-- PostgreSQL. Review and back up before applying. This script is not auto-executed.
-- Preflight: these queries must return no conflicting historical data.
SELECT apartment_id, month, year, count(*) FROM invoices
GROUP BY apartment_id, month, year HAVING count(*) > 1;
SELECT transaction_id, count(*) FROM payments WHERE transaction_id IS NOT NULL
GROUP BY transaction_id HAVING count(*) > 1;

BEGIN;
ALTER TABLE users ADD COLUMN IF NOT EXISTS token_version bigint NOT NULL DEFAULT 0;
CREATE TABLE IF NOT EXISTS auth_sessions (
    id uuid PRIMARY KEY, create_time timestamp NOT NULL, last_modified_time timestamp NOT NULL,
    user_id uuid NOT NULL REFERENCES users(id), refresh_hash varchar(64) NOT NULL,
    expires_at timestamptz NOT NULL, revoked boolean NOT NULL DEFAULT false
);
CREATE INDEX IF NOT EXISTS ix_auth_session_user ON auth_sessions(user_id);
CREATE TABLE IF NOT EXISTS password_reset_tokens (
    id uuid PRIMARY KEY, create_time timestamp NOT NULL, last_modified_time timestamp NOT NULL,
    user_id uuid NOT NULL REFERENCES users(id), issued_by uuid NOT NULL REFERENCES users(id),
    token_hash varchar(64) NOT NULL UNIQUE, expires_at timestamptz NOT NULL, used boolean NOT NULL DEFAULT false
);
CREATE TABLE IF NOT EXISTS apartment_ownership_history (
    id uuid PRIMARY KEY, create_time timestamp NOT NULL, last_modified_time timestamp NOT NULL,
    apartment_id uuid NOT NULL REFERENCES apartments(id), previous_owner_id uuid REFERENCES users(id),
    new_owner_id uuid NOT NULL REFERENCES users(id), changed_by_id uuid NOT NULL REFERENCES users(id)
);
ALTER TABLE payments ADD COLUMN IF NOT EXISTS received_by uuid REFERENCES users(id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_invoice_apartment_period ON invoices(apartment_id, month, year);
CREATE UNIQUE INDEX IF NOT EXISTS uk_payment_transaction ON payments(transaction_id);

-- Hibernate may create an enum CHECK constraint on VARCHAR columns. Discover its actual name
-- in your schema before deployment and include FORMER_OWNER if the relationship check exists.
-- For the conventional Hibernate-generated name:
ALTER TABLE residents DROP CONSTRAINT IF EXISTS residents_relationship_check;
ALTER TABLE residents ADD CONSTRAINT residents_relationship_check CHECK (
    relationship IN ('OWNER','SPOUSE','CHILD','PARENT','RELATIVE','TENANT','FORMER_OWNER')
);
COMMIT;

-- No financial records are deleted, no passwords printed, and no users promoted by this script.
