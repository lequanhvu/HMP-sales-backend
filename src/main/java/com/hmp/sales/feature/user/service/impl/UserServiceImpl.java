package com.hmp.sales.feature.user.service.impl;

import com.hmp.sales.common.exception.BusinessRuleException;
import com.hmp.sales.common.exception.ResourceNotFoundException;
import com.hmp.sales.common.exception.UnauthorizedOperationException;
import com.hmp.sales.common.response.PageResponse;
import com.hmp.sales.common.util.AuditValueUtils;
import com.hmp.sales.common.util.VietnameseStringUtils;
import com.hmp.sales.feature.order.dto.ManagerOrderSummaryResponse;
import com.hmp.sales.feature.order.entity.Order;
import com.hmp.sales.feature.order.repository.OrderRepository;
import com.hmp.sales.feature.user.dto.AddressResponse;
import com.hmp.sales.feature.user.dto.CreateManagerRequest;
import com.hmp.sales.feature.user.dto.UserAuditSnapshot;
import com.hmp.sales.feature.user.dto.UserProfileResponse;
import com.hmp.sales.feature.user.dto.UserSearchRequest;
import com.hmp.sales.feature.user.dto.UserStatusResponse;
import com.hmp.sales.feature.user.dto.UserSummaryResponse;
import com.hmp.sales.feature.user.entity.AuthProvider;
import com.hmp.sales.feature.user.entity.CustomerAddress;
import com.hmp.sales.feature.user.entity.RoleCode;
import com.hmp.sales.feature.user.entity.User;
import com.hmp.sales.feature.user.entity.UserStatus;
import com.hmp.sales.feature.user.repository.CustomerAddressRepository;
import com.hmp.sales.feature.user.repository.RoleRepository;
import com.hmp.sales.feature.user.repository.UserRepository;
import com.hmp.sales.feature.user.service.UserService;
import com.hmp.sales.feature.search.dto.SearchResourceType;
import com.hmp.sales.feature.search.event.SearchIndexInvalidationEvent;
import com.hmp.sales.feature.systemlog.event.SystemAuditEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.redis.core.StringRedisTemplate;

import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Implementation của {@link UserService}.
 * <p>
 * Xử lý các thao tác quản trị người dùng: tìm kiếm, khóa/mở khóa,
 * xóa mềm và tạo Manager. Mọi thao tác nhạy cảm được ghi audit
 * qua {@link SystemAuditEvent}.
 * <p>
 * Token revocation khi xóa user: access token bị xóa khỏi Redis,
 * refresh token bị mark revoked trong PostgreSQL (Phase 2 sẽ bổ sung
 * RefreshTokenRepository khi entity được tạo).
 */
@Slf4j
@Service
public class UserServiceImpl implements UserService {

    private static final String ENTITY_TYPE_USER = "USER";

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final StringRedisTemplate stringRedisTemplate;
    private final CustomerAddressRepository customerAddressRepository;
    private final OrderRepository orderRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Autowired
    public UserServiceImpl(
            UserRepository userRepository,
            RoleRepository roleRepository,
            StringRedisTemplate stringRedisTemplate,
            CustomerAddressRepository customerAddressRepository,
            OrderRepository orderRepository,
            @Autowired(required = false) ApplicationEventPublisher eventPublisher) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.stringRedisTemplate = stringRedisTemplate;
        this.customerAddressRepository = customerAddressRepository;
        this.orderRepository = orderRepository;
        this.eventPublisher = eventPublisher;
    }

    /**
     * Constructor tương thích cho unit test không truyền eventPublisher.
     */
    public UserServiceImpl(
            UserRepository userRepository,
            RoleRepository roleRepository,
            StringRedisTemplate stringRedisTemplate,
            CustomerAddressRepository customerAddressRepository,
            OrderRepository orderRepository) {
        this(userRepository, roleRepository, stringRedisTemplate,
                customerAddressRepository, orderRepository, null);
    }

    /**
     * Constructor tương thích cho unit test tối giản.
     */
    public UserServiceImpl(
            UserRepository userRepository,
            RoleRepository roleRepository,
            StringRedisTemplate stringRedisTemplate) {
        this(userRepository, roleRepository, stringRedisTemplate, null, null, null);
    }

    // -------------------------------------------------------------------------
    // Tìm kiếm người dùng
    // -------------------------------------------------------------------------

    /**
     * {@inheritDoc}
     * <p>
     * Dùng JPA Specification để build câu lệnh WHERE động theo các tham số lọc.
     * Sắp xếp theo {@code createdAt} giảm dần mặc định.
     */
    @Override
    @Transactional(readOnly = true)
    public Page<UserSummaryResponse> searchUsers(UserSearchRequest request) {
        return searchUsersInternal(request, null);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<UserSummaryResponse> searchUsersForManager(UserSearchRequest request) {
        if (request.role() == RoleCode.ADMIN) {
            PageRequest pageable = PageRequest.of(
                    request.pageOrDefault(),
                    request.sizeOrDefault(),
                    Sort.by(Sort.Direction.DESC, "createdAt"));
            return Page.empty(pageable);
        }
        return searchUsersInternal(request, Set.of(RoleCode.CUSTOMER, RoleCode.MANAGER));
    }

    private Page<UserSummaryResponse> searchUsersInternal(UserSearchRequest request, Set<RoleCode> allowedRoles) {
        PageRequest pageable = PageRequest.of(
                request.pageOrDefault(),
                request.sizeOrDefault(),
                Sort.by(Sort.Direction.DESC, "createdAt"));

        Specification<User> spec = buildUserSearchSpec(request, allowedRoles);
        return userRepository.findAll(spec, pageable)
                .map(UserSummaryResponse::from);
    }

    /**
     * Tạo {@link Specification} tìm kiếm người dùng theo tiêu chí lọc.
     *
     * @param request      tiêu chí tìm kiếm
     * @param allowedRoles tập vai trò được phép xem (null nếu không giới hạn)
     * @return Specification dùng cho JPA query
     */
    private Specification<User> buildUserSearchSpec(UserSearchRequest request, Set<RoleCode> allowedRoles) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // Luôn lọc user chưa bị xóa mềm
            predicates.add(cb.equal(root.get("isDeleted"), false));

            if (allowedRoles != null && !allowedRoles.isEmpty()) {
                predicates.add(root.get("role").get("roleCode").in(allowedRoles));
            }

            if (request.keyword() != null && !request.keyword().isBlank()) {
                String trimmedKeyword = request.keyword().trim();
                String normalizedName = VietnameseStringUtils.toUnaccentLowerCase(trimmedKeyword);
                String lowerEmail = trimmedKeyword.toLowerCase();

                List<Predicate> keywordPredicates = new ArrayList<>();
                if (!normalizedName.isEmpty()) {
                    keywordPredicates.add(cb.like(root.get("fullNameUnaccent"),
                            "%" + normalizedName + "%"));
                }
                keywordPredicates.add(cb.like(cb.lower(root.get("email")),
                        "%" + lowerEmail + "%"));
                keywordPredicates.add(cb.like(root.get("phone"),
                        "%" + trimmedKeyword + "%"));

                predicates.add(cb.or(keywordPredicates.toArray(new Predicate[0])));
            }
            if (request.role() != null) {
                predicates.add(cb.equal(root.get("role").get("roleCode"), request.role()));
            }
            if (request.status() != null) {
                predicates.add(cb.equal(root.get("status"), request.status()));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    // -------------------------------------------------------------------------
    // Khóa tài khoản
    // -------------------------------------------------------------------------

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public UserStatusResponse lockUser(Long userId, Long actorId) {
        User user = findUserOrThrow(userId);
        return lockUserInternal(user, actorId, "Admin");
    }

    @Override
    @Transactional
    public UserStatusResponse lockUserForManager(Long userId, Long actorId) {
        User user = findUserForManagerOrThrow(userId);
        return lockUserInternal(user, actorId, "Quản lý");
    }

    private UserStatusResponse lockUserInternal(User user, Long actorId, String actorLabel) {
        Long userId = user.getId();
        if (userId.equals(actorId)) {
            throw new BusinessRuleException(actorLabel + " không thể tự khóa tài khoản của chính mình.");
        }
        if (user.getStatus() == UserStatus.LOCKED) {
            throw new BusinessRuleException("Tài khoản đã ở trạng thái khóa.");
        }

        UserAuditSnapshot oldSnapshot = UserAuditSnapshot.fromEntity(user);
        user.setStatus(UserStatus.LOCKED);
        userRepository.save(user);

        UserAuditSnapshot newSnapshot = UserAuditSnapshot.fromEntity(user);
        publishAuditEventWithChange(actorId, "USER_LOCKED", userId,
                actorLabel + " khóa tài khoản: " + user.getEmail(), oldSnapshot, newSnapshot);
        publishUserSearchInvalidation(userId, SearchIndexInvalidationEvent.Operation.UPSERT);

        return new UserStatusResponse(userId, UserStatus.LOCKED);
    }

    // -------------------------------------------------------------------------
    // Mở khóa tài khoản
    // -------------------------------------------------------------------------

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public UserStatusResponse unlockUser(Long userId, Long actorId) {
        User user = findUserOrThrow(userId);
        return unlockUserInternal(user, actorId, "Admin");
    }

    @Override
    @Transactional
    public UserStatusResponse unlockUserForManager(Long userId, Long actorId) {
        User user = findUserForManagerOrThrow(userId);
        return unlockUserInternal(user, actorId, "Quản lý");
    }

    private UserStatusResponse unlockUserInternal(User user, Long actorId, String actorLabel) {
        Long userId = user.getId();
        if (user.getStatus() == UserStatus.ACTIVE) {
            throw new BusinessRuleException("Tài khoản đang ở trạng thái hoạt động, không cần mở khóa.");
        }

        UserAuditSnapshot oldSnapshot = UserAuditSnapshot.fromEntity(user);
        user.setStatus(UserStatus.ACTIVE);
        userRepository.save(user);

        UserAuditSnapshot newSnapshot = UserAuditSnapshot.fromEntity(user);
        publishAuditEventWithChange(actorId, "USER_UNLOCKED", userId,
                actorLabel + " mở khóa tài khoản: " + user.getEmail(), oldSnapshot, newSnapshot);
        publishUserSearchInvalidation(userId, SearchIndexInvalidationEvent.Operation.UPSERT);

        return new UserStatusResponse(userId, UserStatus.ACTIVE);
    }

    // -------------------------------------------------------------------------
    // Xóa mềm tài khoản
    // -------------------------------------------------------------------------

    /**
     * {@inheritDoc}
     * <p>
     * Sau khi xóa mềm:
     * <ul>
     * <li>Access token (Redis {@code auth:access:{jti}}) bị xóa — Phase 2 sẽ bổ
     * sung
     * khi RefreshToken entity tồn tại để lấy được {@code jti}.</li>
     * <li>Refresh token sẽ bị revoke trong Phase 2 khi
     * {@code RefreshTokenRepository} có sẵn.</li>
     * </ul>
     */
    @Override
    @Transactional
    public void softDeleteUser(Long userId, Long actorId) {
        User user = findUserOrThrow(userId);

        if (userId.equals(actorId)) {
            throw new BusinessRuleException("Admin không thể tự xóa tài khoản của chính mình.");
        }

        UserAuditSnapshot oldSnapshot = UserAuditSnapshot.fromEntity(user);
        String originalEmail = user.getEmail();
        String deleteId = UUID.randomUUID().toString();
        String suffix = "_" + deleteId;

        // Gắn hậu tố UUID vào sau email, số điện thoại và providerSubject trước khi xóa mềm
        // để giải phóng các ràng buộc duy nhất (unique constraints), cho phép tái đăng ký tài khoản mới.
        user.setEmail(user.getEmail() + suffix);
        if (user.getPhone() != null && !user.getPhone().isBlank()) {
            user.setPhone(user.getPhone() + suffix);
        }
        if (user.getProviderSubject() != null && !user.getProviderSubject().isBlank()) {
            user.setProviderSubject(user.getProviderSubject() + suffix);
        }
        userRepository.save(user);

        // Đánh dấu xóa mềm và khóa tài khoản hoàn toàn
        user.setIsDeleted(true);
        user.setStatus(UserStatus.LOCKED);
        userRepository.save(user);

        log.info("[AdminUserService] Đã gắn suffix UUID [{}] và xóa mềm user id={}.", deleteId, userId);

        publishAuditEventWithChange(actorId, "USER_SOFT_DELETED", userId,
                "Admin xóa mềm tài khoản: " + originalEmail + " (UUID: " + deleteId + ")",
                oldSnapshot, null);
        publishUserSearchInvalidation(userId, SearchIndexInvalidationEvent.Operation.DELETE);
    }

    // -------------------------------------------------------------------------
    // Tạo tài khoản Manager
    // -------------------------------------------------------------------------

    /**
     * {@inheritDoc}
     * <p>
     * Manager được provisioned với {@code authProvider = GOOGLE}. Khi Manager
     * đăng nhập Google lần đầu với email này, hệ thống sẽ nhận ra và cấp JWT.
     */
    @Override
    @Transactional
    public UserSummaryResponse createManager(CreateManagerRequest request, Long actorId) {
        if (userRepository.existsByEmailAndIsDeletedFalse(request.email())) {
            throw new BusinessRuleException(
                    "Email '" + request.email() + "' đã được sử dụng bởi tài khoản khác trong hệ thống.");
        }

        var managerRole = roleRepository.findByRoleCodeAndIsDeletedFalse(RoleCode.MANAGER)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy vai trò MANAGER trong hệ thống."));

        User manager = User.builder()
                .fullName(request.fullName())
                .email(request.email())
                .authProvider(AuthProvider.GOOGLE)
                .status(UserStatus.ACTIVE)
                .role(managerRole)
                .isDeleted(false)
                .build();

        User saved = userRepository.save(manager);

        UserAuditSnapshot newSnapshot = UserAuditSnapshot.fromEntity(saved);
        publishAuditEventWithChange(actorId, "MANAGER_CREATED", saved.getId(),
                "Admin tạo tài khoản Manager: " + request.email(), null, newSnapshot);
        publishUserSearchInvalidation(saved.getId(), SearchIndexInvalidationEvent.Operation.UPSERT);

        return UserSummaryResponse.from(saved);
    }

    private void publishAuditEventWithChange(Long actorId, String action, Long targetUserId,
                                             String description, UserAuditSnapshot oldSnapshot,
                                             UserAuditSnapshot newSnapshot) {
        if (eventPublisher != null) {
            eventPublisher.publishEvent(SystemAuditEvent.withChange(
                    actorId, action, ENTITY_TYPE_USER, targetUserId, description,
                    oldSnapshot != null ? AuditValueUtils.toJson(oldSnapshot) : null,
                    newSnapshot != null ? AuditValueUtils.toJson(newSnapshot) : null));
        }
    }

    private void publishUserSearchInvalidation(Long userId, SearchIndexInvalidationEvent.Operation operation) {
        if (eventPublisher != null && userId != null) {
            eventPublisher.publishEvent(new SearchIndexInvalidationEvent(SearchResourceType.USER, userId, operation));
        }
    }

    // -------------------------------------------------------------------------
    // Xem chi tiết hồ sơ, địa chỉ và lịch sử đơn hàng của người dùng
    // -------------------------------------------------------------------------

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public UserProfileResponse getUserDetail(Long userId) {
        User user = findUserOrThrow(userId);
        return UserProfileResponse.fromEntity(user);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public PageResponse<AddressResponse> getUserAddresses(Long userId, Pageable pageable) {
        findUserOrThrow(userId);
        Page<CustomerAddress> page = customerAddressRepository
                .findByCustomerIdAndIsDeletedFalseOrderByIsDefaultDescCreatedAtDesc(userId, pageable);
        return PageResponse.from(page.map(AddressResponse::fromEntity));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public PageResponse<ManagerOrderSummaryResponse> getUserOrders(Long userId, Pageable pageable) {
        findUserOrThrow(userId);
        Page<Order> page = orderRepository
                .findByCustomerIdAndIsDeletedFalseOrderByCreatedAtDesc(userId, pageable);
        return PageResponse.from(page.map(ManagerOrderSummaryResponse::fromEntity));
    }

    @Override
    @Transactional(readOnly = true)
    public UserProfileResponse getUserDetailForManager(Long userId) {
        User user = findUserForManagerOrThrow(userId);
        return UserProfileResponse.fromEntity(user);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AddressResponse> getUserAddressesForManager(Long userId, Pageable pageable) {
        findUserForManagerOrThrow(userId);
        Page<CustomerAddress> page = customerAddressRepository
                .findByCustomerIdAndIsDeletedFalseOrderByIsDefaultDescCreatedAtDesc(userId, pageable);
        return PageResponse.from(page.map(AddressResponse::fromEntity));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ManagerOrderSummaryResponse> getUserOrdersForManager(Long userId, Pageable pageable) {
        findUserForManagerOrThrow(userId);
        Page<Order> page = orderRepository
                .findByCustomerIdAndIsDeletedFalseOrderByCreatedAtDesc(userId, pageable);
        return PageResponse.from(page.map(ManagerOrderSummaryResponse::fromEntity));
    }

    // -------------------------------------------------------------------------
    // Helper methods
    // -------------------------------------------------------------------------

    /**
     * Tìm user theo ID dành cho Quản lý (chặn truy cập tài khoản ADMIN).
     *
     * @param userId ID người dùng
     * @return User entity hợp lệ (CUSTOMER hoặc MANAGER)
     */
    private User findUserForManagerOrThrow(Long userId) {
        User user = findUserOrThrow(userId);
        if (user.getRole() != null && user.getRole().getRoleCode() == RoleCode.ADMIN) {
            throw new UnauthorizedOperationException("Quản lý không có quyền thao tác với tài khoản Quản trị viên.");
        }
        return user;
    }

    /**
     * Tìm user theo ID (kể cả LOCKED), ném exception nếu không tìm thấy hoặc đã xóa
     * mềm.
     *
     * @param userId ID người dùng
     * @return User entity
     * @throws ResourceNotFoundException nếu không tìm thấy
     */
    private User findUserOrThrow(Long userId) {
        return userRepository.findById(userId)
                .filter(u -> !Boolean.TRUE.equals(u.getIsDeleted()))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy tài khoản người dùng với ID: " + userId));
    }
}
