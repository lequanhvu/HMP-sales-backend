package com.hmp.sales.feature.info.controller;

import com.hmp.sales.common.response.ApiSuccessResponse;
import com.hmp.sales.feature.info.dto.CompanyInfoResponse;
import com.hmp.sales.feature.info.dto.PublicFeaturesResponse;
import com.hmp.sales.feature.info.service.CompanyInfoService;
import com.hmp.sales.security.PermissionAuthorizationManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST Controller công khai cung cấp thông tin doanh nghiệp cho Footer và trang Liên hệ.
 */
@RestController
@RequestMapping("/api/v1/info")
public class PublicInfoController {

    private static final String CUSTOMER_ROLE_CODE = "CUSTOMER";
    private static final String ONLINE_ORDERING_PERMISSION = "ONLINE_ORDERING";

    private final CompanyInfoService companyInfoService;
    private final PermissionAuthorizationManager permissionAuthorizationManager;

    /**
     * Khởi tạo controller với dịch vụ thông tin doanh nghiệp và quản lý quyền hạn.
     *
     * @param companyInfoService             service thông tin doanh nghiệp
     * @param permissionAuthorizationManager bộ quản lý phân quyền RAM
     */
    @Autowired
    public PublicInfoController(
            CompanyInfoService companyInfoService,
            @Autowired(required = false) PermissionAuthorizationManager permissionAuthorizationManager) {
        this.companyInfoService = companyInfoService;
        this.permissionAuthorizationManager = permissionAuthorizationManager;
    }

    /**
     * Constructor tương thích ngược cho unit test.
     *
     * @param companyInfoService service thông tin doanh nghiệp
     */
    public PublicInfoController(CompanyInfoService companyInfoService) {
        this(companyInfoService, null);
    }

    /**
     * Lấy danh sách thông tin doanh nghiệp công khai.
     *
     * @return danh sách các mục thông tin doanh nghiệp
     */
    @GetMapping
    public ResponseEntity<ApiSuccessResponse<List<CompanyInfoResponse>>> getPublicInfo() {
        return ResponseEntity.ok(ApiSuccessResponse.success(companyInfoService.listAll()));
    }

    /**
     * Lấy trạng thái bật/tắt các tính năng công khai (như đặt hàng trực tuyến) cho khách vãng lai.
     *
     * @return trạng thái tính năng công khai
     */
    @GetMapping("/features")
    public ResponseEntity<ApiSuccessResponse<PublicFeaturesResponse>> getPublicFeatures() {
        boolean onlineOrderingEnabled = permissionAuthorizationManager == null
                || permissionAuthorizationManager.hasRolePermission(CUSTOMER_ROLE_CODE, ONLINE_ORDERING_PERMISSION);
        return ResponseEntity.ok(ApiSuccessResponse.success(new PublicFeaturesResponse(onlineOrderingEnabled)));
    }
}
