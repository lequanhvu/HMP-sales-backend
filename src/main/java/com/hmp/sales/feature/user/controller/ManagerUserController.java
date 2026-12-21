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
import com.hmp.sales.feature.user.dto.UserProfileResponse;
import com.hmp.sales.feature.user.dto.UserSearchRequest;
import com.hmp.sales.feature.user.dto.UserStatusResponse;
import com.hmp.sales.feature.user.dto.UserSummaryResponse;
import com.hmp.sales.feature.user.entity.RoleCode;
import com.hmp.sales.feature.user.entity.UserStatus;
import com.hmp.sales.feature.user.service.UserService;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.List;

/**
 * REST Controller quản lý khách hàng và nhân sự cấp Quản lý dành cho vai trò {@code MANAGER}.
 * <p>
 * Chỉ cho phép xem danh sách (CUSTOMER, MANAGER), xem chi tiết, địa chỉ, đơn hàng,
 * khóa và mở khóa tài khoản. Không cho phép xem hoặc tác động lên tài khoản ADMIN.
 */
@Validated
@RestController
@RequestMapping("/api/v1/manager/users")
public class ManagerUserController {

    private final UserService userService;
    private final AppProperties appProperties;
    private final SearchSuggestionService searchSuggestionService;

    /**
     * Khởi tạo ManagerUserController.
     *
     * @param userService             service nghiệp vụ người dùng
     * @param appProperties           cấu hình phân trang
     * @param searchSuggestionService service gợi ý tìm kiếm RAM
     */
    @Autowired
    public ManagerUserController(UserService userService,
                                 @Autowired(required = false) AppProperties appProperties,
                                 @Autowired(required = false) SearchSuggestionService searchSuggestionService) {
        this.userService = userService;
        this.appProperties = appProperties;
        this.searchSuggestionService = searchSuggestionService;
    }

    /**
     * Constructor đơn giản dành cho unit test.
     *
     * @param userService service nghiệp vụ người dùng
     */
    public ManagerUserController(UserService userService) {
        this(userService, null, null);
    }

    /**
     * Tìm kiếm và lọc danh sách người dùng (chỉ CUSTOMER và MANAGER).
     *
     * @param keyword từ khóa tìm kiếm theo tên, email hoặc số điện thoại
     * @param role    lọc theo vai trò (CUSTOMER hoặc MANAGER)
     * @param status  lọc theo trạng thái (ACTIVE hoặc LOCKED)
     * @param page    chỉ số trang (0-indexed)
     * @param size    kích thước trang
     * @return danh sách người dùng có phân trang
     */
    @GetMapping
    public ResponseEntity<ApiSuccessResponse<PageResponse<UserSummaryResponse>>> listUsers(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) RoleCode role,
            @RequestParam(required = false) UserStatus status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        int pageNumber = PaginationUtils.resolvePage(page, appProperties);
        int pageSize = PaginationUtils.resolveSize(size, appProperties);
        UserSearchRequest request = new UserSearchRequest(keyword, role, status, pageNumber, pageSize);
        Page<UserSummaryResponse> result = userService.searchUsersForManager(request);
        return ResponseEntity.ok(ApiSuccessResponse.success(PageResponse.from(result)));
    }

    /**
     * Gợi ý tìm kiếm người dùng tức thời từ RAM (loại trừ tài khoản ADMIN).
     *
     * @param keyword từ khóa tìm kiếm
     * @param limit   số lượng gợi ý tối đa
     * @return danh sách gợi ý người dùng
     */
    @GetMapping("/suggestions")
    public ResponseEntity<ApiSuccessResponse<List<UserSearchSuggestionResponse>>> getUserSuggestions(
            @RequestParam(required = false)
            @Size(max = 50, message = "Từ khóa tìm kiếm không được vượt quá 50 ký tự")
            String keyword,

            @RequestParam(defaultValue = "7")
            @Min(value = 1, message = "Số lượng gợi ý tối thiểu là 1")
            @Max(value = 20, message = "Số lượng gợi ý tối đa là 20")
            int limit,

            @RequestParam(required = false) RoleCode role) {
        if (searchSuggestionService == null || role == RoleCode.ADMIN) {
            return ResponseEntity.ok(ApiSuccessResponse.success(Collections.emptyList()));
        }
        int fetchLimit = Math.min(20, limit * 2);
        List<UserSearchSuggestionResponse> rawSuggestions = (role != null)
                ? searchSuggestionService.getUserSuggestions(keyword, fetchLimit, role)
                : searchSuggestionService.getUserSuggestions(keyword, fetchLimit);
        List<UserSearchSuggestionResponse> suggestions = rawSuggestions
                .stream()
                .filter(item -> !RoleCode.ADMIN.name().equalsIgnoreCase(item.role()))
                .limit(limit)
                .toList();
        return ResponseEntity.ok(ApiSuccessResponse.success(suggestions));
    }

    /**
     * Lấy chi tiết hồ sơ người dùng (chỉ CUSTOMER và MANAGER).
     *
     * @param userId ID người dùng
     * @return hồ sơ người dùng
     */
    @GetMapping("/{userId}")
    public ResponseEntity<ApiSuccessResponse<UserProfileResponse>> getUserDetail(@PathVariable Long userId) {
        return ResponseEntity.ok(ApiSuccessResponse.success(userService.getUserDetailForManager(userId)));
    }

    /**
     * Lấy danh sách địa chỉ đặt hàng của người dùng có phân trang.
     *
     * @param userId ID người dùng
     * @param page   chỉ số trang
     * @param size   kích thước trang
     * @return trang địa chỉ
     */
    @GetMapping("/{userId}/addresses")
    public ResponseEntity<ApiSuccessResponse<PageResponse<AddressResponse>>> getUserAddresses(
            @PathVariable Long userId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        int pageNumber = PaginationUtils.resolvePage(page, appProperties);
        int pageSize = PaginationUtils.resolveSize(size, appProperties);
        Pageable pageable = PageRequest.of(pageNumber, pageSize);
        return ResponseEntity.ok(ApiSuccessResponse.success(userService.getUserAddressesForManager(userId, pageable)));
    }

    /**
     * Lấy lịch sử đơn hàng của người dùng có phân trang.
     *
     * @param userId ID người dùng
     * @param page   chỉ số trang
     * @param size   kích thước trang
     * @return trang đơn hàng
     */
    @GetMapping("/{userId}/orders")
    public ResponseEntity<ApiSuccessResponse<PageResponse<ManagerOrderSummaryResponse>>> getUserOrders(
            @PathVariable Long userId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        int pageNumber = PaginationUtils.resolvePage(page, appProperties);
        int pageSize = PaginationUtils.resolveSize(size, appProperties);
        Pageable pageable = PageRequest.of(pageNumber, pageSize);
        return ResponseEntity.ok(ApiSuccessResponse.success(userService.getUserOrdersForManager(userId, pageable)));
    }

    /**
     * Quản lý khóa tài khoản người dùng (chuyển sang LOCKED).
     *
     * @param userId ID người dùng cần khóa
     * @param jwt    JWT của Quản lý đang thực hiện
     * @return trạng thái mới của tài khoản
     */
    @PostMapping("/{userId}/lock")
    public ResponseEntity<ApiSuccessResponse<UserStatusResponse>> lockUser(
            @PathVariable Long userId,
            @AuthenticationPrincipal Jwt jwt) {
        Long actorId = SecurityUtils.extractUserId(jwt);
        UserStatusResponse response = userService.lockUserForManager(userId, actorId);
        return ResponseEntity.ok(ApiSuccessResponse.success("Khóa tài khoản thành công.", response));
    }

    /**
     * Quản lý mở khóa tài khoản người dùng (chuyển về ACTIVE).
     *
     * @param userId ID người dùng cần mở khóa
     * @param jwt    JWT của Quản lý đang thực hiện
     * @return trạng thái mới của tài khoản
     */
    @PostMapping("/{userId}/unlock")
    public ResponseEntity<ApiSuccessResponse<UserStatusResponse>> unlockUser(
            @PathVariable Long userId,
            @AuthenticationPrincipal Jwt jwt) {
        Long actorId = SecurityUtils.extractUserId(jwt);
        UserStatusResponse response = userService.unlockUserForManager(userId, actorId);
        return ResponseEntity.ok(ApiSuccessResponse.success("Mở khóa tài khoản thành công.", response));
    }
}
