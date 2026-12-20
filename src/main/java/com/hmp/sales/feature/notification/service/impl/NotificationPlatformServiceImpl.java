package com.hmp.sales.feature.notification.service.impl;

import com.hmp.sales.common.exception.ResourceNotFoundException;
import com.hmp.sales.common.util.AuditValueUtils;
import com.hmp.sales.feature.notification.dto.NotificationPlatformResponse;
import com.hmp.sales.feature.notification.dto.NotificationPlatformUpdateRequest;
import com.hmp.sales.feature.notification.entity.NotificationPlatform;
import com.hmp.sales.feature.notification.repository.NotificationPlatformRepository;
import com.hmp.sales.feature.notification.service.NotificationPlatformService;
import com.hmp.sales.feature.systemlog.event.SystemAuditEvent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Triển khai nghiệp vụ cho {@link NotificationPlatformService}.
 */
@Service
public class NotificationPlatformServiceImpl implements NotificationPlatformService {

    private static final String ENTITY_TYPE = "NOTIFICATION_PLATFORM";

    private final NotificationPlatformRepository platformRepository;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * Khởi tạo NotificationPlatformServiceImpl.
     *
     * @param platformRepository repository quản lý bảng notification_platforms
     * @param eventPublisher     publisher phát sự kiện ghi nhật ký hệ thống
     */
    @Autowired
    public NotificationPlatformServiceImpl(
            NotificationPlatformRepository platformRepository,
            @Autowired(required = false) ApplicationEventPublisher eventPublisher) {
        this.platformRepository = platformRepository;
        this.eventPublisher = eventPublisher;
    }

    /**
     * Constructor đơn giản dành cho unit test.
     *
     * @param platformRepository repository quản lý bảng notification_platforms
     */
    public NotificationPlatformServiceImpl(NotificationPlatformRepository platformRepository) {
        this(platformRepository, null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<NotificationPlatformResponse> listPlatforms() {
        return platformRepository.findAllByOrderByIdAsc()
                .stream()
                .map(NotificationPlatformResponse::fromEntity)
                .toList();
    }

    @Override
    @Transactional
    public NotificationPlatformResponse updatePlatform(
            String code,
            NotificationPlatformUpdateRequest request,
            Long actorId) {
        NotificationPlatform platform = platformRepository.findByCodeIgnoreCase(code)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy nền tảng thông báo với mã: " + code));

        Map<String, Object> oldSnapshot = buildAuditSnapshot(platform);

        platform.setEnabled(Boolean.TRUE.equals(request.enabled()));
        if (request.name() != null && !request.name().isBlank()) {
            platform.setName(request.name().trim());
        }
        if (request.description() != null) {
            platform.setDescription(request.description().trim());
        }

        NotificationPlatform saved = platformRepository.save(platform);

        if (eventPublisher != null) {
            String actionLabel = saved.isEnabled() ? "Bật" : "Tắt";
            String description = String.format("%s kênh thông báo %s (%s)",
                    actionLabel, saved.getName(), saved.getCode());
            eventPublisher.publishEvent(SystemAuditEvent.withChange(
                    actorId,
                    "NOTIFICATION_PLATFORM_UPDATED",
                    ENTITY_TYPE,
                    saved.getId(),
                    description,
                    AuditValueUtils.toJson(oldSnapshot),
                    AuditValueUtils.toJson(buildAuditSnapshot(saved))));
        }

        return NotificationPlatformResponse.fromEntity(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isPlatformEnabled(String code) {
        if (code == null || code.isBlank()) {
            return false;
        }
        return platformRepository.findByCodeIgnoreCase(code.trim())
                .map(NotificationPlatform::isEnabled)
                .orElse(false);
    }

    private Map<String, Object> buildAuditSnapshot(NotificationPlatform platform) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("code", platform.getCode());
        snapshot.put("name", platform.getName());
        snapshot.put("enabled", platform.isEnabled());
        snapshot.put("description", platform.getDescription());
        return snapshot;
    }
}
