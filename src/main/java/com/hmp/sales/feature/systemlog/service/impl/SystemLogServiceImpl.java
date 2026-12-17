package com.hmp.sales.feature.systemlog.service.impl;

import com.hmp.sales.common.exception.ResourceNotFoundException;
import com.hmp.sales.common.util.AuditValueUtils;
import com.hmp.sales.common.util.DateUtils;
import com.hmp.sales.common.util.RequestAuditContext;
import com.hmp.sales.common.util.UserAgentUtils;
import com.hmp.sales.feature.systemlog.dto.SystemLogDetailResponse;
import com.hmp.sales.feature.systemlog.dto.SystemLogSearchRequest;
import com.hmp.sales.feature.systemlog.dto.SystemLogSummaryResponse;
import com.hmp.sales.feature.systemlog.entity.SystemLog;
import com.hmp.sales.feature.systemlog.event.SecurityAuditEvent;
import com.hmp.sales.feature.systemlog.event.SystemAuditEvent;
import com.hmp.sales.feature.systemlog.repository.SystemLogRepository;
import com.hmp.sales.feature.systemlog.repository.SystemLogSpecification;
import com.hmp.sales.feature.systemlog.service.SystemLogService;
import com.hmp.sales.feature.user.entity.User;
import com.hmp.sales.feature.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Triển khai {@link SystemLogService}: lưu nhật ký vào PostgreSQL (bảng {@code system_logs})
 * và ánh xạ thông tin người thực hiện từ {@code user_id} ra DTO Response.
 */
@Service
public class SystemLogServiceImpl implements SystemLogService {

    /** Độ dài tối đa của mô tả được lưu. */
    static final int MAX_DESCRIPTION_LENGTH = 2000;
    /** Độ dài tối đa của {@code oldValue}/{@code newValue} được lưu. */
    static final int MAX_VALUE_LENGTH = 4000;

    private static final String STATUS_SUCCESS = "SUCCESS";
    private static final String STATUS_FAILED = "FAILED";
    private static final String SYSTEM_ACTOR_NAME = "Hệ thống";
    private static final String SYSTEM_ACTOR_ROLE = "SYSTEM";
    private static final Pattern SOFT_DELETE_UUID_SUFFIX =
            Pattern.compile("_[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    private final SystemLogRepository systemLogRepository;
    private final UserRepository userRepository;

    /**
     * Khởi tạo service với các repository cần thiết.
     *
     * @param systemLogRepository repository nhật ký hệ thống
     * @param userRepository      repository người dùng, dùng để tham chiếu người thực hiện
     */
    @Autowired
    public SystemLogServiceImpl(SystemLogRepository systemLogRepository,
                                UserRepository userRepository) {
        this.systemLogRepository = systemLogRepository;
        this.userRepository = userRepository;
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordAudit(SystemAuditEvent event) {
        if (event == null) {
            return;
        }
        persist(event.actorId(), event.action(), event.entityType(), event.entityId(),
                event.description(), event.oldValue(), event.newValue(),
                event.context(), STATUS_SUCCESS, null);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordSecurity(SecurityAuditEvent event) {
        if (event == null) {
            return;
        }
        persist(event.actorId(), event.action(), event.entityType(), event.entityId(),
                event.description(), null, null,
                event.context(), STATUS_FAILED, event.description());
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void log(Long actorId, String action, String entityType, Long entityId, String description) {
        persist(actorId, action, entityType, entityId, description, null, null, null, STATUS_SUCCESS, null);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void log(Long actorId, String action, String entityType, Long entityId,
                    String description, String ipAddress) {
        RequestAuditContext ctx = new RequestAuditContext(ipAddress, null, null, null, null);
        persist(actorId, action, entityType, entityId, description, null, null, ctx, STATUS_SUCCESS, null);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logWithChange(Long actorId, String action, String entityType, Long entityId,
                              String description, String oldValue, String newValue) {
        persist(actorId, action, entityType, entityId, description, oldValue, newValue, null, STATUS_SUCCESS, null);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logWithChange(Long actorId, String action, String entityType, Long entityId,
                              String description, String oldValue, String newValue, String ipAddress) {
        RequestAuditContext ctx = new RequestAuditContext(ipAddress, null, null, null, null);
        persist(actorId, action, entityType, entityId, description, oldValue, newValue, ctx, STATUS_SUCCESS, null);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logSecurityEvent(Long actorId, String action, String entityType, Long entityId, String description) {
        persist(actorId, action, entityType, entityId, description, null, null, null, STATUS_FAILED, description);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logSecurityEvent(Long actorId, String action, String entityType, Long entityId,
                                 String description, String ipAddress) {
        RequestAuditContext ctx = new RequestAuditContext(ipAddress, null, null, null, null);
        persist(actorId, action, entityType, entityId, description, null, null, ctx, STATUS_FAILED, description);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public Page<SystemLogSummaryResponse> search(SystemLogSearchRequest filter, int page, int size) {
        if (filter != null) {
            DateUtils.validateDateRange(filter.fromDate(), filter.toDate());
        }
        PageRequest pageable = PageRequest.of(page, size,
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
        return systemLogRepository.findAll(SystemLogSpecification.from(filter), pageable)
                .map(this::toSummary);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public SystemLogDetailResponse getById(Long logId) {
        SystemLog entry = systemLogRepository.findByIdAndIsDeletedFalse(logId)
                .orElseThrow(() -> new ResourceNotFoundException("Nhật ký hệ thống", logId));
        User actor = entry.getUser();
        return new SystemLogDetailResponse(
                entry.getId(),
                actorIdOf(actor),
                actorNameOf(actor),
                actorEmailOf(actor),
                actorRoleOf(actor),
                entry.getAction(),
                entry.getEntityType(),
                entry.getEntityId(),
                resolveDisplayEntityCode(entry),
                entry.getDescription(),
                entry.getOldValue(),
                entry.getNewValue(),
                entry.getIpAddress(),
                resolveDisplayDeviceInfo(entry),
                entry.getUserAgent(),
                entry.getHttpMethod(),
                entry.getEndpoint(),
                resolveStatus(entry),
                entry.getErrorMessage(),
                entry.getCreatedAt());
    }

    private void persist(Long actorId, String action, String entityType, Long entityId,
                         String description, String oldValue, String newValue,
                         RequestAuditContext context, String status, String errorMessage) {
        User actor = actorId != null ? userRepository.getReferenceById(actorId) : null;
        RequestAuditContext resolvedContext = context != null ? context : RequestAuditContext.captureCurrent();
        String resolvedDevice = resolvedContext.deviceInfo() != null
                ? resolvedContext.deviceInfo()
                : UserAgentUtils.UNKNOWN_DEVICE;

        SystemLog entry = SystemLog.builder()
                .user(actor)
                .action(AuditValueUtils.truncate(action, 100))
                .entityType(AuditValueUtils.truncate(entityType, 50))
                .entityId(entityId)
                .entityCode(AuditValueUtils.truncate(buildEntityCode(entityType, entityId), 100))
                .description(AuditValueUtils.truncate(description, MAX_DESCRIPTION_LENGTH))
                .oldValue(AuditValueUtils.truncate(oldValue, MAX_VALUE_LENGTH))
                .newValue(AuditValueUtils.truncate(newValue, MAX_VALUE_LENGTH))
                .ipAddress(AuditValueUtils.truncate(resolvedContext.ipAddress(), 45))
                .deviceInfo(AuditValueUtils.truncate(resolvedDevice, UserAgentUtils.MAX_DEVICE_INFO_LENGTH))
                .userAgent(AuditValueUtils.truncate(resolvedContext.userAgent(), UserAgentUtils.MAX_USER_AGENT_LENGTH))
                .httpMethod(AuditValueUtils.truncate(resolvedContext.httpMethod(), 16))
                .endpoint(AuditValueUtils.truncate(resolvedContext.endpoint(), 255))
                .status(status != null ? status : STATUS_SUCCESS)
                .errorMessage(AuditValueUtils.truncate(errorMessage, 500))
                .build();
        systemLogRepository.save(entry);
    }

    private SystemLogSummaryResponse toSummary(SystemLog entry) {
        User actor = entry.getUser();
        return new SystemLogSummaryResponse(
                entry.getId(),
                actorIdOf(actor),
                actorNameOf(actor),
                actorEmailOf(actor),
                actorRoleOf(actor),
                entry.getAction(),
                entry.getEntityType(),
                entry.getEntityId(),
                resolveDisplayEntityCode(entry),
                entry.getDescription(),
                resolveDisplayDeviceInfo(entry),
                entry.getIpAddress(),
                resolveStatus(entry),
                entry.getCreatedAt());
    }

    private Long actorIdOf(User actor) {
        return actor != null ? actor.getId() : null;
    }

    private String actorNameOf(User actor) {
        if (actor == null || actor.getFullName() == null || actor.getFullName().isBlank()) {
            return SYSTEM_ACTOR_NAME;
        }
        return actor.getFullName();
    }

    private String actorEmailOf(User actor) {
        if (actor == null || actor.getEmail() == null || actor.getEmail().isBlank()) {
            return null;
        }
        return SOFT_DELETE_UUID_SUFFIX.matcher(actor.getEmail()).replaceFirst("");
    }

    private String actorRoleOf(User actor) {
        if (actor == null || actor.getRole() == null || actor.getRole().getRoleCode() == null) {
            return SYSTEM_ACTOR_ROLE;
        }
        return "ROLE_" + actor.getRole().getRoleCode().name();
    }

    private String resolveDisplayEntityCode(SystemLog entry) {
        if (entry.getEntityCode() != null && !entry.getEntityCode().isBlank()) {
            return entry.getEntityCode();
        }
        return buildEntityCode(entry.getEntityType(), entry.getEntityId());
    }

    private String resolveDisplayDeviceInfo(SystemLog entry) {
        if (entry.getDeviceInfo() != null && !entry.getDeviceInfo().isBlank()) {
            return entry.getDeviceInfo();
        }
        return UserAgentUtils.UNKNOWN_DEVICE;
    }

    private String resolveStatus(SystemLog entry) {
        return entry.getStatus() != null && !entry.getStatus().isBlank() ? entry.getStatus() : STATUS_SUCCESS;
    }

    private String buildEntityCode(String entityType, Long entityId) {
        if (entityId == null) {
            return null;
        }
        if (entityType == null || entityType.isBlank()) {
            return "#" + entityId;
        }
        String prefix = switch (entityType.trim().toUpperCase(Locale.ROOT)) {
            case "ORDER" -> "#DH";
            case "PRODUCT" -> "#SP";
            case "PRODUCT_VARIANT" -> "#BT";
            case "CATEGORY" -> "#DM";
            case "BRAND" -> "#BRD";
            case "COLOR" -> "#CLR";
            case "UNIT" -> "#DV";
            case "FEATURED_PRODUCT" -> "#NB";
            case "DEBT" -> "#CN";
            case "USER" -> "#USR";
            case "ADDRESS" -> "#DC";
            case "ROLE" -> "#ROLE";
            case "SYSTEM_SETTING" -> "#CFG";
            default -> "#";
        };
        return prefix + entityId;
    }
}
