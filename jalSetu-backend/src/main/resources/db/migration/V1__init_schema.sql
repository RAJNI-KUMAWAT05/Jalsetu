-- JalSetu AI - Initial PostgreSQL + PostGIS Schema
CREATE EXTENSION IF NOT EXISTS postgis;

-- 1. Roles
CREATE TABLE roles (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(50) NOT NULL UNIQUE,
    description VARCHAR(255)
);

-- 2. Users
CREATE TABLE users (
    id BIGSERIAL PRIMARY KEY,
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(180) NOT NULL UNIQUE,
    phone VARCHAR(30),
    password_hash VARCHAR(255) NOT NULL,
    role_id BIGINT NOT NULL REFERENCES roles(id),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_users_email ON users(email);
CREATE INDEX idx_users_role ON users(role_id);

-- Security helper tables: invalidated JWTs & password reset tokens
CREATE TABLE invalidated_tokens (
    id BIGSERIAL PRIMARY KEY,
    token_id VARCHAR(120) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_invalidated_tokens_expires ON invalidated_tokens(expires_at);

CREATE TABLE password_reset_tokens (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token VARCHAR(120) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    used BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 3. WaterBodies
CREATE TABLE water_bodies (
    id BIGSERIAL PRIMARY KEY,
    code VARCHAR(40) NOT NULL UNIQUE,
    name VARCHAR(150) NOT NULL,
    type VARCHAR(40) NOT NULL,
    latitude DOUBLE PRECISION NOT NULL,
    longitude DOUBLE PRECISION NOT NULL,
    location geometry(Point, 4326),
    boundary_note VARCHAR(255),
    is_illustrative BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_water_bodies_location ON water_bodies USING GIST(location);

-- 4. PollutionReports
CREATE TABLE pollution_reports (
    id BIGSERIAL PRIMARY KEY,
    report_code VARCHAR(30) NOT NULL UNIQUE,
    reporter_id BIGINT NOT NULL REFERENCES users(id),
    water_body_id BIGINT REFERENCES water_bodies(id),
    category VARCHAR(50) NOT NULL,
    severity VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
    status VARCHAR(40) NOT NULL DEFAULT 'SUBMITTED',
    description TEXT NOT NULL,
    location_text VARCHAR(255) NOT NULL,
    latitude DOUBLE PRECISION NOT NULL,
    longitude DOUBLE PRECISION NOT NULL,
    location geometry(Point, 4326),
    assigned_officer_id BIGINT REFERENCES users(id),
    rejection_reason VARCHAR(500),
    is_illustrative BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_reports_status ON pollution_reports(status);
CREATE INDEX idx_reports_category ON pollution_reports(category);
CREATE INDEX idx_reports_reporter ON pollution_reports(reporter_id);
CREATE INDEX idx_reports_officer ON pollution_reports(assigned_officer_id);
CREATE INDEX idx_reports_water_body ON pollution_reports(water_body_id);
CREATE INDEX idx_reports_location ON pollution_reports USING GIST(location);

-- 5. Inspections
CREATE TABLE inspections (
    id BIGSERIAL PRIMARY KEY,
    inspection_code VARCHAR(30) NOT NULL UNIQUE,
    report_id BIGINT REFERENCES pollution_reports(id),
    water_body_id BIGINT REFERENCES water_bodies(id),
    assigned_officer_id BIGINT NOT NULL REFERENCES users(id),
    created_by_id BIGINT NOT NULL REFERENCES users(id),
    priority VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
    status VARCHAR(30) NOT NULL DEFAULT 'ASSIGNED',
    deadline TIMESTAMPTZ,
    findings TEXT,
    recommended_action TEXT,
    latitude DOUBLE PRECISION,
    longitude DOUBLE PRECISION,
    location geometry(Point, 4326),
    completed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_inspections_officer ON inspections(assigned_officer_id);
CREATE INDEX idx_inspections_status ON inspections(status);
CREATE INDEX idx_inspections_report ON inspections(report_id);
CREATE INDEX idx_inspections_location ON inspections USING GIST(location);

-- 6. ReportImages (supports report photos & inspection evidence)
CREATE TABLE report_images (
    id BIGSERIAL PRIMARY KEY,
    report_id BIGINT REFERENCES pollution_reports(id) ON DELETE CASCADE,
    inspection_id BIGINT REFERENCES inspections(id) ON DELETE CASCADE,
    file_name VARCHAR(255) NOT NULL,
    original_file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(100) NOT NULL,
    file_size BIGINT NOT NULL,
    storage_path VARCHAR(500) NOT NULL,
    uploaded_by_id BIGINT NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_report_images_report ON report_images(report_id);
CREATE INDEX idx_report_images_inspection ON report_images(inspection_id);

-- 7. DataSources
CREATE TABLE data_sources (
    id BIGSERIAL PRIMARY KEY,
    code VARCHAR(40) NOT NULL UNIQUE,
    name VARCHAR(150) NOT NULL,
    source_type VARCHAR(40) NOT NULL,
    organization VARCHAR(150),
    description VARCHAR(500),
    is_verified BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 8. WaterQualityReadings
CREATE TABLE water_quality_readings (
    id BIGSERIAL PRIMARY KEY,
    sample_code VARCHAR(40) NOT NULL UNIQUE,
    water_body_id BIGINT NOT NULL REFERENCES water_bodies(id),
    data_source_id BIGINT NOT NULL REFERENCES data_sources(id),
    recorded_by_id BIGINT REFERENCES users(id),
    sampling_location VARCHAR(200) NOT NULL,
    latitude DOUBLE PRECISION NOT NULL,
    longitude DOUBLE PRECISION NOT NULL,
    location geometry(Point, 4326),
    sampled_at TIMESTAMPTZ NOT NULL,
    is_simulated BOOLEAN NOT NULL DEFAULT TRUE,
    is_verified BOOLEAN NOT NULL DEFAULT FALSE,
    notes VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_wq_readings_wb ON water_quality_readings(water_body_id);
CREATE INDEX idx_wq_readings_sampled_at ON water_quality_readings(sampled_at DESC);
CREATE INDEX idx_wq_readings_location ON water_quality_readings USING GIST(location);

-- 9. WaterQualityMeasurements
CREATE TABLE water_quality_measurements (
    id BIGSERIAL PRIMARY KEY,
    reading_id BIGINT NOT NULL REFERENCES water_quality_readings(id) ON DELETE CASCADE,
    parameter VARCHAR(40) NOT NULL,
    measurement_value DOUBLE PRECISION NOT NULL,
    unit VARCHAR(30) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'WITHIN_RANGE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_wq_measurements_reading ON water_quality_measurements(reading_id);
CREATE INDEX idx_wq_measurements_param ON water_quality_measurements(parameter);

-- 10. Hotspots
CREATE TABLE hotspots (
    id BIGSERIAL PRIMARY KEY,
    hotspot_code VARCHAR(30) NOT NULL UNIQUE,
    water_body_id BIGINT REFERENCES water_bodies(id),
    name VARCHAR(180) NOT NULL,
    latitude DOUBLE PRECISION NOT NULL,
    longitude DOUBLE PRECISION NOT NULL,
    location geometry(Point, 4326),
    priority_score DOUBLE PRECISION NOT NULL,
    risk_category VARCHAR(20) NOT NULL,
    report_count INT NOT NULL DEFAULT 0,
    contributing_factors TEXT NOT NULL,
    suggested_action VARCHAR(500) NOT NULL,
    last_reported_at TIMESTAMPTZ,
    is_illustrative BOOLEAN NOT NULL DEFAULT TRUE,
    calculated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_hotspots_score ON hotspots(priority_score DESC);
CREATE INDEX idx_hotspots_location ON hotspots USING GIST(location);

-- 11. CorrectiveActions
CREATE TABLE corrective_actions (
    id BIGSERIAL PRIMARY KEY,
    action_code VARCHAR(30) NOT NULL UNIQUE,
    report_id BIGINT REFERENCES pollution_reports(id),
    inspection_id BIGINT REFERENCES inspections(id),
    created_by_id BIGINT NOT NULL REFERENCES users(id),
    approved_by_id BIGINT REFERENCES users(id),
    title VARCHAR(200) NOT NULL,
    description TEXT NOT NULL,
    responsible_team VARCHAR(150) NOT NULL,
    priority VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    due_date TIMESTAMPTZ,
    completion_notes TEXT,
    completed_at TIMESTAMPTZ,
    approved_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_actions_status ON corrective_actions(status);
CREATE INDEX idx_actions_report ON corrective_actions(report_id);

-- 12. StatusHistory
CREATE TABLE status_history (
    id BIGSERIAL PRIMARY KEY,
    entity_type VARCHAR(40) NOT NULL,
    entity_id BIGINT NOT NULL,
    from_status VARCHAR(40),
    to_status VARCHAR(40) NOT NULL,
    changed_by_id BIGINT REFERENCES users(id),
    remarks VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_status_history_entity ON status_history(entity_type, entity_id);

-- 13. Notifications
CREATE TABLE notifications (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title VARCHAR(180) NOT NULL,
    message VARCHAR(500) NOT NULL,
    type VARCHAR(50) NOT NULL,
    reference_type VARCHAR(40),
    reference_id BIGINT,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_notifications_user_read ON notifications(user_id, is_read);

-- PostGIS trigger function to keep geometry(Point, 4326) synchronized with lat/lng
CREATE OR REPLACE FUNCTION sync_point_geometry()
RETURNS TRIGGER AS $$
BEGIN
    IF NEW.latitude IS NOT NULL AND NEW.longitude IS NOT NULL THEN
        NEW.location := ST_SetSRID(ST_MakePoint(NEW.longitude, NEW.latitude), 4326);
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_water_bodies_geom BEFORE INSERT OR UPDATE ON water_bodies FOR EACH ROW EXECUTE FUNCTION sync_point_geometry();
CREATE TRIGGER trg_reports_geom BEFORE INSERT OR UPDATE ON pollution_reports FOR EACH ROW EXECUTE FUNCTION sync_point_geometry();
CREATE TRIGGER trg_inspections_geom BEFORE INSERT OR UPDATE ON inspections FOR EACH ROW EXECUTE FUNCTION sync_point_geometry();
CREATE TRIGGER trg_wq_readings_geom BEFORE INSERT OR UPDATE ON water_quality_readings FOR EACH ROW EXECUTE FUNCTION sync_point_geometry();
CREATE TRIGGER trg_hotspots_geom BEFORE INSERT OR UPDATE ON hotspots FOR EACH ROW EXECUTE FUNCTION sync_point_geometry();
