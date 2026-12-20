package com.hmp.sales.feature.notification.repository;

import com.hmp.sales.feature.notification.entity.NotificationPlatform;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repository truy vấn cấu hình các nền tảng gửi thông báo ({@link NotificationPlatform}).
 */
@Repository
public interface NotificationPlatformRepository extends JpaRepository<NotificationPlatform, Long> {

    /**
     * Lấy toàn bộ danh sách nền tảng sắp xếp theo ID tăng dần.
     *
     * @return danh sách nền tảng thông báo
     */
    List<NotificationPlatform> findAllByOrderByIdAsc();

    /**
     * Tìm nền tảng theo mã code (không phân biệt hoa thường).
     *
     * @param code mã nền tảng (SMS, ZALO, EMAIL)
     * @return Optional chứa nền tảng nếu tồn tại
     */
    Optional<NotificationPlatform> findByCodeIgnoreCase(String code);

    /**
     * Kiểm tra nền tảng đã tồn tại theo mã code chưa.
     *
     * @param code mã nền tảng
     * @return true nếu đã tồn tại
     */
    boolean existsByCodeIgnoreCase(String code);
}
