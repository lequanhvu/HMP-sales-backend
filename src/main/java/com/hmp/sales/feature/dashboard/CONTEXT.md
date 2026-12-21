# Context — Phân Hệ Thống Kê Tổng Quan (`feature/dashboard`)

## 1. Mục tiêu
Cung cấp dữ liệu thống kê thời gian thực cho trang Tổng quan (Dashboard) của Quản trị viên (`ADMIN`) và Quản lý (`MANAGER`), thay thế toàn bộ số liệu tĩnh/giả lập trước đây trên giao diện.

## 2. Quyết định kỹ thuật
- **Múi giờ thống kê:** Sử dụng cố định `ZoneId.of("Asia/Ho_Chi_Minh")` để xác định ranh giới *"hôm nay"*, *"tháng hiện tại"* và *"năm hiện tại"* trước khi chuyển sang `Instant` truy vấn PostgreSQL.
- **Gom nhóm 12 tháng trong Java:** Truy vấn danh sách `createdAt` của các đơn hàng chưa xóa mềm trong năm hiện tại (`findCreatedAtBetween`) rồi gom nhóm theo tháng (`1..12`) tại Java. Cách này độc lập hoàn toàn với hàm `EXTRACT/DATE_TRUNC` của từng hệ quản trị CSDL (tương thích cả PostgreSQL và H2 khi chạy test) và đảm bảo luôn trả về đủ 12 tháng kể cả tháng có `0` đơn.
- **Phạm vi người dùng theo vai trò:**
  - `GET /api/v1/admin/dashboard/overview` (quyền `ADMIN_DASHBOARD_VIEW`): đếm toàn bộ tài khoản `ACTIVE` (`isDeleted = false`).
  - `GET /api/v1/manager/dashboard/overview` (quyền `MANAGER_DASHBOARD_VIEW`): chỉ đếm tài khoản `ACTIVE` thuộc `CUSTOMER` và `MANAGER` (loại trừ `ADMIN`), đồng bộ với phân quyền quản lý người dùng của Manager.
- **Công nợ năm nay:** Đếm số lượng hồ sơ công nợ chưa tất toán (`isCompleted = false`, `isDeleted = false`) được tạo trong năm hiện tại.
