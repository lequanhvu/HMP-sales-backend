package com.hmp.sales.feature.file.dto;

import java.util.Map;

/**
 * Response DTO chứa thông tin Presigned PUT URL để trình duyệt tải ảnh trực tiếp lên Cloudflare R2.
 *
 * @param uploadUrl        URL có chữ ký dùng để gọi HTTP PUT trực tiếp lên R2
 * @param fileUrl          URL công khai vĩnh viễn của ảnh sau khi tải lên thành công
 * @param objectKey        khóa đối tượng trên bucket R2
 * @param originalName     tên tệp gốc từ client
 * @param contentType      định dạng MIME đã ký
 * @param expiresInSeconds thời gian hiệu lực của uploadUrl (giây)
 * @param requiredHeaders  các HTTP header bắt buộc phải gửi kèm khi gọi PUT lên uploadUrl
 */
public record PresignedUploadResponse(
        String uploadUrl,
        String fileUrl,
        String objectKey,
        String originalName,
        String contentType,
        long expiresInSeconds,
        Map<String, String> requiredHeaders
) {}
