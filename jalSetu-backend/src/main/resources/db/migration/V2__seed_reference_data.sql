-- JalSetu AI - Initial role and reference data

-- Roles
INSERT INTO roles (name, description) VALUES
('ADMIN', 'Environmental authority / system administrator'),
('CITIZEN', 'Community member submitting lake pollution observations'),
('FIELD_OFFICER', 'Field inspection officer verifying reports and recording findings');

-- Bhopal Waterbodies (Illustrative coordinates for map display)
INSERT INTO water_bodies (code, name, type, latitude, longitude, boundary_note, is_illustrative) VALUES
('WB-UPPER', 'Upper Lake (Bhojtal)', 'LAKE', 23.2599, 77.3621, 'Illustrative center point for Upper Lake', TRUE),
('WB-LOWER', 'Lower Lake (Chhota Talab)', 'LAKE', 23.2466, 77.4173, 'Illustrative center point for Lower Lake', TRUE),
('WB-SHAHPURA', 'Shahpura Lake', 'LAKE', 23.2324, 77.4026, 'Illustrative center point for Shahpura Lake', TRUE),
('WB-KALIYASOT', 'Kaliyasot Reservoir', 'RESERVOIR', 23.2142, 77.4341, 'Illustrative center point for Kaliyasot Reservoir', TRUE),
('WB-MOTIA', 'Motia Talab', 'POND', 23.2665, 77.3921, 'Illustrative center point for Motia Talab', TRUE),
('WB-SIDDIQUE', 'Siddique Hassan Talab', 'POND', 23.2681, 77.3965, 'Illustrative center point for Siddique Hassan Talab', TRUE),
('WB-MUNSHI', 'Munshi Hussain Khan Talab', 'POND', 23.2642, 77.3992, 'Illustrative center point for Munshi Hussain Khan Talab', TRUE),
('WB-SARANGPANI', 'Sarangpani Lake', 'LAKE', 23.2371, 77.4562, 'Illustrative center point for Sarangpani Lake', TRUE);

-- Data Sources
INSERT INTO data_sources (code, name, source_type, organization, description, is_verified) VALUES
('SIMULATED_SAMPLE', 'Simulated Monitoring Feed', 'SIMULATED', 'Example Dataset', 'Illustrative sample readings; not verified measurements', FALSE),
('FIELD_TEAM', 'Field Officer Sampling Kit', 'FIELD_SENSOR', 'Bhopal Lake Cell', 'Portable multi-parameter water quality measurements recorded during field inspections', TRUE),
('MPPCB_LAB', 'MPPCB Accredited Lab', 'AUTHORITY_VERIFIED', 'Madhya Pradesh Pollution Control Board', 'Laboratory-verified environmental water quality analysis', TRUE);
