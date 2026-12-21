package com.hmp.sales.feature.user.controller;

import com.hmp.sales.common.response.ApiSuccessResponse;
import com.hmp.sales.common.response.PageResponse;
import com.hmp.sales.common.util.PaginationUtils;
import com.hmp.sales.common.util.SecurityUtils;
import com.hmp.sales.config.AppProperties;
import com.hmp.sales.feature.order.dto.ManagerOrderSummaryResponse;
import com.hmp.sales.feature.search.dto.UserSearchSuggestionResponse;
import com.hmp.sales.feature.search.service.SearchSuggestionService;
import com.hmp.sales.feature.user.dto.AddressResponse;
import com.hmp.sales.feature.user.dto.CreateManagerRequest;
import com.hmp.sales.feature.user.dto.UserProfileResponse;
import com.hmp.sales.feature.user.dto.UserSearchRequest;
import com.hmp.sales.feature.user.dto.UserStatusResponse;
import com.hmp.sales.feature.user.dto.UserSummaryResponse;
import com.hmp.sales.feature.user.entity.RoleCode;
import com.hmp.sales.feature.user.entity.UserStatus;
import com.hmp.sales.feature.user.service.UserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.Collections;
import java.util.List;

/**
 * REST Controller quản lý tài khoản người dùng dành cho Admin.
 * <p>
 * Tất cả endpoint yêu cầu xác thực JWT và quyền tương ứng.
 * Controller chỉ xử lý HTTP concerns; business logic nằm trong
 * {@link UserService}.
 */
@Validated
@RestController
@RequestMapping("/api/v1/admin")
public class UserController {

    private final UserService userService;
    private final AppProperties appProperties;
    private final SearchSuggestionService searchSuggestionService;

    /**
     * Khởi tạo UserController với UserService, AppProperties và SearchSuggestionService.
     *
     * @param userService             service xử lý nghiệp vụ quản trị người dùng
     * @param appProperties           cấu hình ứng dụng bao gồm phân trang từ application.yaml
     * @param searchSuggestionService service gợi ý tìm kiếm tức thời từ bộ nhớ RAM
     */
    @Autowired
    public UserController(UserService userService,
                          @Autowired(required = false) AppProperties appProperties,
                          @Autowired(required = false) SearchSuggestionService searchSuggestionService) {
        this.userService = userService;
        this.appProperties = appProperties;
        this.searchSuggestionService = searchSuggestionService;
    }

    /**
     * Khởi tạo UserController đơn giản (dành cho unit test).
     *
     * @param userService service xử lý nghiệp vụ quản trị người dùng
     */
    public UserController(UserService userService) {
        this(userService, null, null);
    }

    /**
     * Tìm kiếm và lọc danh sách người dùng với phân trang.
     * <p>
     * Yêu cầu quyền {@code USER_VIEW_ALL}.
     * Giá trị mặc định của {@code page} và {@code size} được nạp động từ file cấu hình {@code application.yaml}.
     *
     * @param keyword từ khóa tìm kiếm tổng hợp theo tên, email hoặc số điện thoại (tùy chọn)
     * @param role    lọc theo vai trò (ADMIN, MANAGER, CUSTOMER) (tùy chọn)
     * @param status  lọc theo trạng thái (tùy chọn)
     * @param page    chỉ số trang (tùy chọn, mặc định từ app.pagination.default-page)
     * @param size    kích thước trang (tùy chọn, mặc định từ app.pagination.default-page-size)
     * @return danh sách người dùng có phân trang theo cấu trúc chuẩn
     */
    @GetMapping("/users")
    public ResponseEntity<ApiSuccessResponse<PageResponse<UserSummaryResponse>>> listUsers(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) RoleCode role,
            @RequestParam(required = false) UserStatus status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        int pageNumber = PaginationUtils.resolvePage(page, appProperties);
        int pageSize = PaginationUtils.resolveSize(size, appProperties);
        UserSearchRequest request = new UserSearchRequest(keyword, role, status, pageNumber, pageSize);
        Page<UserSummaryResponse> result = userService.searchUsers(request);
        return ResponseEntity.ok(ApiSuccessResponse.success(PageResponse.from(result)));
    }

    /**
     * Gợi ý tìm kiếm người dùng tức thời từ bộ nhớ RAM dành cho Admin.
     * <p>
     * Yêu cầu quyền {@code USER_SUGGESTIONS_VIEW}.
     *
     * @param keyword từ khóa tìm kiếm theo tên, email hoặc số điện thoại (tối đa 50 ký tự)
     * @param limit   số lượng gợi ý tối đa (mặc định 7, tối đa 20)
     * @return danh sách gợi ý người dùng {@link UserSearchSuggestionResponse}
     */
    @GetMapping("/users/suggestions")
    public ResponseEntity<ApiSuccessResponse<List<UserSearchSuggestionResponse>>> getUserSuggestions(
            @RequestParam(required = false)
            @Size(max = 50, message = "Từ khóa tìm kiếm không được vượt quá 50 ký tự")
            String keyword,

            @RequestParam(defaultValue = "7")
            @Min(value = 1, message = "Số lượng gợi ý tối thiểu là 1")
            @Max(value = 20, message = "Số lượng gợi ý tối đa là 20")
            int limit,

            @RequestParam(required = false) RoleCode role) {
        List<UserSearchSuggestionResponse> suggestions = Collections.emptyList();
        if (searchSuggestionService != null) {
            suggestions = (role != null)
                    ? searchSuggestionService.getUserSuggestions(keyword, limit, role)
                    : searchSuggestionService.getUserSuggestions(keyword, limit);
        }
        return ResponseEntity.ok(ApiSuccessResponse.success(suggestions));
    }

    /**
     * Khóa tài khoản người dùng (chuyển sang LOCKED).
     * <p>
     * Yêu cầu quyền {@code USER_LOCK}.
     *
     * @param userId ID người dùng cần khóa
     * @param jwt    JWT của Admin đang thực hiện thao tác
     * @return trạng thái tài khoản sau khi khóa
     */
    @PostMapping("/users/{userId}/lock")
    public ResponseEntity<ApiSuccessResponse<UserStatusResponse>> lockUser(
            @PathVariable Long userId,
            @AuthenticationPrincipal Jwt jwt) {
        Long actorId = SecurityUtils.extractUserId(jwt);
        UserStatusResponse response = userService.lockUser(userId, actorId);
        return ResponseEntity.ok(ApiSuccessResponse.success("Khóa tài khoản thành công.", response));
    }

    /**
     * Mở khóa tài khoản người dùng (chuyển về ACTIVE).
     * <p>
     * Yêu cầu quyền {@code USER_UNLOCK}.
     *
     * @param userId ID người dùng cần mở khóa
     * @param jwt    JWT của Admin đang thực hiện thao tác
     * @return trạng thái tài khoản sau khi mở khóa
     */
    @PostMapping("/users/{userId}/unlock")
    public ResponseEntity<ApiSuccessResponse<UserStatusResponse>> unlockUser(
            @PathVariable Long userId,
            @AuthenticationPrincipal Jwt jwt) {
        Long actorId = SecurityUtils.extractUserId(jwt);
        UserStatusResponse response = userService.unlockUser(userId, actorId);
        return ResponseEntity.ok(ApiSuccessResponse.success("Mở khóa tài khoản thành công.", response));
    }

    /**
     * Xóa mềm tài khoản người dùng (đặt is_deleted = true).
     * <p>
     * Dữ liệu lịch sử vẫn được giữ nguyên. Token bị revoke.
     * Yêu cầu quyền {@code MANAGER_CREATE} (Admin-only action).
     *
     * @param userId ID người dùng cần xóa mềm
     * @param jwt    JWT của Admin đang thực hiện thao tác
     * @return xác nhận xóa thành công
     */
    @DeleteMapping("/users/{userId}")
    public ResponseEntity<ApiSuccessResponse<Void>> deleteUser(
            @PathVariable Long userId,
            @AuthenticationPrincipal Jwt jwt) {
        Long actorId = SecurityUtils.extractUserId(jwt);
        userService.softDeleteUser(userId, actorId);
        return ResponseEntity.ok(ApiSuccessResponse.success("Xóa tài khoản thành công.", null));
    }

    /**
     * Tạo tài khoản Manager mới (provisioned bởi Admin).
     * <p>
     * Manager sẽ đăng nhập bằng tài khoản Google đã đăng ký.
     * Yêu cầu quyền {@code MANAGER_CREATE}.
     *
     * @param request thông tin Manager mới (email, fullName)
     * @param jwt     JWT của Admin đang thực hiện thao tác
     * @return thông tin tóm tắt tài khoản Manager vừa tạo
     */
    @PostMapping("/managers")
    public ResponseEntity<ApiSuccessResponse<UserSummaryResponse>> createManager(
            @RequestBody @Valid CreateManagerRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        Long actorId = SecurityUtils.extractUserId(jwt);
        UserSummaryResponse response = userService.createManager(request, actorId);
        return ResponseEntity.status(201)
                .body(ApiSuccessResponse.created("Tạo tài khoản Manager thành công.", response));
    }

    /**
     * Lấy thông tin chi tiết hồ sơ của một người dùng theo ID.
     *
     * @param userId ID người dùng
     * @return hồ sơ người dùng {@link UserProfileResponse}
     */
    @GetMapping("/users/{userId}")
    public ResponseEntity<ApiSuccessResponse<UserProfileResponse>> getUserDetail(@PathVariable Long userId) {
        return ResponseEntity.ok(ApiSuccessResponse.success(userService.getUserDetail(userId)));
    }

    /**
     * Lấy danh sách địa chỉ đặt hàng của một người dùng có phân trang.
     *
     * @param userId ID người dùng
     * @param page   chỉ số trang (mặc định từ cấu hình)
     * @param size   kích thước trang (mặc định từ cấu hình)
     * @return trang địa chỉ {@link AddressResponse}
     */
    @GetMapping("/users/{userId}/addresses")
    public ResponseEntity<ApiSuccessResponse<PageResponse<AddressResponse>>> getUserAddresses(
            @PathVariable Long userId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        int pageNumber = PaginationUtils.resolvePage(page, appProperties);
        int pageSize = PaginationUtils.resolveSize(size, appProperties);
        Pageable pageable = PageRequest.of(pageNumber, pageSize);
        return ResponseEntity.ok(ApiSuccessResponse.success(userService.getUserAddresses(userId, pageable)));
    }

    /**
     * Lấy lịch sử đơn hàng của một người dùng có phân trang.
     *
     * @param userId ID người dùng
     * @param page   chỉ số trang (mặc định từ cấu hình)
     * @param size   kích thước trang (mặc định từ cấu hình)
     * @return trang đơn hàng {@link ManagerOrderSummaryResponse}
     */
    @GetMapping("/users/{userId}/orders")
    public ResponseEntity<ApiSuccessResponse<PageResponse<ManagerOrderSummaryResponse>>> getUserOrders(
            @PathVariable Long userId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        int pageNumber = PaginationUtils.resolvePage(page, appProperties);
        int pageSize = PaginationUtils.resolveSize(size, appProperties);
        Pageable pageable = PageRequest.of(pageNumber, pageSize);
        return ResponseEntity.ok(ApiSuccessResponse.success(userService.getUserOrders(userId, pageable)));
    }
}
