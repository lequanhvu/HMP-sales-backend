CREATE TABLE IF NOT EXISTS notification_platforms (
    platform_id BIGSERIAL PRIMARY KEY,
    code VARCHAR(30) NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL,
    description TEXT,
    enabled BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

INSERT INTO notification_platforms (code, name, description, enabled)
VALUES
    ('SMS', 'Tin nhắn SMS', 'Gửi thông báo và mã xác thực OTP qua cổng tin nhắn eSMS.', FALSE),
    ('ZALO', 'Zalo ZNS', 'Gửi thông báo đơn hàng qua Zalo Notification Service (ưu tiên trước SMS).', FALSE),
    ('EMAIL', 'Email', 'Gửi thông báo đơn hàng qua Email (SendGrid) độc lập với Zalo và SMS.', TRUE)
ON CONFLICT (code) DO NOTHING;
