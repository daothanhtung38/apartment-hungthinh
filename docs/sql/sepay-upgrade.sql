-- Run against the application database before deploying with ddl-auto=validate/none.
BEGIN;
ALTER TABLE invoices ADD COLUMN IF NOT EXISTS sepay_payment_code varchar(18);
CREATE UNIQUE INDEX IF NOT EXISTS uk_invoice_sepay_payment_code ON invoices (sepay_payment_code);

CREATE TABLE IF NOT EXISTS sepay_webhook_events (
    id uuid PRIMARY KEY,
    create_time timestamp NOT NULL,
    last_modified_time timestamp NOT NULL,
    provider_transaction_id bigint NOT NULL UNIQUE CHECK (provider_transaction_id > 0),
    bank_gateway varchar(100) NOT NULL,
    account_number varchar(100) NOT NULL,
    sub_account varchar(100),
    transfer_type varchar(3) NOT NULL CHECK (transfer_type IN ('in', 'out')),
    transfer_amount numeric(15,2) NOT NULL CHECK (transfer_amount > 0),
    transfer_content varchar(4000),
    reference_code varchar(100),
    invoice_id uuid REFERENCES invoices(id),
    status varchar(20) NOT NULL CHECK (status IN ('RECEIVED', 'APPLIED', 'IGNORED', 'REVIEW')),
    reason varchar(300)
);
CREATE INDEX IF NOT EXISTS idx_sepay_event_status_created ON sepay_webhook_events (status, create_time);
COMMIT;
