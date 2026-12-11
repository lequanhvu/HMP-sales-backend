package com.hmp.sales.feature.debt.controller;

import com.hmp.sales.common.response.ApiSuccessResponse;
import com.hmp.sales.common.response.PageResponse;
import com.hmp.sales.common.util.PaginationUtils;
import com.hmp.sales.common.util.SecurityUtils;
import com.hmp.sales.config.AppProperties;
import com.hmp.sales.feature.debt.dto.DebtDetailResponse;
import com.hmp.sales.feature.debt.dto.DebtSummaryResponse;
import com.hmp.sales.feature.debt.service.DebtService;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST Controller chỉ đọc dành cho Khách hàng xem công nợ và lịch sử thanh toán của chính mình (/api/v1/debts).
 */
@RestController
@RequestMapping("/api/v1/debts")
public class CustomerDebtController {

    private final DebtService debtService;
    private final AppProperties appProperties;

    /**
     * Khởi tạo CustomerDebtController với DebtService và cấu hình phân trang.
     *
     * @param debtService   interface dịch vụ công nợ
     * @param appProperties cấu hình hệ thống
     */
    public CustomerDebtController(DebtService debtService, AppProperties appProperties) {
        this.debtService = debtService;
        this.appProperties = appProperties;
    }

    /**
     * Lấy danh sách công nợ của khách hàng đang đăng nhập.
     *
     * @param isCompleted    lọc theo trạng thái tất toán (tùy chọn)
     * @param page           chỉ số trang (0-indexed)
     * @param size           số bản ghi mỗi trang
     * @param authentication thông tin xác thực khách hàng
     * @return danh sách tóm tắt công nợ của khách hàng
     */
    @GetMapping
    public ResponseEntity<ApiSuccessResponse<PageResponse<DebtSummaryResponse>>> getMyDebts(
            @RequestParam(required = false) Boolean isCompleted,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            Authentication authentication
    ) {
        Long customerId = SecurityUtils.extractUserId(authentication);
        int resolvedPage = PaginationUtils.resolvePage(page, appProperties);
        int resolvedSize = PaginationUtils.resolveSize(size, appProperties);
        Pageable pageable = PageRequest.of(resolvedPage, resolvedSize, Sort.by(Sort.Direction.DESC, "createdAt"));

        PageResponse<DebtSummaryResponse> result = debtService.getMyDebts(customerId, isCompleted, pageable);
        return ResponseEntity.ok(ApiSuccessResponse.success("Lấy danh sách công nợ thành công.", result));
    }

    /**
     * Xem chi tiết một công nợ và lịch sử thanh toán của chính khách hàng.
     *
     * @param debtId         ID công nợ
     * @param authentication thông tin xác thực khách hàng
     * @return chi tiết công nợ
     */
    @GetMapping("/{debtId}")
    public ResponseEntity<ApiSuccessResponse<DebtDetailResponse>> getMyDebtDetail(
            @PathVariable Long debtId,
            Authentication authentication
    ) {
        Long customerId = SecurityUtils.extractUserId(authentication);
        DebtDetailResponse result = debtService.getMyDebtDetail(customerId, debtId);
        return ResponseEntity.ok(ApiSuccessResponse.success("Lấy chi tiết công nợ thành công.", result));
    }
}
