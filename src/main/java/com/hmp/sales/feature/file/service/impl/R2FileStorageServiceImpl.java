package com.hmp.sales.feature.file.service.impl;

import com.hmp.sales.common.exception.BusinessRuleException;
import com.hmp.sales.config.AppProperties;
import com.hmp.sales.feature.file.dto.FileUploadResponse;
import com.hmp.sales.feature.file.dto.PresignedUploadItemRequest;
import com.hmp.sales.feature.file.dto.PresignedUploadResponse;
import com.hmp.sales.feature.file.service.FileStorageService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Triển khai dịch vụ lưu trữ tệp tin sử dụng Cloudflare R2 Object Storage.
 * <p>
 * Thực hiện xác thực kích thước, định dạng tệp ảnh, tạo định danh ngẫu nhiên (UUID),
 * đẩy luồng tệp lên Cloudflare R2 bucket và tạo đường dẫn URL truy cập công khai.
 */
@Slf4j
@Service
public class R2FileStorageServiceImpl implements FileStorageService {

    /**
     * Giới hạn kích thước tệp tối đa: 5MB (5 * 1024 * 1024 bytes).
     */
    private static final long MAX_FILE_SIZE = 5 * 1024 * 1024L;

    /**
     * Danh sách các loại MIME ảnh được phép tải lên.
     */
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/jpeg",
            "image/png",
            "image/webp",
            "image/gif"
    );

    /**
     * Danh sách thư mục được phép cấp Presigned URL.
     */
    private static final Set<String> ALLOWED_FOLDERS = Set.of(
            "products",
            "colors",
            "debts",
            "brands",
            "general"
    );

    /**
     * Thời hạn hiệu lực của Presigned PUT URL (5 phút = 300 giây).
     */
    private static final Duration PRESIGN_DURATION = Duration.ofMinutes(5);

    /**
     * Header Cache-Control tối ưu cho ảnh dùng tên UUID bất biến trên CDN.
     */
    private static final String CACHE_CONTROL_IMMUTABLE = "public, max-age=31536000, immutable";

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final AppProperties appProperties;

    /**
     * Khởi tạo dịch vụ R2FileStorageServiceImpl tương thích ngược cho unit tests.
     *
     * @param s3Client      client kết nối AWS S3 trỏ tới Cloudflare R2 (có thể null nếu chưa bật)
     * @param appProperties cấu hình ứng dụng chứa các thuộc tính lưu trữ
     */
    public R2FileStorageServiceImpl(S3Client s3Client, AppProperties appProperties) {
        this(s3Client, null, appProperties);
    }

    /**
     * Khởi tạo dịch vụ R2FileStorageServiceImpl.
     *
     * @param s3Client      client kết nối AWS S3 trỏ tới Cloudflare R2 (có thể null nếu chưa bật)
     * @param s3Presigner   client ký Presigned PUT URL cho Cloudflare R2 (có thể null nếu chưa bật)
     * @param appProperties cấu hình ứng dụng chứa các thuộc tính lưu trữ
     */
    @Autowired
    public R2FileStorageServiceImpl(
            @Autowired(required = false) S3Client s3Client,
            @Autowired(required = false) S3Presigner s3Presigner,
            AppProperties appProperties) {
        this.s3Client = s3Client;
        this.s3Presigner = s3Presigner;
        this.appProperties = appProperties;
    }

    /**
     * {@inheritDoc}
     *
     * @param file   tệp dữ liệu nhị phân MultipartFile từ client
     * @param folder thư mục con phân loại trên storage (ví dụ: "colors", "products", "general")
     * @return {@link FileUploadResponse} chứa thông tin tệp tải lên bao gồm URL công khai
     * @throws BusinessRuleException nếu tệp không hợp lệ hoặc dịch vụ R2 chưa được kích hoạt
     */
    @Override
    public FileUploadResponse uploadImage(MultipartFile file, String folder) {
        AppProperties.R2Properties r2 = appProperties.storage().r2();
        if (!r2.enabled() || s3Client == null) {
            log.warn("[R2FileStorage] Yêu cầu tải tệp thất bại do Cloudflare R2 chưa được kích hoạt (app.storage.r2.enabled = false).");
            throw new BusinessRuleException("Dịch vụ lưu trữ đám mây Cloudflare R2 chưa được kích hoạt. Vui lòng kiểm tra cấu hình hệ thống.");
        }

        validateFile(file);

        String originalFilename = file.getOriginalFilename() != null ? file.getOriginalFilename().trim() : "file";
        String extension = extractExtension(originalFilename);
        String uniqueFileName = UUID.randomUUID().toString() + extension;

        String sanitizedFolder = sanitizeFolder(folder);
        String objectKey = sanitizedFolder.isEmpty() ? uniqueFileName : sanitizedFolder + "/" + uniqueFileName;

        try {
            PutObjectRequest putRequest = PutObjectRequest.builder()
                    .bucket(r2.bucketName())
                    .key(objectKey)
                    .contentType(file.getContentType())
                    .contentLength(file.getSize())
                    .cacheControl(CACHE_CONTROL_IMMUTABLE)
                    .build();

            s3Client.putObject(putRequest, RequestBody.fromInputStream(file.getInputStream(), file.getSize()));
            log.info("[R2FileStorage] Tải tệp thành công lên R2: bucket={}, key={}", r2.bucketName(), objectKey);

            String publicDomain = r2.publicDomain() != null ? r2.publicDomain().replaceAll("/+$", "") : "";
            String fileUrl = publicDomain + "/" + objectKey;

            return new FileUploadResponse(
                    fileUrl,
                    originalFilename,
                    uniqueFileName,
                    file.getContentType(),
                    file.getSize()
            );
        } catch (IOException e) {
            log.error("[R2FileStorage] Lỗi khi đọc dữ liệu tệp '{}': {}", originalFilename, e.getMessage(), e);
            throw new BusinessRuleException("Không thể đọc dữ liệu tệp tải lên: " + e.getMessage());
        } catch (Exception e) {
            log.error("[R2FileStorage] Lỗi khi tải tệp lên Cloudflare R2: {}", e.getMessage(), e);
            throw new BusinessRuleException("Lỗi máy chủ khi tải tệp lên Cloudflare R2: " + e.getMessage());
        }
    }

    /**
     * {@inheritDoc}
     *
     * @param items danh sách thông tin tệp ảnh cần xin Presigned PUT URL
     * @return danh sách {@link PresignedUploadResponse} chứa uploadUrl và fileUrl công khai
     */
    @Override
    public List<PresignedUploadResponse> generatePresignedUploadUrls(List<PresignedUploadItemRequest> items) {
        if (items == null || items.isEmpty()) {
            throw new BusinessRuleException("Danh sách tệp cần cấp URL không được để trống.");
        }

        AppProperties.R2Properties r2 = appProperties.storage().r2();
        if (!r2.enabled() || s3Presigner == null) {
            log.warn("[R2FileStorage] Yêu cầu cấp Presigned URL thất bại do Cloudflare R2 chưa được kích hoạt.");
            throw new BusinessRuleException("Dịch vụ lưu trữ đám mây Cloudflare R2 chưa được kích hoạt. Vui lòng kiểm tra cấu hình hệ thống.");
        }

        String publicDomain = r2.publicDomain() != null ? r2.publicDomain().replaceAll("/+$", "") : "";

        return items.stream().map(item -> {
            String normalizedContentType = validatePresignedItem(item);
            String originalFilename = item.fileName() != null ? item.fileName().trim() : "file";
            String extension = extractExtension(originalFilename);
            if (extension.isEmpty()) {
                extension = extensionFromContentType(normalizedContentType);
            }

            String uniqueFileName = UUID.randomUUID().toString() + extension;
            String sanitizedFolder = sanitizeAllowedFolder(item.folder());
            String objectKey = sanitizedFolder + "/" + uniqueFileName;

            PutObjectRequest objectRequest = PutObjectRequest.builder()
                    .bucket(r2.bucketName())
                    .key(objectKey)
                    .contentType(normalizedContentType)
                    .cacheControl(CACHE_CONTROL_IMMUTABLE)
                    .build();

            PutObjectPresignRequest presignRequest = PutObjectPresignRequest.builder()
                    .signatureDuration(PRESIGN_DURATION)
                    .putObjectRequest(objectRequest)
                    .build();

            PresignedPutObjectRequest presigned = s3Presigner.presignPutObject(presignRequest);
            String uploadUrl = presigned.url().toString();
            String fileUrl = publicDomain + "/" + objectKey;

            return new PresignedUploadResponse(
                    uploadUrl,
                    fileUrl,
                    objectKey,
                    originalFilename,
                    normalizedContentType,
                    PRESIGN_DURATION.toSeconds(),
                    Map.of(
                            "Content-Type", normalizedContentType,
                            "Cache-Control", CACHE_CONTROL_IMMUTABLE
                    )
            );
        }).toList();
    }

    /**
     * Xác thực thông tin tệp xin cấp Presigned URL.
     *
     * @param item thông tin tệp cần kiểm tra
     * @return contentType đã chuẩn hóa chữ thường
     */
    private String validatePresignedItem(PresignedUploadItemRequest item) {
        if (item == null) {
            throw new BusinessRuleException("Thông tin tệp tải lên không được để trống.");
        }
        if (item.fileSize() == null || item.fileSize() <= 0) {
            throw new BusinessRuleException("Kích thước tệp tải lên phải lớn hơn 0.");
        }
        if (item.fileSize() > MAX_FILE_SIZE) {
            throw new BusinessRuleException("Kích thước tệp vượt quá giới hạn tối đa cho phép (5MB).");
        }
        String contentType = item.contentType() != null ? item.contentType().trim().toLowerCase() : "";
        if (!ALLOWED_CONTENT_TYPES.contains(contentType)) {
            throw new BusinessRuleException("Định dạng tệp không được hỗ trợ. Chỉ chấp nhận các định dạng ảnh: JPEG, PNG, WEBP, GIF.");
        }
        return contentType;
    }

    /**
     * Suy ra phần mở rộng từ loại MIME khi tên tệp không có đuôi.
     *
     * @param contentType loại MIME đã chuẩn hóa
     * @return phần mở rộng bao gồm dấu chấm
     */
    private String extensionFromContentType(String contentType) {
        return switch (contentType) {
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            case "image/gif" -> ".gif";
            default -> "";
        };
    }

    /**
     * Chuẩn hóa và kiểm tra thư mục đích nằm trong danh sách cho phép.
     *
     * @param folder tên thư mục từ client
     * @return tên thư mục hợp lệ
     */
    private String sanitizeAllowedFolder(String folder) {
        String sanitized = sanitizeFolder(folder).toLowerCase();
        if (!ALLOWED_FOLDERS.contains(sanitized)) {
            throw new BusinessRuleException("Thư mục lưu trữ không hợp lệ: " + sanitized);
        }
        return sanitized;
    }

    /**
     * Xác thực tính hợp lệ của tệp tải lên (rỗng, kích thước, định dạng MIME).
     *
     * @param file tệp cần kiểm tra
     * @throws BusinessRuleException nếu tệp vi phạm quy tắc
     */
    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessRuleException("Tệp tải lên không được để trống.");
        }

        if (file.getSize() > MAX_FILE_SIZE) {
            throw new BusinessRuleException("Kích thước tệp vượt quá giới hạn tối đa cho phép (5MB).");
        }

        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_CONTENT_TYPES.contains(contentType.toLowerCase())) {
            throw new BusinessRuleException("Định dạng tệp không được hỗ trợ. Chỉ chấp nhận các định dạng ảnh: JPEG, PNG, WEBP, GIF.");
        }
    }

    /**
     * Trích xuất phần mở rộng của tệp (.jpg, .png,...).
     *
     * @param filename tên tệp
     * @return phần mở rộng bao gồm dấu chấm, hoặc chuỗi rỗng nếu không có
     */
    private String extractExtension(String filename) {
        int dotIndex = filename.lastIndexOf('.');
        if (dotIndex >= 0 && dotIndex < filename.length() - 1) {
            return filename.substring(dotIndex).toLowerCase();
        }
        return "";
    }

    /**
     * Làm sạch tên thư mục để tránh tấn công Path Traversal.
     *
     * @param folder tên thư mục do người dùng truyền vào
     * @return tên thư mục đã chuẩn hóa chỉ chứa ký tự an toàn
     */
    private String sanitizeFolder(String folder) {
        if (folder == null || folder.isBlank()) {
            return "general";
        }
        return folder.trim().replaceAll("[^a-zA-Z0-9_-]", "");
    }
}

