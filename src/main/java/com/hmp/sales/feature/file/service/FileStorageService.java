package com.hmp.sales.feature.file.service;

import com.hmp.sales.common.exception.BusinessRuleException;
import com.hmp.sales.feature.file.dto.FileUploadResponse;
import com.hmp.sales.feature.file.dto.PresignedUploadItemRequest;
import com.hmp.sales.feature.file.dto.PresignedUploadResponse;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * Interface định nghĩa các phương thức lưu trữ và quản lý tệp tin.
 */
public interface FileStorageService {

    /**
     * Tải tệp hình ảnh lên bộ lưu trữ đám mây Cloudflare R2.
     *
     * @param file   tệp dữ liệu nhị phân MultipartFile từ client
     * @param folder thư mục con phân loại trên storage (ví dụ: "colors", "products", "general")
     * @return {@link FileUploadResponse} chứa thông tin tệp tải lên bao gồm URL công khai
     * @throws BusinessRuleException nếu tệp không hợp lệ hoặc cấu hình R2 chưa bật
     */
    FileUploadResponse uploadImage(MultipartFile file, String folder);

    /**
     * Tạo danh sách Presigned PUT URL để trình duyệt tải ảnh trực tiếp lên Cloudflare R2.
     *
     * @param items danh sách thông tin tệp ảnh cần ký URL
     * @return danh sách {@link PresignedUploadResponse} chứa uploadUrl và fileUrl công khai
     * @throws BusinessRuleException nếu thông tin tệp không hợp lệ hoặc cấu hình R2 chưa bật
     */
    List<PresignedUploadResponse> generatePresignedUploadUrls(List<PresignedUploadItemRequest> items);
}

