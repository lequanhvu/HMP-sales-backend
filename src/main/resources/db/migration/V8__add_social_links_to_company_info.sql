-- =============================================================================
-- Migration V8: Bổ sung 2 mục Facebook và Zalo vào bảng company_info
-- =============================================================================

INSERT INTO company_info (name, description, update_date, value)
VALUES
    ('Facebook', 'Đường dẫn trang Facebook chính thức', CURRENT_TIMESTAMP, 'https://www.facebook.com/vinh.lexuan.984786'),
    ('Zalo', 'Đường dẫn hoặc số Zalo liên hệ chính thức', CURRENT_TIMESTAMP, 'https://zalo.me')
ON CONFLICT (name) DO NOTHING;
