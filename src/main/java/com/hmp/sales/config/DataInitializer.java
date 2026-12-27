package com.hmp.sales.config;

import com.hmp.sales.feature.category.entity.Category;
import com.hmp.sales.feature.category.entity.CategoryStatus;
import com.hmp.sales.feature.category.repository.CategoryRepository;
import com.hmp.sales.feature.notification.entity.NotificationPlatform;
import com.hmp.sales.feature.notification.repository.NotificationPlatformRepository;
import com.hmp.sales.feature.product.entity.*;
import com.hmp.sales.feature.product.repository.*;
import com.hmp.sales.feature.setting.entity.SystemSetting;
import com.hmp.sales.feature.setting.repository.SystemSettingRepository;
import com.hmp.sales.feature.user.entity.AuthProvider;
import com.hmp.sales.feature.user.entity.Permission;
import com.hmp.sales.feature.user.entity.Role;
import com.hmp.sales.feature.user.entity.RoleCode;
import com.hmp.sales.feature.user.entity.RolePermission;
import com.hmp.sales.feature.user.entity.User;
import com.hmp.sales.feature.user.entity.UserStatus;
import com.hmp.sales.feature.user.repository.PermissionRepository;
import com.hmp.sales.feature.user.repository.RolePermissionRepository;
import com.hmp.sales.feature.user.repository.RoleRepository;
import com.hmp.sales.feature.user.repository.UserRepository;
import com.hmp.sales.security.PermissionAuthorizationManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Component khởi tạo dữ liệu mặc định cho hệ thống khi ứng dụng khởi động.
 * <p>
 * Thực hiện seed dữ liệu cho bảng {@code roles}, {@code permissions}, {@code role_permissions},
 * người dùng mẫu, danh mục master data (Brand, Unit, Color), cây danh mục phân cấp
 * và sản phẩm mẫu theo nguyên tắc <em>idempotent</em>: chỉ insert bản ghi chưa tồn tại.
 */
@Slf4j
@Component
public class DataInitializer implements ApplicationRunner {

    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final RolePermissionRepository rolePermissionRepository;
    private final UserRepository userRepository;
    private final BrandRepository brandRepository;
    private final UnitRepository unitRepository;
    private final ColorRepository colorRepository;
    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final ProductVariantRepository productVariantRepository;
    private final ProductImageRepository productImageRepository;
    private final ProductColorRepository productColorRepository;
    private final ProductPriceRepository productPriceRepository;
    private final FeaturedProductRepository featuredProductRepository;
    private final ProductTypeRepository productTypeRepository;
    private final SystemSettingRepository systemSettingRepository;
    private final PermissionAuthorizationManager permissionAuthorizationManager;
    private final NotificationPlatformRepository notificationPlatformRepository;

    /**
     * Khởi tạo DataInitializer với các repository và manager cần thiết để seed dữ liệu.
     *
     * @param roleRepository                 repository quản lý vai trò
     * @param permissionRepository           repository quản lý quyền hạn
     * @param rolePermissionRepository       repository liên kết quyền và vai trò
     * @param userRepository                 repository quản lý người dùng
     * @param brandRepository                repository quản lý thương hiệu
     * @param unitRepository                 repository quản lý đơn vị tính
     * @param colorRepository                repository quản lý màu sắc
     * @param categoryRepository             repository quản lý danh mục
     * @param productRepository              repository quản lý sản phẩm
     * @param productVariantRepository       repository quản lý biến thể
     * @param productImageRepository         repository quản lý ảnh sản phẩm
     * @param productColorRepository         repository quản lý màu biến thể
     * @param productPriceRepository         repository quản lý bảng giá
     * @param systemSettingRepository        repository quản lý tham số cấu hình hệ thống
     * @param permissionAuthorizationManager bộ quản lý phân quyền động trên RAM
     */
    @Autowired
    public DataInitializer(
            RoleRepository roleRepository,
            PermissionRepository permissionRepository,
            RolePermissionRepository rolePermissionRepository,
            UserRepository userRepository,
            BrandRepository brandRepository,
            UnitRepository unitRepository,
            ColorRepository colorRepository,
            CategoryRepository categoryRepository,
            ProductRepository productRepository,
            ProductVariantRepository productVariantRepository,
            ProductImageRepository productImageRepository,
            ProductColorRepository productColorRepository,
            ProductPriceRepository productPriceRepository,
            @Autowired(required = false) FeaturedProductRepository featuredProductRepository,
            @Autowired(required = false) ProductTypeRepository productTypeRepository,
            SystemSettingRepository systemSettingRepository,
            PermissionAuthorizationManager permissionAuthorizationManager,
            @Autowired(required = false) NotificationPlatformRepository notificationPlatformRepository) {
        this.roleRepository = roleRepository;
        this.permissionRepository = permissionRepository;
        this.rolePermissionRepository = rolePermissionRepository;
        this.userRepository = userRepository;
        this.brandRepository = brandRepository;
        this.unitRepository = unitRepository;
        this.colorRepository = colorRepository;
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
        this.productVariantRepository = productVariantRepository;
        this.productImageRepository = productImageRepository;
        this.productColorRepository = productColorRepository;
        this.productPriceRepository = productPriceRepository;
        this.featuredProductRepository = featuredProductRepository;
        this.productTypeRepository = productTypeRepository;
        this.systemSettingRepository = systemSettingRepository;
        this.permissionAuthorizationManager = permissionAuthorizationManager;
        this.notificationPlatformRepository = notificationPlatformRepository;
    }

    /**
     * Constructor tương thích cho test cũ không truyền notificationPlatformRepository.
     */
    public DataInitializer(
            RoleRepository roleRepository,
            PermissionRepository permissionRepository,
            RolePermissionRepository rolePermissionRepository,
            UserRepository userRepository,
            BrandRepository brandRepository,
            UnitRepository unitRepository,
            ColorRepository colorRepository,
            CategoryRepository categoryRepository,
            ProductRepository productRepository,
            ProductVariantRepository productVariantRepository,
            ProductImageRepository productImageRepository,
            ProductColorRepository productColorRepository,
            ProductPriceRepository productPriceRepository,
            FeaturedProductRepository featuredProductRepository,
            ProductTypeRepository productTypeRepository,
            SystemSettingRepository systemSettingRepository,
            PermissionAuthorizationManager permissionAuthorizationManager) {
        this(roleRepository, permissionRepository, rolePermissionRepository, userRepository,
                brandRepository, unitRepository, colorRepository, categoryRepository,
                productRepository, productVariantRepository, productImageRepository,
                productColorRepository, productPriceRepository, featuredProductRepository,
                productTypeRepository, systemSettingRepository, permissionAuthorizationManager, null);
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        log.info("[DataInitializer] Bắt đầu khởi tạo dữ liệu mặc định...");
        seedRoles();
        seedPermissions();
        seedRolePermissions();
        seedUsers();
        seedProductTypes();
        seedMasterData();
        seedCategories();
        seedProducts();
        seedFeaturedProducts();
        seedSystemSettings();
        seedNotificationPlatforms();

        // Nạp dữ liệu vừa seed vào bộ nhớ đệm RAM của PermissionAuthorizationManager
        if (permissionAuthorizationManager != null) {
            permissionAuthorizationManager.loadCache();
        }

        log.info("[DataInitializer] Khởi tạo dữ liệu hoàn tất.");
    }

    // -------------------------------------------------------------------------
    // 1. Seed Roles
    // -------------------------------------------------------------------------

    private void seedRoles() {
        seedRoleIfAbsent(RoleCode.ADMIN, "Quản trị viên", "Vai trò có toàn quyền quản trị hệ thống");
        seedRoleIfAbsent(RoleCode.MANAGER, "Quản lý", "Vai trò quản lý sản phẩm, danh mục và đơn hàng");
        seedRoleIfAbsent(RoleCode.CUSTOMER, "Khách hàng", "Vai trò dành cho khách hàng đặt hàng");
    }

    private void seedRoleIfAbsent(RoleCode code, String name, String description) {
        if (!roleRepository.existsByRoleCodeAndIsDeletedFalse(code)) {
            Role role = Role.builder()
                    .roleCode(code)
                    .roleName(name)
                    .description(description)
                    .isDeleted(false)
                    .build();
            roleRepository.save(role);
            log.info("[DataInitializer] Đã tạo vai trò: {}", code);
        }
    }

    // -------------------------------------------------------------------------
    // 2. Seed Permissions
    // -------------------------------------------------------------------------

    private static final List<Object[]> PERMISSIONS = List.of(
            // --- PRODUCT module ---
            new Object[]{"PRODUCT_VIEW",             "PRODUCT",  "/api/v1/products/**",                           "GET",    "Xem danh sách và chi tiết sản phẩm"},
            new Object[]{"PRODUCT_PRICE_VIEW",        "PRODUCT",  "/api/v1/products/price",                        "GET",    "Xem giá sản phẩm (quyền cấu hình được bởi Admin)"},
            new Object[]{"PRODUCT_CREATE",            "PRODUCT",  "/api/v1/manager/categories/**/products",       "POST",   "Tạo sản phẩm mới trong danh mục"},
            new Object[]{"PRODUCT_MANAGER_VIEW",      "PRODUCT",  "/api/v1/manager/products/**",                  "GET",    "Xem chi tiết sản phẩm quản lý (gồm cả sản phẩm khóa)"},
            new Object[]{"PRODUCT_UPDATE",            "PRODUCT",  "/api/v1/manager/products/**",                  "PATCH",  "Cập nhật thông tin sản phẩm"},
            new Object[]{"PRODUCT_LOCK",              "PRODUCT",  "/api/v1/manager/products/**/lock",             "POST",   "Khóa sản phẩm"},
            new Object[]{"PRODUCT_UNLOCK",            "PRODUCT",  "/api/v1/manager/products/**/unlock",           "POST",   "Mở khóa sản phẩm"},
            new Object[]{"PRODUCT_DELETE",            "PRODUCT",  "/api/v1/manager/products/**",                  "DELETE", "Xóa mềm sản phẩm"},
            new Object[]{"PRODUCT_IMAGE_MANAGE",      "PRODUCT",  "/api/v1/manager/products/**/images/**",        "POST",   "Thêm ảnh sản phẩm"},
            new Object[]{"PRODUCT_IMAGE_DELETE",      "PRODUCT",  "/api/v1/manager/products/**/images/**",        "DELETE", "Xóa ảnh sản phẩm"},
            new Object[]{"PRODUCT_VARIANT_CREATE",    "PRODUCT",  "/api/v1/manager/products/**/variants",         "POST",   "Thêm biến thể sản phẩm"},
            new Object[]{"PRODUCT_VARIANT_UPDATE",    "PRODUCT",  "/api/v1/manager/products/**/variants/**",      "PATCH",  "Cập nhật biến thể sản phẩm"},
            new Object[]{"PRODUCT_VARIANT_LOCK",      "PRODUCT",  "/api/v1/manager/products/**/variants/**/lock", "POST",   "Khóa biến thể sản phẩm"},
            new Object[]{"PRODUCT_VARIANT_UNLOCK",    "PRODUCT",  "/api/v1/manager/products/**/variants/**/unlock", "POST", "Mở khóa biến thể sản phẩm"},
            new Object[]{"PRODUCT_VARIANT_DELETE",    "PRODUCT",  "/api/v1/manager/products/**/variants/**",      "DELETE", "Xóa biến thể sản phẩm"},
            // --- FEATURED PRODUCT module ---
            new Object[]{"FEATURED_PRODUCT_VIEW_ALL", "PRODUCT",  "/api/v1/manager/featured-products/**",         "GET",    "Xem danh sách sản phẩm nổi bật quản lý"},
            new Object[]{"FEATURED_PRODUCT_MANAGE",   "PRODUCT",  "/api/v1/manager/featured-products/**",         "POST",   "Thêm sản phẩm vào danh sách nổi bật"},
            new Object[]{"FEATURED_PRODUCT_UPDATE",   "PRODUCT",  "/api/v1/manager/featured-products/**",         "PUT",    "Cập nhật sản phẩm nổi bật"},
            new Object[]{"FEATURED_PRODUCT_DELETE",   "PRODUCT",  "/api/v1/manager/featured-products/**",         "DELETE", "Xóa sản phẩm khỏi danh sách nổi bật"},
            // --- CATEGORY module ---
            new Object[]{"PRODUCT_CATEGORY_VIEW",     "CATEGORY", "/api/v1/manager/categories/**",                "GET",    "Xem danh mục và sản phẩm quản lý"},
            new Object[]{"PRODUCT_CATEGORY_CREATE",   "CATEGORY", "/api/v1/manager/categories/**",                "POST",   "Tạo danh mục sản phẩm"},
            new Object[]{"PRODUCT_CATEGORY_UPDATE",   "CATEGORY", "/api/v1/manager/categories/**",                "PATCH",  "Cập nhật danh mục sản phẩm"},
            new Object[]{"PRODUCT_CATEGORY_LOCK",     "CATEGORY", "/api/v1/manager/categories/**/lock",          "POST",   "Khóa danh mục sản phẩm"},
            new Object[]{"PRODUCT_CATEGORY_UNLOCK",   "CATEGORY", "/api/v1/manager/categories/**/unlock",        "POST",   "Mở khóa danh mục sản phẩm"},
            new Object[]{"PRODUCT_CATEGORY_DELETE",   "CATEGORY", "/api/v1/manager/categories/**",                "DELETE", "Xóa danh mục sản phẩm"},
            // --- BRAND module (Master Data) ---
            new Object[]{"BRAND_VIEW_ALL",            "BRAND",    "/api/v1/admin/brands/**",                      "GET",    "Xem danh sách thương hiệu"},
            new Object[]{"BRAND_CREATE",              "BRAND",    "/api/v1/admin/brands",                         "POST",   "Tạo thương hiệu mới"},
            new Object[]{"BRAND_UPDATE",              "BRAND",    "/api/v1/admin/brands/**",                      "PATCH",  "Cập nhật thương hiệu"},
            new Object[]{"BRAND_LOCK",                "BRAND",    "/api/v1/admin/brands/**/lock",                 "POST",   "Khóa thương hiệu"},
            new Object[]{"BRAND_UNLOCK",              "BRAND",    "/api/v1/admin/brands/**/unlock",               "POST",   "Mở khóa thương hiệu"},
            new Object[]{"BRAND_DELETE",              "BRAND",    "/api/v1/admin/brands/**",                      "DELETE", "Xóa thương hiệu"},
            // --- UNIT module (Master Data) ---
            new Object[]{"UNIT_VIEW_ALL",             "UNIT",     "/api/v1/admin/units/**",                       "GET",    "Xem danh sách đơn vị tính"},
            new Object[]{"UNIT_CREATE",               "UNIT",     "/api/v1/admin/units",                          "POST",   "Tạo đơn vị tính mới"},
            new Object[]{"UNIT_UPDATE",               "UNIT",     "/api/v1/admin/units/**",                       "PATCH",  "Cập nhật đơn vị tính"},
            new Object[]{"UNIT_LOCK",                 "UNIT",     "/api/v1/admin/units/**/lock",                  "POST",   "Khóa đơn vị tính"},
            new Object[]{"UNIT_UNLOCK",               "UNIT",     "/api/v1/admin/units/**/unlock",                "POST",   "Mở khóa đơn vị tính"},
            new Object[]{"UNIT_DELETE",               "UNIT",     "/api/v1/admin/units/**",                       "DELETE", "Xóa đơn vị tính"},
            // --- COLOR module (Master Data) ---
            new Object[]{"COLOR_VIEW_ALL",            "COLOR",    "/api/v1/admin/colors/**",                      "GET",    "Xem danh sách màu sắc"},
            new Object[]{"COLOR_CREATE",              "COLOR",    "/api/v1/admin/colors",                         "POST",   "Tạo màu sắc mới"},
            new Object[]{"COLOR_UPDATE",              "COLOR",    "/api/v1/admin/colors/**",                      "PATCH",  "Cập nhật màu sắc"},
            new Object[]{"COLOR_LOCK",                "COLOR",    "/api/v1/admin/colors/**/lock",                 "POST",   "Khóa màu sắc"},
            new Object[]{"COLOR_UNLOCK",              "COLOR",    "/api/v1/admin/colors/**/unlock",               "POST",   "Mở khóa màu sắc"},
            new Object[]{"COLOR_DELETE",              "COLOR",    "/api/v1/admin/colors/**",                      "DELETE", "Xóa màu sắc"},
            // --- ORDER module ---
            new Object[]{"ORDER_CREATE",              "ORDER",    "/api/v1/orders",                               "POST",   "Tạo đơn hàng mới"},
            new Object[]{"ORDER_VIEW_OWN",            "ORDER",    "/api/v1/orders/**",                            "GET",    "Xem danh sách và chi tiết đơn hàng của chính mình"},
            new Object[]{"ORDER_UPDATE_OWN",          "ORDER",    "/api/v1/orders/**/delivery-info",              "PATCH",  "Khách hàng cập nhật thông tin nhận hàng khi đơn chờ xác nhận"},
            new Object[]{"ORDER_CANCEL_OWN",          "ORDER",    "/api/v1/orders/**/cancel",                     "POST",   "Hủy đơn hàng của chính mình (trong cửa sổ cho phép)"},
            new Object[]{"ORDER_OTP_REQUEST",         "ORDER",    "/api/v1/orders/otp/request",                   "POST",   "Gửi mã OTP xác thực số điện thoại"},
            new Object[]{"ORDER_OTP_VERIFY",          "ORDER",    "/api/v1/orders/otp/verify",                    "POST",   "Xác minh mã OTP số điện thoại"},
            new Object[]{"ME_OTP_REQUEST",            "ORDER",    "/api/v1/me/otp/request",                       "POST",   "Gửi mã OTP xác minh số điện thoại cá nhân"},
            new Object[]{"ME_OTP_VERIFY",             "ORDER",    "/api/v1/me/otp/verify",                        "POST",   "Xác minh mã OTP số điện thoại cá nhân"},
            new Object[]{"ORDER_VIEW_ALL",            "ORDER",    "/api/v1/manager/orders/**",                    "GET",    "Xem toàn bộ đơn hàng trong hệ thống"},
            new Object[]{"ORDER_MANAGER_CREATE",      "ORDER",    "/api/v1/manager/orders",                       "POST",   "Admin/Quản lý tạo đơn hàng hộ khách hàng"},
            new Object[]{"ORDER_CALCULATE",           "ORDER",    "/api/v1/manager/orders/**/calculate",          "POST",   "Tính giá đơn hàng sản xuất"},
            new Object[]{"ORDER_CONFIRM",             "ORDER",    "/api/v1/manager/orders/**/confirm",            "POST",   "Quản lý xác nhận giá đơn hàng"},
            new Object[]{"ORDER_CANCEL_ANY",          "ORDER",    "/api/v1/manager/orders/**/cancel",             "POST",   "Hủy bất kỳ đơn hàng nào"},
            new Object[]{"ORDER_UNDO_CANCEL_OWN",     "ORDER",    "/api/v1/orders/**/undo-cancel",                "POST",   "Khách hàng hoàn tác hủy đơn hàng của chính mình (trong thời hạn 60 phút)"},
            new Object[]{"ORDER_UNDO_CANCEL_ANY",     "ORDER",    "/api/v1/manager/orders/**/undo-cancel",        "POST",   "Quản lý hoàn tác hủy đơn hàng do Quản lý/Admin hủy"},
            new Object[]{"ORDER_STATUS_UPDATE",       "ORDER",    "/api/v1/manager/orders/**/status",             "PATCH",  "Cập nhật trạng thái đơn hàng"},
            new Object[]{"ORDER_MANAGER_UPDATE",      "ORDER",    "/api/v1/manager/orders/**/delivery-info",      "PATCH",  "Admin/Quản lý cập nhật thông tin khách hàng, người nhận, địa chỉ đơn hàng"},
            // --- USER module ---
            new Object[]{"USER_VIEW_ALL",             "USER",     "/api/v1/admin/users",                          "GET",    "Xem danh sách tài khoản người dùng"},
            new Object[]{"USER_SUGGESTIONS_VIEW",     "USER",     "/api/v1/admin/users/suggestions",              "GET",    "Tìm kiếm gợi ý người dùng trong RAM"},
            new Object[]{"USER_VIEW_DETAIL",          "USER",     "/api/v1/admin/users/{id}",                     "GET",    "Xem chi tiết hồ sơ người dùng"},
            new Object[]{"USER_ADDRESS_VIEW",         "USER",     "/api/v1/admin/users/{id}/addresses",           "GET",    "Xem danh sách địa chỉ đặt hàng của người dùng"},
            new Object[]{"USER_ORDER_VIEW",           "USER",     "/api/v1/admin/users/{id}/orders",              "GET",    "Xem lịch sử đơn hàng của người dùng"},
            new Object[]{"USER_LOCK",                 "USER",     "/api/v1/admin/users/{id}/lock",                "POST",   "Khóa tài khoản người dùng"},
            new Object[]{"USER_UNLOCK",               "USER",     "/api/v1/admin/users/{id}/unlock",              "POST",   "Mở khóa tài khoản người dùng"},
            new Object[]{"MANAGER_USER_VIEW_ALL",     "USER",     "/api/v1/manager/users",                        "GET",    "Quản lý xem danh sách khách hàng và quản lý"},
            new Object[]{"MANAGER_USER_SUGGESTIONS_VIEW", "USER", "/api/v1/manager/users/suggestions",            "GET",    "Quản lý tìm kiếm gợi ý người dùng trong RAM"},
            new Object[]{"MANAGER_USER_VIEW_DETAIL",  "USER",     "/api/v1/manager/users/{id}",                   "GET",    "Quản lý xem chi tiết hồ sơ người dùng"},
            new Object[]{"MANAGER_USER_ADDRESS_VIEW", "USER",     "/api/v1/manager/users/{id}/addresses",         "GET",    "Quản lý xem danh sách địa chỉ đặt hàng của người dùng"},
            new Object[]{"MANAGER_USER_ORDER_VIEW",   "USER",     "/api/v1/manager/users/{id}/orders",            "GET",    "Quản lý xem lịch sử đơn hàng của người dùng"},
            new Object[]{"MANAGER_USER_LOCK",         "USER",     "/api/v1/manager/users/{id}/lock",              "POST",   "Quản lý khóa tài khoản người dùng"},
            new Object[]{"MANAGER_USER_UNLOCK",       "USER",     "/api/v1/manager/users/{id}/unlock",            "POST",   "Quản lý mở khóa tài khoản người dùng"},
            new Object[]{"USER_DELETE",               "USER",     "/api/v1/admin/users/{id}",                     "DELETE", "Xóa mềm tài khoản người dùng"},
            new Object[]{"MANAGER_CREATE",            "USER",     "/api/v1/admin/managers",                       "POST",   "Tạo tài khoản quản lý mới"},
            new Object[]{"ME_PROFILE_VIEW",           "USER",     "/api/v1/me",                                   "GET",    "Xem thông tin hồ sơ cá nhân"},
            new Object[]{"ME_OTP_CONFIG_VIEW",        "OTP",      "/api/v1/*/otp/config",                         "GET",    "Kiểm tra cấu hình yêu cầu xác thực OTP"},
            new Object[]{"ME_PROFILE_UPDATE",         "USER",     "/api/v1/me",                                   "PATCH",  "Cập nhật thông tin hồ sơ cá nhân"},
            new Object[]{"ME_ADDRESS_VIEW",           "USER",     "/api/v1/me/addresses",                         "GET",    "Xem danh sách địa chỉ nhận hàng cá nhân"},
            new Object[]{"ME_ADDRESS_CREATE",         "USER",     "/api/v1/me/addresses",                         "POST",   "Thêm mới địa chỉ nhận hàng cá nhân"},
            new Object[]{"ME_ADDRESS_UPDATE",         "USER",     "/api/v1/me/addresses/**",                      "PATCH",  "Cập nhật địa chỉ nhận hàng cá nhân"},
            new Object[]{"ME_ADDRESS_DELETE",         "USER",     "/api/v1/me/addresses/**",                      "DELETE", "Xóa địa chỉ nhận hàng cá nhân"},
            // --- SYSTEM module ---
            new Object[]{"SYSTEM_LOG_VIEW",           "SYSTEM",   "/api/v1/admin/system-logs/**",                 "GET",    "Xem nhật ký hệ thống"},
            new Object[]{"SYSTEM_SETTING_VIEW",       "SYSTEM",   "/api/v1/admin/settings",                       "GET",    "Xem danh sách cấu hình hệ thống"},
            new Object[]{"SYSTEM_SETTING_UPDATE",     "SYSTEM",   "/api/v1/admin/settings/{key}",                 "PUT",    "Cập nhật cấu hình hệ thống"},
            new Object[]{"COMPANY_INFO_VIEW",         "SYSTEM",   "/api/v1/admin/info",                           "GET",    "Xem danh sách thông tin doanh nghiệp"},
            new Object[]{"COMPANY_INFO_UPDATE",       "SYSTEM",   "/api/v1/admin/info/{id}",                      "PUT",    "Cập nhật thông tin doanh nghiệp"},
            // --- ROLE module ---
            new Object[]{"ROLE_VIEW_ALL",             "ROLE",     "/api/v1/admin/roles",                          "GET",    "Xem danh sách vai trò trong hệ thống"},
            new Object[]{"PERMISSION_VIEW_ALL",       "ROLE",     "/api/v1/admin/permissions",                    "GET",    "Xem danh mục toàn bộ quyền hạn trong hệ thống"},
            new Object[]{"ROLE_PERMISSION_VIEW",      "ROLE",     "/api/v1/admin/roles/{id}/permissions",         "GET",    "Xem danh sách quyền hạn của vai trò"},
            new Object[]{"ROLE_PERMISSION_UPDATE",    "ROLE",     "/api/v1/admin/roles/{id}/permissions",         "PUT",    "Thay đổi danh sách quyền hạn của vai trò"},
            // --- NOTIFICATION module ---
            new Object[]{"NOTIFICATION_VIEW_OWN",     "NOTIFICATION", "/api/v1/notifications/**",                 "GET",    "Xem danh sách thông báo và số lượng chưa đọc"},
            new Object[]{"NOTIFICATION_MARK_READ",    "NOTIFICATION", "/api/v1/notifications/**/read",            "POST",   "Đánh dấu thông báo đã đọc"},
            new Object[]{"NOTIFICATION_MARK_ALL_READ", "NOTIFICATION", "/api/v1/notifications/read-all",          "POST",   "Đánh dấu toàn bộ thông báo đã đọc"},
            new Object[]{"NOTIFICATION_PLATFORM_VIEW",   "NOTIFICATION", "/api/v1/admin/notification-platforms",    "GET",    "Xem danh sách cấu hình kênh thông báo"},
            new Object[]{"NOTIFICATION_PLATFORM_UPDATE", "NOTIFICATION", "/api/v1/admin/notification-platforms/**", "PATCH",  "Bật/tắt cấu hình kênh thông báo"},
            // --- FILE module ---
            new Object[]{"FILE_UPLOAD",               "FILE",     "/api/v1/files/upload",                         "POST",   "Tải tệp hình ảnh lên máy chủ lưu trữ"},
            // --- CART module ---
            new Object[]{"CART_VIEW",                 "CART",     "/api/v1/cart/**",                              "GET",    "Xem giỏ hàng và đếm số lượng món"},
            new Object[]{"CART_ADD",                  "CART",     "/api/v1/cart/items",                           "POST",   "Thêm sản phẩm vào giỏ hàng"},
            new Object[]{"CART_UPDATE",               "CART",     "/api/v1/cart/items/**",                        "PATCH",  "Cập nhật số lượng và quy cách trong giỏ hàng"},
            new Object[]{"CART_DELETE",               "CART",     "/api/v1/cart/**",                              "DELETE", "Xóa sản phẩm hoặc làm trống giỏ hàng"},
            // --- DEBT module ---
            new Object[]{"DEBT_VIEW_ALL",             "DEBT",     "/api/v1/manager/debts/**",                     "GET",    "Xem toàn bộ công nợ và lịch sử thanh toán khách hàng"},
            new Object[]{"DEBT_MANAGE",               "DEBT",     "/api/v1/manager/debts/**",                     "POST",   "Khởi tạo công nợ và ghi nhận thanh toán của khách hàng"},
            new Object[]{"DEBT_UPDATE",               "DEBT",     "/api/v1/manager/debts/**",                     "PATCH",  "Chỉnh sửa giao dịch thanh toán công nợ khách hàng"},
            new Object[]{"DEBT_VIEW_OWN",             "DEBT",     "/api/v1/debts/**",                             "GET",    "Khách hàng xem công nợ và lịch sử thanh toán của chính mình"},
            // --- DASHBOARD module ---
            new Object[]{"ADMIN_DASHBOARD_VIEW",      "DASHBOARD", "/api/v1/admin/dashboard/**",                  "GET",    "Admin xem thống kê tổng quan hệ thống"},
            new Object[]{"MANAGER_DASHBOARD_VIEW",    "DASHBOARD", "/api/v1/manager/dashboard/**",                "GET",    "Quản lý xem thống kê tổng quan hệ thống"}
    );

    private void seedPermissions() {
        for (Object[] p : PERMISSIONS) {
            String permName = (String) p[0];
            String module = (String) p[1];
            String apiPath = (String) p[2];
            String method = (String) p[3];
            String description = (String) p[4];

            var existingOpt = permissionRepository.findByPermissionNameAndIsDeletedFalse(permName);
            if (existingOpt.isEmpty()) {
                Permission perm = Permission.builder()
                        .permissionName(permName)
                        .module(module)
                        .apiPath(apiPath)
                        .method(method)
                        .description(description)
                        .isDeleted(false)
                        .build();
                permissionRepository.save(perm);
                log.info("[DataInitializer] Đã tạo quyền: {}", permName);
            } else {
                Permission perm = existingOpt.get();
                boolean changed = false;
                if (!apiPath.equals(perm.getApiPath())) {
                    perm.setApiPath(apiPath);
                    changed = true;
                }
                if (!method.equals(perm.getMethod())) {
                    perm.setMethod(method);
                    changed = true;
                }
                if (!module.equals(perm.getModule())) {
                    perm.setModule(module);
                    changed = true;
                }
                if (!description.equals(perm.getDescription())) {
                    perm.setDescription(description);
                    changed = true;
                }
                if (changed) {
                    permissionRepository.save(perm);
                    log.info("[DataInitializer] Đã cập nhật quyền: {} (apiPath={}, method={})", permName, apiPath, method);
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // 3. Seed RolePermissions
    // -------------------------------------------------------------------------

    private static final Set<String> ADMIN_PERMISSIONS = Set.of(
            "PRODUCT_VIEW", "PRODUCT_PRICE_VIEW",
            "PRODUCT_CATEGORY_VIEW", "PRODUCT_CATEGORY_CREATE", "PRODUCT_CATEGORY_UPDATE", "PRODUCT_CATEGORY_LOCK", "PRODUCT_CATEGORY_UNLOCK", "PRODUCT_CATEGORY_DELETE",
            "PRODUCT_CREATE", "PRODUCT_MANAGER_VIEW", "PRODUCT_UPDATE", "PRODUCT_LOCK", "PRODUCT_UNLOCK", "PRODUCT_DELETE",
            "PRODUCT_IMAGE_MANAGE", "PRODUCT_IMAGE_DELETE",
            "PRODUCT_VARIANT_CREATE", "PRODUCT_VARIANT_UPDATE", "PRODUCT_VARIANT_LOCK", "PRODUCT_VARIANT_UNLOCK", "PRODUCT_VARIANT_DELETE",
            "FEATURED_PRODUCT_VIEW_ALL", "FEATURED_PRODUCT_MANAGE", "FEATURED_PRODUCT_UPDATE", "FEATURED_PRODUCT_DELETE",
            "BRAND_VIEW_ALL", "BRAND_CREATE", "BRAND_UPDATE", "BRAND_LOCK", "BRAND_UNLOCK", "BRAND_DELETE",
            "UNIT_VIEW_ALL", "UNIT_CREATE", "UNIT_UPDATE", "UNIT_LOCK", "UNIT_UNLOCK", "UNIT_DELETE",
            "COLOR_VIEW_ALL", "COLOR_CREATE", "COLOR_UPDATE", "COLOR_LOCK", "COLOR_UNLOCK", "COLOR_DELETE",
            "USER_VIEW_ALL", "USER_SUGGESTIONS_VIEW", "USER_VIEW_DETAIL", "USER_ADDRESS_VIEW", "USER_ORDER_VIEW", "USER_LOCK", "USER_UNLOCK", "USER_DELETE", "MANAGER_CREATE",
            "MANAGER_USER_VIEW_ALL", "MANAGER_USER_SUGGESTIONS_VIEW", "MANAGER_USER_VIEW_DETAIL", "MANAGER_USER_ADDRESS_VIEW", "MANAGER_USER_ORDER_VIEW", "MANAGER_USER_LOCK", "MANAGER_USER_UNLOCK",
            "ORDER_VIEW_ALL", "ORDER_MANAGER_CREATE", "ORDER_MANAGER_UPDATE", "ORDER_CALCULATE", "ORDER_CONFIRM", "ORDER_CANCEL_ANY", "ORDER_STATUS_UPDATE",
            "ORDER_CREATE", "ORDER_VIEW_OWN", "ORDER_UPDATE_OWN", "ORDER_CANCEL_OWN", "ORDER_UNDO_CANCEL_OWN", "ORDER_UNDO_CANCEL_ANY",
            "ME_PROFILE_VIEW", "ME_PROFILE_UPDATE", "ME_OTP_CONFIG_VIEW", "ME_ADDRESS_VIEW", "ME_ADDRESS_CREATE", "ME_ADDRESS_UPDATE", "ME_ADDRESS_DELETE",
            "NOTIFICATION_VIEW_OWN", "NOTIFICATION_MARK_READ", "NOTIFICATION_MARK_ALL_READ",
            "NOTIFICATION_PLATFORM_VIEW", "NOTIFICATION_PLATFORM_UPDATE",
            "SYSTEM_LOG_VIEW", "SYSTEM_SETTING_VIEW", "SYSTEM_SETTING_UPDATE",
            "COMPANY_INFO_VIEW", "COMPANY_INFO_UPDATE",
            "ROLE_VIEW_ALL", "PERMISSION_VIEW_ALL", "ROLE_PERMISSION_VIEW", "ROLE_PERMISSION_UPDATE",
            "FILE_UPLOAD",
            "CART_VIEW", "CART_ADD", "CART_UPDATE", "CART_DELETE",
            "DEBT_VIEW_ALL", "DEBT_MANAGE", "DEBT_UPDATE", "DEBT_VIEW_OWN",
            "ADMIN_DASHBOARD_VIEW", "MANAGER_DASHBOARD_VIEW"
    );

    private static final Set<String> MANAGER_PERMISSIONS = Set.of(
            "PRODUCT_VIEW", "PRODUCT_PRICE_VIEW",
            "PRODUCT_CREATE", "PRODUCT_MANAGER_VIEW", "PRODUCT_UPDATE", "PRODUCT_LOCK", "PRODUCT_UNLOCK", "PRODUCT_DELETE",
            "PRODUCT_IMAGE_MANAGE", "PRODUCT_IMAGE_DELETE",
            "PRODUCT_VARIANT_CREATE", "PRODUCT_VARIANT_UPDATE", "PRODUCT_VARIANT_LOCK", "PRODUCT_VARIANT_UNLOCK", "PRODUCT_VARIANT_DELETE",
            "FEATURED_PRODUCT_VIEW_ALL", "FEATURED_PRODUCT_MANAGE", "FEATURED_PRODUCT_UPDATE", "FEATURED_PRODUCT_DELETE",
            "PRODUCT_CATEGORY_VIEW", "PRODUCT_CATEGORY_CREATE", "PRODUCT_CATEGORY_UPDATE", "PRODUCT_CATEGORY_LOCK", "PRODUCT_CATEGORY_UNLOCK", "PRODUCT_CATEGORY_DELETE",
            "ORDER_VIEW_ALL", "ORDER_MANAGER_CREATE", "ORDER_MANAGER_UPDATE", "ORDER_CALCULATE", "ORDER_CONFIRM", "ORDER_CANCEL_ANY", "ORDER_STATUS_UPDATE",
            "ORDER_CREATE", "ORDER_VIEW_OWN", "ORDER_UPDATE_OWN", "ORDER_CANCEL_OWN", "ORDER_UNDO_CANCEL_OWN", "ORDER_UNDO_CANCEL_ANY",
            "MANAGER_USER_VIEW_ALL", "MANAGER_USER_SUGGESTIONS_VIEW", "MANAGER_USER_VIEW_DETAIL", "MANAGER_USER_ADDRESS_VIEW", "MANAGER_USER_ORDER_VIEW", "MANAGER_USER_LOCK", "MANAGER_USER_UNLOCK",
            "ME_PROFILE_VIEW", "ME_PROFILE_UPDATE", "ME_OTP_CONFIG_VIEW", "ME_ADDRESS_VIEW", "ME_ADDRESS_CREATE", "ME_ADDRESS_UPDATE", "ME_ADDRESS_DELETE",
            "NOTIFICATION_VIEW_OWN", "NOTIFICATION_MARK_READ", "NOTIFICATION_MARK_ALL_READ",
            "FILE_UPLOAD",
            "CART_VIEW", "CART_ADD", "CART_UPDATE", "CART_DELETE",
            "DEBT_VIEW_ALL", "DEBT_MANAGE", "DEBT_UPDATE", "DEBT_VIEW_OWN",
            "MANAGER_DASHBOARD_VIEW"
    );

    private static final Set<String> CUSTOMER_PERMISSIONS = Set.of(
            "PRODUCT_VIEW",
            "ORDER_CREATE", "ORDER_VIEW_OWN", "ORDER_UPDATE_OWN", "ORDER_CANCEL_OWN", "ORDER_UNDO_CANCEL_OWN",
            "ORDER_OTP_REQUEST", "ORDER_OTP_VERIFY",
            "ME_OTP_REQUEST", "ME_OTP_VERIFY",
            "ME_PROFILE_VIEW", "ME_PROFILE_UPDATE", "ME_OTP_CONFIG_VIEW", "ME_ADDRESS_VIEW", "ME_ADDRESS_CREATE", "ME_ADDRESS_UPDATE", "ME_ADDRESS_DELETE",
            "NOTIFICATION_VIEW_OWN", "NOTIFICATION_MARK_READ", "NOTIFICATION_MARK_ALL_READ",
            "CART_VIEW", "CART_ADD", "CART_UPDATE", "CART_DELETE",
            "DEBT_VIEW_OWN"
    );

    private void seedRolePermissions() {
        Map<String, Permission> permMap = permissionRepository.findAllByIsDeletedFalse()
                .stream()
                .collect(Collectors.toMap(Permission::getPermissionName, Function.identity()));

        assignPermissionsToRole(RoleCode.ADMIN, ADMIN_PERMISSIONS, permMap);
        assignPermissionsToRole(RoleCode.MANAGER, MANAGER_PERMISSIONS, permMap);
        assignPermissionsToRole(RoleCode.CUSTOMER, CUSTOMER_PERMISSIONS, permMap);
    }

    private void assignPermissionsToRole(RoleCode roleCode,
                                         Set<String> permissionNames,
                                         Map<String, Permission> permMap) {
        Role role = roleRepository.findByRoleCodeAndIsDeletedFalse(roleCode).orElse(null);
        if (role == null) return;

        for (String permName : permissionNames) {
            Permission perm = permMap.get(permName);
            if (perm == null) continue;
            boolean exists = rolePermissionRepository
                    .findByIdRoleIdAndIdPermissionId(role.getId(), perm.getId())
                    .isPresent();
            if (!exists) {
                RolePermission rp = new RolePermission(role, perm);
                rolePermissionRepository.save(rp);
                log.info("[DataInitializer] Đã gán quyền {} cho vai trò {}.", permName, roleCode);
            }
        }
    }

    // -------------------------------------------------------------------------
    // 4. Seed Users
    // -------------------------------------------------------------------------

    private void seedUsers() {
        Role adminRole = roleRepository.findByRoleCodeAndIsDeletedFalse(RoleCode.ADMIN).orElse(null);
        Role managerRole = roleRepository.findByRoleCodeAndIsDeletedFalse(RoleCode.MANAGER).orElse(null);
        Role customerRole = roleRepository.findByRoleCodeAndIsDeletedFalse(RoleCode.CUSTOMER).orElse(null);

        if (adminRole == null || managerRole == null || customerRole == null) {
            log.warn("[DataInitializer] Thiếu vai trò hệ thống — không thể seed người dùng.");
            return;
        }

        String defaultPasswordHash = "$2a$10$wE44W7nL7jIuR26LdM2lYuvbZkH5Zl5J2P1L6c3kK9eB7uQ8aB6re";

        // Admin
        seedUserIfAbsent("Nguyễn Văn Admin", "admin@hmp.vn", "0901234561",
                defaultPasswordHash, AuthProvider.LOCAL, null, UserStatus.ACTIVE, adminRole);

        // Manager
        seedUserIfAbsent("Trần Thị Quản Lý", "manager1@hmp.vn", "0901234562",
                defaultPasswordHash, AuthProvider.LOCAL, null, UserStatus.ACTIVE, managerRole);
        seedUserIfAbsent("Lê Hoàng Quản Lý", "manager2@hmp.vn", "0901234563",
                defaultPasswordHash, AuthProvider.LOCAL, null, UserStatus.ACTIVE, managerRole);

        // Customer
        seedUserIfAbsent("Phạm Minh Khách", "customer1@gmail.com", "0901234564",
                null, AuthProvider.GOOGLE, "google_sub_001", UserStatus.ACTIVE, customerRole);
        seedUserIfAbsent("Hoàng Đức Anh", "customer2@gmail.com", "0901234565",
                null, AuthProvider.GOOGLE, "google_sub_002", UserStatus.ACTIVE, customerRole);
        seedUserIfAbsent("Vũ Thu Trang", "customer3@gmail.com", "0901234566",
                null, AuthProvider.GOOGLE, "google_sub_003", UserStatus.ACTIVE, customerRole);
        seedUserIfAbsent("Đặng Tuấn Kiệt", "customer4@gmail.com", "0901234567",
                null, AuthProvider.GOOGLE, "google_sub_004", UserStatus.ACTIVE, customerRole);
        seedUserIfAbsent("Bùi Ngọc Hân", "customer5@gmail.com", "0901234568",
                null, AuthProvider.GOOGLE, "google_sub_005", UserStatus.ACTIVE, customerRole);
        seedUserIfAbsent("Ngô Gia Bảo", "customer6@gmail.com", "0901234569",
                null, AuthProvider.GOOGLE, "google_sub_006", UserStatus.LOCKED, customerRole);
    }

    private void seedUserIfAbsent(String fullName, String email, String phone,
                                  String passwordHash, AuthProvider authProvider,
                                  String providerSubject, UserStatus status, Role role) {
        if (!userRepository.existsByEmailAndIsDeletedFalse(email)) {
            User user = User.builder()
                    .fullName(fullName)
                    .email(email)
                    .phone(phone)
                    .passwordHash(passwordHash)
                    .authProvider(authProvider)
                    .providerSubject(providerSubject)
                    .status(status)
                    .role(role)
                    .isDeleted(false)
                    .build();
            userRepository.save(user);
            log.info("[DataInitializer] Đã khởi tạo người dùng mẫu: {} ({}) - {}", fullName, email, role.getRoleCode());
        }
    }

    // -------------------------------------------------------------------------
    // 5. Seed Master Data (Brand, Unit, Color)
    // -------------------------------------------------------------------------

    private void seedMasterData() {
        // Brands
        List<String> brands = List.of("Tôn Hoa Sen", "Tôn Đông Á", "Tôn Nam Kim");
        for (String b : brands) {
            if (!brandRepository.existsByBrandName(b)) {
                brandRepository.save(Brand.builder().brandName(b).status(BrandStatus.ACTIVE).isDeleted(false).build());
                log.info("[DataInitializer] Đã tạo thương hiệu: {}", b);
            }
        }

        // Units
        List<String> units = List.of("m", "tấm", "cuộn", "cái");
        for (String u : units) {
            if (!unitRepository.existsByUnitName(u)) {
                unitRepository.save(Unit.builder().unitName(u).status(UnitStatus.ACTIVE).isDeleted(false).build());
                log.info("[DataInitializer] Đã tạo đơn vị tính: {}", u);
            }
        }

        // Colors (Sử dụng URL ảnh mẫu thực tế từ Cloudflare R2, tránh domain giả định example.com)
        Map<String, String> colors = Map.of(
                "Xanh ngọc", "https://pub-bfe744e964c247d7b2604c2136385d1f.r2.dev/colors/03069d46-82e8-4ef7-9802-5679fd99eb98.png",
                "Đỏ đậm", "https://pub-bfe744e964c247d7b2604c2136385d1f.r2.dev/colors/a03fce64-6167-43aa-a8dc-09529fb1d5b9.png"
        );
        for (Map.Entry<String, String> entry : colors.entrySet()) {
            Color existing = colorRepository.findByColorName(entry.getKey()).orElse(null);
            if (existing == null) {
                colorRepository.save(Color.builder()
                        .colorName(entry.getKey())
                        .imageUrl(entry.getValue())
                        .status(ColorStatus.ACTIVE)
                        .isDeleted(false)
                        .build());
                log.info("[DataInitializer] Đã tạo màu sắc: {}", entry.getKey());
            } else if (existing.getImageUrl() != null && existing.getImageUrl().contains("example.com")) {
                existing.setImageUrl(entry.getValue());
                colorRepository.save(existing);
                log.info("[DataInitializer] Đã cập nhật ảnh mẫu màu sắc {} sang URL R2 hợp lệ", entry.getKey());
            }
        }
    }

    // -------------------------------------------------------------------------
    // 6. Seed Categories
    // -------------------------------------------------------------------------

    private void seedCategories() {
        User manager = userRepository.findByEmailAndIsDeletedFalse("manager1@hmp.vn").orElse(null);
        if (manager == null) return;

        // 1. Tôn lợp mái
        Category roofing = categoryRepository.findByCategoryNameAndParentCategoryIsNullAndIsDeletedFalse("Tôn lợp mái")
                .orElseGet(() -> categoryRepository.save(Category.builder()
                        .categoryName("Tôn lợp mái")
                        .status(CategoryStatus.ACTIVE)
                        .createdBy(manager)
                        .isDeleted(false)
                        .build()));

        // Con của Tôn lợp mái: Tôn sóng vuông, Tôn sóng ngói
        if (!categoryRepository.existsByCategoryNameAndParentCategory_IdAndIsDeletedFalse("Tôn sóng vuông", roofing.getId())) {
            categoryRepository.save(Category.builder()
                    .categoryName("Tôn sóng vuông")
                    .parentCategory(roofing)
                    .status(CategoryStatus.ACTIVE)
                    .createdBy(manager)
                    .isDeleted(false)
                    .build());
        }
        if (!categoryRepository.existsByCategoryNameAndParentCategory_IdAndIsDeletedFalse("Tôn sóng ngói", roofing.getId())) {
            categoryRepository.save(Category.builder()
                    .categoryName("Tôn sóng ngói")
                    .parentCategory(roofing)
                    .status(CategoryStatus.ACTIVE)
                    .createdBy(manager)
                    .isDeleted(false)
                    .build());
        }

        // 2. Phụ kiện tôn
        Category accessories = categoryRepository.findByCategoryNameAndParentCategoryIsNullAndIsDeletedFalse("Phụ kiện tôn")
                .orElseGet(() -> categoryRepository.save(Category.builder()
                        .categoryName("Phụ kiện tôn")
                        .status(CategoryStatus.ACTIVE)
                        .createdBy(manager)
                        .isDeleted(false)
                        .build()));

        // Con của Phụ kiện tôn: Máng xối, Diềm nóc, Sườn tôn
        List<String> subAccessories = List.of("Máng xối", "Diềm nóc", "Sườn tôn");
        for (String sub : subAccessories) {
            if (!categoryRepository.existsByCategoryNameAndParentCategory_IdAndIsDeletedFalse(sub, accessories.getId())) {
                categoryRepository.save(Category.builder()
                        .categoryName(sub)
                        .parentCategory(accessories)
                        .status(CategoryStatus.ACTIVE)
                        .createdBy(manager)
                        .isDeleted(false)
                        .build());
            }
        }
    }

    // -------------------------------------------------------------------------
    // 7. Seed Sample Product
    // -------------------------------------------------------------------------

    private void seedProducts() {
        String sampleProductName = "Tôn Hoa Sen 11 sóng vuông";
        List<Product> existing = productRepository.findByCategoryIdAndStatusAndIsDeletedFalse(null, ProductStatus.ACTIVE);
        // Kiểm tra xem đã có sản phẩm tên này chưa
        boolean alreadyExists = productRepository.findAll().stream()
                .anyMatch(p -> !p.getIsDeleted() && sampleProductName.equals(p.getProductName()));
        if (alreadyExists) return;

        User manager = userRepository.findByEmailAndIsDeletedFalse("manager1@hmp.vn").orElse(null);
        Brand brand = brandRepository.findByBrandNameAndIsDeletedFalse("Tôn Hoa Sen").orElse(null);
        Unit unitMeter = unitRepository.findByUnitNameAndIsDeletedFalse("m").orElse(null);
        Unit unitSheet = unitRepository.findByUnitNameAndIsDeletedFalse("tấm").orElse(null);
        Color colorGreen = colorRepository.findByColorNameAndIsDeletedFalse("Xanh ngọc").orElse(null);
        Color colorRed = colorRepository.findByColorNameAndIsDeletedFalse("Đỏ đậm").orElse(null);

        Category subCategory = categoryRepository.findAllByIsDeletedFalse().stream()
                .filter(c -> "Tôn sóng vuông".equals(c.getCategoryName()))
                .findFirst()
                .orElse(null);

        if (manager == null || brand == null || subCategory == null || unitMeter == null || unitSheet == null) {
            return;
        }

        // Tạo Product
        ProductType roofingType = productTypeRepository != null ? productTypeRepository.findByCode("ROOFING_SHEET").orElse(null) : null;
        Product product = Product.builder()
                .productName(sampleProductName)
                .description("Tôn lợp mái 11 sóng vuông công nghệ mạ kẽm phủ màu cao cấp Hoa Sen.")
                .status(ProductStatus.ACTIVE)
                .category(subCategory)
                .brand(brand)
                .productType(roofingType)
                .createdBy(manager)
                .isDeleted(false)
                .build();
        product = productRepository.save(product);

        // Ảnh chính
        ProductImage primaryImage = ProductImage.builder()
                .product(product)
                .imageUrl("https://placehold.co/600x400/png?text=Ton+Hoa+Sen+11+Song")
                .isPrimary(true)
                .displayOrder(0)
                .isDeleted(false)
                .build();
        productImageRepository.save(primaryImage);

        // Biến thể 1: 0.40mm
        ProductVariant variant1 = ProductVariant.builder()
                .product(product)
                .variantCode("VAR-HS11-040")
                .variantName("Tôn Hoa Sen 11 sóng - 0.40mm")
                .typeValue("11 sóng vuông")
                .thickness(new BigDecimal("0.40"))
                .width(new BigDecimal("1070"))
                .status(VariantStatus.ACTIVE)
                .isDeleted(false)
                .build();
        variant1 = productVariantRepository.save(variant1);

        if (colorGreen != null) {
            productColorRepository.save(ProductColor.builder()
                    .id(new ProductColorId(variant1.getId(), colorGreen.getId()))
                    .variant(variant1).color(colorGreen).isDeleted(false).build());
        }
        if (colorRed != null) {
            productColorRepository.save(ProductColor.builder()
                    .id(new ProductColorId(variant1.getId(), colorRed.getId()))
                    .variant(variant1).color(colorRed).isDeleted(false).build());
        }

        productPriceRepository.save(ProductPrice.builder()
                .id(new ProductPriceId(variant1.getId(), unitMeter.getId()))
                .variant(variant1).unit(unitMeter).price(95000).isDeleted(false).build());
        productPriceRepository.save(ProductPrice.builder()
                .id(new ProductPriceId(variant1.getId(), unitSheet.getId()))
                .variant(variant1).unit(unitSheet).price(145000).isDeleted(false).build());

        // Biến thể 2: 0.45mm
        ProductVariant variant2 = ProductVariant.builder()
                .product(product)
                .variantCode("VAR-HS11-045")
                .variantName("Tôn Hoa Sen 11 sóng - 0.45mm")
                .typeValue("11 sóng vuông")
                .thickness(new BigDecimal("0.45"))
                .width(new BigDecimal("1070"))
                .status(VariantStatus.ACTIVE)
                .isDeleted(false)
                .build();
        variant2 = productVariantRepository.save(variant2);

        if (colorGreen != null) {
            productColorRepository.save(ProductColor.builder()
                    .id(new ProductColorId(variant2.getId(), colorGreen.getId()))
                    .variant(variant2).color(colorGreen).isDeleted(false).build());
        }
        productPriceRepository.save(ProductPrice.builder()
                .id(new ProductPriceId(variant2.getId(), unitMeter.getId()))
                .variant(variant2).unit(unitMeter).price(110000).isDeleted(false).build());
        productPriceRepository.save(ProductPrice.builder()
                .id(new ProductPriceId(variant2.getId(), unitSheet.getId()))
                .variant(variant2).unit(unitSheet).price(165000).isDeleted(false).build());

        log.info("[DataInitializer] Đã khởi tạo sản phẩm mẫu thành công: {}", sampleProductName);
    }

    /**
     * Khởi tạo các tham số cấu hình hệ thống mặc định (SystemSetting).
     */
    private void seedSystemSettings() {
        if (systemSettingRepository == null) {
            return;
        }

        seedSettingIfNotExists(
                "ORDER_CUSTOMER_CANCELLATION_WINDOW_MINUTES",
                "30",
                "INT",
                "Thời gian tối đa (phút) khách hàng được phép hủy đơn hàng sau khi tạo đơn hoặc sau khi Quản lý chốt giá"
        );

        seedSettingIfNotExists(
                "ORDER_UNDO_CANCEL_WINDOW_MINUTES",
                "60",
                "INT",
                "Thời gian tối đa (phút) khách hàng được phép hoàn tác đơn hàng vừa bị hủy"
        );

        seedSettingIfNotExists(
                "STORE_NAME",
                "Xưởng Cơ Khí & Tôn Thép HMP",
                "STRING",
                "Tên đại lý / xưởng sản xuất phục vụ"
        );

        seedSettingIfNotExists(
                "STORE_ADDRESS",
                "Khu Công Nghiệp Huyện, Tỉnh Vĩnh Phúc",
                "STRING",
                "Địa chỉ cơ sở của xưởng sản xuất tôn lợp mái"
        );

        seedSettingIfNotExists(
                "STORE_LATITUDE",
                "21.352410",
                "DECIMAL",
                "Vĩ độ (latitude) vị trí xưởng sản xuất dùng làm tâm tính bán kính giao hàng"
        );

        seedSettingIfNotExists(
                "STORE_LONGITUDE",
                "105.541280",
                "DECIMAL",
                "Kinh độ (longitude) vị trí xưởng sản xuất dùng làm tâm tính bán kính giao hàng"
        );

        seedSettingIfNotExists(
                "STORE_MAX_DELIVERY_RADIUS_KM",
                "25.0",
                "DECIMAL",
                "Bán kính giao hàng tối đa cho phép (km) tính từ xưởng sản xuất"
        );

        seedSettingIfNotExists(
                "STORE_HOTLINE",
                "0987654321",
                "STRING",
                "Số điện thoại hotline tư vấn hỗ trợ khi đơn hàng ngoài vùng phục vụ"
        );
    }

    private void seedSettingIfNotExists(String key, String value, String dataType, String description) {
        systemSettingRepository.findBySettingKeyAndIsDeletedFalse(key)
                .ifPresentOrElse(
                        setting -> log.debug("[DataInitializer] SystemSetting '{}' đã tồn tại: {}",
                                setting.getSettingKey(), setting.getSettingValue()),
                        () -> {
                            SystemSetting setting = SystemSetting.builder()
                                    .settingKey(key)
                                    .settingValue(value)
                                    .dataType(dataType)
                                    .description(description)
                                    .isDeleted(false)
                                    .build();
                            systemSettingRepository.save(setting);
                            log.info("[DataInitializer] Khởi tạo SystemSetting mặc định '{}' = {}", key, value);
                        }
                );
    }

    private void seedProductTypes() {
        if (productTypeRepository == null) {
            return;
        }
        Map<String, String[]> types = Map.of(
                "ROOFING_SHEET", new String[]{"Tôn lợp mái", "Chiều dài (mét) × Số lượng (tấm)"},
                "GUTTER", new String[]{"Máng xối", "Chiều cao thành ngoài × Chiều rộng đáy × Chiều cao thành trong × Mép gập nép"},
                "GABLE_FLASHING", new String[]{"Diềm sườn / Diềm hồi", "Cánh phủ tôn × Cánh rủ xà gồ × Mép móc"},
                "RIDGE_CAP", new String[]{"Úp nóc", "Cánh trái × Cánh phải × Góc dốc mái"},
                "RETAIL", new String[]{"Mặt hàng bán lẻ", "Bán theo đơn vị tính rời (cái, bịch, hộp, chai), không có kích thước gia công"},
                "UNKNOWN", new String[]{"Chưa thể xác định", "Cho phép nhập tự do tất cả các thông số"}
        );

        for (Map.Entry<String, String[]> entry : types.entrySet()) {
            String code = entry.getKey();
            if (!productTypeRepository.existsByCode(code)) {
                ProductType pt = ProductType.builder()
                        .code(code)
                        .name(entry.getValue()[0])
                        .note(entry.getValue()[1])
                        .build();
                productTypeRepository.save(pt);
                log.info("[DataInitializer] Đã tạo loại sản phẩm: {} - {}", code, entry.getValue()[0]);
            }
        }
    }

    private void seedFeaturedProducts() {
        if (featuredProductRepository == null) return;
        if (featuredProductRepository.count() > 0) return;

        Product sampleProduct = productRepository.findAll().stream()
                .filter(p -> !Boolean.TRUE.equals(p.getIsDeleted()) && p.getStatus() == ProductStatus.ACTIVE)
                .findFirst()
                .orElse(null);
        if (sampleProduct == null) return;

        User manager = userRepository.findByEmailAndIsDeletedFalse("manager1@hmp.vn").orElse(null);

        FeaturedProduct fp = FeaturedProduct.builder()
                .product(sampleProduct)
                .displayOrder(1)
                .status(FeaturedProductStatus.ACTIVE)
                .createdBy(manager)
                .isDeleted(false)
                .build();
        featuredProductRepository.save(fp);
        log.info("[DataInitializer] Đã tạo sản phẩm nổi bật mẫu cho: {}", sampleProduct.getProductName());
    }

    private void seedNotificationPlatforms() {
        if (notificationPlatformRepository == null) return;

        seedPlatformIfAbsent("SMS", "Tin nhắn SMS",
                "Gửi thông báo và mã xác thực OTP qua cổng tin nhắn eSMS.", false);
        seedPlatformIfAbsent("ZALO", "Zalo ZNS",
                "Gửi thông báo đơn hàng qua Zalo Notification Service (ưu tiên trước SMS).", false);
        seedPlatformIfAbsent("EMAIL", "Email",
                "Gửi thông báo đơn hàng qua Email (SendGrid) độc lập với Zalo và SMS.", true);
    }

    private void seedPlatformIfAbsent(String code, String name, String description, boolean enabled) {
        if (!notificationPlatformRepository.existsByCodeIgnoreCase(code)) {
            NotificationPlatform platform = NotificationPlatform.builder()
                    .code(code)
                    .name(name)
                    .description(description)
                    .enabled(enabled)
                    .build();
            notificationPlatformRepository.save(platform);
            log.info("[DataInitializer] Đã khởi tạo kênh thông báo: {} (enabled={})", code, enabled);
        }
    }
}
