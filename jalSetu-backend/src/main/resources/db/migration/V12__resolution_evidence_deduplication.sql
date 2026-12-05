ALTER TABLE report_images
    ADD COLUMN sha256 VARCHAR(64);

CREATE UNIQUE INDEX uq_report_image_evidence_hash
    ON report_images(report_id, evidence_type, sha256)
    WHERE report_id IS NOT NULL AND sha256 IS NOT NULL;
