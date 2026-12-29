ALTER TABLE apartments ADD COLUMN IF NOT EXISTS building_block_id uuid;
ALTER TABLE devices ADD COLUMN IF NOT EXISTS building_block_id uuid;
ALTER TABLE maintenances ADD COLUMN IF NOT EXISTS allocated_block_id uuid;
ALTER TABLE maintenances ADD CONSTRAINT fk_maintenance_block FOREIGN KEY (allocated_block_id) REFERENCES building_blocks(id);
ALTER TABLE notification_recipients ADD COLUMN IF NOT EXISTS read_at timestamp(6);
ALTER TABLE building_blocks ADD CONSTRAINT fk_block_building FOREIGN KEY (building_id) REFERENCES buildings(id);
ALTER TABLE apartments ADD CONSTRAINT fk_apartment_block FOREIGN KEY (building_block_id) REFERENCES building_blocks(id);
ALTER TABLE devices ADD CONSTRAINT fk_device_block FOREIGN KEY (building_block_id) REFERENCES building_blocks(id);
ALTER TABLE amenity_bookings ADD CONSTRAINT fk_booking_amenity FOREIGN KEY (amenity_id) REFERENCES amenities(id);
ALTER TABLE amenity_bookings ADD CONSTRAINT fk_booking_user FOREIGN KEY (user_id) REFERENCES users(id);
ALTER TABLE amenity_bookings ADD CONSTRAINT fk_booking_apartment FOREIGN KEY (apartment_id) REFERENCES apartments(id);
ALTER TABLE amenity_slots ADD CONSTRAINT fk_slot_booking FOREIGN KEY (booking_id) REFERENCES amenity_bookings(id);
ALTER TABLE amenity_slots ADD CONSTRAINT fk_slot_amenity FOREIGN KEY (amenity_id) REFERENCES amenities(id);
ALTER TABLE meter_readings ADD CONSTRAINT fk_reading_apartment FOREIGN KEY (apartment_id) REFERENCES apartments(id);
ALTER TABLE feedback_comments ADD CONSTRAINT fk_comment_feedback FOREIGN KEY (feedback_id) REFERENCES feedbacks(id);
ALTER TABLE feedback_attachments ADD CONSTRAINT fk_attachment_feedback FOREIGN KEY (feedback_id) REFERENCES feedbacks(id);
ALTER TABLE feedback_policies ADD CONSTRAINT fk_policy_feedback FOREIGN KEY (feedback_id) REFERENCES feedbacks(id);
CREATE INDEX IF NOT EXISTS idx_payment_invoice ON payments(invoice_id);
CREATE INDEX IF NOT EXISTS idx_feedback_author_date ON feedbacks(resident_id,create_time);
CREATE INDEX IF NOT EXISTS idx_feedback_handler_status ON feedbacks(assigned_to,status);
CREATE INDEX IF NOT EXISTS idx_notification_delivered_read ON notification_recipients(resident_id,read_at);
CREATE INDEX IF NOT EXISTS idx_event_start_public ON events(start_time,is_public);
CREATE INDEX IF NOT EXISTS idx_booking_expiry ON amenity_bookings(status,expires_at);
CREATE INDEX IF NOT EXISTS idx_booking_user_date ON amenity_bookings(user_id,starts_at);
CREATE INDEX IF NOT EXISTS idx_meter_period ON meter_readings(period,apartment_id);
ALTER TABLE amenity_bookings ADD CONSTRAINT ck_booking_interval CHECK (ends_at > starts_at AND ends_at <= starts_at + interval '4 hours');
ALTER TABLE meter_readings ADD CONSTRAINT ck_meter_values CHECK (current_value >= previous_value AND previous_value >= 0);
ALTER TABLE utility_tariffs ADD CONSTRAINT ck_tariff_price CHECK (unit_price >= 0);
-- Upgrade the enum check on an adopted database to include reconciliation states.
DO $$ DECLARE item record; BEGIN
 FOR item IN SELECT conname FROM pg_constraint WHERE conrelid='sepay_webhook_events'::regclass AND contype='c' AND pg_get_constraintdef(oid) LIKE '%status%' LOOP
   EXECUTE format('ALTER TABLE sepay_webhook_events DROP CONSTRAINT %I',item.conname);
 END LOOP;
END $$;
ALTER TABLE sepay_webhook_events ADD CONSTRAINT ck_sepay_status CHECK (status IN ('RECEIVED','APPLIED','IGNORED','REVIEW','RECONCILED','REJECTED'));
