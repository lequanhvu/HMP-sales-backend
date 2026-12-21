# Delivery Feature Context

## Mục đích và Phạm vi
Module `delivery` cung cấp các dịch vụ kiểm tra vị trí địa lý, tính toán khoảng cách và xác thực bán kính giao hàng cho xưởng gia công tôn thép HMP.
- **Quy mô kinh doanh:** Phục vụ giao hàng tận nơi (`SHIPPING`) trong phạm vi bán kính giới hạn quanh xưởng (cấu hình động qua DB, mặc định 25.0 km thuộc địa bàn huyện Lập Thạch, Vĩnh Phúc).
- **Hỗ trợ khách ngoài bán kính:** Cho phép chọn phương thức "Khách tự bốc hàng tại xưởng" (`PICKUP`), không giới hạn khoảng cách và cung cấp thông tin hotline liên hệ điều phối.

## Kiến trúc và Thành phần
1. **Utility:**
   - `com.hmp.sales.common.util.GeoUtils`:
     - `calculateDistanceKm(lat1, lon1, lat2, lon2)`: Công thức Haversine thuần túy, tính chính xác khoảng cách trắc địa trên mặt cong Trái Đất (bán kính R = 6371 km), làm tròn 2 chữ số thập phân.
     - `isWithinRadius(lat1, lon1, lat2, lon2, maxRadiusKm)`: So sánh trực tiếp khoảng cách tính được với bán kính cho phép.

2. **DTOs:**
   - `StoreInfoResponse`: Tên xưởng, địa chỉ, tọa độ tâm (`latitude`, `longitude`), bán kính phục vụ tối đa (`maxRadiusKm`), số điện thoại hotline, và `goongMaptilesKey` (khóa hiển thị bản đồ Vector Goong JS phía trình duyệt).
   - `DeliveryDistanceResponse`: Khoảng cách tính toán (`distanceKm`), bán kính tối đa (`maxRadiusKm`), trạng thái cho phép (`allowed`), thông tin liên hệ xưởng.
   - `GoongPlaceSuggestionResponse` & `GoongLocationResponse`: DTO phản hồi gợi ý địa danh (Autocomplete) và tọa độ định vị (Place Detail / Forward Geocode) kèm cấp độ fallback nông thôn (`NONE`, `WARD`, `DISTRICT`).

3. **Services:**
   - `DeliveryService` / `DeliveryServiceImpl`:
     - Đọc cấu hình động từ `system_settings`: `STORE_NAME`, `STORE_ADDRESS`, `STORE_LATITUDE`, `STORE_LONGITUDE`, `STORE_MAX_DELIVERY_RADIUS_KM`, `STORE_HOTLINE`, kết hợp `app.goong.maptiles-key`.
     - `getStoreInfo()`: Trả về thông tin xưởng công khai kèm `goongMaptilesKey`.
     - `checkDistance(customerLat, customerLng)` & `validateDeliveryLocation(customerLat, customerLng)`: Kiểm tra bán kính Haversine và chặn đặt hàng ngoài bán kính.
   - `GoongMapService` / `GoongMapServiceImpl`:
     - Proxy bảo mật `GOONG_API_KEY` tại máy chủ (tuyệt đối không lộ key ra Frontend), gọi `rsapi.goong.io` (`place/autocomplete`, `place/detail`, `geocode`) với bias quanh tâm đại lý.
     - Bảo vệ quota bằng **Redis Cache 24h** (`goong:place:*`, `goong:geocode:*`) và **Redis IP Rate Limiting** (`goong:ratelimit:{ip}`, mặc định 30 req/phút/IP).
     - Hỗ trợ **Fallback đa tầng nông thôn**: Chi tiết -> POI Autocomplete -> Trung tâm Xã (`WARD`) -> Trung tâm Huyện (`DISTRICT`).

4. **Controllers:**
   - `PublicDeliveryController`: Public endpoints không yêu cầu xác thực (`/api/v1/delivery/store-info`, `/check-distance`, `/places/autocomplete`, `/places/detail`, `/geocode`).

5. **Tích hợp với Đơn hàng (Order Feature):**
   - `CustomerOrderServiceImpl`:
     - Với `deliveryMethod == SHIPPING`: Bắt buộc địa chỉ phải có tọa độ `latitude` và `longitude`, gọi `deliveryService.validateDeliveryLocation(...)`. Lưu `deliveryMethod`, `deliveryLatitude`, `deliveryLongitude`, `deliveryDistanceKm` vào entity `Order`.
     - Với `deliveryMethod == PICKUP`: Bỏ qua kiểm tra bán kính, khách hàng tự vận chuyển tôn.
