package com.hmp.sales.feature.debt.dto;

import com.hmp.sales.feature.debt.entity.PaymentMethod;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;

/**
 * Request DTO ghi nhận một lần thanh toán công nợ đã được Quản lý / Admin xác nhận.
 *
 * @param amount        số tiền thanh toán (VNĐ, bắt buộc > 0)
 * @param paymentMethod phương thức thanh toán (CASH / BANK_TRANSFER)
 * @param note          ghi chú thông tin thanh toán (tối đa 255 ký tự)
 * @param imageEvidence đường dẫn URL ảnh chứng từ có sẵn (tùy chọn)
 * @param image         tệp ảnh chứng từ tải lên từ trường 'image'
 * @param images        tệp ảnh chứng từ tải lên từ trường 'images'
 */
public record RecordDebtPaymentRequest(
        @NotNull(message = "Số tiền thanh toán không được để trống.")
        @Positive(message = "Số tiền thanh toán phải lớn hơn 0.")
        Long amount,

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
    public RecordDebtPaymentRequest(
            Long amount,
            PaymentMethod paymentMethod,
            String note,
            String imageEvidence
    ) {
        this(amount, paymentMethod, note, imageEvidence, null, null);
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
