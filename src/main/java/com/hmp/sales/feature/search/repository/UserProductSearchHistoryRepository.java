package com.hmp.sales.feature.search.repository;

import com.hmp.sales.feature.search.entity.UserProductSearchHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Repository truy vấn lịch sử tìm kiếm sản phẩm của người dùng.
 */
public interface UserProductSearchHistoryRepository extends JpaRepository<UserProductSearchHistory, Long> {

    /**
     * Tìm bản ghi lịch sử tìm kiếm theo người dùng và sản phẩm.
     *
     * @param userId    ID người dùng
     * @param productId ID sản phẩm
     * @return Optional chứa bản ghi nếu đã tồn tại
     */
    Optional<UserProductSearchHistory> findByUserIdAndProductId(Long userId, Long productId);

    /**
     * Kiểm tra người dùng đã có lịch sử tìm kiếm sản phẩm nào chưa.
     *
     * @param userId ID người dùng
     * @return true nếu đã có ít nhất 1 bản ghi
     */
    boolean existsByUserId(Long userId);

    /**
     * Lấy danh sách ID sản phẩm ACTIVE được người dùng tìm kiếm gần nhất, sắp xếp theo thời gian giảm dần.
     *
     * @param userId ID người dùng
     * @return danh sách productId theo thứ tự tìm kiếm gần nhất
     */
    @Query("""
            SELECT h.product.id FROM UserProductSearchHistory h
            JOIN h.product p
            WHERE h.user.id = :userId
              AND p.isDeleted = false
              AND p.status = 'ACTIVE'
            ORDER BY h.lastSearchedAt DESC, h.id DESC
            """)
    List<Long> findRecentActiveProductIdsByUserId(@Param("userId") Long userId);
}
