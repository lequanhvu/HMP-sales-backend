package com.hmp.sales.feature.file.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Thông tin một tệp ảnh cần xin Presigned PUT URL để tải trực tiếp lên Cloudflare R2.
 *
 * @param fileName    tên gốc của tệp (dùng để lấy phần mở rộng nếu cần)
 * @param contentType loại MIME của ảnh (image/jpeg, image/png, image/webp, image/gif)
 * @param fileSize    kích thước tệp tính theo byte (tối đa 5MB)
 * @param folder      thư mục đích trên R2 (products, colors, debts, brands, general)
 */
public record PresignedUploadItemRequest(
        @NotBlank(message = "Tên tệp không được để trống.")
        @Size(max = 255, message = "Tên tệp không được vượt quá 255 ký tự.")
        String fileName,

        @NotBlank(message = "Định dạng MIME (contentType) không được để trống.")
        @Size(max = 100, message = "Định dạng MIME không được vượt quá 100 ký tự.")
        String contentType,

        @NotNull(message = "Kích thước tệp không được để trống.")
        @Positive(message = "Kích thước tệp phải lớn hơn 0.")
        @Max(value = 5 * 1024 * 1024L, message = "Kích thước tệp vượt quá giới hạn tối đa cho phép (5MB).")
        Long fileSize,

        @Size(max = 50, message = "Tên thư mục không được vượt quá 50 ký tự.")
        String folder
) {}
