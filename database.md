# Database Design — PostgreSQL

## 1. Design principles

PostgreSQL is the authoritative persistence layer for all durable business data.

Redis is not a replacement for PostgreSQL. It is reserved for temporary state, TTL data (OTP, active access tokens), rate limiting, and optional cache. Orders are persisted and processed directly in PostgreSQL.

Historical order data must remain stable when mutable master data changes.

## 2. Entity relationship overview

```text
User
 ├──< Role
 │        │
 │        └──< RolePermission >── Permission
 │
 ├──< CustomerAddress
 ├──< RefreshToken
 ├──< Order
 ├──< Notification
 └──< SystemLog

Category
 └──< Category (parent-child)
      
Category
 └──< Product
       ├──< ProductType
       ├──< ProductImage
       ├──< ProductVariant ──< ProductPrice >── Unit
                     └──< ProductColor >── Color

Brand ──< Product

User ──< Cart ──< CartItem >── Product
CartItem ──< ProductVariant
CartItem ──< Color
CartItem ──< Unit

Product ──< OrderItem >── Order
Order ──< OrderStatusHistory
Product ──< FeaturedProduct

SystemSetting
```

## 3. Table: Role

| Column | PostgreSQL | Null | Notes |
|---|---|---:|---|
| RoleID | INT IDENTITY | No | PK |
| RoleCode | VARCHAR(30) | No | `ADMIN`, `MANAGER`, `CUSTOMER` |
| RoleName | NVARCHAR(100) | No | Display name |
| Description | NVARCHAR(500) | Yes | Optional |
| IsDeleted | BOOLEAN | No | Default false; soft delete flag |

Unique constraint on `RoleCode`.

## 4. Table: User

Purpose: all application identities.

| Column | PostgreSQL | Null | Notes |
|---|---|---:|---|
| UserID | BIGINT IDENTITY | No | PK |
| FullName | NVARCHAR(150) | No | Display name |
| FullNameUnaccent | VARCHAR(150) | Yes | Normalized lowercase unaccented name for accent-insensitive search |
| Email | NVARCHAR(255) | No | Unique for application account |
| Phone | VARCHAR(100) | Yes | Customer contact; suffixed with UUID on soft delete |
| PasswordHash | NVARCHAR(255) | Yes | Null for Google-authenticated Customer |
| AuthProvider | VARCHAR(30) | No | `GOOGLE`, `LOCAL` |
| ProviderSubject | NVARCHAR(255) | Yes | Stable Google subject/identity key; suffixed with UUID on soft delete |
| Status | VARCHAR(20) | No | `ACTIVE`, `LOCKED` |
| CreatedAt | DATETIME2 | No | Default current UTC/application time policy |
| UpdatedAt | DATETIME2 | No | Updated timestamp |
| RoleID | INT | No | FK |
| IsDeleted | BOOLEAN | No | Default false; soft delete flag |

Recommended uniqueness:
- `Email` unique.
- `(AuthProvider, ProviderSubject)` unique when ProviderSubject is not null.

Soft delete rule:
- Prior to setting `IsDeleted = true`, the system generates a random UUID and appends `_<UUID>` to `Email`, `Phone` (if present), and `ProviderSubject` (if present), then persists the record before marking `IsDeleted = true` and `Status = LOCKED`. This frees the unique constraints and allows a customer to register or authenticate again with the original email or phone number without database conflicts.

Customer forgot-password/change-password endpoints are not part of this project for Google accounts.

Access tokens are JWTs and are stored only in Redis while active. Refresh tokens are stored durably in PostgreSQL and rotated.

## 5. Table: Permission

Permission-driven authorization allows Admin to expose product prices later without changing application code.

Recommended permissions include:

```text
PRODUCT_PRICE_VIEW
PRODUCT_VIEW
PRODUCT_CREATE
PRODUCT_UPDATE
PRODUCT_LOCK
PRODUCT_CATEGORY_CREATE
PRODUCT_CATEGORY_UPDATE
PRODUCT_CATEGORY_DELETE
ORDER_CREATE
ORDER_VIEW_OWN
ORDER_CANCEL_OWN
ORDER_CONFIRM_OWN
ORDER_VIEW_ALL
ORDER_CALCULATE
ORDER_CANCEL_ANY
ORDER_STATUS_UPDATE
CUSTOMER_VIEW_ALL
USER_VIEW_ALL
USER_LOCK
USER_UNLOCK
USER_DELETE
MANAGER_CREATE
SYSTEM_LOG_VIEW
SYSTEM_SETTING_UPDATE
ROLE_PERMISSION_VIEW
ROLE_PERMISSION_UPDATE
BRAND_VIEW_ALL
BRAND_CREATE
BRAND_UPDATE
BRAND_DELETE
UNIT_VIEW_ALL
UNIT_CREATE
UNIT_UPDATE
UNIT_DELETE
COLOR_VIEW_ALL
COLOR_CREATE
COLOR_UPDATE
COLOR_DELETE
```

The exact permission catalog can grow, but each permission should represent an actual server-side authorization decision.

| Column | PostgreSQL | Null | Notes |
|---|---|---:|---|
| PermissionID | INT IDENTITY | No | PK |
| PermissionName | NVARCHAR(150) | No | Display name |
| Api_path | NVARCHAR(255) | No | e.g. /api/v1/users |
| Method | VARCHAR(10) | NOT NULL | GET, POST, PUT, DELETE |
| Module | VARCHAR(100) | NOT NULL | e.g. USER, COMPANY, ROLE |
| Created_at | DATETIME2 | NOT NULL, DEFAULT CURRENT_DATETIME | |
| Updated_at | DATETIME2 | NULLABLE, ON UPDATE CURRENT_DATETIME | |
| Description | NVARCHAR(500) | Yes | Optional |
| IsDeleted | BOOLEAN | No | Default false; soft delete flag |

## 6. Table: RolePermission

| Column | PostgreSQL | Null | Notes |
|---|---|---:|---|
| RoleID | INT | No | FK Role |
| PermissionID | INT | No | FK Permission |
| IsDeleted | BOOLEAN | No | Default false; soft delete flag |

PK: `(RoleID, PermissionID)`.

Admin changes to this table should be audited in SystemLog.

## 7. Table: Category

This is a self-referencing tree.

| Column | PostgreSQL | Null | Notes |
|---|---|---:|---|
| CategoryID | BIGINT IDENTITY | No | PK |
| ParentCategoryID | BIGINT | Yes | FK Category.CategoryID; null = root |
| CategoryName | NVARCHAR(150) | No | Name |
| CategoryNameUnaccent | VARCHAR(150) | Yes | Normalized lowercase unaccented name for accent-insensitive search |
| Status | VARCHAR(20) | No | `ACTIVE`, `INACTIVE` |
| CreatedBy | BIGINT | No | FK User |
| CreatedAt | DATETIME2 | No | Created timestamp |
| UpdatedAt | DATETIME2 | No | Updated timestamp |
| IsDeleted | BOOLEAN | No | Default false; soft delete flag |

Rules:
- Root category has null ParentCategoryID.
- A category cannot be its own parent.
- Application logic must prevent cycles when moving categories.
- Soft-delete policy:
  - Soft delete is supported (`IsDeleted = true`).
  - If the category contains child categories or products: The system requires user confirmation by returning a warning with counts of impacted child categories and products. When confirmed (`force=true`), the system performs a cascade soft delete on the entire sub-tree.
  - Reject deletion (409 Conflict) if any product within the sub-tree belongs to an active, incomplete order (status other than `COMPLETED` or `CANCELLED`).

## 8. Table: Brand

Admin-configurable brand/manufacturer.

| Column | PostgreSQL | Null | Notes |
|---|---|---:|---|
| BrandID | BIGINT IDENTITY | No | PK |
| BrandName | NVARCHAR(150) | No | Unique |
| BrandNameUnaccent | VARCHAR(150) | Yes | Normalized lowercase unaccented name for accent-insensitive search |
| Status | VARCHAR(20) | No | `ACTIVE`, `INACTIVE` / `LOCKED` |
| CreatedAt | DATETIME2 | No | |
| UpdatedAt | DATETIME2 | No | |
| IsDeleted | BOOLEAN | No | Default false; soft delete flag |

Rules:
- Unique `BrandName`.
- Admin manages full CRUD (Create, Read/Filter, Update, Lock/Unlock, Soft Delete).
- Cannot delete if referenced by existing active products.

## 9. Table: Unit

Admin-configurable selling unit.

| Column | PostgreSQL | Null | Notes |
|---|---|---:|---|
| UnitID | BIGINT IDENTITY | No | PK |
| UnitName | NVARCHAR(50) | No | `m`, `cái`, `tấm`, etc. |
| UnitNameUnaccent | VARCHAR(50) | Yes | Normalized lowercase unaccented name for accent-insensitive search |
| Status | VARCHAR(20) | No | `ACTIVE`, `INACTIVE` / `LOCKED` |
| CreatedAt | DATETIME2 | No | |
| UpdatedAt | DATETIME2 | No | |
| IsDeleted | BOOLEAN | No | Default false; soft delete flag |

Rules:
- Unique `UnitName`.
- Admin manages full CRUD (Create, Read/Filter, Update, Lock/Unlock, Soft Delete).
- Cannot delete if referenced by existing active product prices.

## 10. Table: Product

| Column | PostgreSQL | Null | Notes |
|---|---|---:|---|
| ProductID | BIGINT IDENTITY | No | PK |
| CategoryID | BIGINT | No | FK Category |
| BrandID | BIGINT | Yes | FK Brand |
| ProductTypeID | BIGINT | Yes | FK ProductType (`product_type_id`, default UNKNOWN) |
| ProductName | NVARCHAR(250) | No | Product name |
| ProductNameUnaccent | VARCHAR(250) | Yes | Normalized lowercase unaccented name for accent-insensitive search |
| Description | NVARCHAR(MAX) | Yes | Product description |
| Status | VARCHAR(20) | No | `ACTIVE`, `INACTIVE` |
| CreatedBy | BIGINT | No | FK User |
| CreatedAt | DATETIME2 | No | |
| UpdatedAt | DATETIME2 | No | |
| IsDeleted | BOOLEAN | No | Default false; soft delete flag |

`INACTIVE` means the product is locked/unavailable for new orders.

Soft-delete policy:
- Soft delete is supported (`IsDeleted = true`) even if the product was referenced in completed (`COMPLETED`) or cancelled (`CANCELLED`) historical orders, as historical orders preserve immutable snapshots.
- Reject deletion (409 Conflict) ONLY WHEN the product is currently part of an incomplete order (status: `PENDING`, `CONFIRMED`, `PROCESSING`, `SHIPPING`).
- Soft deleting a product automatically marks its associated variants (`ProductVariant`) and images (`ProductImage`) as `IsDeleted = true`.

## 11. Table: ProductImage

Requirement: one primary image and up to 10 secondary images.

| Column | PostgreSQL | Null | Notes |
|---|---|---:|---|
| ProductImageID | BIGINT IDENTITY | No | PK |
| ProductID | BIGINT | No | FK Product |
| ImageUrl | NVARCHAR(1000) | No | Cloud/object storage URL |
| IsPrimary | BOOLEAN | No | Exactly one primary for a completed product |
| DisplayOrder | INT | No | Ordering |
| CreatedAt | DATETIME2 | No | |
| IsDeleted | BOOLEAN | No | Default false; soft delete flag |

Application/service rules:
- Maximum 11 total images per Product in V1.
- Maximum one primary image.
- Enforce one-primary invariant transactionally/application-side; if supported by the chosen schema strategy, add a filtered unique index for `IsPrimary = 1`.

## 12. Table: Color

Admin-configurable manufacturing color.

| Column | PostgreSQL | Null | Notes |
|---|---|---:|---|
| ColorID | BIGINT IDENTITY | No | PK |
| ColorName | NVARCHAR(100) | No | Manufacturing color (Unique) |
| ColorNameUnaccent | VARCHAR(100) | Yes | Normalized lowercase unaccented name for accent-insensitive search |
| ImageURL | NVARCHAR(500) | Yes | Color swatch / sample preview image URL |
| Status | VARCHAR(20) | No | `ACTIVE`, `INACTIVE` / `LOCKED` |
| CreatedAt | DATETIME2 | No | |
| UpdatedAt | DATETIME2 | No | |
| IsDeleted | BOOLEAN | No | Default false; soft delete flag |

Rules:
- Unique `ColorName`.
- Admin manages full CRUD (Create, Read/Filter, Update, Lock/Unlock, Soft Delete).
- Cannot delete if referenced by existing product variants.

## 13. Table: ProductVariant

The requirements state that products, especially manufacturing products, can have multiple variants. V1 explicitly needs manufacturing attributes such as type, color and thickness.

| Column | PostgreSQL | Null | Notes |
|---|---|---:|---|
| VariantID | BIGINT IDENTITY | No | PK |
| ProductID | BIGINT | No | FK Product |
| VariantCode | VARCHAR(80) | Yes | Internal/business code if needed |
| VariantName | NVARCHAR(150) | No | Human-readable variant |
| TypeValue | NVARCHAR(100) | Yes | Manufacturing type |
| Thickness | DECIMAL(10,3) | Yes | mm; exact precision/range TBD |
| Width | DECIMAL(10,3) | Yes | mm hoặc m; Khổ rộng (chiều rộng tôn) |
| VariantPrice | DECIMAL(19,4) | Yes | Variant-level price when applicable |
| Status | VARCHAR(20) | No | `ACTIVE`, `INACTIVE` |
| CreatedAt | DATETIME2 | No | |
| UpdatedAt | DATETIME2 | No | |
| IsDeleted | BOOLEAN | No | Default false; soft delete flag |

Important: `Size/Length` supplied by the customer during a manufacturing order is not stored as a static variant attribute. It belongs to the OrderItem snapshot.

## 14. Table: ProductPrice

| Column | PostgreSQL | Null | Notes |
|---|---|---:|---|
| VariantID | INT | No | FK ProductVariant |
| UnitID | INT | No | FK Unit |
| Price | INT | No | Price of product by variant |
| IsDeleted | BOOLEAN | No | Default false; soft delete flag |

PK: `(VariantID, UnitID)`.

## 15. Table: ProductColor

| Column | PostgreSQL | Null | Notes |
|---|---|---:|---|
| VariantID | INT | No | FK ProductVariant |
| ColorID | INT | No | FK Color |
| IsDeleted | BOOLEAN | No | Default false; soft delete flag |

PK: `(VariantID, ColorID)`.

## 16. Table: CustomerAddress

Saved addresses selectable during ordering.

| Column | PostgreSQL | Null | Notes |
|---|---|---:|---|
| AddressID | BIGINT IDENTITY | No | PK |
| CustomerID | BIGINT | No | FK User |
| AddressLine | NVARCHAR(500) | No | Full address |
| Province | VARCHAR(100) | Yes | Tỉnh / Thành phố trực thuộc trung ương |
| District | VARCHAR(100) | Yes | Quận / Huyện / Thị xã / Thành phố thuộc tỉnh |
| Ward | VARCHAR(100) | Yes | Xã / Phường / Thị trấn |
| Latitude | NUMERIC(10,8) | Yes | GPS latitude pinned on map |
| Longitude | NUMERIC(11,8) | Yes | GPS longitude pinned on map |
| IsDefault | BOOLEAN | No | Default selection |
| Status | VARCHAR(20) | No | `ACTIVE`, `INACTIVE` |
| CreatedAt | DATETIME2 | No | |
| UpdatedAt | DATETIME2 | No | |
| IsDeleted | BOOLEAN | No | Default false; soft delete flag |

Customer may save multiple addresses. Keep order delivery information separate from mutable address records.

## 17. Table: RefreshToken

Refresh tokens are durable authentication-session records. The plaintext refresh token is returned only to the client at issuance time; PostgreSQL stores a cryptographic hash for lookup/revocation.

| Column | PostgreSQL | Null | Notes |
|---|---|---:|---|
| RefreshTokenID | BIGINT IDENTITY | No | PK |
| UserID | BIGINT | No | FK User |
| TokenFamilyID | UNIQUEIDENTIFIER | No | Token-rotation family/session |
| TokenHash | VARBINARY(32) | No | SHA-256 hash of the opaque refresh token |
| AccessTokenJti | UNIQUEIDENTIFIER | No | JTI of the currently linked access token |
| ExpiresAt | DATETIME2 | No | |
| IsRevoked | BOOLEAN | DEFAULT False | Set the token is revoked/rotated |
| CreatedAt | DATETIME2 | No | |
| IsDeleted | BOOLEAN | No | Default false; soft delete flag |

Rules:
- Only one active use of a refresh token is allowed.
- On successful refresh, the old token is revoked/consumed and a new row is created.
- The new row belongs to the same `TokenFamilyID`.
- A reused/replayed revoked token may trigger revocation of the whole token family according to the final security policy.
- Do not store plaintext refresh-token values in PostgreSQL.
- Keep refresh-token records even after rotation until the retention/cleanup policy permits deletion.

## 18. Table: Orders

Avoid the SQL keyword `Order` as an unquoted physical table name if the project convention considers it reserved/confusing. Recommended physical name: `Orders`.

| Column | PostgreSQL | Null | Notes |
|---|---|---:|---|
| OrderID | BIGINT IDENTITY | No | PK |
| CustomerID | BIGINT | No | FK User |
| Status | VARCHAR(30) | No | `PENDING`, `CONFIRMED`, `PROCESSING`, `SHIPPING`, `COMPLETED`, `CANCELLED` |
| DeliveryMethod | VARCHAR(20) | No | Default `SHIPPING` (`SHIPPING`: giao tận nơi trong bán kính; `PICKUP`: khách tự bốc tôn tại xưởng) |
| DeliveryLatitude | NUMERIC(10,8) | Yes | Pinned delivery latitude for `SHIPPING` orders |
| DeliveryLongitude | NUMERIC(11,8) | Yes | Pinned delivery longitude for `SHIPPING` orders |
| DeliveryDistanceKm | NUMERIC(6,2) | Yes | Calculated geodesic distance from store in kilometers |
| TotalAmount | BIGINT | Yes | Null until price calculation is complete when applicable |
| SubtotalAmount | BIGINT | Yes | Total before order-level discount; sum of OrderItem TotalPrice |
| DiscountAmount | BIGINT | No | Default 0; whole-order discount |
| ReceiverName | NVARCHAR(150) | No | Historical snapshot |
| ReceiverPhone | VARCHAR(20) | No | Historical snapshot |
| ShippingAddress | NVARCHAR(1000) | No | Historical snapshot |
| Note | NVARCHAR(1000) | Yes | Customer note |
| NoteForDiscount | NVARCHAR(1000) | Yes | Manager note when calculating/discounting |
| CancellationReason | NVARCHAR(500) | Yes | Optional for every role |
| CancelledBy | BIGINT | Yes | FK User |
| CancelledAt | DATETIME2 | Yes | |
| CalculatedBy | BIGINT | Yes | FK User; typically Manager |
| CalculatedAt | DATETIME2 | Yes | |
| ConfirmedAt | DATETIME2 | Yes | |
| CompletedAt | DATETIME2 | No | Only if IsCompleted = true|
| CreatedAt | DATETIME2 | No | |
| UpdatedAt | DATETIME2 | No | |
| IsDeleted | BOOLEAN | No | Default false; soft delete flag |

The order is the durable business record. Orders are persisted and managed directly in PostgreSQL without an external Redis order queue.

## 19. Table: OrderItem

| Column | PostgreSQL | Null | Notes |
|---|---|---:|---|
| OrderItemID | BIGINT IDENTITY | No | PK |
| OrderID | BIGINT | No | FK Orders |
| ProductID | BIGINT | No | FK Product |
| VariantID | BIGINT | Yes | FK ProductVariant |
| UnitID | BIGINT | Yes | FK Unit |
| Quantity | DECIMAL(18,4) | No | For future unit flexibility; integer-only enforcement may be business-specific |
| Size | DECIMAL(18,4) | Yes | Customer-entered length/size/multiplier (m, m2, kg) |
| Dimensions | NVARCHAR(MAX) | Yes | Complex shape / bent profile specifications (e.g. 15x20x15cm, mép 1.5cm) |
| UnitPrice | INT | Yes | Price snapshot after Manager calculation |
| DiscountAmount | BIGINT | No | Default 0; line item discount |
| TotalPrice | BIGINT | Yes | Calculated line total |
| ColorSnapshot | NVARCHAR(100) | Yes | Preserve customer-selected color |
| ProductNameSnapshot | NVARCHAR(250) | No | Protect order history from product rename |
| VariantNameSnapshot | NVARCHAR(150) | Yes | Protect order history from variant rename |
| UnitNameSnapshot | NVARCHAR(50) | Yes | Protect unit display history |
| IsDeleted | BOOLEAN | No | Default false; soft delete flag |

For current size-based manufacturing calculation:

```text
TotalPrice = UnitPrice × Size × Quantity
```
Note:
For production categories, the size will be null; in this case, the calculation formula will be: 
TotalPrice = UnitPrice × Size × Quantity

Store the calculation result so later master-price changes do not alter completed/historical orders.

## 20. Table: OrderStatusHistory

| Column | PostgreSQL | Null | Notes |
|---|---|---:|---|
| HistoryID | BIGINT IDENTITY | No | PK |
| OrderID | BIGINT | No | FK Orders |
| FromStatus | VARCHAR(30) | Yes | Null for first state |
| ToStatus | VARCHAR(30) | No | New state |
| ChangedBy | BIGINT | No | FK User |
| Reason | NVARCHAR(500) | Yes | Optional |
| CreatedAt | DATETIME2 | No | |
| IsDeleted | BOOLEAN | No | Default false; soft delete flag |

Every status transition must be recorded.

## 21. Table: Notification

For in-website notification history.

| Column | PostgreSQL | Null | Notes |
|---|---|---:|---|
| NotificationID | BIGINT IDENTITY | No | PK |
| UserID | BIGINT | No | Recipient |
| Type | VARCHAR(50) | No | `ORDER_CREATED`, `ORDER_CONFIRMED`, `ORDER_PROCESSING`, `ORDER_SHIPPING`, `ORDER_COMPLETED`, `ORDER_CANCELLED` |
| Title | NVARCHAR(250) | No | |
| Message | NVARCHAR(MAX) | No | |
| RelatedEntityType | VARCHAR(50) | Yes | e.g. `ORDER` |
| RelatedEntityID | BIGINT | Yes | e.g. OrderID |
| IsRead | BOOLEAN | No | Default False |
| CreatedAt | DATETIME2 | No | |
| ReadAt | DATETIME2 | Yes | |
| IsDeleted | BOOLEAN | No | Default false; soft delete flag |

Zalo/email delivery should not require duplicating the notification content into separate durable business tables unless a provider audit requirement appears.

## 22. Table: SystemLog

Audit trail for administrative and important business actions.

| Column | PostgreSQL | Null | Notes |
|---|---|---:|---|
| SystemLogID | BIGINT IDENTITY | No | PK |
| UserID | BIGINT | Yes | Actor |
| Action | VARCHAR(100) | No | Machine-readable action |
| EntityType | VARCHAR(50) | Yes | Entity affected |
| EntityID | BIGINT | Yes | Entity ID |
| EntityCode | VARCHAR(100) | Yes | Display code (e.g. `#DH105`, `#SP100`) |
| Description | NVARCHAR(MAX) | Yes | Human-readable explanation |
| OldValue | NVARCHAR(MAX) | Yes | Before state / JSON-like text |
| NewValue | NVARCHAR(MAX) | Yes | After state / JSON-like text |
| IpAddress | VARCHAR(45) | Yes | Client IPv4/IPv6 address (`null` for system tasks) |
| DeviceInfo | VARCHAR(150) | Yes | Parsed browser/OS string (e.g. `Chrome 131 trên Windows 10`) |
| UserAgent | VARCHAR(512) | Yes | Raw HTTP User-Agent header |
| HttpMethod | VARCHAR(16) | Yes | HTTP method (`GET`, `POST`, `PUT`, `PATCH`, `DELETE`) |
| Endpoint | VARCHAR(255) | Yes | API path invoked |
| Status | VARCHAR(20) | No | Execution status (`SUCCESS` / `FAILED`), default `SUCCESS` |
| ErrorMessage | VARCHAR(500) | Yes | Error reason when `Status = FAILED` |
| CreatedAt | DATETIME2 | No | |
| IsDeleted | BOOLEAN | No | Default false; soft delete flag |

Never store passwords, JWTs, OTP values, OAuth tokens, or other secrets in OldValue/NewValue.

## 23. Table: SystemSetting

Admin-configurable parameters.

| Column | PostgreSQL | Null | Notes |
|---|---|---:|---|
| SettingID | INT IDENTITY | No | PK |
| SettingKey | VARCHAR(100) | No | Unique key |
| SettingValue | NVARCHAR(1000) | No | Serialized value |
| DataType | VARCHAR(30) | No | `INT`, `BOOLEAN`, `DECIMAL`, `STRING`, etc. |
| Description | NVARCHAR(500) | Yes | |
| UpdatedBy | BIGINT | Yes | FK User |
| UpdatedAt | DATETIME2 | No | |
| IsDeleted | BOOLEAN | No | Default false; soft delete flag |

Initial settings can include:

```text
ORDER_CUSTOMER_CANCELLATION_WINDOW_MINUTES
ORDER_UNDO_CANCEL_WINDOW_MINUTES
```

Additional settings should be added only when an explicit requirement exists.

## 24. Table: FeaturedProduct

Purpose: Curated showcase products displayed prominently on the homepage and promotional sliders/grids.

| Column | PostgreSQL | Null | Notes |
|---|---|---:|---|
| FeaturedID | BIGINT IDENTITY | No | PK (`featured_id`) |
| ProductID | BIGINT | No | FK Product (`product_id`) |
| DisplayOrder | INT | No | Priority sort order (ascending, default 0) |
| Status | VARCHAR(20) | No | `ACTIVE`, `INACTIVE` (default `ACTIVE`) |
| CreatedBy | BIGINT | Yes | FK User (`created_by`) |
| CreatedAt | DATETIME2 | No | Timestamp of creation |
| UpdatedAt | DATETIME2 | Yes | Timestamp of latest update |
| IsDeleted | BOOLEAN | No | Default false; soft delete flag |

Application/service rules:
- Only products with `Status = ACTIVE` and `IsDeleted = false` can be added to featured products.
- Each product can only appear at most once in active/non-deleted featured products (`existsByProductIdAndIsDeletedFalse`).
- When a `Product` is soft deleted, any associated `FeaturedProduct` record is automatically cascade soft deleted (`is_deleted = true`).
- Display ordering: sorted by `DisplayOrder ASC`, followed by `CreatedAt DESC`.
- Price visibility inside responses adheres dynamically to `PRODUCT_PRICE_VIEW` authorization.

## 25. Table: ProductType

Purpose: Internal technical product classification to control which parameter fields appear on the ordering interface.

| Column | PostgreSQL | Null | Notes |
|---|---|---:|---|
| ProductTypeID | BIGINT IDENTITY | No | PK (`product_type_id`) |
| Code | VARCHAR(50) | No | Unique type code: `ROOFING_SHEET`, `GUTTER`, `GABLE_FLASHING`, `RIDGE_CAP`, `RETAIL`, `UNKNOWN` |
| Name | NVARCHAR(150) | No | Vietnamese display name |
| Note | NVARCHAR(MAX) | Yes | Parameter formula / guide description |
| CreatedAt | DATETIME2 | No | Creation timestamp |
| UpdatedAt | DATETIME2 | Yes | Update timestamp |

Rules:
- Static master data; managed internally via Repository/Service, no external CRUD controller.
- Embedded into `ProductResponse` to inform client UI rendering.

## 26. Table: Cart

Purpose: Persistent customer shopping cart (1 User <-> 1 Cart).

| Column | PostgreSQL | Null | Notes |
|---|---|---:|---|
| CartID | BIGINT IDENTITY | No | PK (`cart_id`) |
| UserID | BIGINT | No | FK User (`user_id`), UNIQUE |
| CreatedAt | DATETIME2 | No | Timestamp |
| UpdatedAt | DATETIME2 | Yes | Timestamp |

## 27. Table: CartItem

Purpose: Line items inside a customer's persistent shopping cart.

| Column | PostgreSQL | Null | Notes |
|---|---|---:|---|
| CartItemID | BIGINT IDENTITY | No | PK (`cart_item_id`) |
| CartID | BIGINT | No | FK Cart (`cart_id`) |
| ProductID | BIGINT | No | FK Product (`product_id`) |
| VariantID | BIGINT | Yes | FK ProductVariant (`variant_id`) |
| ColorID | BIGINT | Yes | FK Color (`color_id`) |
| UnitID | BIGINT | Yes | FK Unit (`unit_id`) |
| Size | DECIMAL(18,4) | Yes | Size/length/quantity multiplier |
| Dimensions | NVARCHAR(MAX) | Yes | Detailed geometry / custom bent specifications |
| Quantity | DECIMAL(18,4) | No | Item quantity |
| CreatedAt | DATETIME2 | No | Timestamp |
| UpdatedAt | DATETIME2 | Yes | Timestamp |

Rules:
- Deduplication: When adding an item with identical `(product_id, variant_id, color_id, unit_id, size, dimensions)`, merge by adding `quantity` instead of creating duplicate row.
- Ordering: Always ordered by `updated_at DESC`.
- Retention: Items remain in Cart after order placement (for easy re-ordering), not auto-deleted.

## 28. Relationships

```text
Role 1---N User
Role 1---N RolePermission N---1 Permission

User 1---N CustomerAddress
User 1---N RefreshToken
User 1---N Order
User 1---N Notification
User 1---N SystemLog
User 1---N FeaturedProduct
User 1---1 Cart
Cart 1---N CartItem

ProductType 1---N Product
Category 1---N Category
Category 1---N Product
Brand 1---N Product
Product 1---N ProductVariant
Unit 1---N ProductPrice N---1 ProductVariant 
Color 1---N ProductColor N---1 ProductVariant
Product 1---N ProductImage
Product 1---N FeaturedProduct
Product 1---N CartItem

Order 1---N OrderItem
Product 1---N OrderItem
ProductVariant 1---N OrderItem
Order 1---N OrderStatusHistory
```

## 29. Key indexes

Recommended starting indexes:

```text
User:            UX_User_Email
User:            UX_User_Provider
User:            idx_users_deleted_status_role (is_deleted, status, role_id)
User:            idx_users_created_at (created_at DESC) WHERE is_deleted = false
User:            idx_users_fullname_unaccent_trgm (GIN pg_trgm on full_name_unaccent) WHERE is_deleted = false
User:            idx_users_email_lower_trgm (GIN pg_trgm on LOWER(email)) WHERE is_deleted = false
User:            idx_users_phone_trgm (GIN pg_trgm on phone) WHERE is_deleted = false
RefreshToken:    UX_RefreshToken_Hash
RefreshToken:    IX_RefreshToken_User_ExpiresAt
RefreshToken:    IX_RefreshToken_Family
Category:        IX_Category_Parent_Status
Product:         idx_products_deleted_status_category (is_deleted, status, category_id)
Product:         idx_products_brand_id (brand_id)
Product:         idx_products_name_unaccent_trgm (GIN pg_trgm on product_name_unaccent) WHERE is_deleted = false
Variant:         IX_ProductVariant_Product_Status
FeaturedProduct: IX_FeaturedProduct_Status_Order (status, is_deleted, display_order, created_at)
FeaturedProduct: UX_FeaturedProduct_Product (product_id, is_deleted)
Order:           IX_Order_Customer_CreatedAt
Order:           IX_Order_Status_CreatedAt
OrderItem:       IX_OrderItem_Order
History:         IX_OrderStatusHistory_Order_CreatedAt
Notification:    IX_Notification_User_IsRead_CreatedAt
SystemLog:       IX_SystemLog_User_CreatedAt
SystemLog:       IX_SystemLog_Entity
Setting:         UX_SystemSetting_Key
```

Exact index strategy should be confirmed from query plans after implementation rather than creating every possible index upfront.

## 27. Delete/update policy

- Soft delete: all durable tables include IsDeleted (BOOLEAN, default false) for soft-deletion without breaking foreign key references or audit history.
- Product: prefer status change over physical delete when referenced.
- Category: do not delete a non-empty category without a defined child/product migration policy.
- FeaturedProduct: soft-deleted on removal (IsDeleted = true) and automatically cascade soft-deleted when its parent Product is soft-deleted.
- User: Admin can soft-delete a user by setting `IsDeleted = true`. Physical deletion is never performed. Historical order records remain intact and readable. Active access tokens (Redis) and all refresh tokens (PostgreSQL) for the deleted user are revoked at deletion time.
- Order: never hard-delete ordinary business orders from normal admin flows.
- OrderItem snapshots protect historical information.

## 28. Redis data design

Redis keys should be namespaced.

Examples:

```text
auth:access:{jti}
auth:otp:phone:{phone}
notification:queue:v1
cache:product:{productId}
```

### Access tokens

The issued JWT access token is stored in Redis while active.

Example:

```text
Key:   auth:access:{jti}
Value: <JWT access token>
TTL:   access-token expiration - current time
```

The API authentication path validates the JWT and then checks this Redis key. Missing/expired Redis state means the access token is rejected even if its JWT signature is otherwise valid.

When the access token is refreshed or the user logs out, its Redis entry is removed/revoked.

### OTP

OTP should have a short TTL. Exact TTL is configed by Admin.

---

## 29. Customer Debt Tables (PostgreSQL)

### `customer_debts` (`CustomerDebt`)
- `debt_id` (`BIGINT`, PK, Identity)
- `order_id` (`BIGINT`, NOT NULL, UNIQUE, FK -> `orders(order_id)`) — quan hệ 1:0..1 với đơn hàng.
- `user_id` (`BIGINT`, NOT NULL, FK -> `users(user_id)`) — khách hàng sở hữu công nợ.
- `original_amount` (`BIGINT`, NOT NULL, >= 0) — số tiền nợ gốc ban đầu (VNĐ).
- `paid_amount` (`BIGINT`, NOT NULL, DEFAULT 0, >= 0, <= `original_amount`) — tổng số tiền đã thanh toán (VNĐ).
- `remaining_amount` (`BIGINT`, NOT NULL, >= 0, = `original_amount - paid_amount`) — số tiền còn nợ (VNĐ).
- `is_completed` (`BOOLEAN`, NOT NULL, DEFAULT FALSE) — trạng thái tất toán.
- `created_by` (`BIGINT`, FK -> `users(user_id)`), `created_at` (`TIMESTAMPTZ`), `updated_at` (`TIMESTAMPTZ`), `complete_at` (`TIMESTAMPTZ`, NULL khi chưa tất toán), `is_deleted` (`BOOLEAN`, DEFAULT FALSE).

### `debt_payments` (`DebtPayment`)
- `payment_id` (`BIGINT`, PK, Identity)
- `debt_id` (`BIGINT`, NOT NULL, FK -> `customer_debts(debt_id)`)
- `amount` (`BIGINT`, NOT NULL, > 0) — số tiền thanh toán (VNĐ).
- `payment_date` (`TIMESTAMPTZ`, NOT NULL, DEFAULT NOW())
- `payment_method` (`VARCHAR(30)`) — enum `CASH` | `BANK_TRANSFER`.
- `note` (`VARCHAR(255)`)
- `image_evidence` (`VARCHAR(500)`) — URL ảnh chứng từ trên Cloudflare R2.
- `created_by` (`BIGINT`, FK -> `users(user_id)`), `is_deleted` (`BOOLEAN`, DEFAULT FALSE).

---

## 30. Personalization & Product Popularity Tables (PostgreSQL, Flyway `V6`)

### `user_product_search_history` (`UserProductSearchHistory`)
- `search_history_id` (`BIGINT`, PK, Identity)
- `user_id` (`BIGINT`, NOT NULL, FK -> `users(user_id)`) — người dùng đã đăng nhập.
- `product_id` (`BIGINT`, NOT NULL, FK -> `products(product_id)`) — sản phẩm được click từ kết quả/gợi ý tìm kiếm.
- `last_keyword` (`VARCHAR(250)`, NULL) — từ khóa tìm kiếm gần nhất dẫn tới sản phẩm.
- `search_count` (`INTEGER`, NOT NULL, DEFAULT 1) — số lần tìm kiếm sản phẩm này.
- `last_searched_at` (`TIMESTAMPTZ`, NOT NULL, DEFAULT NOW()) — thời điểm tìm kiếm gần nhất (index `idx_upsh_user_recent`).
- `created_at` (`TIMESTAMPTZ`, NOT NULL, DEFAULT NOW()).
- Ràng buộc duy nhất: `UNIQUE (user_id, product_id)` (`uq_upsh_user_product`).

### `product_stats` (`ProductStats`)
- `product_id` (`BIGINT`, PK, FK -> `products(product_id)`) — quan hệ 1:1 với sản phẩm.
- `order_count` (`BIGINT`, NOT NULL, DEFAULT 0) — tổng số đơn hàng hợp lệ (không tính `CANCELLED`, `is_deleted = false`).
- `total_quantity` (`NUMERIC(18, 4)`, NOT NULL, DEFAULT 0) — tổng số lượng đã đặt hợp lệ.
- `last_ordered_at` (`TIMESTAMPTZ`, NULL) — lần đặt mua gần nhất.
- `updated_at` (`TIMESTAMPTZ`, NOT NULL, DEFAULT NOW()).
- Index: `idx_product_stats_popularity (order_count DESC, last_ordered_at DESC)`.



---

## 31. Company Information Table (PostgreSQL, Flyway `V7`)

### `company_info` (`CompanyInfo`)
- `id` (`BIGINT`, PK, Identity)
- `name` (`VARCHAR(150)`, NOT NULL, UNIQUE) — tên mục thông tin doanh nghiệp (`Số điện thoại`, `Địa chỉ`, `MST`, `Tên doanh nghiệp`, `Email`, `Số đăng kí doanh nghiệp`, `Ngày cấp đăng kí doanh nghiệp`, `Nơi cấp đăng kí doanh nghiệp`).
- `description` (`VARCHAR(500)`, NULL) — mô tả ý nghĩa thông tin.
- `update_date` (`TIMESTAMPTZ`, NOT NULL, DEFAULT NOW()) — thời điểm cập nhật gần nhất.
- `value` (`VARCHAR(1000)`, NOT NULL) — giá trị hiển thị (với `Số điện thoại`, định dạng `sđt1 – sđt2`).
