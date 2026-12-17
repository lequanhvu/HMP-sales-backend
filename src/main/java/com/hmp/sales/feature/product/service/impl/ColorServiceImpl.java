package com.hmp.sales.feature.product.service.impl;

import com.hmp.sales.common.exception.BusinessRuleException;
import com.hmp.sales.common.exception.ResourceNotFoundException;
import com.hmp.sales.common.util.AuditValueUtils;
import com.hmp.sales.common.util.SecurityUtils;
import com.hmp.sales.common.util.VietnameseStringUtils;
import com.hmp.sales.feature.file.dto.FileUploadResponse;
import com.hmp.sales.feature.file.service.FileStorageService;
import com.hmp.sales.feature.product.dto.ColorAuditSnapshot;
import com.hmp.sales.feature.product.dto.ColorRequest;
import com.hmp.sales.feature.product.dto.ColorResponse;
import com.hmp.sales.feature.product.dto.ColorUploadRequest;
import com.hmp.sales.feature.product.entity.Color;
import com.hmp.sales.feature.product.entity.ColorStatus;
import com.hmp.sales.feature.product.repository.ColorRepository;
import com.hmp.sales.feature.product.service.ColorService;
import com.hmp.sales.feature.systemlog.event.SystemAuditEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Triển khai nghiệp vụ quản lý màu sắc tôn sản xuất (Color) cho Admin.
 */
@Slf4j
@Service
public class ColorServiceImpl implements ColorService {

    private final ColorRepository colorRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final FileStorageService fileStorageService;

    /**
     * Khởi tạo ColorServiceImpl với đầy đủ các dependency.
     *
     * @param colorRepository    repository quản lý màu sắc
     * @param eventPublisher     publisher phát sự kiện kiểm toán hệ thống
     * @param fileStorageService service tải tệp lưu trữ đám mây (tùy chọn)
     */
    @Autowired
    public ColorServiceImpl(ColorRepository colorRepository,
                            @Autowired(required = false) ApplicationEventPublisher eventPublisher,
                            @Autowired(required = false) FileStorageService fileStorageService) {
        this.colorRepository = colorRepository;
        this.eventPublisher = eventPublisher;
        this.fileStorageService = fileStorageService;
    }

    /**
     * Khởi tạo ColorServiceImpl đơn giản (dành cho unit test).
     *
     * @param colorRepository repository quản lý màu sắc
     * @param eventPublisher  publisher phát sự kiện kiểm toán hệ thống
     */
    public ColorServiceImpl(ColorRepository colorRepository, ApplicationEventPublisher eventPublisher) {
        this(colorRepository, eventPublisher, null);
    }

    private void publishAuditEvent(SystemAuditEvent event) {
        if (eventPublisher != null) {
            eventPublisher.publishEvent(event);
        }
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public Page<ColorResponse> searchColors(String keyword, String status, int page, int size) {
        ColorStatus colorStatus = parseStatus(status);
        var pageable = PageRequest.of(page, size, Sort.by("colorName").ascending());
        String normalizedKeyword = VietnameseStringUtils.toUnaccentLowerCase(keyword);
        if (normalizedKeyword == null) {
            normalizedKeyword = "";
        }
        return colorRepository.searchColors(normalizedKeyword, colorStatus, pageable)
                .map(ColorResponse::fromEntity);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public ColorResponse getColorById(Long colorId) {
        return ColorResponse.fromEntity(findActiveColor(colorId));
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public ColorResponse createColor(ColorRequest request) {
        if (colorRepository.existsByColorNameAndIsDeletedFalse(request.colorName())) {
            throw new BusinessRuleException("Tên màu sắc '" + request.colorName() + "' đã tồn tại.");
        }
        Color color = Color.builder()
                .colorName(request.colorName())
                .imageUrl(request.imageUrl())
                .build();
        color = colorRepository.save(color);
        log.info("[ColorService] Tạo màu sắc: {} (ID={})", color.getColorName(), color.getId());
        Long actorId = SecurityUtils.extractCurrentUserId();
        publishAuditEvent(SystemAuditEvent.withChange(actorId, "COLOR_CREATED", "COLOR", color.getId(),
                "Tạo màu sắc: " + color.getColorName(),
                null,
                AuditValueUtils.toJson(ColorAuditSnapshot.fromEntity(color))));
        return ColorResponse.fromEntity(color);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public ColorResponse createColor(ColorUploadRequest request) {
        if (request == null) {
            throw new BusinessRuleException("Dữ liệu tạo màu sắc không được để trống.");
        }

        List<MultipartFile> uploadedFiles = request.allUploadedFiles();
        if (uploadedFiles.size() > 1) {
            throw new BusinessRuleException("Mỗi màu sắc chỉ được phép có tối đa 1 ảnh mẫu.");
        }

        MultipartFile targetFile = uploadedFiles.isEmpty() ? null : uploadedFiles.get(0);
        String resolvedImageUrl = request.imageUrl();
        if (targetFile != null && !targetFile.isEmpty()) {
            if (fileStorageService == null) {
                throw new BusinessRuleException("Dịch vụ lưu trữ tệp chưa sẵn sàng để xử lý ảnh tải lên.");
            }
            FileUploadResponse uploadResponse = fileStorageService.uploadImage(targetFile, "colors");
            resolvedImageUrl = uploadResponse.fileUrl();
        }

        return createColor(new ColorRequest(request.colorName(), resolvedImageUrl));
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public ColorResponse createColor(String colorName, MultipartFile imageFile, String imageUrl) {
        return createColor(new ColorUploadRequest(colorName, imageFile, imageUrl));
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public ColorResponse updateColor(Long colorId, ColorRequest request) {
        Color color = findActiveColor(colorId);
        ColorAuditSnapshot oldSnapshot = ColorAuditSnapshot.fromEntity(color);
        if (colorRepository.existsByColorNameAndIsDeletedFalseAndIdNot(request.colorName(), colorId)) {
            throw new BusinessRuleException("Tên màu sắc '" + request.colorName() + "' đã tồn tại.");
        }
        color.setColorName(request.colorName());
        if (request.imageUrl() != null && !request.imageUrl().isBlank()) {
            color.setImageUrl(request.imageUrl().trim());
        }
        Color saved = colorRepository.save(color);
        Long actorId = SecurityUtils.extractCurrentUserId();
        publishAuditEvent(SystemAuditEvent.withChange(actorId, "COLOR_UPDATED", "COLOR", colorId,
                "Cập nhật màu sắc: " + saved.getColorName(),
                AuditValueUtils.toJson(oldSnapshot),
                AuditValueUtils.toJson(ColorAuditSnapshot.fromEntity(saved))));
        return ColorResponse.fromEntity(saved);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public ColorResponse updateColor(Long colorId, ColorUploadRequest request) {
        if (request == null) {
            throw new BusinessRuleException("Dữ liệu cập nhật màu sắc không được để trống.");
        }

        List<MultipartFile> uploadedFiles = request.allUploadedFiles();
        if (uploadedFiles.size() > 1) {
            throw new BusinessRuleException("Mỗi màu sắc chỉ được phép có tối đa 1 ảnh mẫu.");
        }

        MultipartFile targetFile = uploadedFiles.isEmpty() ? null : uploadedFiles.get(0);
        String resolvedImageUrl = request.imageUrl();
        if (targetFile != null && !targetFile.isEmpty()) {
            if (fileStorageService == null) {
                throw new BusinessRuleException("Dịch vụ lưu trữ tệp chưa sẵn sàng để xử lý ảnh tải lên.");
            }
            FileUploadResponse uploadResponse = fileStorageService.uploadImage(targetFile, "colors");
            resolvedImageUrl = uploadResponse.fileUrl();
        }

        return updateColor(colorId, new ColorRequest(request.colorName(), resolvedImageUrl));
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public ColorResponse updateColor(Long colorId, String colorName, MultipartFile imageFile, String imageUrl) {
        return updateColor(colorId, new ColorUploadRequest(colorName, imageFile, imageUrl));
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public ColorResponse lockColor(Long colorId) {
        Color color = findActiveColor(colorId);
        if (colorRepository.hasActiveVariants(colorId)) {
            throw new BusinessRuleException("Không thể khóa màu sắc vì đang có sản phẩm/biến thể sử dụng màu này.");
        }
        color.setStatus(ColorStatus.LOCKED);
        Color saved = colorRepository.save(color);
        Long actorId = SecurityUtils.extractCurrentUserId();
        publishAuditEvent(SystemAuditEvent.withChange(actorId, "COLOR_LOCKED", "COLOR", colorId,
                "Khóa màu sắc: " + saved.getColorName(),
                AuditValueUtils.toJson(Map.of("status", "ACTIVE")),
                AuditValueUtils.toJson(Map.of("status", "LOCKED"))));
        return ColorResponse.fromEntity(saved);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public ColorResponse unlockColor(Long colorId) {
        Color color = findActiveColor(colorId);
        color.setStatus(ColorStatus.ACTIVE);
        Color saved = colorRepository.save(color);
        Long actorId = SecurityUtils.extractCurrentUserId();
        publishAuditEvent(SystemAuditEvent.withChange(actorId, "COLOR_UNLOCKED", "COLOR", colorId,
                "Mở khóa màu sắc: " + saved.getColorName(),
                AuditValueUtils.toJson(Map.of("status", "LOCKED")),
                AuditValueUtils.toJson(Map.of("status", "ACTIVE"))));
        return ColorResponse.fromEntity(saved);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public void deleteColor(Long colorId) {
        Color color = findActiveColor(colorId);
        if (colorRepository.hasActiveVariants(colorId)) {
            throw new BusinessRuleException("Không thể xóa màu sắc vì còn biến thể sản phẩm đang liên kết.");
        }
        ColorAuditSnapshot oldSnapshot = ColorAuditSnapshot.fromEntity(color);
        String originalName = color.getColorName();
        color.setColorName(MasterDataUtils.appendDeletedUuid(originalName, 100));
        color.setIsDeleted(true);
        colorRepository.save(color);
        Long actorId = SecurityUtils.extractCurrentUserId();
        publishAuditEvent(SystemAuditEvent.withChange(actorId, "COLOR_DELETED", "COLOR", colorId,
                "Xóa mềm màu sắc: " + originalName,
                AuditValueUtils.toJson(oldSnapshot),
                null));
        log.info("[ColorService] Xóa mềm màu sắc ID={}", colorId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public List<ColorResponse> getActiveColors() {
        return colorRepository.findByStatusAndIsDeletedFalseOrderByColorNameAsc(ColorStatus.ACTIVE)
                .stream().map(ColorResponse::fromEntity).collect(Collectors.toList());
    }

    private Color findActiveColor(Long colorId) {
        return colorRepository.findByIdAndIsDeletedFalse(colorId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy màu sắc ID: " + colorId));
    }

    private ColorStatus parseStatus(String status) {
        if (status == null || status.isBlank()) return null;
        try { return ColorStatus.valueOf(status.toUpperCase()); }
        catch (IllegalArgumentException e) { return null; }
    }
}
