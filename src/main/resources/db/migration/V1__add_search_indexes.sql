-- ==============================================================================
-- V1: Bổ sung B-Tree & GIN Trigram Indexes cho tìm kiếm Sản phẩm và Người dùng
-- ==============================================================================

CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- 1. Indexes cho bảng products
DO $$
BEGIN
    IF to_regclass('public.products') IS NOT NULL THEN
        -- B-Tree: tối ưu lọc sản phẩm theo trạng thái xóa, status và danh mục
        CREATE INDEX IF NOT EXISTS idx_products_deleted_status_category
            ON products (is_deleted, status, category_id);

        -- B-Tree: tối ưu lọc sản phẩm theo thương hiệu
        CREATE INDEX IF NOT EXISTS idx_products_brand_id
            ON products (brand_id);

        -- GIN Trigram: tối ưu tìm kiếm LIKE '%...%' không dấu theo tên sản phẩm
        CREATE INDEX IF NOT EXISTS idx_products_name_unaccent_trgm
            ON products USING gin (product_name_unaccent gin_trgm_ops)
            WHERE is_deleted = false;
    END IF;
END $$;

-- 2. Indexes cho bảng users
DO $$
BEGIN
    IF to_regclass('public.users') IS NOT NULL THEN
        -- B-Tree: tối ưu lọc người dùng theo trạng thái xóa, status và vai trò
        CREATE INDEX IF NOT EXISTS idx_users_deleted_status_role
            ON users (is_deleted, status, role_id);

        -- B-Tree: tối ưu sắp xếp danh sách người dùng mới nhất lên đầu
        CREATE INDEX IF NOT EXISTS idx_users_created_at
            ON users (created_at DESC)
            WHERE is_deleted = false;

        -- GIN Trigram: tối ưu tìm kiếm tổng hợp theo tên không dấu, email và SĐT
        CREATE INDEX IF NOT EXISTS idx_users_fullname_unaccent_trgm
            ON users USING gin (full_name_unaccent gin_trgm_ops)
            WHERE is_deleted = false;

        CREATE INDEX IF NOT EXISTS idx_users_email_lower_trgm
            ON users USING gin (LOWER(email) gin_trgm_ops)
            WHERE is_deleted = false;

        CREATE INDEX IF NOT EXISTS idx_users_phone_trgm
            ON users USING gin (phone gin_trgm_ops)
            WHERE is_deleted = false;
    END IF;
END $$;
