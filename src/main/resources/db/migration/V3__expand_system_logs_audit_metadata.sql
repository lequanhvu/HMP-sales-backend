-- ==============================================================================
-- V3: Mở rộng bảng system_logs với ngữ cảnh kỹ thuật & thiết bị (Audit Log Spec)
-- ==============================================================================

DO $$
BEGIN
    IF to_regclass('public.system_logs') IS NOT NULL THEN
        ALTER TABLE system_logs
            ADD COLUMN IF NOT EXISTS entity_code VARCHAR(100),
            ADD COLUMN IF NOT EXISTS device_info VARCHAR(150),
            ADD COLUMN IF NOT EXISTS user_agent VARCHAR(512),
            ADD COLUMN IF NOT EXISTS http_method VARCHAR(16),
            ADD COLUMN IF NOT EXISTS endpoint VARCHAR(255),
            ADD COLUMN IF NOT EXISTS status VARCHAR(20) NOT NULL DEFAULT 'SUCCESS',
            ADD COLUMN IF NOT EXISTS error_message VARCHAR(500);

        CREATE INDEX IF NOT EXISTS ix_system_logs_entity_type
            ON system_logs (entity_type);

        CREATE INDEX IF NOT EXISTS ix_system_logs_status
            ON system_logs (status);

        CREATE INDEX IF NOT EXISTS ix_system_logs_created_at
            ON system_logs (created_at DESC);
    END IF;
END $$;
