package com.hmp.sales.feature.search.service;

/**
 * Service ghi nhận hành vi tìm kiếm sản phẩm của người dùng để phục vụ cá nhân hóa hiển thị.
 */
public interface SearchTrackingService {

    /**
     * Ghi nhận sự kiện người dùng click vào sản phẩm từ kết quả hoặc gợi ý tìm kiếm.
     * Nếu người dùng chưa đăng nhập ({@code userId == null}), thao tác sẽ được bỏ qua an toàn.
     *
     * @param userId    ID người dùng đang đăng nhập (có thể null với khách vãng lai)
     * @param productId ID sản phẩm được click
     * @param keyword   từ khóa tìm kiếm liên quan (tùy chọn)
     */
    void trackProductClick(Long userId, Long productId, String keyword);
}
