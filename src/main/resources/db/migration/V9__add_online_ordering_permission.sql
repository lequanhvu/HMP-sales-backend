-- =============================================================================
-- Migration V9: Thêm quyền tổng ONLINE_ORDERING (Ẩn/hiện chức năng bán hàng trực tuyến)
-- =============================================================================

INSERT INTO permissions (permission_name, api_path, method, module, description, is_deleted, created_at, updated_at)
VALUES (
    'ONLINE_ORDERING',
    '/api/v1/feature/online-ordering',
    'POST',
    'ORDER',
    'Đặt hàng trực tuyến và sử dụng giỏ hàng',
    FALSE,
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP
)
ON CONFLICT (permission_name) DO NOTHING;

-- Gán quyền ONLINE_ORDERING cho ADMIN, MANAGER và CUSTOMER mặc định
-- Admin có thể bật/tắt quyền này cho CUSTOMER bất kỳ lúc nào trong trang Cài đặt -> Quyền hạn
INSERT INTO role_permissions (role_id, permission_id, is_deleted, created_at, updated_at)
SELECT r.role_id, p.permission_id, FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM roles r
JOIN permissions p ON p.permission_name = 'ONLINE_ORDERING'
WHERE r.role_code IN ('ADMIN', 'MANAGER', 'CUSTOMER')
  AND r.is_deleted = FALSE
  AND p.is_deleted = FALSE
ON CONFLICT (role_id, permission_id) DO NOTHING;
