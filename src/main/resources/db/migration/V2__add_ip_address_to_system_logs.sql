-- ==============================================================================
-- V2: Bổ sung cột ip_address (IPv4/IPv6) cho bảng system_logs
-- ==============================================================================

DO $$
BEGIN
    IF to_regclass('public.system_logs') IS NOT NULL THEN
        ALTER TABLE system_logs
            ADD COLUMN IF NOT EXISTS ip_address VARCHAR(45);
    END IF;
END $$;
