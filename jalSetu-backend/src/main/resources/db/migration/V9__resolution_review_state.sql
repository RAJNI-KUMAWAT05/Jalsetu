ALTER TABLE pollution_reports
    ADD COLUMN resolution_review_status VARCHAR(30),
    ADD COLUMN resolution_review_notes TEXT;

UPDATE pollution_reports
SET resolution_review_status = CASE
    WHEN resolved_at IS NOT NULL THEN 'APPROVED'
    WHEN resolution_requested_at IS NOT NULL THEN 'REQUESTED'
    ELSE NULL
END
WHERE resolved_at IS NOT NULL OR resolution_requested_at IS NOT NULL;
