package com.hmp.sales.feature.info.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.Objects;

/**
 * Thực thể lưu trữ thông tin doanh nghiệp hiển thị động tại Footer và trang Liên hệ.
 */
@Entity
@Table(name = "company_info")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CompanyInfo {

    /**
     * Khóa chính tự tăng.
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    /**
     * Tên mục thông tin doanh nghiệp (duy nhất).
     */
    @Column(name = "name", nullable = false, unique = true, length = 150)
    private String name;

    /**
     * Mô tả chi tiết ý nghĩa mục thông tin.
     */
    @Column(name = "description", length = 500)
    private String description;

    /**
     * Thời điểm cập nhật gần nhất.
     */
    @Column(name = "update_date", nullable = false)
    private Instant updateDate;

    /**
     * Giá trị hiển thị của mục thông tin.
     */
    @Column(name = "value", nullable = false, length = 1000)
    private String value;

    /**
     * Tự động gán thời gian cập nhật trước khi lưu mới.
     */
    @PrePersist
    public void prePersist() {
        if (this.updateDate == null) {
            this.updateDate = Instant.now();
        }
    }

    /**
     * Tự động cập nhật thời gian trước khi lưu thay đổi.
     */
    @PreUpdate
    public void preUpdate() {
        this.updateDate = Instant.now();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof CompanyInfo that)) return false;
        return id != null && Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
