package com.hmp.sales.feature.product.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Thực thể lưu trữ thống kê độ phổ biến đặt mua của từng sản phẩm.
 * <p>
 * Ánh xạ bảng {@code product_stats} (quan hệ 1:1 với {@link Product}),
 * phục vụ xếp hạng nhóm "sản phẩm được nhiều người đặt mua nhất" cho khách vãng lai/khách mới.
 */
@Entity
@Table(name = "product_stats")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProductStats {

    /**
     * Khóa chính đồng thời là khóa ngoại tới {@code products(product_id)}.
     */
    @Id
    @Column(name = "product_id")
    private Long productId;

    /**
     * Sản phẩm liên kết.
     */
    @OneToOne(fetch = FetchType.LAZY)
    @MapsId
    @JoinColumn(name = "product_id")
    private Product product;

    /**
     * Tổng số đơn hàng hợp lệ (không tính CANCELLED và chưa xóa mềm) chứa sản phẩm.
     */
    @Column(name = "order_count", nullable = false)
    @Builder.Default
    private Long orderCount = 0L;

    /**
     * Tổng số lượng sản phẩm đã được đặt hợp lệ.
     */
    @Column(name = "total_quantity", nullable = false, precision = 18, scale = 4)
    @Builder.Default
    private BigDecimal totalQuantity = BigDecimal.ZERO;

    /**
     * Thời điểm đặt mua gần nhất.
     */
    @Column(name = "last_ordered_at")
    private Instant lastOrderedAt;

    /**
     * Thời điểm cập nhật thống kê gần nhất.
     */
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /**
     * Khởi tạo giá trị mặc định trước khi lưu mới.
     */
    @PrePersist
    protected void onCreate() {
        if (this.orderCount == null) {
            this.orderCount = 0L;
        }
        if (this.totalQuantity == null) {
            this.totalQuantity = BigDecimal.ZERO;
        }
        if (this.updatedAt == null) {
            this.updatedAt = Instant.now();
        }
    }

    /**
     * Cập nhật thời điểm chỉnh sửa trước khi cập nhật bản ghi.
     */
    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
