ALTER TABLE inspections
    ADD COLUMN scheduled_at TIMESTAMPTZ,
    ADD COLUMN instructions TEXT,
    ADD COLUMN review_notes TEXT,
    ADD COLUMN reviewed_by_id BIGINT REFERENCES users(id),
    ADD COLUMN approved_at TIMESTAMPTZ,
    ADD COLUMN closed_at TIMESTAMPTZ;

ALTER TABLE corrective_actions
    ADD COLUMN assigned_officer_id BIGINT REFERENCES users(id),
    ADD COLUMN extension_requested_due_date TIMESTAMPTZ,
    ADD COLUMN extension_request_notes TEXT,
    ADD COLUMN review_notes TEXT;

ALTER TABLE report_images
    ADD COLUMN corrective_action_id BIGINT REFERENCES corrective_actions(id) ON DELETE CASCADE;

UPDATE corrective_actions ca
SET assigned_officer_id = COALESCE(
    (SELECT i.assigned_officer_id FROM inspections i WHERE i.id = ca.inspection_id),
    (SELECT r.assigned_officer_id FROM pollution_reports r WHERE r.id = ca.report_id)
)
WHERE ca.assigned_officer_id IS NULL
  AND (ca.inspection_id IS NOT NULL OR ca.report_id IS NOT NULL);

CREATE INDEX idx_inspections_scheduled_at ON inspections(scheduled_at);
CREATE INDEX idx_inspections_deadline ON inspections(deadline);
CREATE INDEX idx_actions_assigned_officer ON corrective_actions(assigned_officer_id);
CREATE INDEX idx_actions_due_date ON corrective_actions(due_date);
CREATE INDEX idx_report_images_action ON report_images(corrective_action_id);
CREATE INDEX idx_notifications_user_read_created ON notifications(user_id, is_read, created_at DESC);
CREATE INDEX idx_reports_lat_lng ON pollution_reports(latitude, longitude);
