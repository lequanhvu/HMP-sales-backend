# API Specification — Sales Website

## 1. API conventions

### 1.1 Base URL

```text
/api/v1
```

### 1.2 Transport

- HTTPS only in production.
- JSON is the default request/response format.
- All API responses use the same JSON response envelope.
- The HTTP status code and `statusCode` in the response body must match.

### 1.3 Response message convention

- `message` must always be written in Vietnamese.
- Success examples use Vietnamese messages such as `Thành công`, `Tạo đơn hàng thành công.`, or `Cập nhật sản phẩm thành công.`.
- Failure examples use Vietnamese messages that clearly describe the reason for failure.

### 1.4 Authentication

Protected APIs use JWT Bearer authentication through Spring Security OAuth2 Resource Server:

```http
Authorization: Bearer <access-token>
```

The application additionally checks the JWT `jti` against Redis for server-side access-token state and revocation.

Token storage contract:

```text
Access Token (JWT)
    -> Client: used as Bearer token
    -> Redis: auth:access:{jti}
    -> TTL: same lifetime as JWT expiration

Refresh Token (opaque random value)
    -> Client: HttpOnly + Secure cookie
    -> PostgreSQL: store only TokenHash
    -> Rotation: every successful refresh
```

The refresh token is not accepted as a Bearer token for ordinary business APIs.

### 1.5 Authorization

Authorization is always enforced server-side. Frontend visibility of buttons, menus, or URLs is not a security mechanism.

Examples:

```text
PRODUCT_PRICE_VIEW
PRODUCT_CREATE
PRODUCT_UPDATE
PRODUCT_DELETE
CATEGORY_CREATE
CATEGORY_UPDATE
CATEGORY_DELETE
USER_MANAGE
ROLE_PERMISSION_MANAGE
```

### 1.5 Resource state model

For business resources that support locking:

```text
ACTIVE -> LOCKED
LOCKED -> ACTIVE
```

`LOCK` is reversible through `UNLOCK`.

For business resources that support deletion:

```text
DELETE -> permanently removed
```

Permanent deletion has no restore operation. A deleted resource must be created again from the beginning.

Resources containing audit/security history must not use a destructive delete API unless that policy is explicitly approved. System logs are append-only.

---

## 2. Standard response contract

Every API response must use this structure. Do not add a `success` field.

### 2.1 Success response

```json
{
  "statusCode": 200,
  "data": {},
  "message": "Thành công",
  "timestamp": "20xx-02-28T10:00:00"
}
```

### 2.2 Failure response

```json
{
  "statusCode": 400,
  "data": null,
  "message": "Invalid request.",
  "timestamp": "20xx-02-28T10:00:00"
}
```

For validation errors, details may be placed inside `data`:

```json
{
  "statusCode": 400,
  "data": null,
  "errors": [
      {
        "field": "quantity",
        "message": "Quantity must be greater than 0."
      }
  ],
  "message": "Validation failed.",
  "timestamp": "20xx-02-28T10:00:00"
}
```

### 2.3 Standard status codes

| HTTP status | Meaning |
|---|---|
| 200 | Successful read or successful action with response data |
| 201 | Resource created successfully |
| 400 | Invalid request / validation failure |
| 401 | Missing or invalid authentication |
| 403 | Authenticated but not authorized |
| 404 | Resource not found |
| 409 | Business conflict / invalid current state |
| 500 | Unexpected server error |

---

# 3. Authentication APIs

## 3.1 Google login

```http
POST /api/v1/auth/google
```

Purpose: authenticate a Google identity and issue the application's tokens.

Google authentication is used for both `CUSTOMER` and `MANAGER` accounts. Admin creates/provisions Manager accounts by Google identity; Manager does not use a local password.

The exact Google credential/token payload is `TBD` because it depends on the frontend Google OAuth integration.

### Request example

```json
{
  "credential": "<google-credential-or-id-token>"
}
```

### Success response — 200

Refresh token is returned through `Set-Cookie`, not inside JSON.

```json
{
  "statusCode": 200,
  "data": {
    "accessToken": "<JWT>",
    "refreshToken": "eyJ..."
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

Response header:

```http
Set-Cookie: refresh_token=<opaque-token>; HttpOnly; Secure; SameSite=Lax; Path=/api/v1/auth
```

### Failure response — 401

```json
{
  "statusCode": 401,
  "data": null,
  "message": "Google authentication failed.",
  "timestamp": "2026-10-01T10:00:00"
}
```

---

## 3.2 Refresh access token

```http
POST /api/v1/auth/refresh
```

The refresh token is read from the secure HttpOnly cookie. Do not send the refresh token in the JSON request body.

### Request example

```json
{
  "refreshToken": "eyJ..."
}
```

### Success response — 200

The old refresh token is revoked. A new refresh token is issued through `Set-Cookie` and a new access token is returned in JSON.

```json
{
  "statusCode": 200,
  "data": {
    "accessToken": "eyJ...(new)",
    "refreshToken": "eyJ...(new)"
  },
  "message": "Token refreshed",
  "timestamp": "20xx-02-28T10:15:00"
}
```

Response header:

```http
Set-Cookie: refresh_token=<new-opaque-token>; HttpOnly; Secure; SameSite=Lax; Path=/api/v1/auth
```

### Failure response — 401

```json
{
  "statusCode": 401,
  "data": null,
  "message": "Refresh token is invalid, expired, revoked, or already used.",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Rotation behavior

```text
R1
 ↓ refresh
R1 -> REVOKED
 ↓
create R2
create new Access Token
 ↓
R2 -> PostgreSQL
new Access Token jti -> Redis
```

A replay of an already-consumed refresh token must be rejected. The implementation should support refresh-token family tracking for replay detection.

---

## 3.3 Logout

```http
POST /api/v1/auth/logout
```

The access token is identified by its JWT `jti`. The corresponding access-token state is removed/revoked in Redis. The refresh token from the HttpOnly cookie is revoked in PostgreSQL. The refresh-token cookie is cleared.

### Success response — 200

```json
{
  "statusCode": 200,
  "data": null,
  "message": "Đăng xuất thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

Response header:

```http
Set-Cookie: refresh_token=; Max-Age=0; HttpOnly; Secure; SameSite=Lax; Path=/api/v1/auth
```

## 3.4 Customer password endpoints

Google-authenticated customers do not use application password endpoints:

```text
POST /api/v1/auth/forgot-password
POST /api/v1/auth/change-password
```

These endpoints are not part of the Customer authentication flow.

---

# 4. Public category & master data APIs

## 4.1 Get category tree

```http
GET /api/v1/categories/tree
```

Returns the hierarchical category tree. Only active, non-deleted categories are included.

### Success response — 200

```json
{
  "statusCode": 200,
  "data": [
    {
      "categoryId": 1,
      "name": "Tôn lợp mái",
      "status": "ACTIVE",
      "children": [
        {
          "categoryId": 10,
          "name": "Tôn sóng vuông",
          "status": "ACTIVE",
          "children": []
        }
      ]
    }
  ],
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 4.2 Get products in category

```http
GET /api/v1/categories/{categoryId}/products
```

Only products with `ACTIVE` status are returned to public clients.

The result aggregates the products of the requested category **and all of its descendant categories** (entire subtree), sorted by product ID ascending for stable pagination. Query parameters: `page` (0-indexed), `size`.

### Request example

```json
{}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "categoryId": 10,
    "categoryName": "Tôn sóng",
    "products": {
      "result": [
        {
          "id": 100,
          "productName": "Tôn sóng A",
          "status": "ACTIVE"
        }
      ],
      "meta": {
        "page": 0,
        "size": 20,
        "totalElements": 1,
        "totalPages": 1
      }
    }
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 404

```json
{
  "statusCode": 404,
  "data": null,
  "message": "Danh mục không tồn tại",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 4.3 List active brands

```http
GET /api/v1/brands
```

Returns list of active brands for customer browsing and dropdown filters.

### Success response — 200

```json
{
  "statusCode": 200,
  "data": [
    {
      "brandId": 1,
      "brandName": "Hoa Sen",
      "status": "ACTIVE"
    },
    {
      "brandId": 2,
      "brandName": "Đông Á",
      "status": "ACTIVE"
    }
  ],
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 4.4 List active units

```http
GET /api/v1/units
```

Returns list of active units (`m`, `tấm`, `cái`, etc.) for customer and manager reference.

### Success response — 200

```json
{
  "statusCode": 200,
  "data": [
    {
      "unitId": 1,
      "unitName": "m",
      "status": "ACTIVE"
    },
    {
      "unitId": 2,
      "unitName": "tấm",
      "status": "ACTIVE"
    }
  ],
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 4.5 List active colors

```http
GET /api/v1/colors
```

Returns list of active manufacturing colors.

### Success response — 200

```json
{
  "statusCode": 200,
  "data": [
    {
      "colorId": 1,
      "colorName": "Xanh ngọc",
      "imageUrl": "https://cdn.example.com/colors/xanh-ngoc.png",
      "status": "ACTIVE"
    },
    {
      "colorId": 2,
      "colorName": "Đỏ đậm",
      "imageUrl": "https://cdn.example.com/colors/do-dam.png",
      "status": "ACTIVE"
    }
  ],
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 4.6 List product types

```http
GET /api/v1/product-types
```

Returns list of all technical product types (`ProductType`).

### Success response — 200

```json
{
  "statusCode": 200,
  "data": [
    {
      "id": 1,
      "code": "ROOFING_SHEET",
      "name": "Tôn lợp mái",
      "note": "Nhập chiều dài tấm (m) và số lượng tấm."
    }
  ],
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

---

# 5. Public product APIs

## 5.0 Search Suggestions / Type-Ahead Autocomplete

```http
GET /api/v1/search/suggestions
```

Phục vụ thanh tìm kiếm nhanh (Type-ahead / Autocomplete) với tốc độ phản hồi tức thời từ bộ nhớ RAM ($< 2\text{ms}$).
Hỗ trợ tìm kiếm tiếng Việt không dấu (`"ton"` $\rightarrow$ `"Tôn sóng"`), sai nguyên âm (`"lọp"` $\rightarrow$ `"lợp"`), và tự động sửa lỗi gõ trượt phím (Fuzzy Search Levenshtein Distance $\le 2$, ví dụ: `"ton sog"` $\rightarrow$ `"Tôn sóng"`, `"hoa senn"` $\rightarrow$ `"Hoa Sen"`).

### Query parameters

```text
keyword # string, optional, tối đa 50 ký tự (từ khóa người dùng đang gõ)
type    # PRODUCT | CATEGORY | BRAND, optional (loại tài nguyên cần lọc; nếu null sẽ tìm tổng hợp)
limit   # int, optional, mặc định 10, tối đa 20
```

### Request example

```http
GET /api/v1/search/suggestions?keyword=ton&type=PRODUCT&limit=10
```

### Success response — 200

```json
{
  "statusCode": 200,
  "message": "Thành công",
  "data": [
    {
      "id": 1,
      "name": "Tôn sóng lợp mái Hoa Sen",
      "type": "PRODUCT",
      "imageUrl": "https://example.com/images/ton-hoa-sen.jpg",
      "extraInfo": "Phụ kiện lợp mái"
    },
    {
      "id": 2,
      "name": "Tôn Đông Á lạnh màu",
      "type": "PRODUCT",
      "imageUrl": null,
      "extraInfo": "Tôn lạnh"
    }
  ],
  "timestamp": "2026-11-01T12:00:00"
}
```

---

## 5.0.1 Track product search click

```http
POST /api/v1/search/track
```

Ghi nhận hành vi người dùng đã đăng nhập click chọn sản phẩm từ kết quả hoặc gợi ý tìm kiếm vào `user_product_search_history` và xóa cache Redis cá nhân hóa của user. Khách vãng lai gọi endpoint này vẫn nhận `200 OK` (không lưu DB).

```json
{
  "productId": 100,
  "keyword": "Tôn Hoa Sen"
}
```

---

## 5.1 Search/filter products

```http
GET /api/v1/products
```

### Query parameters

```text
productName
categoryName
brandId       # optional brand ID filter
status
sortBy        # recommended (default) | createdAt | price
sortDirection # ASC | DESC
priceUnit     # required when sorting by price and price sorting is allowed
page
size
```

Khi `sortBy=recommended` (mặc định):
- Nếu không truyền `productName`, `categoryName`, `brandId`:
  - User đã đăng nhập có lịch sử: `Tìm kiếm gần nhất -> Đặt hàng gần nhất -> Sản phẩm khác` (khử trùng lặp, giữ hạng cao nhất).
  - Khách vãng lai / user mới: `Sản phẩm nổi bật -> Mua nhiều nhất -> Sản phẩm khác` (khử trùng lặp).
- Nếu có `productName`: `Sản phẩm khớp nguyên cụm từ khóa -> Sản phẩm cùng danh mục -> Sản phẩm chứa các từ đơn lẻ trong từ khóa (xếp theo số từ khớp giảm dần)` (khử trùng lặp).

Business requirements support filtering by product name, category, and product status, and sorting by time and price.

A caller without `PRODUCT_PRICE_VIEW` must not receive price values. Price sorting should not be exposed to such a caller because ordering can indirectly reveal price information.

### Request example

```json
{
  "productName": "Tôn",
  "categoryName": "Tôn sóng",
  "status": "ACTIVE",
  "sortBy": "createdAt",
  "sortDirection": "DESC",
  "page": 0,
  "size": 10
}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "result": [
      {
        "productId": 100,
        "name": "Tôn sóng A",
        "description": "Mô tả sản phẩm.",
        "brand": {
          "brandId": 1,
          "name": "Brand A"
        },
        "unit": "m",
        "category": {
          "categoryId": 10,
          "name": "Tôn sóng"
        },
        "images": [],
        "variants": [],
        "prices": null,
        "priceVisible": false,
        "status": "ACTIVE"
      }
    ],
    "meta": {
      "page": 0,
      "size": 10,
      "totalElements": 1,
      "totalPages": 1
    }
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Success response when caller has `PRODUCT_PRICE_VIEW` — 200

```json
{
  "statusCode": 200,
  "data": {
    "result": [
      {
        "productId": 100,
        "name": "Tôn sóng A",
        "prices": {
          "m": 100000,
          "tam": 150000
        },
        "priceVisible": true,
        "status": "ACTIVE"
      }
    ],
    "meta": {
      "page": 0,
      "size": 10,
      "totalElements": 1,
      "totalPages": 1
    }
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 400

```json
{
  "statusCode": 400,
  "data": null,
  "message": "Invalid search parameters.",
  "timestamp": "2026-10-01T10:00:00"
}
```

---

## 5.2 Product detail

```http
GET /api/v1/products/{productId}
```

### Request example

```json
{}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "productId": 1,
    "name": "Tôn sóng",
    "description": "...",
    "brand": {
      "brandId": 1,
      "name": "Brand A"
    },
    "unit": "m",
    "category": {
      "categoryId": 10,
      "name": "Tôn sóng"
    },
    "images": [],
    "variants": [],
    "prices": null,
    "priceVisible": false,
    "status": "ACTIVE"
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

When the caller has `PRODUCT_PRICE_VIEW`, `prices` may be returned as a unit-to-price map:

```json
{
  "statusCode": 200,
  "data": {
    "productId": 1,
    "name": "Tôn sóng",
    "prices": {
      "m": 100000,
      "tam": 150000
    },
    "priceVisible": true,
    "status": "ACTIVE"
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 404

```json
{
  "statusCode": 404,
  "data": null,
  "message": "Product not found.",
  "timestamp": "2026-10-01T10:00:00"
}
```

Price fields must not be leaked through search, category listing, detail, variant, or other public endpoints when the caller lacks `PRODUCT_PRICE_VIEW`.

---

## 5.3 Public featured products

Lấy danh sách các sản phẩm nổi bật đang kích hoạt (`ACTIVE`) để hiển thị trên trang chủ (Showcase / Carousel / Grid đề xuất).

```http
GET /api/v1/featured-products
```

Không yêu cầu xác thực (`PUBLIC_GET_WHITELIST`).
Sắp xếp mặc định: `displayOrder ASC`, sau đó `createdAt DESC`.
Chỉ trả về các sản phẩm nổi bật `ACTIVE` có sản phẩm gốc `ACTIVE` và chưa bị xóa mềm.

### Request example

```http
GET /api/v1/featured-products
```

### Success response — 200

```json
{
  "statusCode": 200,
  "message": "Lấy danh sách sản phẩm nổi bật thành công.",
  "data": [
    {
      "id": 1,
      "productId": 100,
      "productName": "Tôn Hoa Sen 11 sóng vuông",
      "productStatus": "ACTIVE",
      "categoryId": 10,
      "categoryName": "Tôn sóng vuông",
      "brandId": 1,
      "brandName": "Tôn Hoa Sen",
      "primaryImageUrl": "https://pub-r2.dev/products/ton-hoa-sen-11-song.jpg",
      "displayOrder": 1,
      "status": "ACTIVE",
      "createdAt": "2026-11-16T00:00:00Z",
      "updatedAt": "2026-11-16T00:00:00Z",
      "priceVisible": false
    }
  ],
  "timestamp": "2026-11-16T10:00:00"
}
```

---

# 6. Customer profile and address APIs

## 6.1 Get profile list 

only for manager, admin

```http
GET /api/v1/profiles

```

```json
{
  "statusCode": 200,
  "data": {
    "result": [
      {
        "userId": 1001,
        "fullName": "Nguyen Van A",
        "email": "user@example.com",
        "phone": "0987654321",
        "status": "ACTIVE"
      },
      {
        "userId": 1002,
        "fullName": "Nguyen Van B",
        "email": "userB@example.com",
        "phone": "0987654320",
        "status": "ACTIVE"
      }
    ],
    "meta": {
      "page": 0,
      "size": 10,
      "totalElements": 2,
      "totalPages": 1
    }
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 6.2 Get own profile

```http
GET /api/v1/me

```

### Request example

```json
{}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "userId": 1001,
    "fullName": "Nguyen Van A",
    "email": "user@example.com",
    "phone": "0987654321",
    "status": "ACTIVE",
    "role": "CUSTOMER"
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 401

```json
{
  "statusCode": 401,
  "data": null,
  "message": "Authentication is required.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 6.3 Update own profile

```http
PATCH /api/v1/me
```

### Request example

```json
{
  "fullName": "Nguyen Van B",
  "phone": "0987654321"
}
```

If the user enters a phone number for the first time or changes it, OTP verification is required according to the current requirement.

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "userId": 1001,
    "fullName": "Nguyen Van B",
    "email": "user@example.com",
    "phone": "0987654321"
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 400

```json
{
  "statusCode": 400,
  "data": null,
  "message": "Validation failed.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 6.4 List saved addresses

```http
GET /api/v1/me/addresses
```

### Request example

```json
{}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": [
    {
      "addressId": 1,
      "address": "123 Example Street, Xã Thái Sơn, Huyện Thái Thụy, Tỉnh Thái Bình",
      "province": "Tỉnh Thái Bình",
      "district": "Huyện Thái Thụy",
      "ward": "Xã Thái Sơn",
      "latitude": 20.534212,
      "longitude": 106.562145,
      "isDefault": true,
      "status": "ACTIVE"
    }
  ],
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 401

```json
{
  "statusCode": 401,
  "data": null,
  "message": "Authentication is required.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 6.5 Create address

```http
POST /api/v1/me/addresses
```

### Request example

```json
{
  "address": "Cầu Hoàng Nguyên, Xã Thái Sơn, Huyện Thái Thụy, Tỉnh Thái Bình",
  "province": "Tỉnh Thái Bình",
  "district": "Huyện Thái Thụy",
  "ward": "Xã Thái Sơn",
  "latitude": 20.534212,
  "longitude": 106.562145,
  "isDefault": true
}
```

### Success response — 201

```json
{
  "statusCode": 201,
  "data": {
    "addressId": 2,
    "address": "Cầu Hoàng Nguyên, Xã Thái Sơn, Huyện Thái Thụy, Tỉnh Thái Bình",
    "province": "Tỉnh Thái Bình",
    "district": "Huyện Thái Thụy",
    "ward": "Xã Thái Sơn",
    "latitude": 20.534212,
    "longitude": 106.562145,
    "isDefault": true,
    "status": "ACTIVE"
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 400

```json
{
  "statusCode": 400,
  "data": null,
  "message": "Validation failed.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 6.6 Update address

```http
PATCH /api/v1/me/addresses/{addressId}
```

### Request example

```json
{
  "address": "456 New Street, Xã Thái Sơn, Huyện Thái Thụy, Tỉnh Thái Bình",
  "province": "Tỉnh Thái Bình",
  "district": "Huyện Thái Thụy",
  "ward": "Xã Thái Sơn",
  "latitude": 20.534212,
  "longitude": 106.562145,
  "isDefault": false
}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "addressId": 2,
    "address": "456 New Street, Xã Thái Sơn, Huyện Thái Thụy, Tỉnh Thái Bình",
    "province": "Tỉnh Thái Bình",
    "district": "Huyện Thái Thụy",
    "ward": "Xã Thái Sơn",
    "latitude": 20.534212,
    "longitude": 106.562145,
    "isDefault": false,
    "status": "ACTIVE"
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 404

```json
{
  "statusCode": 404,
  "data": null,
  "message": "Address not found.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 6.7 Delete address

```http
DELETE /api/v1/me/addresses/{addressId}
```

Deletion is permanent and has no restore operation. Historical orders use an address snapshot and are not changed by address deletion.

### Request example

```json
{}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": null,
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 409

```json
{
  "statusCode": 409,
  "data": null,
  "message": "Address cannot be deleted because it is required by the current account state.",
  "timestamp": "2026-10-01T10:00:00"
}
```

---

# 7. OTP APIs

## 7.1 Request OTP

```http
POST /api/v1/me/otp/request
```

### Request example

```json
{
  "phone": "0987654321"
}
```

OTP is stored temporarily in Redis with TTL and is never returned in the API response.

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "phone": "0987654321",
    "expiresIn": 120
  },
  "message": "OTP sent successfully.",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 429

```json
{
  "statusCode": 429,
  "data": null,
  "message": "Too many OTP requests. Please try again later.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 7.2 Verify OTP

```http
POST /api/v1/me/otp/verify
```

### Request example

```json
{
  "phone": "0987654321",
  "otp": "123456"
}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "phone": "0987654321",
    "verified": true
  },
  "message": "OTP verified successfully.",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 400

```json
{
  "statusCode": 400,
  "data": null,
  "message": "Invalid OTP.",
  "timestamp": "2026-10-01T10:00:00"
}
```

Other possible failure cases:

```json
{
  "statusCode": 400,
  "data": null,
  "message": "OTP has expired.",
  "timestamp": "2026-10-01T10:00:00"
}
```

```json
{
  "statusCode": 409,
  "data": null,
  "message": "Phone number is already linked to another account.",
  "timestamp": "2026-10-01T10:00:00"
}
```

---

# 8. Customer order APIs

## 8.1 Create order

```http
POST /api/v1/orders
```

Customer must be authenticated.

The order is created and stored directly in PostgreSQL within an atomic transaction.

Initial status:

```text
PENDING
```

Retail item: product + quantity.

Manufacturing item in V1 (tôn sóng): type + color + size/length + quantity.

### Request example

```json
{
  "receiverName": "Nguyen Van A",
  "receiverPhone": "0987654321",
  "shippingAddress": "123 Example Street",
  "note": "Giao giờ hành chính",
  "phoneVerified": true,
  "items": [
    {
      "productId": 100,
      "variantId": 1001,
      "colorId": 1,
      "unitId": 2,
      "quantity": 10,
      "size": 5,
      "dimensions": "Thành 15cm x Đáy 20cm x Mép 1.5cm"
    }
  ]
}
```

The authenticated user's ID must be taken from the JWT subject/server-side authentication context, not trusted from a `userId` request field.

### Success response — 201

```json
{
  "statusCode": 201,
  "data": {
    "orderId": 10025,
    "status": "PENDING",
    "totalAmount": null,
    "items": [
      {
        "orderItemId": 1,
        "productId": 100,
        "variantId": 1001,
        "variantName": "Tôn 0.35mm - 5 sóng",
        "quantity": 10,
        "size": 5,
        "dimensions": "Thành 15cm x Đáy 20cm x Mép 1.5cm",
        "unit": "m",
        "unitPrice": null,
        "totalPrice": null
      }
    ]
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 400

```json
{
  "statusCode": 400,
  "data": {
    "errors": [
      {
        "field": "quantity",
        "message": "Quantity must be greater than 0."
      }
    ]
  },
  "message": "Validation failed.",
  "timestamp": "2026-10-01T10:00:00"
}
```

---

## 8.2 List own orders

```http
GET /api/v1/orders
```

Query parameters:

```text
dateFrom
dateTo
status
```

### Request example

```json
{
  "dateFrom": "2026-09-01",
  "dateTo": "2026-10-01",
  "status": "PENDING",
  "page": 0,
  "size": 10
}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "result": [
      {
        "orderId": 10025,
        "status": "PENDING",
        "totalAmount": null,
        "receiverName": "Nguyen Van A",
        "createdAt": "2026-10-01T09:30:00",
        "confirmedAt": null
      }
    ],
    "meta": {
      "page": 0,
      "size": 10,
      "totalElements": 1,
      "totalPages": 1
    }
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 401

```json
{
  "statusCode": 401,
  "data": null,
  "message": "Authentication is required.",
  "timestamp": "2026-10-01T10:00:00"
}
```

---

## 8.3 Get own order

```http
GET /api/v1/orders/{orderId}
```

The customer can see `TotalAmount` after Manager has calculated the order.

### Request example

```json
{}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "orderId": 10025,
    "status": "WAITING_FOR_CUSTOMER_CONFIRMATION",
    "totalAmount": 5000000,
    "items": [
      {
        "orderItemId": 1,
        "productId": 100,
        "productName": "Tôn lạnh Hoa Sen",
        "variantId": 1001,
        "variantName": "Tôn 0.35mm - 5 sóng",
        "quantity": 10,
        "size": 5,
        "unit": "m",
        "unitPrice": 100000,
        "totalPrice": 5000000
      }
    ]
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 404

```json
{
  "statusCode": 404,
  "data": null,
  "message": "Order not found.",
  "timestamp": "2026-10-01T10:00:00"
}
```

---

## 8.4 Order confirmation & automatic progression

> **Lưu ý nghiệp vụ**: Khách hàng không cần thực hiện thao tác duyệt đơn thủ công. Sau khi Quản lý tính giá và xác nhận (`CONFIRMED`), khách hàng có thể vào xem giá chi tiết (`GET /api/v1/orders/{orderId}`). Đơn hàng sẽ được giữ ở trạng thái `CONFIRMED` trong khoảng thời gian `cancellationWindowMinutes` (cấu hình động qua `SystemSetting: ORDER_CUSTOMER_CANCELLATION_WINDOW_MINUTES`, mặc định 30 phút). Nếu khách hàng không hủy đơn trong thời gian này, hệ thống sẽ tự động chuyển trạng thái đơn hàng sang `PROCESSING` (bắt đầu gia công sản xuất tôn / chuẩn bị hàng).

---

## 8.5 Cancel own order

```http
POST /api/v1/orders/{orderId}/cancel
```

Cancellation reason is optional for all roles.

### Request example

```json
{
  "reason": "Không còn nhu cầu"
}
```

The request can also be:

```json
{}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "orderId": 10025,
    "status": "CANCELLED",
    "reason": null
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 409

```json
{
  "statusCode": 409,
  "data": null,
  "message": "Order cannot be cancelled at this time.",
  "timestamp": "2026-10-01T10:00:00"
}
```

The server validates both the configured cancellation window and the current order status.

## 8.6 Undo cancel order

```http
POST /api/v1/orders/{orderId}/undo-cancel
```

Khách hàng thực hiện hoàn tác hủy đơn hàng đã lỡ tay hủy.
- **Ràng buộc:** Chỉ áp dụng cho đơn hàng đang ở trạng thái `CANCELLED`, do chính khách hàng chủ động hủy, và còn trong thời hạn hoàn tác (mặc định 60 phút cấu hình qua `ORDER_UNDO_CANCEL_WINDOW_MINUTES`).
- **Trạng thái khôi phục:** Trở về trạng thái ngay trước khi bị hủy (`PENDING` hoặc `CONFIRMED`). Mốc thời gian `confirmedAt` cũ được giữ nguyên (không bị reset).
- **Request Body:** Không có request body (không cần lý do).

### Request example

```http
POST /api/v1/orders/10025/undo-cancel
Authorization: Bearer <customer_jwt>
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "orderId": 10025,
    "status": "PENDING",
    "subtotalAmount": null,
    "discountAmount": 0,
    "totalAmount": null,
    "receiverName": "Nguyen Van A",
    "receiverPhone": "0987654321",
    "shippingAddress": "123 Example Street",
    "note": "Giao giờ hành chính",
    "cancellationReason": null,
    "cancelledAt": null,
    "confirmedAt": null,
    "items": [],
    "statusHistories": []
  },
  "message": "Hoàn tác hủy đơn hàng thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 400

```json
{
  "statusCode": 400,
  "data": null,
  "message": "Đã quá thời hạn 60 phút cho phép hoàn tác hủy đơn hàng.",
  "timestamp": "2026-10-01T10:00:00"
}
```

Hoặc khi đơn do Quản lý hủy:

```json
{
  "statusCode": 400,
  "data": null,
  "message": "Đơn hàng này không phải do bạn hủy, không thể thực hiện hoàn tác.",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 409

```json
{
  "statusCode": 409,
  "data": null,
  "message": "Không thể hoàn tác đơn hàng không ở trạng thái CANCELLED. Trạng thái hiện tại: PENDING",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 8.7 Update delivery info (Customer)

```http
PATCH /api/v1/orders/{orderId}/delivery-info
```

Khách hàng cập nhật tên người nhận, số điện thoại người nhận và địa chỉ nhận hàng (qua `addressId` từ sổ địa chỉ).
- **Ràng buộc:** Chỉ cho phép khi đơn hàng thuộc về chính khách hàng và đang ở trạng thái `PENDING`. Nếu đổi sang SĐT mới khác SĐT tài khoản khi kênh SMS đang bật, yêu cầu SĐT đó đã được xác thực OTP. Nếu truyền `addressId` và `deliveryMethod == SHIPPING`, kiểm tra bán kính giao hàng hợp lệ.

### Request example

```json
{
  "receiverName": "Nguyễn Văn B",
  "receiverPhone": "0987654321",
  "addressId": 12
}
```

---

# 9. Manager category APIs

Categories form a tree similar to a file-system folder structure.

```text
Category Root
├── Child Category A
│   ├── Child Category A1
│   └── Product A
└── Product B
```

A Manager can create either a child category or a product under the current category.

## 9.1 Create root category

```http
POST /api/v1/manager/categories
```

### Request example

```json
{
  "name": "Vật liệu xây dựng"
}
```

### Success response — 201

```json
{
  "statusCode": 201,
  "data": {
    "categoryId": 1,
    "name": "Vật liệu xây dựng",
    "parentCategoryId": null,
    "status": "ACTIVE"
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 409

```json
{
  "statusCode": 409,
  "data": null,
  "message": "Category name already exists at this level.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 9.2 Create child category

```http
POST /api/v1/manager/categories/{parentId}/children
```

### Request example

```json
{
  "name": "Tôn sóng"
}
```

### Success response — 201

```json
{
  "statusCode": 201,
  "data": {
    "categoryId": 10,
    "name": "Tôn sóng",
    "parentCategoryId": 1,
    "status": "ACTIVE"
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 404

```json
{
  "statusCode": 404,
  "data": null,
  "message": "Parent category not found.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 9.3 Update category

```http
PATCH /api/v1/manager/categories/{categoryId}
```

### Request example

```json
{
  "name": "Tôn lợp mái"
}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "categoryId": 10,
    "name": "Tôn lợp mái",
    "parentCategoryId": 1,
    "status": "ACTIVE"
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 404

```json
{
  "statusCode": 404,
  "data": null,
  "message": "Category not found.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 9.4 Lock category

```http
POST /api/v1/manager/categories/{categoryId}/lock?force=false
```

### Query parameters
- `force` (boolean, optional, default: `false`): Xác nhận khóa cascade toàn bộ cây con khi danh mục còn chứa danh mục con hoặc sản phẩm.

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "categoryId": 10,
    "categoryName": "Tôn lợp mái",
    "parentId": null,
    "status": "LOCKED"
  },
  "message": "Khóa danh mục thành công.",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 409 (Cần xác nhận khi có danh mục con hoặc sản phẩm)

```json
{
  "statusCode": 409,
  "data": {
    "categoryId": 10,
    "categoryName": "Tôn lợp mái",
    "childCategoryCount": 2,
    "productCount": 5,
    "totalImpactCount": 7
  },
  "message": "Danh mục này chứa 7 danh mục và sản phẩm. Vui lòng xác nhận khóa toàn bộ.",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 400 (Có đơn hàng chưa hoàn thành trong cây con khi force=true)

```json
{
  "statusCode": 400,
  "data": null,
  "message": "Không thể khóa danh mục vì có sản phẩm đang nằm trong đơn hàng chưa hoàn thành.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 9.5 Unlock category

```http
POST /api/v1/manager/categories/{categoryId}/unlock
```

### Request example

```json
{}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "categoryId": 10,
    "status": "ACTIVE"
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 409

```json
{
  "statusCode": 409,
  "data": null,
  "message": "Category cannot be unlocked in its current state.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 9.6 Delete category

```http
DELETE /api/v1/manager/categories/{categoryId}
DELETE /api/v1/manager/categories/{categoryId}?force=true
```

Performs a soft delete (`isDeleted = true`).

Business rules:
1. **If the category is empty** (contains no child categories and no products): Soft-deleted immediately.
2. **If the category contains child categories or products**:
   - Calling `DELETE /api/v1/manager/categories/{categoryId}` (without `force=true`):
     The server rejects deletion with `409 Conflict`, returning the counts of impacted child categories and products so the frontend client can display a confirmation popup.
   - When the user confirms in the popup and the client calls `DELETE /api/v1/manager/categories/{categoryId}?force=true`:
     - The server validates whether any product in the sub-tree belongs to an **incomplete order** (status other than `COMPLETED` or `CANCELLED`). If so, deletion is rejected with `409 Conflict`.
     - Otherwise, the server performs a cascade soft delete: marks `isDeleted = true` for the current category and all child categories and products under its tree.

### Success response — 200

```json
{
  "statusCode": 200,
  "data": null,
  "message": "Xóa danh mục thành công.",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response when confirmation is required (without `force=true`) — 409

```json
{
  "statusCode": 409,
  "data": {
    "childCategoryCount": 5,
    "productCount": 15,
    "totalImpactCount": 20,
    "requiresConfirmation": true
  },
  "message": "Trong danh mục này chứa 20 danh mục con và sản phẩm khác. Bạn có chắc chắn muốn xóa danh mục này không?",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response when sub-tree contains a product in an incomplete order — 409

```json
{
  "statusCode": 409,
  "data": {
    "productId": 100,
    "orderId": 10025,
    "orderStatus": "PROCESSING"
  },
  "message": "Không thể xóa vì sản phẩm 'Tôn sóng A' đang nằm trong đơn hàng #10025 chưa hoàn thành.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 9.6 Get products by category (Manager & Admin)

```http
GET /api/v1/manager/categories/{categoryId}/products
```

Returns all non-deleted products under the given category, including both `ACTIVE` and `INACTIVE` products, for operational and inventory management by Managers and Admins.

Requires permission `PRODUCT_CATEGORY_VIEW` (granted to `ADMIN` and `MANAGER`).

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "categoryId": 1,
    "categoryName": "Tôn lợp mái",
    "products": {
      "result": [
        {
          "id": 1,
          "productName": "Tôn Hoa Sen 11 sóng vuông",
          "status": "ACTIVE",
          "categoryId": 1,
          "categoryName": "Tôn lợp mái",
          "brandId": 1,
          "brandName": "Tôn Hoa Sen",
          "primaryImageUrl": "https://cdn.example.com/products/ton-hoa-sen-1.jpg",
          "priceVisible": true
        },
        {
          "id": 2,
          "productName": "Tôn sóng cũ ngừng sản xuất",
          "status": "INACTIVE",
          "categoryId": 1,
          "categoryName": "Tôn lợp mái",
          "brandId": 1,
          "brandName": "Tôn Hoa Sen",
          "primaryImageUrl": null,
          "priceVisible": true
        }
      ],
      "meta": {
        "page": 0,
        "size": 20,
        "totalElements": 2,
        "totalPages": 1
      }
    }
  },
  "message": "Thành công",
  "timestamp": "2026-10-28T20:00:00"
}
```

### Failure response — 404

```json
{
  "statusCode": 404,
  "data": null,
  "message": "Không tìm thấy danh mục ID: 99",
  "timestamp": "2026-10-28T20:00:00"
}
```

---

# 10. Manager product APIs

## 10.1 Create product under category

```http
POST /api/v1/manager/categories/{categoryId}/products
```

A Manager chooses a category folder and then creates the product under that category. Supports both JSON payload (`application/json`) and 1-step direct upload (`multipart/form-data`) with image files (`primaryImage`, `secondaryImages`) uploaded straight to Cloudflare R2.

### 10.1.1 1-Step creation with direct image upload (`multipart/form-data`)

Gửi qua DTO form-data `ProductCreateUploadRequest`:
- `product` (nested DTO, tùy chọn): Full `ProductCreateRequest` payload (`productName`, `description`, `brandId`, `productTypeId`, `variants`, `images`).
- `productName` (String, bắt buộc nếu không có trong `product`): Tên sản phẩm.
- `description` (String, tùy chọn): Mô tả sản phẩm.
- `brandId` (Long, tùy chọn): ID thương hiệu.
- `productTypeId` (Long, bắt buộc nếu không có trong `product`): ID loại sản phẩm kỹ thuật (`ProductType`).
- `variants` / `variantsJson` (bắt buộc ít nhất 1 biến thể nếu không có trong `product`): Danh sách `ProductVariantRequest` hoặc chuỗi JSON mảng biến thể.
- `primaryImage` (MultipartFile, tùy chọn, tối đa 1): Tệp ảnh đại diện tải lên Cloudflare R2 trong thư mục `products`.
- `secondaryImages` (List of MultipartFile, tùy chọn, tối đa 10): Danh sách tệp ảnh phụ tải lên Cloudflare R2 trong thư mục `products`.

### 10.1.2 JSON payload (`application/json`)

```json
{
  "productName": "Tôn sóng A",
  "description": "Mô tả sản phẩm.",
  "brandId": 1,
  "productTypeId": 1,
  "variants": [
    {
      "variantCode": "TON-11S-040",
      "variantName": "11 sóng 0.40mm",
      "typeValue": "11 sóng",
      "thickness": 0.40,
      "width": 1070,
      "colorIds": [1, 2],
      "prices": {
        "1": 100000,
        "2": 150000
      }
    }
  ]
}
```

### Success response — 201

```json
{
  "statusCode": 201,
  "data": {
    "productId": 100,
    "categoryId": 10,
    "name": "Tôn sóng A",
    "prices": {
      "m": 100000,
      "tam": 150000
    },
    "status": "ACTIVE"
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 400

```json
{
  "statusCode": 400,
  "data": null,
  "message": "Product validation failed.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 10.2 Update product

```http
PATCH /api/v1/manager/products/{productId}
```

### Request example

```json
{
  "productName": "Tôn sóng A cập nhật",
  "description": "Mô tả mới.",
  "brandId": 1,
  "categoryId": 10,
  "productTypeId": 1
}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "productId": 100,
    "name": "Tôn sóng A cập nhật",
    "prices": {
      "m": 105000,
      "tam": 155000
    },
    "status": "ACTIVE"
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 404

```json
{
  "statusCode": 404,
  "data": null,
  "message": "Product not found.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 10.3 Lock product

```http
POST /api/v1/manager/products/{productId}/lock
```

### Request example

```json
{}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "productId": 100,
    "status": "LOCKED"
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 409

```json
{
  "statusCode": 409,
  "data": null,
  "message": "Product cannot be locked in its current state.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 10.4 Unlock product

```http
POST /api/v1/manager/products/{productId}/unlock
```

### Request example

```json
{}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "productId": 100,
    "status": "ACTIVE"
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 409

```json
{
  "statusCode": 409,
  "data": null,
  "message": "Product cannot be unlocked in its current state.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 10.5 Delete product

```http
DELETE /api/v1/manager/products/{productId}
```

Performs a soft delete (`isDeleted = true`).

Business rules:
- Soft delete is supported even if the product was referenced in completed (`COMPLETED`) or cancelled (`CANCELLED`) historical orders, as historical orders retain immutable snapshots.
- Soft deleting a product automatically marks its associated variants (`ProductVariant`) and images (`ProductImage`) as `isDeleted = true`.
- **Deletion is REJECTED (409 Conflict)** ONLY WHEN this product belongs to an active, incomplete order (status: `PENDING`, `CONFIRMED`, `PROCESSING`, `SHIPPING`).

### Success response — 200

```json
{
  "statusCode": 200,
  "data": null,
  "message": "Xóa sản phẩm thành công.",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response when product is in an incomplete order — 409

```json
{
  "statusCode": 409,
  "data": {
    "productId": 100,
    "orderId": 10025,
    "orderStatus": "PROCESSING"
  },
  "message": "Không thể xóa sản phẩm vì đang nằm trong đơn hàng #10025 chưa hoàn thành.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 10.6 Add product image

```http
POST /api/v1/manager/products/{productId}/images
```

Adds an image to a product. Supports both direct binary upload (`multipart/form-data`) uploading directly to Cloudflare R2 and JSON payload (`application/json`) with a pre-existing image URL.

The product supports 1 primary image and up to 10 secondary images (max 11 images total).

### 10.6.1 Direct binary upload (`multipart/form-data`)

Gửi qua DTO form-data `ProductImageUploadMultipartRequest`:
- `image` / `file` (MultipartFile, tùy chọn): Tệp ảnh nhị phân (JPEG, PNG, WEBP, GIF, tối đa 5MB). Tự động tải lên Cloudflare R2 thư mục `products`.
- `imageUrl` (String, tùy chọn, tối đa 1000 ký tự): Đường dẫn URL trực tiếp (sử dụng khi không tải tệp).
- `isPrimary` (Boolean, tùy chọn, mặc định: `false`): Đánh dấu ảnh đại diện.
- `displayOrder` (Integer, tùy chọn, min: 0): Thứ tự hiển thị ảnh.

### 10.6.2 JSON payload (`application/json`)

#### Request body
```json
{
  "imageUrl": "https://pub-r2.dev/products/ton-song-a.jpg",
  "isPrimary": true,
  "displayOrder": 0
}
```

### Success response — 201

```json
{
  "statusCode": 201,
  "data": {
    "id": 501,
    "imageUrl": "https://pub-r2.dev/products/ton-song-a.jpg",
    "isPrimary": true,
    "displayOrder": 0
  },
  "message": "Thêm ảnh sản phẩm thành công.",
  "timestamp": "2026-11-15T00:00:00"
}
```

### Failure response — 400

```json
{
  "statusCode": 400,
  "data": null,
  "message": "Sản phẩm đã đủ tối đa 11 ảnh.",
  "timestamp": "2026-11-15T00:00:00"
}
```

## 10.7 Batch upload product images

```http
POST /api/v1/manager/products/{productId}/images/batch
```

Upload multiple product images at once (typically secondary images). Supports both direct binary upload (`multipart/form-data`) to Cloudflare R2 and JSON array (`application/json`). Enforces maximum batch size and total secondary image limit (configurable via `app.product.max-secondary-images`, default 10).

### 10.7.1 Direct binary batch upload (`multipart/form-data`)

Gửi qua DTO form-data `ProductImageBatchUploadRequest`:
- `images` / `files` (List of MultipartFile, bắt buộc): Danh sách tệp ảnh nhị phân tải lên.
- `isPrimary` (Boolean, tùy chọn, mặc định: `false`): Đánh dấu các ảnh này có phải là ảnh đại diện hay không.
- `startDisplayOrder` (Integer, tùy chọn): Thứ tự hiển thị bắt đầu (tự động tăng nối tiếp).

### 10.7.2 JSON batch upload (`application/json`)

#### Request body
```json
[
  {
    "imageUrl": "https://pub-r2.dev/products/img1.jpg",
    "isPrimary": false,
    "displayOrder": 1
  },
  {
    "imageUrl": "https://pub-r2.dev/products/img2.jpg",
    "isPrimary": false,
    "displayOrder": 2
  }
]
```

### Success response — 201

```json
{
  "statusCode": 201,
  "data": [
    {
      "id": 501,
      "imageUrl": "https://pub-r2.dev/products/img1.jpg",
      "isPrimary": false,
      "displayOrder": 1
    },
    {
      "id": 502,
      "imageUrl": "https://pub-r2.dev/products/img2.jpg",
      "isPrimary": false,
      "displayOrder": 2
    }
  ],
  "message": "Tải lên danh sách ảnh sản phẩm thành công.",
  "timestamp": "2026-11-15T00:00:00"
}
```
      "productId": 100,
      "imageUrl": "https://cdn.example.com/products/img2.jpg",
      "isPrimary": false,
      "displayOrder": 2
    }
  ],
  "message": "Tải lên danh sách ảnh sản phẩm thành công.",
  "timestamp": "2026-10-29T20:00:00"
}
```

## 10.8 Delete product image

```http
DELETE /api/v1/manager/products/{productId}/images/{imageId}
```

Deletion is soft-delete (`isDeleted = true`).

### Success response — 200

```json
{
  "statusCode": 200,
  "data": null,
  "message": "Xóa ảnh sản phẩm thành công.",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 404

```json
{
  "statusCode": 404,
  "data": null,
  "message": "Không tìm thấy ảnh ID: 99",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 10.9 Batch delete product images

```http
DELETE /api/v1/manager/products/{productId}/images/batch
```

Soft-delete multiple product images at once by a list of image IDs. Accepts IDs via JSON array in request body or `ids` query parameter.

### Request example

```json
[501, 502]
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": null,
  "message": "Xóa danh sách ảnh sản phẩm thành công.",
  "timestamp": "2026-10-29T20:00:00"
}
```

### Failure response — 400

```json
{
  "statusCode": 400,
  "data": null,
  "message": "Danh sách ID ảnh cần xóa không được để trống.",
  "timestamp": "2026-10-29T20:00:00"
}
```

```json
{
  "statusCode": 404,
  "data": null,
  "message": "Product image not found.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 10.8 Manage product variants

```http
POST  /api/v1/manager/products/{productId}/variants
PATCH /api/v1/manager/products/{productId}/variants/{variantId}
POST  /api/v1/manager/products/{productId}/variants/{variantId}/lock
POST  /api/v1/manager/products/{productId}/variants/{variantId}/unlock
DELETE /api/v1/manager/products/{productId}/variants/{variantId}
```

### Create variant request example

```json
{
  "variantCode": "VAR-01",
  "variantName": "Tôn 0.40mm - 11 sóng",
  "typeValue": "11 sóng vuông",
  "thickness": 0.40,
  "width": 1070.0,
  "colorIds": [1, 2],
  "prices": {
    "1": 95000,
    "2": 145000
  }
}
```

### Success response — 201

```json
{
  "statusCode": 201,
  "data": {
    "id": 1001,
    "variantCode": "VAR-01",
    "variantName": "Tôn 0.40mm - 11 sóng",
    "typeValue": "11 sóng vuông",
    "thickness": 0.40,
    "width": 1070.0,
    "status": "ACTIVE",
    "colors": ["Xanh rêu", "Đỏ đậm"],
    "prices": [
      { "unitId": 1, "unitName": "Mét", "price": 95000 },
      { "unitId": 2, "unitName": "Tấm", "price": 145000 }
    ]
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 409

```json
{
  "statusCode": 409,
  "data": null,
  "message": "This product variant already exists.",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Delete variant success — 200

```json
{
  "statusCode": 200,
  "data": null,
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Delete variant failure — 409

```json
{
  "statusCode": 409,
  "data": null,
  "message": "Variant cannot be deleted because it is referenced by historical orders.",
  "timestamp": "2026-10-01T10:00:00"
}
```

Locking a variant is reversible; deleting it is permanent.

---

## 10.10 Manage featured products

Nhóm API dành riêng cho Quản lý (Manager/Admin) điều hành danh sách sản phẩm nổi bật phục vụ trưng bày trang chủ.

Yêu cầu quyền hạn:
- `FEATURED_PRODUCT_VIEW_ALL`: Xem danh sách và chi tiết cấu hình sản phẩm nổi bật.
- `FEATURED_PRODUCT_MANAGE`: Thêm sản phẩm vào danh sách nổi bật.
- `FEATURED_PRODUCT_UPDATE`: Cập nhật thứ tự hiển thị hoặc trạng thái.
- `FEATURED_PRODUCT_DELETE`: Xóa mềm khỏi danh sách nổi bật.

### 10.10.1 List all featured products (Manager)

```http
GET /api/v1/manager/featured-products
```

Trả về toàn bộ danh sách sản phẩm nổi bật trong hệ thống (bao gồm cả `ACTIVE` và `INACTIVE`), sắp xếp theo `displayOrder ASC, createdAt DESC`.

#### Success response — 200

```json
{
  "statusCode": 200,
  "message": "Lấy danh sách sản phẩm nổi bật quản lý thành công.",
  "data": [
    {
      "id": 1,
      "productId": 100,
      "productName": "Tôn Hoa Sen 11 sóng vuông",
      "productStatus": "ACTIVE",
      "categoryId": 10,
      "categoryName": "Tôn sóng vuông",
      "brandId": 1,
      "brandName": "Tôn Hoa Sen",
      "primaryImageUrl": "https://pub-r2.dev/products/ton-hoa-sen-11-song.jpg",
      "displayOrder": 1,
      "status": "ACTIVE",
      "createdAt": "2026-11-16T00:00:00Z",
      "updatedAt": "2026-11-16T00:00:00Z",
      "priceVisible": true
    }
  ],
  "timestamp": "2026-11-16T10:00:00"
}
```

### 10.10.2 Get featured product detail

```http
GET /api/v1/manager/featured-products/{id}
```

#### Success response — 200

```json
{
  "statusCode": 200,
  "message": "Lấy thông tin sản phẩm nổi bật thành công.",
  "data": {
    "id": 1,
    "productId": 100,
    "productName": "Tôn Hoa Sen 11 sóng vuông",
    "productStatus": "ACTIVE",
    "categoryId": 10,
    "categoryName": "Tôn sóng vuông",
    "brandId": 1,
    "brandName": "Tôn Hoa Sen",
    "primaryImageUrl": "https://pub-r2.dev/products/ton-hoa-sen-11-song.jpg",
    "displayOrder": 1,
    "status": "ACTIVE",
    "createdAt": "2026-11-16T00:00:00Z",
    "updatedAt": "2026-11-16T00:00:00Z",
    "priceVisible": true
  },
  "timestamp": "2026-11-16T10:00:00"
}
```

### 10.10.3 Add product to featured products

```http
POST /api/v1/manager/featured-products
```

Chỉ cho phép thêm sản phẩm đang ở trạng thái `ACTIVE` và chưa tồn tại trong danh sách nổi bật chưa bị xóa mềm.

#### Request body

```json
{
  "productId": 100,
  "displayOrder": 1,
  "status": "ACTIVE"
}
```

#### Success response — 201

```json
{
  "statusCode": 201,
  "message": "Thêm sản phẩm nổi bật thành công.",
  "data": {
    "id": 1,
    "productId": 100,
    "productName": "Tôn Hoa Sen 11 sóng vuông",
    "productStatus": "ACTIVE",
    "categoryId": 10,
    "categoryName": "Tôn sóng vuông",
    "brandId": 1,
    "brandName": "Tôn Hoa Sen",
    "primaryImageUrl": "https://pub-r2.dev/products/ton-hoa-sen-11-song.jpg",
    "displayOrder": 1,
    "status": "ACTIVE",
    "createdAt": "2026-11-16T10:00:00Z",
    "updatedAt": null,
    "priceVisible": true
  },
  "timestamp": "2026-11-16T10:00:00"
}
```

#### Failure response — 400 (Sản phẩm đã tồn tại trong danh sách nổi bật)

```json
{
  "statusCode": 400,
  "message": "Sản phẩm 'Tôn Hoa Sen 11 sóng vuông' đã tồn tại trong danh sách nổi bật.",
  "data": null,
  "timestamp": "2026-11-16T10:00:00"
}
```

### 10.10.4 Update featured product configuration

```http
PUT /api/v1/manager/featured-products/{id}
```

Cập nhật thứ tự hiển thị hoặc bật/tắt trạng thái (`ACTIVE` / `INACTIVE`).

#### Request body

```json
{
  "displayOrder": 2,
  "status": "ACTIVE"
}
```

#### Success response — 200

```json
{
  "statusCode": 200,
  "message": "Cập nhật sản phẩm nổi bật thành công.",
  "data": {
    "id": 1,
    "productId": 100,
    "productName": "Tôn Hoa Sen 11 sóng vuông",
    "productStatus": "ACTIVE",
    "categoryId": 10,
    "categoryName": "Tôn sóng vuông",
    "brandId": 1,
    "brandName": "Tôn Hoa Sen",
    "primaryImageUrl": "https://pub-r2.dev/products/ton-hoa-sen-11-song.jpg",
    "displayOrder": 2,
    "status": "ACTIVE",
    "createdAt": "2026-11-16T10:00:00Z",
    "updatedAt": "2026-11-16T10:05:00Z",
    "priceVisible": true
  },
  "timestamp": "2026-11-16T10:05:00"
}
```

### 10.10.5 Delete featured product (Soft Delete)

```http
DELETE /api/v1/manager/featured-products/{id}
```

Đánh dấu `isDeleted = true`, đưa sản phẩm ra khỏi danh sách nổi bật mà không xóa dữ liệu sản phẩm gốc.

#### Success response — 200

```json
{
  "statusCode": 200,
  "message": "Xóa sản phẩm nổi bật thành công.",
  "data": null,
  "timestamp": "2026-11-16T10:00:00"
}
```

---

# 11. Manager order APIs

## 11.1 List all orders

```http
GET /api/v1/manager/orders
```

Filters required by the current requirements:

```text
orderId
dateFrom
dateTo
customerName
customerPhone
customerEmail
status
```

Response `ManagerOrderSummaryResponse` bổ sung trường `paidAmount` (tổng tiền đã thanh toán từ `customer_debts`, `null` nếu đơn hàng chưa tạo công nợ).

### Request example

```json
{
  "dateFrom": "2026-09-01",
  "dateTo": "2026-10-01",
  "customerName": "Nguyen Van A",
  "status": "PENDING",
  "page": 0,
  "size": 20
}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "content": [
      {
        "orderId": 10025,
        "customer": {
          "userId": 1001,
          "fullName": "Nguyen Van A",
          "phone": "0987654321"
        },
        "status": "PENDING",
        "totalAmount": null,
        "createdAt": "2026-10-01T09:30:00"
      }
    ],
    "meta": {
      "page": 0,
      "size": 10,
      "totalElements": 1,
      "totalPages": 1
    }
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 403

```json
{
  "statusCode": 403,
  "data": null,
  "message": "You are not authorized to view all orders.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 11.2 Get order detail

```http
GET /api/v1/manager/orders/{orderId}
```

### Request example

```json
{}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "orderId": 10025,
    "customer": {
      "userId": 1001,
      "fullName": "Nguyen Van A",
      "phone": "0987654321"
    },
    "status": "PENDING",
    "totalAmount": null,
    "items": []
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 404

```json
{
  "statusCode": 404,
  "data": null,
  "message": "Order not found.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 11.3 Calculate order price

```http
POST /api/v1/manager/orders/{orderId}/calculate
```

For manufacturing items in V1:

```text
Gross = UnitPrice × (Size != null ? Size : 1) × Quantity
Item TotalPrice = max(0, Gross - ItemDiscountAmount)
SubtotalAmount = sum(Item TotalPrice)
Order TotalAmount = max(0, SubtotalAmount - OrderDiscountAmount)
```

Quản lý có thể tùy chọn:
1. Giảm giá theo đơn giá: truyền `unitPrice` mới trong `items`. Nếu không truyền, hệ thống tự động tra cứu từ bảng giá niêm yết `ProductPrice`.
2. Giảm giá theo số tiền: truyền `discountAmount` cho từng dòng hoặc cho toàn bộ đơn hàng.
3. Kết hợp cả hai: vừa giảm đơn giá, vừa giảm thêm số tiền thành tiền.

*Lưu ý:* Thao tác tính giá **không tự động chuyển trạng thái đơn hàng** (giữ nguyên `PENDING`, Quản lý có thể tính lại nhiều lần khi thỏa thuận giá thay đổi).

### Request example

```json
{
  "discountAmount": 100000,
  "items": [
    {
      "orderItemId": 1,
      "unitPrice": 95000,
      "discountAmount": 20000
    }
  ],
  "note": "Giảm 5k/m đơn giá và giảm 100k tổng hóa đơn"
}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "orderId": 10025,
    "status": "PENDING",
    "subtotalAmount": 4730000,
    "discountAmount": 100000,
    "totalAmount": 4630000,
    "receiverName": "Nguyen Van A",
    "receiverPhone": "0987654321",
    "shippingAddress": "123 Duong ABC",
    "items": [
      {
        "orderItemId": 1,
        "productId": 10,
        "productName": "Tôn sóng Hoa Sen",
        "unit": "m",
        "unitPrice": 95000,
        "discountAmount": 20000,
        "size": 5,
        "quantity": 10,
        "totalPrice": 4730000
      }
    ]
  },
  "message": "Tính giá đơn hàng thành công.",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 409

```json
{
  "statusCode": 409,
  "data": null,
  "message": "Không thể tính giá đơn hàng đang ở trạng thái 'COMPLETED'.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 11.4 Confirm order price

```http
POST /api/v1/manager/orders/{orderId}/confirm
```

Xác nhận chốt giá đơn hàng và chuyển trạng thái sang `CONFIRMED`.
Yêu cầu đơn hàng bắt buộc phải đã được tính giá trước đó (`totalAmount != null`). Thao tác này kích hoạt `confirmedAt` và bắt đầu thời hạn cho phép hủy đơn (`cancellationWindowMinutes`) của khách hàng.

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "orderId": 10025,
    "status": "CONFIRMED",
    "totalAmount": 4630000,
    "confirmedAt": "2026-10-01T10:05:00"
  },
  "message": "Xác nhận đơn hàng thành công.",
  "timestamp": "2026-10-01T10:05:00"
}
```

### Failure response — 400

```json
{
  "statusCode": 400,
  "data": null,
  "message": "Đơn hàng chưa được tính giá, không thể xác nhận.",
  "timestamp": "2026-10-01T10:05:00"
}
```

## 11.5 Cancel order

```http
POST /api/v1/manager/orders/{orderId}/cancel
```

Quản lý có thể hủy đơn hàng ở các trạng thái: `PENDING`, `CONFIRMED`, `PROCESSING`, và **`SHIPPING`**.
Lý do hủy là tùy chọn (optional).

### Request example

```json
{
  "reason": "Khách hàng từ chối nhận hàng lúc giao"
}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "orderId": 10025,
    "status": "CANCELLED",
    "cancellationReason": "Khách hàng từ chối nhận hàng lúc giao"
  },
  "message": "Hủy đơn hàng thành công.",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 409

```json
{
  "statusCode": 409,
  "data": null,
  "message": "Không thể hủy đơn hàng đang ở trạng thái 'COMPLETED'.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 11.6 Update order status

```http
PATCH /api/v1/manager/orders/{orderId}/status
```

Cập nhật trạng thái tiến trình đơn hàng tuần tự: `CONFIRMED -> PROCESSING -> SHIPPING -> COMPLETED`.

### Request example

```json
{
  "status": "PROCESSING",
  "reason": "Đã bắt đầu chuẩn bị hàng"
}
```

`reason` here may be optional unless a later business rule makes it mandatory for a specific transition.

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "orderId": 10025,
    "status": "PROCESSING"
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 409

```json
{
  "statusCode": 409,
  "data": null,
  "message": "Invalid order status transition.",
  "timestamp": "2026-10-01T10:00:00"
}
```

Every successful status transition must append an `OrderStatusHistory` record.

## 11.7 Undo cancel order (Manager / Admin)

```http
POST /api/v1/manager/orders/{orderId}/undo-cancel
```

Quản lý / Admin thực hiện hoàn tác hủy đơn hàng đã lỡ tay hủy.
- **Ràng buộc:** Chỉ áp dụng cho đơn hàng đang ở trạng thái `CANCELLED` và do Quản lý/Admin hủy. Quản lý **không thể** hoàn tác đơn hàng do khách hàng chủ động hủy (để tôn trọng quyết định của khách).
- **Trạng thái khôi phục:** Trở về trạng thái ngay trước khi bị hủy (`PENDING`, `CONFIRMED`, `PROCESSING`, `SHIPPING`). Mốc thời gian `confirmedAt` cũ được giữ nguyên (không bị reset).
- **Thời hạn:** Quản lý/Admin **không bị giới hạn** thời gian 60 phút.
- **Request Body:** Không có request body (không cần lý do).
- **Thông báo:** Khách hàng (chủ đơn) vẫn nhận được thông báo in-app và email (`ORDER_RESTORED`) khi đơn hàng được khôi phục.

### Request example

```http
POST /api/v1/manager/orders/10025/undo-cancel
Authorization: Bearer <manager_jwt>
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "orderId": 10025,
    "status": "PROCESSING",
    "subtotalAmount": 5000000,
    "discountAmount": 0,
    "totalAmount": 5000000,
    "receiverName": "Nguyen Van A",
    "receiverPhone": "0987654321",
    "shippingAddress": "123 Duong ABC",
    "cancellationReason": null,
    "cancelledAt": null,
    "confirmedAt": "2026-10-01T09:30:00",
    "items": [],
    "statusHistories": []
  },
  "message": "Hoàn tác hủy đơn hàng thành công.",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 400

```json
{
  "statusCode": 400,
  "data": null,
  "message": "Đơn hàng này do khách hàng chủ động hủy, Quản lý không thể thực hiện hoàn tác.",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 409

```json
{
  "statusCode": 409,
  "data": null,
  "message": "Không thể hoàn tác đơn hàng không ở trạng thái CANCELLED. Trạng thái hiện tại: CONFIRMED",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 11.8 Update order info (Manager / Admin)

```http
PATCH /api/v1/manager/orders/{orderId}/delivery-info
```

Admin hoặc Quản lý cập nhật khách hàng (`customerId`), người nhận, số điện thoại người nhận và địa chỉ giao hàng cho đơn hàng.
- **Ràng buộc:** Được phép ở mọi trạng thái ngoại trừ `COMPLETED` và `CANCELLED`. Nếu `customerId` thay đổi và đơn hàng đã phát sinh công nợ (`customer_debts`), hệ thống tự động đồng bộ `customer` sang khách hàng mới.

### Request example

```json
{
  "customerId": 25,
  "receiverName": "Trần Văn C",
  "receiverPhone": "0912345678",
  "shippingAddress": "Số 10 Đường Giải Phóng, Hà Nội"
}
```

---

# 12. Admin user APIs

## 12.1 List users

```http
GET /api/v1/admin/users
```

Filters:

```text
keyword
role
status
```

### Request example

```json
{
  "keyword": "Nguyen",
  "role": "CUSTOMER",
  "status": "ACTIVE",
  "page": 0,
  "size": 20
}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "content": [
      {
        "userId": 1001,
        "fullName": "Nguyen Van A",
        "email": "user@example.com",
        "phone": "0987654321",
        "roles": ["CUSTOMER"],
        "status": "ACTIVE"
      }
    ],
    "meta": {
      "page": 0,
      "size": 10,
      "totalElements": 1,
      "totalPages": 1
    }
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 403

```json
{
  "statusCode": 403,
  "data": null,
  "message": "You are not authorized to manage users.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 12.2 Lock user

```http
POST /api/v1/admin/users/{userId}/lock
```

### Request example

```json
{}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "userId": 1001,
    "status": "LOCKED"
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 409

```json
{
  "statusCode": 409,
  "data": null,
  "message": "User is already locked or cannot be locked.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 12.3 Unlock user

```http
POST /api/v1/admin/users/{userId}/unlock
```

### Request example

```json
{}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "userId": 1001,
    "status": "ACTIVE"
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 409

```json
{
  "statusCode": 409,
  "data": null,
  "message": "User is already active or cannot be unlocked.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 12.4 Delete user

```http
DELETE /api/v1/admin/users/{userId}
```

Deletion is permanent and cannot be restored.

Because orders and audit records may reference users, the implementation must reject destructive deletion when the database integrity/business-history rules would be violated.

### Request example

```json
{}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": null,
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 409

```json
{
  "statusCode": 409,
  "data": null,
  "message": "User cannot be permanently deleted because historical records depend on this account.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 12.5 Get user detail

```http
GET /api/v1/admin/users/{userId}
```

Requires permission `USER_VIEW_DETAIL` (`ADMIN`). Returns `UserProfileResponse` including `createdAt`.

## 12.6 Get user addresses (paginated)

```http
GET /api/v1/admin/users/{userId}/addresses?page=0&size=5
```

Requires permission `USER_ADDRESS_VIEW` (`ADMIN`). Returns `PageResponse<AddressResponse>`.

## 12.7 Get user orders (paginated)

```http
GET /api/v1/admin/users/{userId}/orders?page=0&size=4
```

Requires permission `USER_ORDER_VIEW` (`ADMIN`). Returns `PageResponse<ManagerOrderSummaryResponse>`.

## 12.8 Suggest users (Admin RAM search)

```http
GET /api/v1/admin/users/suggestions?keyword=nguyen&limit=7
```

Requires permission `USER_SUGGESTIONS_VIEW` (`ADMIN`). Returns `List<UserSearchSuggestionResponse>` (`userId`, `fullName`, `email`, `phone`, `role`, `status`) matched from the in-memory RAM index across name (unaccented & fuzzy), email, and phone.

---

# 13. Admin Manager-account APIs

## 13.1 Create Manager account

```http
POST /api/v1/admin/managers
```

Admin provisions a Manager account by Google identity. No local password is created for the Manager.

The expected business flow is:

```text
Admin enters Manager Google email / identity
    ↓
Backend creates or provisions Manager account
    ↓
Manager later authenticates through Google
    ↓
Backend recognizes the provisioned Google identity
    ↓
Manager receives application JWT access token + refresh token
```

The exact Google account-linking payload remains `TBD` until the frontend/admin onboarding flow is finalized.

### Request example

```json
{
  "email": "manager@example.com",
  "fullName": "Manager A"
}
```

### Success response — 201

```json
{
  "statusCode": 201,
  "data": {
    "userId": 2001,
    "fullName": "Manager A",
    "email": "manager@example.com",
    "roles": ["MANAGER"],
    "authProvider": "GOOGLE",
    "status": "ACTIVE"
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 409

```json
{
  "statusCode": 409,
  "data": null,
  "message": "A user already exists for this Google email.",
  "timestamp": "2026-10-01T10:00:00"
}
```

---

# 14. Admin permission APIs

## 14.0 List roles & permissions catalog

```http
GET /api/v1/admin/roles
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": [
    {
      "id": 1,
      "roleCode": "ADMIN",
      "roleName": "Quản trị viên",
      "description": "Vai trò có toàn quyền quản trị hệ thống"
    }
  ],
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

```http
GET /api/v1/admin/permissions
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": [
    {
      "id": 1,
      "permissionName": "PRODUCT_PRICE_VIEW",
      "module": "PRODUCT",
      "apiPath": "/api/v1/products/price",
      "method": "GET",
      "description": "Xem giá sản phẩm (quyền cấu hình được bởi Admin)"
    }
  ],
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 14.1 View role permissions

```http
GET /api/v1/admin/roles/{roleId}/permissions
```

### Request example

```json
{}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "roleId": 3,
    "roleName": "CUSTOMER",
    "permissions": [
      "PRODUCT_VIEW",
      "ORDER_CREATE",
      "ORDER_VIEW_OWN"
    ]
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 404

```json
{
  "statusCode": 404,
  "data": null,
  "message": "Role not found.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 14.2 Replace role permissions

```http
PUT /api/v1/admin/roles/{roleId}/permissions
```

### Request example

```json
{
  "permissions": [
    "PRODUCT_VIEW",
    "PRODUCT_PRICE_VIEW"
  ]
}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "roleId": 3,
    "roleName": "CUSTOMER",
    "permissions": [
      "PRODUCT_VIEW",
      "PRODUCT_PRICE_VIEW"
    ]
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 400

```json
{
  "statusCode": 400,
  "data": null,
  "message": "One or more permissions are invalid.",
  "timestamp": "2026-10-01T10:00:00"
}
```

This is the mechanism used by Admin to enable Customer price visibility without changing business code.

---

# 15. Admin system-setting APIs

## 15.1 List settings

```http
GET /api/v1/admin/settings
```

### Request example

```json
{}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": [
    {
      "key": "ORDER_CUSTOMER_CANCELLATION_WINDOW_MINUTES",
      "value": "30",
      "dataType": "INT",
      "description": "Thời gian tối đa (phút) khách hàng được phép hủy đơn hàng sau khi tạo đơn hoặc sau khi Quản lý chốt giá",
      "updatedAt": "2026-10-01T10:00:00Z"
    }
  ],
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 403

```json
{
  "statusCode": 403,
  "data": null,
  "message": "You are not authorized to view system settings.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 15.2 Update setting

```http
PUT /api/v1/admin/settings/{key}
```

### Request example

```json
{
  "value": "60"
}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "key": "ORDER_CUSTOMER_CANCELLATION_WINDOW_MINUTES",
    "value": "60",
    "dataType": "INT",
    "description": "Thời gian tối đa (phút) khách hàng được phép hủy đơn hàng sau khi tạo đơn hoặc sau khi Quản lý chốt giá",
    "updatedAt": "2026-10-01T10:00:00Z"
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 400

```json
{
  "statusCode": 400,
  "data": null,
  "message": "Invalid setting value.",
  "timestamp": "2026-10-01T10:00:00"
}
```

All changes must be audited.

---

# 15.3 Admin brand management APIs

## 15.3.1 List brands

```http
GET /api/v1/admin/brands
```

Query parameters:
- `name`: search by brand name
- `status`: `ACTIVE` | `LOCKED`
- `page`: default 0
- `size`: default 10

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "result": [
      {
        "brandId": 1,
        "brandName": "Hoa Sen",
        "status": "ACTIVE",
        "createdAt": "2026-10-01T10:00:00",
        "updatedAt": "2026-10-01T10:00:00"
      }
    ],
    "meta": {
      "page": 0,
      "size": 10,
      "totalElements": 1,
      "totalPages": 1
    }
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 15.3.2 Create brand

```http
POST /api/v1/admin/brands
```

### Request example

```json
{
  "brandName": "Đông Á"
}
```

### Success response — 201

```json
{
  "statusCode": 201,
  "data": {
    "brandId": 2,
    "brandName": "Đông Á",
    "status": "ACTIVE"
  },
  "message": "Tạo thương hiệu thành công.",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 409

```json
{
  "statusCode": 409,
  "data": null,
  "message": "Tên thương hiệu đã tồn tại.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 15.3.3 Update brand

```http
PATCH /api/v1/admin/brands/{brandId}
```

### Request example

```json
{
  "brandName": "Tôn Đông Á (cập nhật)"
}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "brandId": 2,
    "brandName": "Tôn Đông Á (cập nhật)",
    "status": "ACTIVE"
  },
  "message": "Cập nhật thương hiệu thành công.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 15.3.4 Lock / Unlock brand

```http
POST /api/v1/admin/brands/{brandId}/lock
POST /api/v1/admin/brands/{brandId}/unlock
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "brandId": 2,
    "status": "LOCKED"
  },
  "message": "Khóa thương hiệu thành công.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 15.3.5 Delete brand

```http
DELETE /api/v1/admin/brands/{brandId}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": null,
  "message": "Xóa thương hiệu thành công.",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 409

```json
{
  "statusCode": 409,
  "data": null,
  "message": "Không thể xóa thương hiệu vì đang được sử dụng bởi các sản phẩm hiện có.",
  "timestamp": "2026-10-01T10:00:00"
}
```

---

# 15.4 Admin unit management APIs

## 15.4.1 List units

```http
GET /api/v1/admin/units
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "result": [
      {
        "unitId": 1,
        "unitName": "m",
        "status": "ACTIVE",
        "createdAt": "2026-10-01T10:00:00",
        "updatedAt": "2026-10-01T10:00:00"
      }
    ],
    "meta": {
      "page": 0,
      "size": 10,
      "totalElements": 1,
      "totalPages": 1
    }
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 15.4.2 Create unit

```http
POST /api/v1/admin/units
```

### Request example

```json
{
  "unitName": "cuộn"
}
```

### Success response — 201

```json
{
  "statusCode": 201,
  "data": {
    "unitId": 3,
    "unitName": "cuộn",
    "status": "ACTIVE"
  },
  "message": "Tạo đơn vị tính thành công.",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 409

```json
{
  "statusCode": 409,
  "data": null,
  "message": "Đơn vị tính đã tồn tại.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 15.4.3 Update unit

```http
PATCH /api/v1/admin/units/{unitId}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "unitId": 3,
    "unitName": "cuộn lớn",
    "status": "ACTIVE"
  },
  "message": "Cập nhật đơn vị tính thành công.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 15.4.4 Lock / Unlock unit

```http
POST /api/v1/admin/units/{unitId}/lock
POST /api/v1/admin/units/{unitId}/unlock
```

## 15.4.5 Delete unit

```http
DELETE /api/v1/admin/units/{unitId}
```

### Failure response — 409

```json
{
  "statusCode": 409,
  "data": null,
  "message": "Không thể xóa đơn vị tính vì đang được sử dụng trong bảng giá sản phẩm.",
  "timestamp": "2026-10-01T10:00:00"
}
```

---

# 15.5 Admin color management APIs

## 15.5.1 List colors

```http
GET /api/v1/admin/colors
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "result": [
      {
        "colorId": 1,
        "colorName": "Xanh ngọc",
        "imageUrl": "https://cdn.example.com/colors/xanh-ngoc.png",
        "status": "ACTIVE",
        "createdAt": "2026-10-01T10:00:00",
        "updatedAt": "2026-10-01T10:00:00"
      }
    ],
    "meta": {
      "page": 0,
      "size": 10,
      "totalElements": 1,
      "totalPages": 1
    }
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 15.5.2 Create color

```http
POST /api/v1/admin/colors
```

Hỗ trợ 2 phương thức gửi dữ liệu:

### Phương thức 1: `multipart/form-data` (Khuyến nghị cho UI / 1 bước hoàn tất)
Tải trực tiếp tệp ảnh mẫu kèm tên màu sắc trong cùng 1 request qua DTO `ColorUploadRequest`:
- `colorName` (Text, bắt buộc, tối đa 100 ký tự)
- `image` (File, tùy chọn, định dạng JPEG/PNG/WebP, tối đa 5MB) hoặc `images` (List File, tối đa 1 ảnh)
- `imageUrl` (Text, tùy chọn, nếu không tải tệp)

Hệ thống sẽ kiểm tra nghiêm ngặt: nếu số lượng ảnh tải lên vượt quá 1 sẽ trả về lỗi 400 Bad Request ("Mỗi màu sắc chỉ được phép có tối đa 1 ảnh mẫu.").

```http
POST /api/v1/admin/colors
Authorization: Bearer <admin_jwt>
Content-Type: multipart/form-data

--boundary
Content-Disposition: form-data; name="colorName"

Xanh rêu
--boundary
Content-Disposition: form-data; name="image"; filename="xanh-reu.png"
Content-Type: image/png

<binary data>
--boundary--
```

### Phương thức 2: `application/json` (Dành cho client đã có sẵn URL ảnh)

```http
POST /api/v1/admin/colors
Authorization: Bearer <admin_jwt>
Content-Type: application/json
```

```json
{
  "colorName": "Xanh rêu",
  "imageUrl": "https://pub-your-id.r2.dev/colors/xanh-reu.png"
}
```

### Success response — 201

```json
{
  "statusCode": 201,
  "data": {
    "id": 3,
    "colorName": "Xanh rêu",
    "imageUrl": "https://pub-your-id.r2.dev/colors/abc-xyz-xanh-reu.png",
    "status": "ACTIVE",
    "createdAt": "2026-10-01T10:00:00Z",
    "updatedAt": "2026-10-01T10:00:00Z"
  },
  "message": "Tạo màu sắc thành công.",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 409

```json
{
  "statusCode": 409,
  "data": null,
  "message": "Tên màu sắc 'Xanh rêu' đã tồn tại.",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response when more than 1 image is uploaded — 400

```json
{
  "statusCode": 400,
  "data": null,
  "message": "Mỗi màu sắc chỉ được phép có tối đa 1 ảnh mẫu.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 15.5.3 Update color

```http
PATCH /api/v1/admin/colors/{colorId}
```

Hỗ trợ cả 2 định dạng:
- `multipart/form-data`: DTO `ColorUploadRequest` gồm `colorName` (bắt buộc), `image` (hoặc `images`, tùy chọn, tối đa 1 ảnh), `imageUrl` (tùy chọn). Hệ thống sẽ kiểm tra nghiêm ngặt: nếu số lượng ảnh tải lên vượt quá 1 sẽ trả về lỗi 400 Bad Request ("Mỗi màu sắc chỉ được phép có tối đa 1 ảnh mẫu.").
- `application/json`: payload `ColorRequest` gồm `colorName` và `imageUrl`.

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "id": 3,
    "colorName": "Xanh rêu nhạt",
    "imageUrl": "https://pub-your-id.r2.dev/colors/new-xanh-reu.png",
    "status": "ACTIVE",
    "createdAt": "2026-10-01T10:00:00Z",
    "updatedAt": "2026-10-01T10:30:00Z"
  },
  "message": "Cập nhật màu sắc thành công.",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response when more than 1 image is uploaded — 400

```json
{
  "statusCode": 400,
  "data": null,
  "message": "Mỗi màu sắc chỉ được phép có tối đa 1 ảnh mẫu.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 15.5.4 Lock / Unlock color

```http
POST /api/v1/admin/colors/{colorId}/lock
POST /api/v1/admin/colors/{colorId}/unlock
```

## 15.5.5 Delete color

```http
DELETE /api/v1/admin/colors/{colorId}
```

### Failure response — 409

```json
{
  "statusCode": 409,
  "data": null,
  "message": "Không thể xóa màu sắc vì đang được liên kết với các biến thể sản phẩm.",
  "timestamp": "2026-10-01T10:00:00"
}
```

---

# 16. Admin system-log APIs

## 16.1 Search system logs

```http
GET /api/v1/admin/system-logs
```

Filters:

```text
role
activity
fromDate
toDate
name
phone
email
actorId
entityType
actionGroup
status
keyword
```

System logs are audit records and are not exposed through destructive delete APIs.

### Request example

```json
{
  "role": "MANAGER",
  "activity": "PRODUCT_UPDATE",
  "fromDate": "2026-10-01",
  "toDate": "2026-10-01",
  "page": 0,
  "size": 20
}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "result": [
      {
        "logId": 9001,
        "userId": 2001,
        "actorName": "Trần Văn B",
        "actorEmail": "manager@hmp.vn",
        "actorRole": "ROLE_MANAGER",
        "activity": "PRODUCT_UPDATE",
        "entityType": "PRODUCT",
        "entityId": 100,
        "entityCode": "#SP100",
        "description": "Updated product 100",
        "deviceInfo": "Chrome 131 trên Windows 10",
        "ipAddress": "127.0.0.1",
        "status": "SUCCESS",
        "createdAt": "2026-10-01T09:40:00Z"
      }
    ],
    "meta": {
      "page": 0,
      "size": 20,
      "totalElements": 1,
      "totalPages": 1
    }
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 403

```json
{
  "statusCode": 403,
  "data": null,
  "message": "You are not authorized to view system logs.",
  "timestamp": "2026-10-01T10:00:00"
}
```

## 16.2 Get system-log detail

```http
GET /api/v1/admin/system-logs/{logId}
```

### Request example

```json
{}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "logId": 9001,
    "userId": 2001,
    "actorName": "Trần Văn B",
    "actorEmail": "manager@hmp.vn",
    "actorRole": "ROLE_MANAGER",
    "activity": "PRODUCT_UPDATE",
    "entityType": "PRODUCT",
    "entityId": 100,
    "entityCode": "#SP100",
    "description": "Updated product 100",
    "oldValue": "...",
    "newValue": "...",
    "ipAddress": "127.0.0.1",
    "deviceInfo": "Chrome 131 trên Windows 10",
    "userAgent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/131.0.0.0",
    "httpMethod": "PUT",
    "endpoint": "/api/v1/manager/products/100",
    "status": "SUCCESS",
    "errorMessage": null,
    "createdAt": "2026-10-01T09:40:00"
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 404

```json
{
  "statusCode": 404,
  "data": null,
  "message": "System log not found.",
  "timestamp": "2026-10-01T10:00:00"
}
```

---

# 17. Notification APIs

## 17.1 Get own notifications

```http
GET /api/v1/notifications
```

Lấy danh sách thông báo phân trang của người dùng hiện tại (sắp xếp theo thời gian mới nhất lên đầu).

### Query parameters

```text
page # int, optional (0-indexed, mặc định từ app.pagination.default-page)
size # int, optional (mặc định từ app.pagination.default-page-size)
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "result": [
      {
        "notificationId": 5001,
        "type": "ORDER_CONFIRMED",
        "title": "Đơn hàng đã được xác nhận",
        "message": "Đơn hàng #10025 đã được Quản lý xác nhận giá. Vào đây để xem chi tiết và hủy trong vòng 30 phút nếu không đồng ý.",
        "relatedEntityType": "ORDER",
        "relatedEntityId": 10025,
        "isRead": false,
        "createdAt": "2026-10-01T09:50:00",
        "readAt": null
      }
    ],
    "meta": {
      "page": 0,
      "size": 20,
      "totalElements": 1,
      "totalPages": 1
    }
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 401

```json
{
  "statusCode": 401,
  "data": null,
  "message": "Authentication is required.",
  "timestamp": "2026-10-01T10:00:00"
}
```

---

## 17.2 Get unread notification count

```http
GET /api/v1/notifications/unread-count
```

Lấy tổng số lượng thông báo chưa đọc của người dùng hiện tại phục vụ hiển thị badge số đỏ trên giao diện người dùng.

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "unreadCount": 3
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 401

```json
{
  "statusCode": 401,
  "data": null,
  "message": "Authentication is required.",
  "timestamp": "2026-10-01T10:00:00"
}
```

---

## 17.3 Mark notification as read

```http
POST /api/v1/notifications/{notificationId}/read
```

### Request example

```json
{}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "notificationId": 5001,
    "type": "ORDER_CONFIRMED",
    "title": "Đơn hàng đã được xác nhận",
    "message": "Đơn hàng #10025 đã được Quản lý xác nhận giá. Vào đây để xem chi tiết và hủy trong vòng 30 phút nếu không đồng ý.",
    "relatedEntityType": "ORDER",
    "relatedEntityId": 10025,
    "isRead": true,
    "createdAt": "2026-10-01T09:50:00",
    "readAt": "2026-10-01T10:00:00"
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 404

```json
{
  "statusCode": 404,
  "data": null,
  "message": "Không tìm thấy Thông báo với mã: 5001",
  "timestamp": "2026-10-01T10:00:00"
}
```

---

## 17.4 Mark all notifications as read

```http
POST /api/v1/notifications/read-all
```

### Request example

```json
{}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "updatedCount": 5
  },
  "message": "Thành công",
  "timestamp": "2026-10-01T10:00:00"
}
```

### Failure response — 401

```json
{
  "statusCode": 401,
  "data": null,
  "message": "Authentication is required.",
  "timestamp": "2026-10-01T10:00:00"
}
```

---

# 17.5 File Storage & Upload APIs

## 17.5.1 Upload Image File

Upload tệp hình ảnh (PNG, JPEG, WEBP, GIF) lên Cloudflare R2 Object Storage phục vụ ảnh sản phẩm, ảnh mẫu màu sắc, logo thương hiệu.

```http
POST /api/v1/files/upload
```

### Request Headers
- `Content-Type`: `multipart/form-data`
- `Authorization`: `Bearer <token>` (Yêu cầu quyền `FILE_UPLOAD` — ADMIN hoặc MANAGER)

### Form-data Parameters
- `file` (MultipartFile, required): Dữ liệu nhị phân của tệp ảnh (tối đa 5MB).
- `folder` (string, optional, default: `"general"`): Thư mục con phân loại trên storage (ví dụ: `"colors"`, `"products"`, `"brands"`).

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "fileUrl": "https://pub-xxx.r2.dev/colors/6d1ce6d3-f82d-4ed7-98cd-1c20ccb43db5.png",
    "originalName": "mau-ton-xanh.png",
    "storedName": "6d1ce6d3-f82d-4ed7-98cd-1c20ccb43db5.png",
    "contentType": "image/png",
    "size": 102400
  },
  "message": "Tải tệp lên thành công.",
  "timestamp": "2026-11-10T00:30:00"
}
```

### Failure response — 400 (Tệp không hợp lệ / dung lượng vượt quá giới hạn)

```json
{
  "statusCode": 400,
  "data": null,
  "message": "Kích thước tệp vượt quá giới hạn tối đa cho phép (5MB).",
  "timestamp": "2026-11-10T00:30:00"
}
```

### Failure response — 403 (Không có quyền FILE_UPLOAD)

```json
{
  "statusCode": 403,
  "data": null,
  "message": "Không có quyền thực hiện thao tác này.",
  "timestamp": "2026-11-10T00:30:00"
}
```

---

## 17.5.2 Cấp Presigned PUT URL tải ảnh trực tiếp lên Cloudflare R2

```http
POST /api/v1/files/presigned-urls
```

### Request Headers
- `Content-Type`: `application/json`
- `Authorization`: `Bearer <token>` (Yêu cầu quyền `FILE_UPLOAD` — ADMIN hoặc MANAGER)

### Request Body
```json
{
  "files": [
    {
      "fileName": "ton-song.webp",
      "contentType": "image/webp",
      "fileSize": 184320,
      "folder": "products"
    }
  ]
}
```
- `files`: Danh sách từ 1 đến 15 tệp ảnh.
- `folder`: Chỉ chấp nhận `products`, `colors`, `debts`, `brands`, `general`.
- `contentType`: `image/jpeg`, `image/png`, `image/webp`, `image/gif`.
- `fileSize`: `1` đến `5242880` bytes (5MB).

### Success response — 200
```json
{
  "statusCode": 200,
  "data": [
    {
      "uploadUrl": "https://<accountId>.r2.cloudflarestorage.com/<bucket>/products/<uuid>.webp?...",
      "fileUrl": "https://pub-xxx.r2.dev/products/<uuid>.webp",
      "objectKey": "products/<uuid>.webp",
      "originalName": "ton-song.webp",
      "contentType": "image/webp",
      "expiresInSeconds": 300,
      "requiredHeaders": {
        "Content-Type": "image/webp",
        "Cache-Control": "public, max-age=31536000, immutable"
      }
    }
  ],
  "message": "Cấp URL tải ảnh trực tiếp thành công.",
  "timestamp": "2026-12-28T23:55:00"
}
```

---

# 17.6 Customer Cart APIs

Tất cả các endpoint giỏ hàng yêu cầu xác thực (`ROLE_CUSTOMER`, `ROLE_MANAGER`, hoặc `ROLE_ADMIN`). Mỗi khách hàng có duy nhất 1 giỏ hàng gắn với `userId`. Danh sách sản phẩm trong giỏ luôn được sắp xếp theo `updated_at DESC`.

## 17.6.1 Get Cart

```http
GET /api/v1/cart
Authorization: Bearer <customer_jwt>
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "cartId": 50,
    "totalItems": 2,
    "items": [
      {
        "cartItemId": 12,
        "productId": 100,
        "productName": "Máng xối Inox 304",
        "primaryImageUrl": "https://pub-xxx.r2.dev/products/mang-xoi.png",
        "productType": {
          "id": 2,
          "code": "GUTTER",
          "name": "Máng xối",
          "note": "Chiều cao thành ngoài × Chiều rộng đáy × Chiều cao thành trong × Mép gập nép"
        },
        "variantId": 1001,
        "variantName": "Inox dày 0.4mm",
        "colorId": 1,
        "colorName": "Trắng inox",
        "unitId": 2,
        "unitName": "cây",
        "size": 2.4,
        "dimensions": "Thành 15cm x Đáy 20cm x Thành 20cm, móc 1.5cm",
        "quantity": 5,
        "unitPrice": 120000,
        "totalPrice": 1440000,
        "priceVisible": true,
        "productStatus": "ACTIVE",
        "isAvailable": true,
        "createdAt": "2026-11-25T10:00:00",
        "updatedAt": "2026-11-25T10:30:00"
      }
    ]
  },
  "message": "Lấy thông tin giỏ hàng thành công.",
  "timestamp": "2026-11-25T10:30:00"
}
```

## 17.6.2 Get Cart Item Count (Badge)

```http
GET /api/v1/cart/count
Authorization: Bearer <customer_jwt>
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "totalCount": 5
  },
  "message": "Lấy số lượng món trong giỏ hàng thành công.",
  "timestamp": "2026-11-25T10:30:00"
}
```

## 17.6.3 Add Item to Cart

```http
POST /api/v1/cart/items
Authorization: Bearer <customer_jwt>
Content-Type: application/json
```

```json
{
  "productId": 100,
  "variantId": 1001,
  "colorId": 1,
  "unitId": 2,
  "size": 2.4,
  "dimensions": "Thành 15cm x Đáy 20cm x Thành 20cm, móc 1.5cm",
  "quantity": 5
}
```

*Quy tắc gộp dòng (Deduplication):* Nếu sản phẩm đã tồn tại trong giỏ với cùng `productId`, `variantId`, `colorId`, `unitId`, `size` và `dimensions`, hệ thống sẽ tự động cộng dồn `quantity` thay vì thêm dòng mới.

### Success response — 201

```json
{
  "statusCode": 201,
  "data": {
    "cartItemId": 12,
    "quantity": 5,
    "size": 2.4,
    "dimensions": "Thành 15cm x Đáy 20cm x Thành 20cm, móc 1.5cm"
  },
  "message": "Thêm sản phẩm vào giỏ hàng thành công.",
  "timestamp": "2026-11-25T10:30:00"
}
```

## 17.6.4 Update Cart Item

```http
PATCH /api/v1/cart/items/{cartItemId}
Authorization: Bearer <customer_jwt>
Content-Type: application/json
```

```json
{
  "quantity": 10,
  "size": 2.4,
  "dimensions": "Thành 15cm x Đáy 20cm x Thành 20cm, móc 1.5cm"
}
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "cartItemId": 12,
    "quantity": 10,
    "size": 2.4,
    "dimensions": "Thành 15cm x Đáy 20cm x Thành 20cm, móc 1.5cm"
  },
  "message": "Cập nhật sản phẩm trong giỏ hàng thành công.",
  "timestamp": "2026-11-25T10:35:00"
}
```

## 17.6.5 Remove Cart Item

```http
DELETE /api/v1/cart/items/{cartItemId}
Authorization: Bearer <customer_jwt>
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": null,
  "message": "Xóa sản phẩm khỏi giỏ hàng thành công.",
  "timestamp": "2026-11-25T10:40:00"
}
```

## 17.6.6 Clear All Cart Items

```http
DELETE /api/v1/cart/clear
Authorization: Bearer <customer_jwt>
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": null,
  "message": "Đã làm trống giỏ hàng.",
  "timestamp": "2026-11-25T10:40:00"
}
```

---

# 17.7 Delivery & Geo Verification APIs

## 17.7.1 Get Store Info

Public API retrieving workshop location coordinates, maximum delivery service radius, and contact hotline.

```http
GET /api/v1/delivery/store-info
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "storeName": "Xưởng Cán Tôn HMP",
    "storeAddress": "Thôn Liễn Sơn, Huyện Lập Thạch, Tỉnh Vĩnh Phúc",
    "storeLatitude": 21.352410,
    "storeLongitude": 105.541280,
    "maxRadiusKm": 25.0,
    "storeHotline": "0987654321",
    "goongMaptilesKey": "your-goong-maptiles-key"
  },
  "message": "Lấy thông tin cửa hàng thành công",
  "timestamp": "2026-11-27T02:00:00"
}
```

## 17.7.2 Check Delivery Distance

Public API checking geodesic distance (Haversine formula) from store center to customer coordinates.

```http
GET /api/v1/delivery/check-distance?lat=21.360000&lng=105.550000
```

### Success response — 200 (Within Radius)

```json
{
  "statusCode": 200,
  "data": {
    "distanceKm": 1.22,
    "maxRadiusKm": 25.0,
    "withinRadius": true,
    "storeName": "Xưởng Cán Tôn HMP",
    "storeAddress": "Thôn Liễn Sơn, Huyện Lập Thạch, Tỉnh Vĩnh Phúc",
    "storeHotline": "0987654321"
  },
  "message": "Kiểm tra khoảng cách giao hàng thành công",
  "timestamp": "2026-11-27T02:00:00"
}
```

### Success response — 200 (Out of Radius)

```json
{
  "statusCode": 200,
  "data": {
    "distanceKm": 42.15,
    "maxRadiusKm": 25.0,
    "withinRadius": false,
    "storeName": "Xưởng Cán Tôn HMP",
    "storeAddress": "Thôn Liễn Sơn, Huyện Lập Thạch, Tỉnh Vĩnh Phúc",
    "storeHotline": "0987654321"
  },
  "message": "Kiểm tra khoảng cách giao hàng thành công",
  "timestamp": "2026-11-27T02:00:00"
}
```

## 17.7.3 Goong Place Autocomplete (Backend Proxy)

Public API proxying Goong Place Autocomplete (`GOONG_API_KEY` hidden on server, biased around store coordinates, protected by Redis IP rate limiting).

```http
GET /api/v1/delivery/places/autocomplete?input=Cho%20Thai%20Giang&sessionToken=550e8400-e29b-41d4-a716-446655440000
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": [
    {
      "placeId": "place_id_example",
      "description": "Chợ Thái Giang, Xã Thái Giang, Huyện Thái Thụy, Thái Bình",
      "mainText": "Chợ Thái Giang",
      "secondaryText": "Xã Thái Giang, Huyện Thái Thụy, Thái Bình"
    }
  ],
  "message": "Gợi ý địa điểm thành công",
  "timestamp": "2026-12-22T00:00:00"
}
```

## 17.7.4 Goong Place Detail (Backend Proxy + 24h Redis Cache)

```http
GET /api/v1/delivery/places/detail?placeId=place_id_example&sessionToken=550e8400-e29b-41d4-a716-446655440000
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "placeId": "place_id_example",
    "address": "Chợ Thái Giang, Xã Thái Giang, Huyện Thái Thụy, Thái Bình",
    "lat": 20.53916,
    "lng": 106.51688,
    "fallbackLevel": "NONE",
    "landmarkHint": null,
    "fallback": false
  },
  "message": "Tra cứu chi tiết địa điểm thành công",
  "timestamp": "2026-12-22T00:00:00"
}
```

## 17.7.5 Goong Multi-Tier Forward Geocode (Backend Proxy + 24h Redis Cache)

Resolves full rural address (`address` + `ward` + `district` + `province`) with automatic fallback to `WARD` or `DISTRICT` center when deep village landmarks are not yet indexed.

```http
GET /api/v1/delivery/geocode?address=Xom%204&ward=Xa%20Thai%20Giang&district=Huyen%20Thai%20Thuy&province=Thai%20Binh
```

### Success response — 200

```json
{
  "statusCode": 200,
  "data": {
    "placeId": "ward_thai_giang",
    "address": "Xã Thái Giang, Huyện Thái Thụy, Tỉnh Thái Bình",
    "lat": 20.5385,
    "lng": 106.5155,
    "fallbackLevel": "WARD",
    "landmarkHint": "Xóm 4",
    "fallback": true
  },
  "message": "Định vị địa chỉ thành công",
  "timestamp": "2026-12-22T00:00:00"
}
```

---

# 18. Authorization matrix

| Operation | Guest | Customer | Manager | Admin |
|---|---:|---:|---:|---:|
| Browse active products | Yes | Yes | Yes | Yes |
| View product price | No | Permission-controlled | Yes | Yes |
| Create order | No | Yes | No | No |
| View own orders | No | Yes | No | No |
| Cancel own order | No | Yes, within rule | No | No |
| Confirm own calculated order | No | Yes | No | No |
| Create/update/lock/unlock/delete categories | No | No | Yes | TBD |
| Create/update/lock/unlock/delete products | No | No | Yes | TBD |
| Calculate order | No | No | Yes | TBD |
| Update order status | No | No | Yes | TBD |
| Manage users | No | No | No | Yes |
| Create Manager Google account | No | No | No | Yes |
| Manage permissions | No | No | No | Yes |
| View system logs | No | No | No | Yes |
| Configure system settings | No | No | No | Yes |
| Manage brands (CRUD/Lock) | No | No | View only | Yes |
| Manage units (CRUD/Lock) | No | No | View only | Yes |
| Manage colors (CRUD/Lock) | No | No | View only | Yes |

`TBD` means the requirements do not yet define the full Admin scope for product/category/order operations.

---

# 19. Price visibility API rules

Price visibility is controlled by permission, not by hard-coded role checks in the controller.

```text
PRODUCT_PRICE_VIEW
```

Server-side rule:

```text
hasAuthority("PRODUCT_PRICE_VIEW")
```

### When the caller has the permission

The API may return:

```json
{
  "prices": {
    "m": 100000,
    "tam": 150000
  }
}
```

### When the caller does not have the permission

The API must not leak price values through any alternative field or endpoint.

```json
{
  "prices": null,
  "priceVisible": false
}
```

Order totals are a separate business concern. Once Manager calculates an order, the Customer may see that order's `totalAmount` so the Customer can decide whether to confirm.

---

# 20. Product price map contract

Product price is represented as a map/dictionary:

```text
Map<unit, price>
```

Example:

```json
{
  "m": 100000,
  "tam": 150000,
  "kg": 75000
}
```

Rules:

1. The map key is the configured selling unit.
2. The map value is the price for that unit.
3. Admin/Manager may manage price data according to the authorization rules.
4. Customer visibility depends on `PRODUCT_PRICE_VIEW`.
5. Order calculation must snapshot the selected unit and unit price into the order item so later product-price changes do not change historical order totals.

---

# 21. Lock and delete API contract

For resources that support both operations:

```text
POST   /resource/{id}/lock
POST   /resource/{id}/unlock
DELETE /resource/{id}
```

Behavior:

```text
LOCK
  -> reversible
  -> resource can later be UNLOCKED

DELETE
  -> permanent
  -> no RESTORE endpoint
  -> recreate the resource if it is needed again
```

The following business resources currently use this pattern where applicable:

```text
Category
Product
ProductVariant
Brand
Unit
Color
User account
```

Product images and customer addresses support permanent deletion where allowed.

System logs are append-only and are not physically deleted through the API.

---

# 22. Order status contract

Current status flow:

```text
PENDING
   ↓
WAITING_FOR_CUSTOMER_CONFIRMATION
   ↓
CONFIRMED
   ↓
PROCESSING
   ↓
SHIPPING
   ↓
COMPLETED
```

Cancellation branch:

```text
PENDING --------------------┐
WAITING_FOR_CUSTOMER_CONFIRMATION -> CANCELLED
CONFIRMED ------------------┘
```

Customer can cancel within the configured cancellation window. Manager can cancel according to the business rules. Cancellation reason is optional for every role.

Every status transition must create an `OrderStatusHistory` record.

---

# 23. Redis-related API behavior

Redis is used for temporary state and access token validation; PostgreSQL remains the authoritative store for all business data.

Relevant data:

```text
OTP
    -> Redis
    -> TTL

Access Token state
    -> Redis
    -> key = auth:access:{jti}
    -> TTL = JWT lifetime
```

Orders and order items are stored and processed directly in PostgreSQL without an external Redis order queue.

---

# 24. API implementation rules

1. Every controller response must use the standard envelope:

```json
{
  "statusCode": 200,
  "data": {},
  "message": "Thành công",
  "timestamp": "20xx-02-28T10:00:00"
}
```

2. Never add a `success: true/false` property.
3. Every endpoint documented in this file must have a concrete JSON success example and a concrete JSON failure example.
4. Use `201` for successful resource creation.
5. Use `200` for successful reads, state changes, and deletes so every API still returns the JSON envelope.
6. Validation and exception handling must be centralized where possible.
7. Authorization must be checked on the server.
8. Never trust a `userId` supplied by the client when the authenticated user identity is already available in the JWT/security context.
9. Never expose product prices to callers without `PRODUCT_PRICE_VIEW`.
10. Refresh-token values must not be returned in JSON; use the secure HttpOnly cookie contract.
11. Refresh-token storage must use a hash in PostgreSQL.
12. Access-token state must be registered in Redis by JWT `jti`.
13. Lock operations are reversible; delete operations are permanent.
14. Product price is stored/exposed as a unit-to-price map.
15. Any change to endpoint, request field, response field, authorization rule, or status transition must update this file together with the related architecture/database documentation.

---

# 25. Customer Debt APIs

## 25.1 Create debt (Manager / Admin)
`POST /api/v1/manager/debts` (`application/json` hoặc `multipart/form-data`, quyền `DEBT_MANAGE`).
- Body: `orderId` (bắt buộc), `originalAmount` (tùy chọn, mặc định `order.totalAmount`), `paidAmount` (tùy chọn, mặc định `0`, cho phép `0 <= paidAmount <= originalAmount`), `paymentMethod` (`CASH` | `BANK_TRANSFER`), `note`, `image` / `imageEvidence`.
- Nếu `paidAmount > 0`, tự động tạo bản ghi `DebtPayment` ban đầu tương ứng; nếu `remainingAmount == 0`, tự động đặt `isCompleted = true`, `completeAt = now`.

## 25.2 List all debts (Manager / Admin)
`GET /api/v1/manager/debts?keyword=&orderId=&isCompleted=&updatedFrom=&updatedTo=&page=0&size=20` (quyền `DEBT_VIEW_ALL`).

## 25.3 Get debt detail / by orderId (Manager / Admin)
- `GET /api/v1/manager/debts/{debtId}` (quyền `DEBT_VIEW_ALL`)
- `GET /api/v1/manager/orders/{orderId}/debt` (quyền `ORDER_VIEW_ALL`)

## 25.4 Record confirmed payment (Manager / Admin)
`POST /api/v1/manager/debts/{debtId}/payments` (`application/json` hoặc `multipart/form-data`, quyền `DEBT_MANAGE`).
- Body: `amount` (bắt buộc `> 0` và `<= remainingAmount`), `paymentMethod` (`CASH` | `BANK_TRANSFER`), `note`, `image` (upload R2 thư mục `debts`) / `imageEvidence`.

## 25.4b Update debt payment (Manager / Admin)
`PATCH /api/v1/manager/debts/{debtId}/payments/{paymentId}` (`application/json` hoặc `multipart/form-data`, quyền `DEBT_UPDATE`).
- Body: `amount` (bắt buộc `> 0`, sao cho `paidAmount - oldAmount + newAmount <= originalAmount`), `paymentMethod` (`CASH` | `BANK_TRANSFER`, tùy chọn), `note` (tùy chọn, tối đa 255 ký tự), `image` (upload R2 thư mục `debts`) / `imageEvidence` (tùy chọn).
- Hệ thống tự động tính lại `paidAmount`, `remainingAmount = originalAmount - paidAmount`, cập nhật `isCompleted` / `completeAt` tương ứng, đồng thời ghi nhật ký `DEBT_PAYMENT_UPDATED` với `DebtAuditSnapshot`.

## 25.5 Customer view own debts (Customer — Read-only)
- `GET /api/v1/debts?orderId=&isCompleted=&updatedFrom=&updatedTo=&page=0&size=20` (quyền `DEBT_VIEW_OWN`, luôn lọc cứng theo `customerId` từ JWT)
- `GET /api/v1/debts/{debtId}` (quyền `DEBT_VIEW_OWN`, trả 403 nếu xem công nợ của khách khác)
- `GET /api/v1/debts/order/{orderId}` (quyền `DEBT_VIEW_OWN`, tra cứu công nợ theo đơn hàng của chính khách hàng, trả 403 nếu đơn hàng/công nợ thuộc khách hàng khác)


## 25.6 Debt statistics by filter
- `GET /api/v1/manager/debts/stats?keyword=&orderId=&isCompleted=&updatedFrom=&updatedTo=` (quyền `DEBT_VIEW_ALL`)
- `GET /api/v1/debts/stats?orderId=&isCompleted=&updatedFrom=&updatedTo=` (quyền `DEBT_VIEW_OWN`, luôn lọc theo `customerId` từ JWT)
- Response `data`:
```json
{
  "totalDebts": 12,
  "pendingDebts": 8,
  "completedDebts": 4,
  "totalRemainingAmount": 45000000
}
```

## 11.8 Manager order statistics by filter
`GET /api/v1/manager/orders/stats?orderId=&dateFrom=&dateTo=&customerName=&customerPhone=&customerEmail=&status=` (quyền `ORDER_VIEW_ALL`)
- Response `data` (`totalAmount` tự động loại trừ các đơn có `status = CANCELLED`):
```json
{
  "totalOrders": 25,
  "pendingOrders": 5,
  "completedOrders": 14,
  "totalAmount": 320000000
}
```

## 26. Dashboard Overview (Admin & Manager)
- `GET /api/v1/admin/dashboard/overview` (quyền `ADMIN_DASHBOARD_VIEW`)
- `GET /api/v1/manager/dashboard/overview` (quyền `MANAGER_DASHBOARD_VIEW`, trường `activeUsersCount` chỉ tính `CUSTOMER` & `MANAGER`)
- Response `data`:
```json
{
  "activeProductsCount": 18,
  "currentMonthOrdersCount": 42,
  "activeUsersCount": 120,
  "currentYearUncompletedDebtsCount": 9,
  "currentYear": 2026,
  "monthlyOrders": [
    { "month": 1, "orderCount": 10 }
  ],
  "todayOrders": {
    "total": 6,
    "pending": 2,
    "confirmed": 1,
    "processing": 1,
    "shipping": 1,
    "completed": 1,
    "cancelled": 0
  },
  "recentCustomers": [
    {
      "userId": 101,
      "fullName": "Nguyễn Văn A",
      "createdAt": "2026-12-21T10:15:30Z",
      "status": "ACTIVE"
    }
  ]
}
```


## 27. Company Information (Public & Admin)
- `GET /api/v1/info` (Công khai, không yêu cầu token) — trả về danh sách 8 mục thông tin doanh nghiệp theo `id ASC` (`id`, `name`, `description`, `updateDate`, `value`) để hiển thị động tại Footer và trang Liên hệ.
- `GET /api/v1/admin/info` (quyền `COMPANY_INFO_VIEW`) — danh sách thông tin doanh nghiệp cho Admin.
- `PUT /api/v1/admin/info/{id}` (quyền `COMPANY_INFO_UPDATE`) — cập nhật `value` (bắt buộc) và `description` (tùy chọn), tự động cập nhật `updateDate` và ghi `SystemAuditEvent` (`COMPANY_INFO_UPDATED`).
