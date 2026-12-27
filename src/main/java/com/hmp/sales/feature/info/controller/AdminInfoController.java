package com.hmp.sales.feature.info.controller;

import com.hmp.sales.common.response.ApiSuccessResponse;
import com.hmp.sales.common.util.SecurityUtils;
import com.hmp.sales.feature.info.dto.CompanyInfoResponse;
import com.hmp.sales.feature.info.dto.UpdateCompanyInfoRequest;
import com.hmp.sales.feature.info.service.CompanyInfoService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST Controller cho Admin xem và cập nhật thông tin doanh nghiệp.
 */
@RestController
@RequestMapping("/api/v1/admin/info")
public class AdminInfoController {

    private final CompanyInfoService companyInfoService;

    /**
     * Khởi tạo controller với dịch vụ thông tin doanh nghiệp.
     *
     * @param companyInfoService service thông tin doanh nghiệp
     */
    public AdminInfoController(CompanyInfoService companyInfoService) {
        this.companyInfoService = companyInfoService;
    }

    /**
     * Liệt kê toàn bộ thông tin doanh nghiệp cho Admin.
     *
     * @return danh sách thông tin doanh nghiệp
     */
    @GetMapping
    public ResponseEntity<ApiSuccessResponse<List<CompanyInfoResponse>>> listInfo() {
        return ResponseEntity.ok(ApiSuccessResponse.success(companyInfoService.listAll()));
    }

    /**
     * Cập nhật một mục thông tin doanh nghiệp theo id.
     *
     * @param id             mã mục thông tin
     * @param request        payload chứa giá trị mới
     * @param authentication thông tin xác thực của Admin
     * @return mục thông tin sau khi cập nhật
     */
    @PutMapping("/{id}")
    public ResponseEntity<ApiSuccessResponse<CompanyInfoResponse>> updateInfo(
            @PathVariable Long id,
            @Valid @RequestBody UpdateCompanyInfoRequest request,
            Authentication authentication) {
        Long actorId = SecurityUtils.extractUserId(authentication);
        return ResponseEntity.ok(ApiSuccessResponse.success(
                companyInfoService.updateInfo(actorId, id, request.value(), request.description())));
    }
}
