package com.hmp.sales.feature.auth.service.impl;

import com.hmp.sales.common.exception.ResourceNotFoundException;
import com.hmp.sales.common.exception.UnauthorizedOperationException;
import com.hmp.sales.common.util.AuditValueUtils;
import com.hmp.sales.config.AppProperties;
import com.hmp.sales.feature.auth.dto.AuthResponse;
import com.hmp.sales.feature.auth.service.AuthService;
import com.hmp.sales.feature.auth.service.GoogleAuthService;
import com.hmp.sales.feature.auth.service.GoogleAuthService.GoogleUserPayload;
import com.hmp.sales.feature.auth.service.JwtTokenService;
import com.hmp.sales.feature.auth.service.RefreshTokenService;
import com.hmp.sales.feature.auth.service.RefreshTokenService.RefreshTokenPair;
import com.hmp.sales.feature.auth.util.CookieUtils;
import com.hmp.sales.feature.search.dto.SearchResourceType;
import com.hmp.sales.feature.search.event.SearchIndexInvalidationEvent;
import com.hmp.sales.feature.systemlog.event.SecurityAuditEvent;
import com.hmp.sales.feature.systemlog.event.SystemAuditEvent;
import com.hmp.sales.feature.user.dto.UserAuditSnapshot;
import com.hmp.sales.feature.user.entity.AuthProvider;
import com.hmp.sales.feature.user.entity.Role;
import com.hmp.sales.feature.user.entity.RoleCode;
import com.hmp.sales.feature.user.entity.User;
import com.hmp.sales.feature.user.entity.UserStatus;
import com.hmp.sales.feature.user.repository.RoleRepository;
import com.hmp.sales.feature.user.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Triển khai dịch vụ xác thực người dùng.
 * <p>
 * Điều phối toàn bộ luồng đăng nhập Google, làm mới token và đăng xuất.
 * Tài khoản CUSTOMER được tạo tự động nếu chưa tồn tại (idempotent).
 * MANAGER và ADMIN phải được Admin provision trước — không tự đăng ký.
 */
@Service
public class AuthServiceImpl implements AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthServiceImpl.class);

    private final GoogleAuthService googleAuthService;
    private final JwtTokenService jwtTokenService;
    private final RefreshTokenService refreshTokenService;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final AppProperties appProperties;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * Khởi tạo service với các phụ thuộc cần thiết.
     *
     * @param googleAuthService   dịch vụ xác minh Google ID Token
     * @param jwtTokenService     dịch vụ cấp phát JWT Access Token
     * @param refreshTokenService dịch vụ quản lý Refresh Token
     * @param userRepository      repository người dùng
     * @param roleRepository      repository vai trò (để lấy Role CUSTOMER)
     * @param appProperties       cấu hình ứng dụng (refreshExpirationDays)
     * @param eventPublisher      publisher phát sự kiện đồng bộ chỉ mục tìm kiếm và nhật ký hệ thống
     */
    @Autowired
    public AuthServiceImpl(
            GoogleAuthService googleAuthService,
            JwtTokenService jwtTokenService,
            RefreshTokenService refreshTokenService,
            UserRepository userRepository,
            RoleRepository roleRepository,
            AppProperties appProperties,
            @Autowired(required = false) ApplicationEventPublisher eventPublisher) {
        this.googleAuthService = googleAuthService;
        this.jwtTokenService = jwtTokenService;
        this.refreshTokenService = refreshTokenService;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.appProperties = appProperties;
        this.eventPublisher = eventPublisher;
    }

    /**
     * Constructor tương thích cho unit test không truyền eventPublisher.
     */
    public AuthServiceImpl(
            GoogleAuthService googleAuthService,
            JwtTokenService jwtTokenService,
            RefreshTokenService refreshTokenService,
            UserRepository userRepository,
            RoleRepository roleRepository,
            AppProperties appProperties) {
        this(googleAuthService, jwtTokenService, refreshTokenService, userRepository,
                roleRepository, appProperties, null);
    }

    /**
     * {@inheritDoc}
     * <p>
     * Luồng:
     * <ol>
     *   <li>Xác minh Google ID Token.</li>
     *   <li>Tìm User theo (GOOGLE, sub) → tạo mới nếu chưa tồn tại (CUSTOMER).</li>
     *   <li>Kiểm tra tài khoản không bị khóa.</li>
     *   <li>Cấp Access Token + Refresh Token.</li>
     *   <li>Gắn Refresh Token vào cookie HttpOnly.</li>
     * </ol>
     */
    @Override
    @Transactional
    public AuthResponse loginWithGoogle(String credential, HttpServletResponse httpResponse) {
        GoogleUserPayload payload = googleAuthService.verifyGoogleToken(credential);

        // Kiểm tra tài khoản Manager được Admin tạo trước (sub = null) để liên kết Google sub
        Optional<User> pendingManager = userRepository.findByEmailAndIsDeletedFalse(payload.email())
                .filter(u -> u.getProviderSubject() == null
                        && u.getRole() != null
                        && RoleCode.MANAGER.equals(u.getRole().getRoleCode()));
        User user;
        if (pendingManager.isPresent()) {
            user = pendingManager.get();
            user.setProviderSubject(payload.sub());
            user = userRepository.save(user);
            log.info("[GoogleAuth] Liên kết Google sub [{}] thành công cho tài khoản Manager: email={}", payload.sub(), payload.email());
        } else {
            user = userRepository
                    .findByAuthProviderAndProviderSubjectAndIsDeletedFalse(AuthProvider.GOOGLE, payload.sub())
                    .orElseGet(() -> createNewCustomer(payload));
        }

        if (UserStatus.LOCKED.equals(user.getStatus())) {
            if (eventPublisher != null) {
                eventPublisher.publishEvent(SecurityAuditEvent.of(
                        user.getId(), "LOGIN_BLOCKED_LOCKED_ACCOUNT", "USER", user.getId(),
                        "Chặn đăng nhập tài khoản đã bị khóa: " + AuditValueUtils.maskEmail(user.getEmail())));
            }
            throw new UnauthorizedOperationException("Tài khoản đã bị khóa. Vui lòng liên hệ quản trị viên.");
        }

        return issueTokensAndSetCookie(user, httpResponse);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public AuthResponse refreshToken(HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        String rawRefreshToken = CookieUtils.getRefreshTokenFromCookie(httpRequest)
                .orElseThrow(() -> new UnauthorizedOperationException("Refresh token không tìm thấy trong cookie"));

        UUID newAccessJti = jwtTokenService.generateJti();

        // Trong cùng transaction: revoke token cũ, tạo token mới
        RefreshTokenPair pair = refreshTokenService.rotateRefreshToken(rawRefreshToken, newAccessJti);

        // Lấy user từ entity đã lưu
        User user = pair.savedToken().getUser();

        // Cấp Access Token mới với đúng newAccessJti đã lưu trong PostgreSQL và đăng ký Redis
        String accessToken = jwtTokenService.generateAccessToken(user, newAccessJti);

        boolean secureCookie = appProperties.cookie().secure();
        int accessMaxAge = (int) (appProperties.jwt().expirationMinutes() * 60L);
        CookieUtils.setAccessTokenCookie(httpResponse, accessToken, accessMaxAge, secureCookie);

        int maxAge = (int) (appProperties.jwt().refreshExpirationDays() * 86400L);
        CookieUtils.setRefreshTokenCookie(httpResponse, pair.rawToken(), maxAge, secureCookie);

        return AuthResponse.bearer(accessToken);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public void logout(String authorizationHeader, HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        // Thu hồi Access Token trên Redis (hỗ trợ cả header Bearer và cookie HttpOnly access_token)
        String rawJwt = null;
        if (authorizationHeader != null && authorizationHeader.startsWith("Bearer ")) {
            rawJwt = authorizationHeader.substring(7);
        } else {
            rawJwt = CookieUtils.getAccessTokenFromCookie(httpRequest).orElse(null);
        }

        if (rawJwt != null) {
            try {
                UUID jti = jwtTokenService.extractJti(rawJwt);
                jwtTokenService.revokeAccessToken(jti);
            } catch (Exception e) {
                log.warn("Không thể thu hồi access token khi logout: {}", e.getMessage());
            }
        }

        // Thu hồi Refresh Token trong PostgreSQL
        CookieUtils.getRefreshTokenFromCookie(httpRequest).ifPresent(rawToken -> {
            try {
                refreshTokenService.revokeRefreshToken(rawToken);
            } catch (Exception e) {
                log.warn("Không thể thu hồi refresh token khi logout: {}", e.getMessage());
            }
        });

        // Xóa cả 2 cookie Access Token và Refresh Token
        boolean secureCookie = appProperties.cookie().secure();
        CookieUtils.clearAccessTokenCookie(httpResponse, secureCookie);
        CookieUtils.clearRefreshTokenCookie(httpResponse, secureCookie);
    }

    /**
     * Tạo tài khoản CUSTOMER mới từ thông tin Google OAuth payload.
     * Chỉ được gọi khi không tìm thấy tài khoản tồn tại với cùng (GOOGLE, sub).
     *
     * @param payload thông tin người dùng từ Google
     * @return {@link User} mới đã được lưu vào PostgreSQL
     */
    private User createNewCustomer(GoogleUserPayload payload) {
        Role customerRole = roleRepository.findByRoleCodeAndIsDeletedFalse(RoleCode.CUSTOMER)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy vai trò CUSTOMER trong hệ thống"));

        User newUser = User.builder()
                .fullName(payload.name())
                .email(payload.email())
                .authProvider(AuthProvider.GOOGLE)
                .providerSubject(payload.sub())
                .role(customerRole)
                .status(UserStatus.ACTIVE)
                .isDeleted(false)
                .build();

        User saved = userRepository.save(newUser);
        log.info("Tạo tài khoản CUSTOMER mới cho email={}", payload.email());
        if (eventPublisher != null) {
            UserAuditSnapshot newSnapshot = UserAuditSnapshot.fromEntity(saved);
            eventPublisher.publishEvent(SystemAuditEvent.withChange(
                    saved.getId(), "CUSTOMER_REGISTERED", "USER", saved.getId(),
                    "Khách hàng đăng ký tài khoản qua Google: " + AuditValueUtils.maskEmail(saved.getEmail()),
                    null,
                    AuditValueUtils.toJson(newSnapshot)));
            eventPublisher.publishEvent(new SearchIndexInvalidationEvent(
                    SearchResourceType.USER, saved.getId(), SearchIndexInvalidationEvent.Operation.UPSERT));
        }
        return saved;
    }

    /**
     * Cấp phát Access Token + Refresh Token và gắn cookie cho người dùng đã xác thực.
     *
     * @param user         người dùng cần cấp token
     * @param httpResponse servlet response để gắn cookie
     * @return {@link AuthResponse} chứa Access Token
     */
    private AuthResponse issueTokensAndSetCookie(User user, HttpServletResponse httpResponse) {
        String accessToken = jwtTokenService.generateAccessToken(user);
        UUID accessJti = jwtTokenService.extractJti(accessToken);

        RefreshTokenPair pair = refreshTokenService.createRefreshToken(user, accessJti);

        boolean secureCookie = appProperties.cookie().secure();
        int accessMaxAge = (int) (appProperties.jwt().expirationMinutes() * 60L);
        CookieUtils.setAccessTokenCookie(httpResponse, accessToken, accessMaxAge, secureCookie);

        int maxAge = (int) (appProperties.jwt().refreshExpirationDays() * 86400L);
        CookieUtils.setRefreshTokenCookie(httpResponse, pair.rawToken(), maxAge, secureCookie);

        return AuthResponse.bearer(accessToken);
    }
}
