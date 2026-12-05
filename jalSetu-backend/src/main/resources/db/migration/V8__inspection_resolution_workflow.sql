ALTER TABLE inspections
    ADD COLUMN started_at TIMESTAMPTZ,
    ADD COLUMN inspection_at TIMESTAMPTZ,
    ADD COLUMN observed_severity VARCHAR(20),
    ADD COLUMN additional_observations TEXT,
    ADD COLUMN corrective_action_required BOOLEAN,
    ADD COLUMN resolution_justification TEXT;

ALTER TABLE pollution_reports
    ADD COLUMN resolution_summary TEXT,
    ADD COLUMN resolution_requested_at TIMESTAMPTZ,
    ADD COLUMN resolution_requested_by_id BIGINT REFERENCES users(id),
    ADD COLUMN resolved_at TIMESTAMPTZ,
    ADD COLUMN resolved_by_id BIGINT REFERENCES users(id);

CREATE INDEX idx_inspections_report_created ON inspections(report_id, created_at DESC);
CREATE INDEX idx_actions_inspection_status ON corrective_actions(inspection_id, status);

ALTER TABLE corrective_actions
    ADD COLUMN work_location_confirmed BOOLEAN NOT NULL DEFAULT FALSE;
