package com.hmp.sales.feature.debt.dto;

import com.hmp.sales.feature.debt.entity.PaymentMethod;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;

/**
 * Request DTO khởi tạo bản ghi công nợ cho đơn hàng (hỗ trợ cả JSON và multipart/form-data).
 * <p>
 * Cho phép truyền {@code paidAmount >= 0} ngay lúc khởi tạo; nếu {@code paidAmount > 0},
 * hệ thống tự động tạo một bản ghi lịch sử thanh toán ban đầu tương ứng.
 * </p>
 *
 * @param orderId        ID đơn hàng cần tạo công nợ (bắt buộc)
 * @param originalAmount số tiền nợ gốc ban đầu (VNĐ; tùy chọn, mặc định lấy tổng tiền đơn hàng)
 * @param paidAmount     số tiền đã thanh toán ban đầu (VNĐ; tùy chọn, mặc định 0)
 * @param paymentMethod  phương thức thanh toán cho khoản trả trước nếu có (CASH / BANK_TRANSFER)
 * @param note           ghi chú khoản thanh toán ban đầu (nếu có)
 * @param imageEvidence  URL ảnh chứng từ có sẵn (tùy chọn)
 * @param image          tệp ảnh chứng từ tải lên từ trường 'image'
 * @param images         tệp ảnh chứng từ tải lên từ trường 'images'
 */
public record CreateDebtRequest(
        @NotNull(message = "Mã đơn hàng không được để trống.")
        @Positive(message = "Mã đơn hàng phải là số nguyên dương.")
        Long orderId,

        @Positive(message = "Số tiền nợ gốc phải là số nguyên dương.")
        Long originalAmount,

        @PositiveOrZero(message = "Số tiền đã thanh toán ban đầu không được âm.")
        Long paidAmount,

        PaymentMethod paymentMethod,

        @Size(max = 255, message = "Ghi chú thanh toán không được vượt quá 255 ký tự.")
        String note,

        @Size(max = 500, message = "Đường dẫn ảnh chứng từ không được vượt quá 500 ký tự.")
        String imageEvidence,

        List<MultipartFile> image,

        List<MultipartFile> images
) {
    /**
     * Constructor thuận tiện cho JSON / unit test không đính kèm tệp.
     */
    public CreateDebtRequest(
            Long orderId,
            Long originalAmount,
            Long paidAmount,
            PaymentMethod paymentMethod,
            String note,
            String imageEvidence
    ) {
        this(orderId, originalAmount, paidAmount, paymentMethod, note, imageEvidence, null, null);
    }

    /**
     * Thu thập toàn bộ tệp ảnh chứng từ không rỗng được gửi lên.
     *
     * @return danh sách tệp ảnh hợp lệ
     */
    public List<MultipartFile> allUploadedFiles() {
        List<MultipartFile> result = new ArrayList<>();
        collectNonEmpty(result, image);
        collectNonEmpty(result, images);
        return result;
    }

    private static void collectNonEmpty(List<MultipartFile> target, List<MultipartFile> source) {
        if (source != null) {
            for (MultipartFile file : source) {
                if (file != null && !file.isEmpty()) {
                    target.add(file);
                }
            }
        }
    }
}
