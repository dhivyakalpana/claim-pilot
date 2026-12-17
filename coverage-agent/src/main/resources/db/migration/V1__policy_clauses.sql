CREATE EXTENSION IF NOT EXISTS vector SCHEMA public;

CREATE TABLE policy_clause (
    id            BIGSERIAL PRIMARY KEY,
    incident_type VARCHAR(40) NOT NULL UNIQUE,
    covered       BOOLEAN NOT NULL,
    max_amount    NUMERIC(14,2) NOT NULL,
    deductible    NUMERIC(14,2) NOT NULL,
    clause_text   TEXT NOT NULL,
    embedding     public.vector(768)
);
CREATE INDEX ix_policy_clause_embedding ON policy_clause USING hnsw (embedding public.vector_cosine_ops);

INSERT INTO policy_clause (incident_type, covered, max_amount, deductible, clause_text) VALUES
('FIRE', true, 100000, 500, 'Section 4.1 Fire: Loss or damage to insured property caused by fire, smoke or explosion is covered up to 100,000 per claim, subject to a 500 deductible.'),
('THEFT', true, 25000, 250, 'Section 4.2 Theft: Loss of insured property through burglary, robbery or theft involving forced entry is covered up to 25,000 per claim, subject to a 250 deductible. A police report is required.'),
('WATER_DAMAGE', true, 30000, 300, 'Section 4.3 Water Damage: Sudden and accidental escape of water from pipes, tanks or appliances, and flood damage, is covered up to 30,000 per claim, subject to a 300 deductible.'),
('COLLISION', true, 40000, 400, 'Section 4.4 Collision: Damage to the insured vehicle from collision with another vehicle or object is covered up to 40,000 per claim, subject to a 400 deductible.'),
('NATURAL_DISASTER', true, 80000, 1000, 'Section 4.5 Natural Disaster: Damage from storm, earthquake, cyclone, lightning or landslide is covered up to 80,000 per claim, subject to a 1,000 deductible.'),
('WEAR_AND_TEAR', false, 0, 0, 'Section 7.1 Exclusion - Wear and Tear: Gradual deterioration, rust, corrosion, ageing or normal wear and tear of property is not covered.'),
('INTENTIONAL_DAMAGE', false, 0, 0, 'Section 7.2 Exclusion - Intentional Acts: Loss or damage deliberately caused by the policyholder or with their consent is not covered.'),
('WAR', false, 0, 0, 'Section 7.3 Exclusion - War: Loss or damage caused by war, invasion, military action or civil commotion is not covered.');
