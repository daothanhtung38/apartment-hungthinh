-- EXPLAIN on 10,001 synthetic devices found a full scan + top-N sort for the default page.
-- This ordering matches PagedSearchService (create_time DESC, id ASC).
CREATE INDEX IF NOT EXISTS idx_device_created_id ON devices(create_time DESC,id ASC);
