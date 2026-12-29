package com.hmp.sales.feature.user.service.impl;

import com.hmp.sales.common.exception.BusinessRuleException;
import com.hmp.sales.common.exception.ResourceNotFoundException;
import com.hmp.sales.common.util.AuditValueUtils;
import com.hmp.sales.feature.notification.service.NotificationPlatformService;
import com.hmp.sales.feature.otp.service.PhoneOtpService;
import com.hmp.sales.feature.search.dto.SearchResourceType;
import com.hmp.sales.feature.search.event.SearchIndexInvalidationEvent;
import com.hmp.sales.feature.systemlog.event.SystemAuditEvent;
import com.hmp.sales.feature.user.dto.UpdateProfileRequest;
import com.hmp.sales.feature.user.dto.UserProfileAuditSnapshot;
import com.hmp.sales.feature.user.dto.UserProfileResponse;
import com.hmp.sales.feature.user.entity.Permission;
import com.hmp.sales.feature.user.entity.User;
import com.hmp.sales.feature.user.repository.UserRepository;
import com.hmp.sales.feature.user.service.UserProfileService;
import com.hmp.sales.security.PermissionAuthorizationManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Triển khai dịch vụ quản lý hồ sơ cá nhân của người dùng (UserProfileService).
 */
@Slf4j
@Service
public class UserProfileServiceImpl implements UserProfileService {

    private final UserRepository userRepository;
    private final PhoneOtpService phoneOtpService;
    private final ApplicationEventPublisher eventPublisher;
    private final NotificationPlatformService notificationPlatformService;

    @Autowired(required = false)
    private PermissionAuthorizationManager permissionAuthorizationManager;

    /**
     * Khởi tạo UserProfileServiceImpl với các phụ thuộc cần thiết.
     *
     * @param userRepository              repository truy xuất người dùng
     * @param phoneOtpService             service xác thực OTP số điện thoại
     * @param eventPublisher              publisher phát sự kiện đồng bộ chỉ mục tìm kiếm RAM và nhật ký hệ thống
     * @param notificationPlatformService service kiểm tra trạng thái kênh SMS
     */
    @Autowired
    public UserProfileServiceImpl(UserRepository userRepository, PhoneOtpService phoneOtpService,
                                  @Autowired(required = false) ApplicationEventPublisher eventPublisher,
                                  @Autowired(required = false) NotificationPlatformService notificationPlatformService) {
        this.userRepository = userRepository;
        this.phoneOtpService = phoneOtpService;
        this.eventPublisher = eventPublisher;
        this.notificationPlatformService = notificationPlatformService;
    }

    /**
     * Constructor tương thích cho unit test không truyền notificationPlatformService.
     */
    public UserProfileServiceImpl(UserRepository userRepository, PhoneOtpService phoneOtpService,
                                  ApplicationEventPublisher eventPublisher) {
        this(userRepository, phoneOtpService, eventPublisher, null);
    }

    /**
     * Constructor tương thích cho unit test không truyền eventPublisher.
     */
    public UserProfileServiceImpl(UserRepository userRepository, PhoneOtpService phoneOtpService) {
        this(userRepository, phoneOtpService, null, null);
    }

    @Override
    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(Long userId) {
        User user = findActiveUser(userId);
        return UserProfileResponse.fromEntity(user, resolveRolePermissions(user));
    }

    private List<String> resolveRolePermissions(User user) {
        if (permissionAuthorizationManager == null || user.getRole() == null || user.getRole().getRoleCode() == null) {
            return List.of();
        }
        List<Permission> perms = permissionAuthorizationManager.getRolePermissionsCache()
                .get(user.getRole().getRoleCode().name());
        if (perms == null || perms.isEmpty()) {
            return List.of();
        }
        return perms.stream()
                .map(Permission::getPermissionName)
                .toList();
    }

    @Override
    @Transactional
    public UserProfileResponse updateProfile(Long userId, UpdateProfileRequest request) {
        User user = findActiveUser(userId);
        UserProfileAuditSnapshot oldSnapshot = UserProfileAuditSnapshot.fromEntity(user);
        boolean fullNameChanged = false;
        boolean phoneChanged = false;

        if (request.fullName() != null && !request.fullName().isBlank()) {
            String newName = request.fullName().trim();
            if (!Objects.equals(user.getFullName(), newName)) {
                fullNameChanged = true;
                user.setFullName(newName);
            }
        }

        if (request.phone() != null && !request.phone().isBlank()) {
            String newPhone = request.phone().trim();
            if (!Objects.equals(user.getPhone(), newPhone)) {
                boolean otpRequired = notificationPlatformService == null
                        || notificationPlatformService.isPlatformEnabled("SMS");
                if (otpRequired && !phoneOtpService.isVerified(newPhone)) {
                    throw new BusinessRuleException("Số điện thoại cần được xác thực OTP trước khi cập nhật.");
                }
                phoneChanged = true;
                user.setPhone(newPhone);
            }
        }

        User savedUser = userRepository.save(user);
        if (eventPublisher != null) {
            eventPublisher.publishEvent(new SearchIndexInvalidationEvent(
                    SearchResourceType.USER, savedUser.getId(), SearchIndexInvalidationEvent.Operation.UPSERT));
        }
        if ((fullNameChanged || phoneChanged) && eventPublisher != null) {
            UserProfileAuditSnapshot newSnapshot = UserProfileAuditSnapshot.fromEntity(savedUser);
            String action = (phoneChanged && !fullNameChanged) ? "USER_PHONE_CHANGED" : "USER_PROFILE_UPDATED";
            String description = (phoneChanged && !fullNameChanged)
                    ? "Người dùng thay đổi số điện thoại"
                    : "Người dùng cập nhật thông tin cá nhân";
            eventPublisher.publishEvent(SystemAuditEvent.withChange(
                    userId, action, "USER", userId,
                    description,
                    AuditValueUtils.toJson(oldSnapshot),
                    AuditValueUtils.toJson(newSnapshot)));
        }
        log.info("[UserProfileService] Đã cập nhật hồ sơ cho người dùng ID: {}", userId);
        return UserProfileResponse.fromEntity(savedUser);
    }

    /**
     * Dựng JSON audit chứa số điện thoại đã che.
     *
     * @param phone số điện thoại gốc (có thể null)
     * @return chuỗi JSON; {@code "{}"} nếu không có số điện thoại
     */
    private static String maskedPhoneJson(String phone) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("phone", AuditValueUtils.maskPhone(phone));
        return AuditValueUtils.toJson(fields);
    }

    private User findActiveUser(Long userId) {
        if (userId == null) {
            throw new ResourceNotFoundException("Không tìm thấy người dùng");
        }
        return userRepository.findById(userId)
                .filter(u -> !Boolean.TRUE.equals(u.getIsDeleted()))
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng ID: " + userId));
    }
}

