CREATE TABLE cleanup_contributions (
    id BIGSERIAL PRIMARY KEY,
    citizen_id BIGINT NOT NULL REFERENCES users(id),
    reviewed_by_id BIGINT REFERENCES users(id),
    description VARCHAR(2000) NOT NULL,
    location_text VARCHAR(255) NOT NULL,
    latitude DOUBLE PRECISION NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude DOUBLE PRECISION NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','APPROVED','REJECTED')),
    review_notes VARCHAR(1000),
    credits_awarded INTEGER NOT NULL DEFAULT 0 CHECK (credits_awarded >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_cleanup_citizen_created ON cleanup_contributions(citizen_id, created_at DESC);
CREATE INDEX idx_cleanup_status_created ON cleanup_contributions(status, created_at DESC);

CREATE TABLE cleanup_evidence (
    id BIGSERIAL PRIMARY KEY,
    contribution_id BIGINT NOT NULL REFERENCES cleanup_contributions(id) ON DELETE CASCADE,
    uploaded_by_id BIGINT NOT NULL REFERENCES users(id),
    stage VARCHAR(20) NOT NULL CHECK (stage IN ('BEFORE','AFTER','VIDEO')),
    file_name VARCHAR(255) NOT NULL UNIQUE,
    original_file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(100) NOT NULL,
    file_size BIGINT NOT NULL CHECK (file_size > 0),
    storage_path VARCHAR(500) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_cleanup_evidence_contribution ON cleanup_evidence(contribution_id, created_at);

CREATE TABLE reward_transactions (
    id BIGSERIAL PRIMARY KEY,
    citizen_id BIGINT NOT NULL REFERENCES users(id),
    contribution_id BIGINT NOT NULL UNIQUE REFERENCES cleanup_contributions(id),
    credits INTEGER NOT NULL CHECK (credits > 0),
    description VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_rewards_citizen_created ON reward_transactions(citizen_id, created_at DESC);
