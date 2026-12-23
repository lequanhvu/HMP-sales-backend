package com.hmp.sales.feature.search.entity;

import com.hmp.sales.feature.product.entity.Product;
import com.hmp.sales.feature.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Thực thể lưu trữ lịch sử tìm kiếm sản phẩm của từng người dùng đã đăng nhập.
 * <p>
 * Ánh xạ bảng {@code user_product_search_history} với ràng buộc duy nhất
 * {@code (user_id, product_id)} để cập nhật thời điểm tìm kiếm gần nhất và số lần tìm kiếm.
 */
@Entity
@Table(
        name = "user_product_search_history",
        uniqueConstraints = @UniqueConstraint(name = "uq_upsh_user_product", columnNames = {"user_id", "product_id"})
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserProductSearchHistory {

    /**
     * Khóa chính tự tăng (BIGINT IDENTITY).
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "search_history_id")
    private Long id;

    /**
     * Người dùng thực hiện tìm kiếm.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /**
     * Sản phẩm được người dùng click chọn từ kết quả hoặc gợi ý tìm kiếm.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    /**
     * Từ khóa tìm kiếm gần nhất dẫn tới sản phẩm này.
     */
    @Column(name = "last_keyword", length = 250)
    private String lastKeyword;

    /**
     * Số lần người dùng tìm kiếm/click vào sản phẩm này.
     */
    @Column(name = "search_count", nullable = false)
    @Builder.Default
    private Integer searchCount = 1;

    /**
     * Thời điểm tìm kiếm gần nhất (dùng để xếp hạng ưu tiên 1).
     */
    @Column(name = "last_searched_at", nullable = false)
    private Instant lastSearchedAt;

    /**
     * Thời điểm ghi nhận lần đầu.
     */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /**
     * Khởi tạo giá trị thời gian mặc định trước khi lưu mới.
     */
    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.lastSearchedAt == null) {
            this.lastSearchedAt = now;
        }
        if (this.searchCount == null || this.searchCount < 1) {
            this.searchCount = 1;
        }
    }
}
