# CONTEXT.md — Phân Hệ Công Nợ Khách Hàng (`feature/debt`)

> **Ngày tạo:** 2026-12-11 | **Tác giả:** @antigravity  
> **CSDL:** PostgreSQL (`customer_debts`, `debt_payments`)

## 1. Mục Đích & Phạm Vi
- Quản lý công nợ cho từng đơn hàng (`Orders (1) -> (0..1) CustomerDebts`) và lịch sử các lần thanh toán (`CustomerDebts (1) -> (N) DebtPayments`).
- **Admin & Manager** có toàn quyền khởi tạo công nợ cho đơn hàng hợp lệ (không bị hủy), ghi nhận thanh toán và tải ảnh chứng từ (`ImageEvidence`) lên Cloudflare R2.
- **Customer** chỉ có quyền xem công nợ và lịch sử thanh toán của chính mình (`GET /api/v1/debts/**`).

## 2. Quyết Định Kỹ Thuật
- Toàn bộ tiền tệ VNĐ sử dụng kiểu `BIGINT` (`Long`) trong PostgreSQL.
- Khi khởi tạo công nợ (`createDebt`), cho phép truyền `paidAmount >= 0`; nếu `paidAmount > 0`, hệ thống tự động tạo bản ghi `DebtPayment` ban đầu tương ứng trong cùng `@Transactional` để lịch sử thanh toán luôn khớp 100% với `paidAmount`.
- Chỉ hỗ trợ 2 phương thức thanh toán theo enum `PaymentMethod`: `CASH` (Tiền mặt) và `BANK_TRANSFER` (Chuyển khoản).
- Ảnh chứng từ chỉ lưu URL Cloudflare R2 (thư mục `debts`), không lưu binary và không tự động xác nhận thanh toán khi chỉ tải ảnh.
- Khi `remainingAmount` về `0`, tự động đặt `isCompleted = true` và `completeAt = Instant.now()`.
