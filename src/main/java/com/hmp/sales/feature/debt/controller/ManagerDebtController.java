package com.hmp.sales.feature.debt.controller;

import com.hmp.sales.common.response.ApiSuccessResponse;
import com.hmp.sales.common.response.PageResponse;
import com.hmp.sales.common.util.PaginationUtils;
import com.hmp.sales.common.util.SecurityUtils;
import com.hmp.sales.config.AppProperties;
import com.hmp.sales.feature.debt.dto.CreateDebtRequest;
import com.hmp.sales.feature.debt.dto.DebtDetailResponse;
import com.hmp.sales.feature.debt.dto.DebtStatsResponse;
import com.hmp.sales.feature.debt.dto.DebtSummaryResponse;
import com.hmp.sales.feature.debt.dto.RecordDebtPaymentRequest;
import com.hmp.sales.feature.debt.dto.UpdateDebtPaymentRequest;
import com.hmp.sales.feature.debt.service.DebtService;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * REST Controller quản lý công nợ và lịch sử thanh toán dành cho Quản lý & Admin (/api/v1/manager).
 */
@RestController
@RequestMapping("/api/v1/manager")
public class ManagerDebtController {

    private final DebtService debtService;
    private final AppProperties appProperties;

    /**
     * Khởi tạo ManagerDebtController với DebtService và cấu hình phân trang.
     *
     * @param debtService   interface dịch vụ công nợ
     * @param appProperties cấu hình hệ thống
     */
    public ManagerDebtController(DebtService debtService, AppProperties appProperties) {
        this.debtService = debtService;
        this.appProperties = appProperties;
    }

    /**
     * Khởi tạo bản ghi công nợ mới từ JSON.
     *
     * @param request        thông tin khởi tạo công nợ
     * @param authentication thông tin nhân viên thực hiện
     * @return chi tiết công nợ vừa tạo (HTTP 201)
     */
    @PostMapping(value = "/debts", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiSuccessResponse<DebtDetailResponse>> createDebtJson(
            @Valid @RequestBody CreateDebtRequest request,
            Authentication authentication
    ) {
        Long staffId = SecurityUtils.extractUserId(authentication);
        DebtDetailResponse result = debtService.createDebt(staffId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiSuccessResponse.success("Khởi tạo công nợ thành công.", result));
    }

    /**
     * Khởi tạo bản ghi công nợ mới kèm tệp ảnh chứng từ (multipart/form-data).
     *
     * @param request        dữ liệu form khởi tạo công nợ
     * @param authentication thông tin nhân viên thực hiện
     * @return chi tiết công nợ vừa tạo (HTTP 201)
     */
    @PostMapping(value = "/debts", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiSuccessResponse<DebtDetailResponse>> createDebtMultipart(
            @Valid @ModelAttribute CreateDebtRequest request,
            Authentication authentication
    ) {
        Long staffId = SecurityUtils.extractUserId(authentication);
        DebtDetailResponse result = debtService.createDebt(staffId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiSuccessResponse.success("Khởi tạo công nợ thành công.", result));
    }

    /**
     * Lấy danh sách công nợ toàn hệ thống có phân trang và lọc.
     *
     * @param keyword     từ khóa tìm kiếm (tên khách hàng, SĐT, mã đơn)
     * @param orderId     lọc theo mã đơn hàng
     * @param isCompleted lọc theo trạng thái tất toán
     * @param updatedFrom lọc theo ngày cập nhật từ (YYYY-MM-DD)
     * @param updatedTo   lọc theo ngày cập nhật đến (YYYY-MM-DD)
     * @param page        chỉ số trang (0-indexed)
     * @param size        số bản ghi mỗi trang
     * @return danh sách tóm tắt công nợ phân trang
     */
    @GetMapping("/debts")
    public ResponseEntity<ApiSuccessResponse<PageResponse<DebtSummaryResponse>>> getAllDebts(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long orderId,
            @RequestParam(required = false) Boolean isCompleted,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate updatedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate updatedTo,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size
    ) {
        int resolvedPage = PaginationUtils.resolvePage(page, appProperties);
        int resolvedSize = PaginationUtils.resolveSize(size, appProperties);
        Pageable pageable = PageRequest.of(resolvedPage, resolvedSize, Sort.by(Sort.Direction.DESC, "updatedAt"));

        PageResponse<DebtSummaryResponse> result = debtService.getManagerDebts(
                keyword, orderId, isCompleted, updatedFrom, updatedTo, pageable);
        return ResponseEntity.ok(ApiSuccessResponse.success("Lấy danh sách công nợ thành công.", result));
    }

    /**
     * Lấy thống kê tổng hợp công nợ toàn hệ thống theo bộ lọc hiện tại.
     *
     * @param keyword     từ khóa tìm kiếm (tên khách hàng, SĐT, mã đơn)
     * @param orderId     lọc theo mã đơn hàng
     * @param isCompleted lọc theo trạng thái tất toán
     * @param updatedFrom lọc theo ngày cập nhật từ (YYYY-MM-DD)
     * @param updatedTo   lọc theo ngày cập nhật đến (YYYY-MM-DD)
     * @return thống kê tổng hợp công nợ khớp bộ lọc
     */
    @GetMapping("/debts/stats")
    public ResponseEntity<ApiSuccessResponse<DebtStatsResponse>> getManagerDebtStats(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long orderId,
            @RequestParam(required = false) Boolean isCompleted,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate updatedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate updatedTo
    ) {
        DebtStatsResponse result = debtService.getManagerDebtStats(
                keyword, orderId, isCompleted, updatedFrom, updatedTo);
        return ResponseEntity.ok(ApiSuccessResponse.success("Lấy thống kê công nợ thành công.", result));
    }

    /**
     * Xem chi tiết công nợ và lịch sử thanh toán theo ID công nợ.
     *
     * @param debtId ID công nợ
     * @return chi tiết công nợ
     */
    @GetMapping("/debts/{debtId}")
    public ResponseEntity<ApiSuccessResponse<DebtDetailResponse>> getDebtDetail(
            @PathVariable Long debtId
    ) {
        DebtDetailResponse result = debtService.getManagerDebtDetail(debtId);
        return ResponseEntity.ok(ApiSuccessResponse.success("Lấy chi tiết công nợ thành công.", result));
    }

    /**
     * Tra cứu công nợ theo mã đơn hàng.
     *
     * @param orderId ID đơn hàng
     * @return chi tiết công nợ của đơn hàng
     */
    @GetMapping("/orders/{orderId}/debt")
    public ResponseEntity<ApiSuccessResponse<DebtDetailResponse>> getDebtByOrderId(
            @PathVariable Long orderId
    ) {
        DebtDetailResponse result = debtService.getManagerDebtByOrderId(orderId);
        return ResponseEntity.ok(ApiSuccessResponse.success("Lấy công nợ đơn hàng thành công.", result));
    }

    /**
     * Ghi nhận thanh toán công nợ từ JSON.
     *
     * @param debtId         ID công nợ
     * @param request        thông tin thanh toán
     * @param authentication thông tin nhân viên xác nhận
     * @return chi tiết công nợ sau khi cập nhật (HTTP 201)
     */
    @PostMapping(value = "/debts/{debtId}/payments", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiSuccessResponse<DebtDetailResponse>> recordPaymentJson(
            @PathVariable Long debtId,
            @Valid @RequestBody RecordDebtPaymentRequest request,
            Authentication authentication
    ) {
        Long staffId = SecurityUtils.extractUserId(authentication);
        DebtDetailResponse result = debtService.recordPayment(staffId, debtId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiSuccessResponse.success("Ghi nhận thanh toán công nợ thành công.", result));
    }

    /**
     * Ghi nhận thanh toán công nợ kèm tải lên ảnh chứng từ (multipart/form-data).
     *
     * @param debtId         ID công nợ
     * @param request        dữ liệu thanh toán và tệp ảnh chứng từ
     * @param authentication thông tin nhân viên xác nhận
     * @return chi tiết công nợ sau khi cập nhật (HTTP 201)
     */
    @PostMapping(value = "/debts/{debtId}/payments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiSuccessResponse<DebtDetailResponse>> recordPaymentMultipart(
            @PathVariable Long debtId,
            @Valid @ModelAttribute RecordDebtPaymentRequest request,
            Authentication authentication
    ) {
        Long staffId = SecurityUtils.extractUserId(authentication);
        DebtDetailResponse result = debtService.recordPayment(staffId, debtId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiSuccessResponse.success("Ghi nhận thanh toán công nợ thành công.", result));
    }

    /**
     * Chỉnh sửa thông tin một giao dịch thanh toán công nợ từ JSON (dành cho Quản lý & Admin).
     *
     * @param debtId         ID công nợ
     * @param paymentId      ID giao dịch thanh toán
     * @param request        thông tin thanh toán điều chỉnh
     * @param authentication thông tin nhân viên thực hiện
     * @return chi tiết công nợ sau khi cập nhật
     */
    @PatchMapping(value = "/debts/{debtId}/payments/{paymentId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiSuccessResponse<DebtDetailResponse>> updatePaymentJson(
            @PathVariable Long debtId,
            @PathVariable Long paymentId,
            @Valid @RequestBody UpdateDebtPaymentRequest request,
            Authentication authentication
    ) {
        Long staffId = SecurityUtils.extractUserId(authentication);
        DebtDetailResponse result = debtService.updatePayment(staffId, debtId, paymentId, request);
        return ResponseEntity.ok(ApiSuccessResponse.success("Cập nhật giao dịch thanh toán thành công.", result));
    }

    /**
     * Chỉnh sửa thông tin một giao dịch thanh toán công nợ kèm tệp ảnh chứng từ (multipart/form-data).
     *
     * @param debtId         ID công nợ
     * @param paymentId      ID giao dịch thanh toán
     * @param request        dữ liệu thanh toán điều chỉnh và tệp ảnh chứng từ mới (nếu có)
     * @param authentication thông tin nhân viên thực hiện
     * @return chi tiết công nợ sau khi cập nhật
     */
    @PatchMapping(value = "/debts/{debtId}/payments/{paymentId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiSuccessResponse<DebtDetailResponse>> updatePaymentMultipart(
            @PathVariable Long debtId,
            @PathVariable Long paymentId,
            @Valid @ModelAttribute UpdateDebtPaymentRequest request,
            Authentication authentication
    ) {
        Long staffId = SecurityUtils.extractUserId(authentication);
        DebtDetailResponse result = debtService.updatePayment(staffId, debtId, paymentId, request);
        return ResponseEntity.ok(ApiSuccessResponse.success("Cập nhật giao dịch thanh toán thành công.", result));
    }
}
