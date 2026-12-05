ALTER TABLE report_images
    ADD COLUMN evidence_type VARCHAR(30) NOT NULL DEFAULT 'REPORT';

UPDATE report_images
SET evidence_type = 'INSPECTION'
WHERE inspection_id IS NOT NULL;

UPDATE report_images
SET evidence_type = 'CORRECTIVE_ACTION'
WHERE corrective_action_id IS NOT NULL;
