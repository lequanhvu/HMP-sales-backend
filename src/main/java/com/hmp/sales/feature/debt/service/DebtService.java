package com.hmp.sales.feature.debt.service;

import com.hmp.sales.common.response.PageResponse;
import com.hmp.sales.feature.debt.dto.CreateDebtRequest;
import com.hmp.sales.feature.debt.dto.DebtDetailResponse;
import com.hmp.sales.feature.debt.dto.DebtStatsResponse;
import com.hmp.sales.feature.debt.dto.DebtSummaryResponse;
import com.hmp.sales.feature.debt.dto.RecordDebtPaymentRequest;
import com.hmp.sales.feature.debt.dto.UpdateDebtPaymentRequest;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;

/**
 * Interface dịch vụ quản lý công nợ khách hàng và lịch sử thanh toán.
 */
public interface DebtService {

    /**
     * Khởi tạo bản ghi công nợ mới cho đơn hàng (dành cho Admin / Manager).
     *
     * @param staffId ID nhân viên thực hiện
     * @param request thông tin khởi tạo công nợ
     * @return chi tiết công nợ vừa tạo
     */
    DebtDetailResponse createDebt(Long staffId, CreateDebtRequest request);

    /**
     * Tra cứu danh sách công nợ toàn hệ thống có phân trang và lọc (dành cho Admin / Manager).
     *
     * @param keyword     từ khóa tìm kiếm (tên, SĐT, mã đơn)
     * @param orderId     lọc theo mã đơn hàng
     * @param isCompleted lọc theo trạng thái tất toán
     * @param updatedFrom lọc theo ngày cập nhật từ (tùy chọn)
     * @param updatedTo   lọc theo ngày cập nhật đến (tùy chọn)
     * @param pageable    thông tin phân trang
     * @return danh sách tóm tắt công nợ
     */
    PageResponse<DebtSummaryResponse> getManagerDebts(
            String keyword,
            Long orderId,
            Boolean isCompleted,
            LocalDate updatedFrom,
            LocalDate updatedTo,
            Pageable pageable
    );

    /**
     * Xem chi tiết công nợ và lịch sử thanh toán theo ID công nợ (dành cho Admin / Manager).
     *
     * @param debtId ID công nợ
     * @return chi tiết công nợ
     */
    DebtDetailResponse getManagerDebtDetail(Long debtId);

    /**
     * Xem chi tiết công nợ theo mã đơn hàng (dành cho Admin / Manager).
     *
     * @param orderId ID đơn hàng
     * @return chi tiết công nợ
     */
    DebtDetailResponse getManagerDebtByOrderId(Long orderId);

    /**
     * Ghi nhận một lần thanh toán đã xác nhận cho công nợ (dành cho Admin / Manager).
     *
     * @param staffId ID nhân viên xác nhận
     * @param debtId  ID công nợ
     * @param request thông tin thanh toán và ảnh chứng từ tùy chọn
     * @return chi tiết công nợ sau khi cập nhật
     */
    DebtDetailResponse recordPayment(Long staffId, Long debtId, RecordDebtPaymentRequest request);

    /**
     * Chỉnh sửa thông tin một giao dịch thanh toán công nợ đã ghi nhận (dành cho Admin / Manager).
     *
     * @param staffId   ID nhân viên thực hiện
     * @param debtId    ID công nợ
     * @param paymentId ID giao dịch thanh toán
     * @param request   thông tin thanh toán điều chỉnh
     * @return chi tiết công nợ sau khi tính toán lại số tiền đã trả và còn lại
     */
    DebtDetailResponse updatePayment(Long staffId, Long debtId, Long paymentId, UpdateDebtPaymentRequest request);

    /**
     * Khách hàng xem danh sách công nợ của chính mình.
     *
     * @param customerId  ID khách hàng đang đăng nhập
     * @param isCompleted lọc theo trạng thái tất toán
     * @param pageable    thông tin phân trang
     * @return danh sách tóm tắt công nợ của khách hàng
     */
    PageResponse<DebtSummaryResponse> getMyDebts(Long customerId, Boolean isCompleted, Pageable pageable);

    /**
     * Khách hàng xem và lọc danh sách công nợ của chính mình.
     *
     * @param customerId  ID khách hàng đang đăng nhập
     * @param orderId     lọc theo mã đơn hàng (tùy chọn)
     * @param isCompleted lọc theo trạng thái tất toán (tùy chọn)
     * @param updatedFrom lọc theo ngày cập nhật từ (tùy chọn)
     * @param updatedTo   lọc theo ngày cập nhật đến (tùy chọn)
     * @param pageable    thông tin phân trang
     * @return danh sách tóm tắt công nợ của khách hàng
     */
    PageResponse<DebtSummaryResponse> getMyDebts(
            Long customerId,
            Long orderId,
            Boolean isCompleted,
            LocalDate updatedFrom,
            LocalDate updatedTo,
            Pageable pageable
    );

    /**
     * Khách hàng xem chi tiết một công nợ và lịch sử thanh toán của chính mình.
     *
     * @param customerId ID khách hàng đang đăng nhập
     * @param debtId     ID công nợ
     * @return chi tiết công nợ
     */
    DebtDetailResponse getMyDebtDetail(Long customerId, Long debtId);

    /**
     * Khách hàng xem chi tiết công nợ theo mã đơn hàng của chính mình.
     *
     * @param customerId ID khách hàng đang đăng nhập
     * @param orderId    ID đơn hàng
     * @return chi tiết công nợ
     */
    DebtDetailResponse getMyDebtByOrderId(Long customerId, Long orderId);

    /**
     * Tính thống kê tổng hợp công nợ toàn hệ thống theo bộ lọc hiện tại (dành cho Admin / Manager).
     *
     * @param keyword     từ khóa tìm kiếm (tên, SĐT, mã đơn)
     * @param orderId     lọc theo mã đơn hàng
     * @param isCompleted lọc theo trạng thái tất toán
     * @param updatedFrom lọc theo ngày cập nhật từ (tùy chọn)
     * @param updatedTo   lọc theo ngày cập nhật đến (tùy chọn)
     * @return thống kê tổng hợp công nợ khớp bộ lọc
     */
    DebtStatsResponse getManagerDebtStats(
            String keyword,
            Long orderId,
            Boolean isCompleted,
            LocalDate updatedFrom,
            LocalDate updatedTo
    );

    /**
     * Tính thống kê tổng hợp công nợ của chính khách hàng theo bộ lọc hiện tại.
     *
     * @param customerId  ID khách hàng đang đăng nhập
     * @param orderId     lọc theo mã đơn hàng (tùy chọn)
     * @param isCompleted lọc theo trạng thái tất toán (tùy chọn)
     * @param updatedFrom lọc theo ngày cập nhật từ (tùy chọn)
     * @param updatedTo   lọc theo ngày cập nhật đến (tùy chọn)
     * @return thống kê tổng hợp công nợ khớp bộ lọc
     */
    DebtStatsResponse getMyDebtStats(
            Long customerId,
            Long orderId,
            Boolean isCompleted,
            LocalDate updatedFrom,
            LocalDate updatedTo
    );
}
