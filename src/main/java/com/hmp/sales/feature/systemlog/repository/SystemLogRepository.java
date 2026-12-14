package com.hmp.sales.feature.systemlog.repository;

import com.hmp.sales.feature.systemlog.entity.SystemLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repository truy vấn nhật ký hệ thống. Chỉ phục vụ ghi thêm và tra cứu, không dùng để xóa.
 * <p>
 * Sử dụng {@link EntityGraph} nạp sẵn {@code user} và {@code user.role} để truy xuất
 * thông tin người thực hiện từ {@code user_id} mà không gây lỗi {@code N+1} query.
 */
@Repository
public interface SystemLogRepository extends JpaRepository<SystemLog, Long>, JpaSpecificationExecutor<SystemLog> {

    /**
     * Tra cứu phân trang nhật ký hệ thống kèm sẵn thông tin {@code user} và {@code user.role}.
     *
     * @param spec     điều kiện lọc động
     * @param pageable thông tin phân trang và sắp xếp
     * @return trang kết quả {@link SystemLog}
     */
    @Override
    @EntityGraph(attributePaths = {"user", "user.role"})
    Page<SystemLog> findAll(Specification<SystemLog> spec, Pageable pageable);

    /**
     * Tra cứu một bản ghi nhật ký chưa bị xóa mềm theo ID, nạp sẵn {@code user} và {@code user.role}.
     *
     * @param id ID bản ghi nhật ký
     * @return bản ghi nếu tồn tại
     */
    @EntityGraph(attributePaths = {"user", "user.role"})
    Optional<SystemLog> findByIdAndIsDeletedFalse(Long id);
}
