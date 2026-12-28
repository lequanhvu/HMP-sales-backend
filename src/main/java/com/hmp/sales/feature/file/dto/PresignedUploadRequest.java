package com.hmp.sales.feature.file.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Request DTO để xin danh sách Presigned PUT URL tải ảnh trực tiếp lên Cloudflare R2.
 *
 * @param files danh sách thông tin các tệp ảnh cần tải lên (tối đa 15 tệp/lần)
 */
public record PresignedUploadRequest(
        @NotEmpty(message = "Danh sách tệp cần cấp URL không được để trống.")
        @Size(max = 15, message = "Mỗi lần chỉ được yêu cầu tối đa 15 URL tải lên.")
        List<@Valid PresignedUploadItemRequest> files
) {}
