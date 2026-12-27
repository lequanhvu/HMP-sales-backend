package com.hmp.sales.feature.info.controller;

import com.hmp.sales.common.response.ApiSuccessResponse;
import com.hmp.sales.feature.info.dto.CompanyInfoResponse;
import com.hmp.sales.feature.info.service.CompanyInfoService;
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

    private final CompanyInfoService companyInfoService;

    /**
     * Khởi tạo controller với dịch vụ thông tin doanh nghiệp.
     *
     * @param companyInfoService service thông tin doanh nghiệp
     */
    public PublicInfoController(CompanyInfoService companyInfoService) {
        this.companyInfoService = companyInfoService;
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
}
