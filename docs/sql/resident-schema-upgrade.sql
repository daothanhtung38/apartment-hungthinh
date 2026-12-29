-- PostgreSQL: align Resident.fullName with the existing canonical full_name column.
-- Run once against the intended schema before restarting the updated application.
-- Safe to rerun. Existing rows and the legacy fullname column are preserved.
BEGIN;
SET LOCAL lock_timeout = '10s';
LOCK TABLE residents IN ACCESS EXCLUSIVE MODE;

DO $$
DECLARE
    has_canonical boolean;
    has_legacy boolean;
BEGIN
    SELECT EXISTS (SELECT 1 FROM information_schema.columns
        WHERE table_schema = current_schema() AND table_name = 'residents' AND column_name = 'full_name')
        INTO has_canonical;
    SELECT EXISTS (SELECT 1 FROM information_schema.columns
        WHERE table_schema = current_schema() AND table_name = 'residents' AND column_name = 'fullname')
        INTO has_legacy;

    IF NOT has_canonical AND NOT has_legacy THEN
        RAISE EXCEPTION 'No resident name column found; no schema changes applied';
    ELSIF NOT has_canonical THEN
        ALTER TABLE residents RENAME COLUMN fullname TO full_name;
    ELSIF has_legacy THEN
        -- Do not silently overwrite historical names when both columns differ.
        IF EXISTS (SELECT 1 FROM residents
            WHERE NULLIF(btrim(full_name), '') IS NOT NULL
              AND NULLIF(btrim(fullname), '') IS NOT NULL
              AND full_name IS DISTINCT FROM fullname) THEN
            RAISE EXCEPTION 'Resident name columns contain conflicting values; reconcile before migrating';
        END IF;
        UPDATE residents SET full_name = fullname
            WHERE NULLIF(btrim(full_name), '') IS NULL AND fullname IS NOT NULL;
        ALTER TABLE residents ALTER COLUMN fullname DROP NOT NULL;
    END IF;

    IF EXISTS (SELECT 1 FROM residents WHERE NULLIF(btrim(full_name), '') IS NULL) THEN
        RAISE EXCEPTION 'Residents have missing names; no schema changes applied';
    END IF;
    ALTER TABLE residents ALTER COLUMN full_name SET NOT NULL;
END $$;

-- Keep the relationship check aligned with RelationshipType, including transfers.
ALTER TABLE residents DROP CONSTRAINT IF EXISTS residents_relationship_check;
ALTER TABLE residents ADD CONSTRAINT residents_relationship_check CHECK (
    relationship IN ('OWNER', 'SPOUSE', 'CHILD', 'PARENT', 'RELATIVE', 'TENANT', 'FORMER_OWNER')
);
COMMIT;
