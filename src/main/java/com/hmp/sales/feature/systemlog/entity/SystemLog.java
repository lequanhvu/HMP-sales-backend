package com.hmp.sales.feature.systemlog.entity;

import com.hmp.sales.feature.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.Objects;

/**
 * Thực thể nhật ký hệ thống (bảng {@code system_logs}).
 * <p>
 * Là audit trail chỉ-ghi-thêm (append-only) cho các hành động quản trị và nghiệp vụ quan trọng.
 * Không có API sửa hay xóa bản ghi. Tuyệt đối không lưu mật khẩu, JWT, OTP hay secret
 * vào {@code oldValue}/{@code newValue}.
 */
@Entity
@Table(name = "system_logs", indexes = {
        @Index(name = "ix_system_logs_user_created_at", columnList = "user_id, created_at"),
        @Index(name = "ix_system_logs_entity", columnList = "entity_type, entity_id"),
        @Index(name = "ix_system_logs_action", columnList = "action")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SystemLog {

    /** Khóa chính tự tăng (BIGINT IDENTITY). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "log_id")
    private Long id;

    /** Người thực hiện hành động; {@code null} nếu do hệ thống tự thực hiện (ví dụ scheduler). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    /** Mã hành động dạng máy đọc được (ví dụ {@code PRODUCT_UPDATED}). */
    @Column(name = "action", nullable = false, length = 100)
    private String action;

    /** Loại thực thể bị ảnh hưởng (ví dụ {@code PRODUCT}). */
    @Column(name = "entity_type", length = 50)
    private String entityType;

    /** ID thực thể bị ảnh hưởng. */
    @Column(name = "entity_id")
    private Long entityId;

    /** Mã hiển thị của thực thể bị ảnh hưởng (ví dụ {@code #DH105}, {@code #SP100}). */
    @Column(name = "entity_code", length = 100)
    private String entityCode;

    /** Mô tả hành động bằng tiếng Việt. */
    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    /** Trạng thái trước thay đổi (chuỗi JSON ngắn, đã loại bỏ dữ liệu nhạy cảm). */
    @Column(name = "old_value", columnDefinition = "TEXT")
    private String oldValue;

    /** Trạng thái sau thay đổi (chuỗi JSON ngắn, đã loại bỏ dữ liệu nhạy cảm). */
    @Column(name = "new_value", columnDefinition = "TEXT")
    private String newValue;

    /** Địa chỉ IP (IPv4/IPv6) của client thực hiện hành động ({@code null} nếu do hệ thống). */
    @Column(name = "ip_address", length = 45)
    private String ipAddress;

    /** Chuỗi thiết bị/trình duyệt đã phân tích thân thiện (ví dụ {@code "Chrome 131 trên Windows 10"}). */
    @Column(name = "device_info", length = 150)
    private String deviceInfo;

    /** Chuỗi User-Agent gốc từ HTTP Request (lưu nguyên bản để điều tra kỹ thuật). */
    @Column(name = "user_agent", length = 512)
    private String userAgent;

    /** Phương thức HTTP của request (GET, POST, PUT, PATCH, DELETE). */
    @Column(name = "http_method", length = 16)
    private String httpMethod;

    /** Đường dẫn API endpoint được gọi. */
    @Column(name = "endpoint", length = 255)
    private String endpoint;

    /** Kết quả thực thi hành động ({@code SUCCESS} hoặc {@code FAILED}). */
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private String status = "SUCCESS";

    /** Thông báo lỗi khi thao tác thất bại ({@code status = FAILED}). */
    @Column(name = "error_message", length = 500)
    private String errorMessage;

    /** Thời điểm ghi nhận. */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Cờ xóa mềm (dành cho chính sách lưu trữ trong tương lai, không có API xóa). */
    @Column(name = "is_deleted", nullable = false)
    @Builder.Default
    private Boolean isDeleted = false;

    /** Khởi tạo thời gian tạo và cờ xóa mềm trước khi lưu. */
    @PrePersist
    public void prePersist() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
        if (this.isDeleted == null) {
            this.isDeleted = false;
        }
        if (this.status == null || this.status.isBlank()) {
            this.status = "SUCCESS";
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        SystemLog that = (SystemLog) o;
        return id != null && Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}

