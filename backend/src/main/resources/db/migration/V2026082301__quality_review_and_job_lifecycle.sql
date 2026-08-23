-- P5-4 quality review and durable async-job schema.
-- Timestamp version avoids taking V4 while the two already-committed V3 migrations
-- are being reconciled by the team.

ALTER TABLE participants
    ADD COLUMN IF NOT EXISTS upload_capability_hash VARCHAR(64);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_participants_upload_capability_hash'
          AND conrelid = 'participants'::regclass
    ) THEN
        ALTER TABLE participants
            ADD CONSTRAINT ck_participants_upload_capability_hash
            CHECK (
                upload_capability_hash IS NULL
                OR upload_capability_hash ~ '^[0-9a-f]{64}$'
            );
    END IF;
END $$;

CREATE TABLE IF NOT EXISTS clip_upload_reservations (
    id UUID PRIMARY KEY,
    participant_id BIGINT NOT NULL REFERENCES participants(id) ON DELETE CASCADE,
    session_id BIGINT NOT NULL REFERENCES recording_sessions(id) ON DELETE CASCADE,
    sign_id BIGINT NOT NULL,
    video_r2_key VARCHAR(512) UNIQUE,
    landmark_r2_key VARCHAR(512) UNIQUE,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    consumed_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_clip_upload_reservation_expiry CHECK (expires_at > created_at),
    CONSTRAINT ck_clip_upload_reservation_key_present
        CHECK (video_r2_key IS NOT NULL OR landmark_r2_key IS NOT NULL)
);

CREATE INDEX IF NOT EXISTS idx_clip_upload_reservations_available
    ON clip_upload_reservations (participant_id, session_id, sign_id, expires_at)
    WHERE consumed_at IS NULL;

ALTER TABLE clips
    ADD COLUMN IF NOT EXISTS quality_status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    ADD COLUMN IF NOT EXISTS quality_metrics JSONB,
    ADD COLUMN IF NOT EXISTS reviewed_by VARCHAR(255),
    ADD COLUMN IF NOT EXISTS reviewed_at TIMESTAMP WITH TIME ZONE;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_clips_quality_status'
          AND conrelid = 'clips'::regclass
    ) THEN
        ALTER TABLE clips
            ADD CONSTRAINT ck_clips_quality_status
            CHECK (quality_status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'NEEDS_REVIEW'));
    END IF;
END $$;

ALTER TABLE processing_jobs
    ADD COLUMN IF NOT EXISTS error_code VARCHAR(64),
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP WITH TIME ZONE;

UPDATE processing_jobs
SET updated_at = COALESCE(updated_at, created_at, CURRENT_TIMESTAMP)
WHERE updated_at IS NULL;

ALTER TABLE processing_jobs
    ALTER COLUMN updated_at SET DEFAULT CURRENT_TIMESTAMP,
    ALTER COLUMN updated_at SET NOT NULL;

-- The committed foundation used BIGSERIAL while Spec 011 requires UUID. Preserve
-- every existing job row, replace only the internal identifier, and keep clip_id
-- BIGINT because the P3 collection contract owns clips.id as BIGSERIAL.
DO $$
DECLARE
    current_id_type TEXT;
BEGIN
    SELECT data_type
    INTO current_id_type
    FROM information_schema.columns
    WHERE table_schema = current_schema()
      AND table_name = 'processing_jobs'
      AND column_name = 'id';

    IF current_id_type = 'bigint' THEN
        ALTER TABLE processing_jobs ADD COLUMN IF NOT EXISTS job_uuid UUID;
        UPDATE processing_jobs SET job_uuid = gen_random_uuid() WHERE job_uuid IS NULL;
        ALTER TABLE processing_jobs ALTER COLUMN job_uuid SET NOT NULL;
        ALTER TABLE processing_jobs DROP CONSTRAINT IF EXISTS processing_jobs_pkey;
        ALTER TABLE processing_jobs DROP COLUMN id;
        ALTER TABLE processing_jobs RENAME COLUMN job_uuid TO id;
        ALTER TABLE processing_jobs ADD CONSTRAINT processing_jobs_pkey PRIMARY KEY (id);
    END IF;
END $$;

ALTER TABLE processing_jobs ALTER COLUMN id SET DEFAULT gen_random_uuid();

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'fk_processing_jobs_clip'
          AND conrelid = 'processing_jobs'::regclass
    ) THEN
        ALTER TABLE processing_jobs
            ADD CONSTRAINT fk_processing_jobs_clip
            FOREIGN KEY (clip_id) REFERENCES clips(id) ON DELETE CASCADE;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_processing_jobs_status'
          AND conrelid = 'processing_jobs'::regclass
    ) THEN
        ALTER TABLE processing_jobs
            ADD CONSTRAINT ck_processing_jobs_status
            CHECK (status IN ('PENDING', 'RUNNING', 'COMPLETED', 'FAILED'));
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_processing_jobs_attempts'
          AND conrelid = 'processing_jobs'::regclass
    ) THEN
        ALTER TABLE processing_jobs
            ADD CONSTRAINT ck_processing_jobs_attempts CHECK (attempts BETWEEN 0 AND 3);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uq_processing_jobs_clip_active
    ON processing_jobs (clip_id)
    WHERE status IN ('PENDING', 'RUNNING');

CREATE INDEX IF NOT EXISTS idx_processing_jobs_recovery
    ON processing_jobs (status, updated_at, created_at);
