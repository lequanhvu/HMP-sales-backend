package com.hmp.sales.feature.user.controller;

import com.hmp.sales.common.response.ApiSuccessResponse;
import com.hmp.sales.feature.user.dto.PermissionResponse;
import com.hmp.sales.feature.user.service.RoleService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST Controller cung cấp danh mục toàn bộ quyền hạn hệ thống dành cho Admin.
 * <p>
 * Mọi endpoint đều yêu cầu xác thực JWT và quyền {@code PERMISSION_VIEW_ALL}.
 */
@RestController
@RequestMapping("/api/v1/admin/permissions")
public class PermissionController {

    private final RoleService roleService;

    /**
     * Khởi tạo PermissionController với dependency RoleService.
     *
     * @param roleService service xử lý nghiệp vụ vai trò và quyền hạn
     */
    public PermissionController(RoleService roleService) {
        this.roleService = roleService;
    }

    /**
     * Lấy danh mục toàn bộ quyền hạn đang hoạt động trong hệ thống.
     *
     * @return danh sách {@link PermissionResponse}
     */
    @GetMapping
    public ResponseEntity<ApiSuccessResponse<List<PermissionResponse>>> listPermissions() {
        List<PermissionResponse> response = roleService.listPermissions();
        return ResponseEntity.ok(ApiSuccessResponse.success(response));
    }
}
