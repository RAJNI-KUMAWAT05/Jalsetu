ALTER TABLE cleanup_contributions
    ADD COLUMN assigned_officer_id BIGINT REFERENCES users(id),
    ADD COLUMN reviewed_at TIMESTAMPTZ;

CREATE INDEX idx_cleanup_assigned_status_created
    ON cleanup_contributions(assigned_officer_id, status, created_at DESC);

ALTER TABLE water_quality_readings
    ADD COLUMN provenance VARCHAR(30) NOT NULL DEFAULT 'SIMULATED',
    ADD COLUMN verified_by_id BIGINT REFERENCES users(id),
    ADD COLUMN verified_at TIMESTAMPTZ;

UPDATE water_quality_readings r
SET provenance = CASE
    WHEN r.is_simulated THEN 'SIMULATED'
    WHEN ds.source_type = 'AUTHORITY_VERIFIED' AND ds.is_verified THEN 'OFFICIALLY_SOURCED'
    ELSE 'FIELD_VERIFIED'
END
FROM data_sources ds
WHERE ds.id = r.data_source_id;

ALTER TABLE water_quality_readings
    ADD CONSTRAINT chk_water_quality_provenance
    CHECK (provenance IN ('SIMULATED','CITIZEN_REPORTED','FIELD_VERIFIED','OFFICIALLY_SOURCED'));
