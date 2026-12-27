package com.hmp.sales.feature.info.service.impl;

import com.hmp.sales.common.exception.BusinessRuleException;
import com.hmp.sales.common.exception.ResourceNotFoundException;
import com.hmp.sales.common.util.AuditValueUtils;
import com.hmp.sales.feature.info.dto.CompanyInfoResponse;
import com.hmp.sales.feature.info.entity.CompanyInfo;
import com.hmp.sales.feature.info.repository.CompanyInfoRepository;
import com.hmp.sales.feature.info.service.CompanyInfoService;
import com.hmp.sales.feature.systemlog.event.SystemAuditEvent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * Triển khai dịch vụ quản lý thông tin doanh nghiệp.
 */
@Service
public class CompanyInfoServiceImpl implements CompanyInfoService {

    private final CompanyInfoRepository companyInfoRepository;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * Khởi tạo service với repository và event publisher.
     *
     * @param companyInfoRepository repository bảng {@code company_info}
     * @param eventPublisher        publisher phát sự kiện kiểm toán hệ thống
     */
    @Autowired
    public CompanyInfoServiceImpl(
            CompanyInfoRepository companyInfoRepository,
            @Autowired(required = false) ApplicationEventPublisher eventPublisher) {
        this.companyInfoRepository = companyInfoRepository;
        this.eventPublisher = eventPublisher;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public List<CompanyInfoResponse> listAll() {
        return companyInfoRepository.findAllByOrderByIdAsc().stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public CompanyInfoResponse updateInfo(Long actorId, Long id, String value, String description) {
        CompanyInfo info = companyInfoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Thông tin doanh nghiệp", id));

        String newValue = value == null ? "" : value.trim();
        if (newValue.isEmpty()) {
            throw new BusinessRuleException("Giá trị thông tin không được để trống");
        }

        String oldValue = info.getValue();
        String oldDescription = info.getDescription();
        info.setValue(newValue);
        if (description != null) {
            info.setDescription(description.trim());
        }

        CompanyInfo saved = companyInfoRepository.save(info);

        if (eventPublisher != null) {
            eventPublisher.publishEvent(SystemAuditEvent.withChange(
                    actorId,
                    "COMPANY_INFO_UPDATED",
                    "COMPANY_INFO",
                    saved.getId(),
                    "Cập nhật thông tin doanh nghiệp: " + saved.getName(),
                    AuditValueUtils.toJson(Map.of(
                            "name", saved.getName(),
                            "value", oldValue == null ? "" : oldValue,
                            "description", oldDescription == null ? "" : oldDescription)),
                    AuditValueUtils.toJson(Map.of(
                            "name", saved.getName(),
                            "value", saved.getValue(),
                            "description", saved.getDescription() == null ? "" : saved.getDescription()))));
        }

        return toResponse(saved);
    }

    private CompanyInfoResponse toResponse(CompanyInfo info) {
        return new CompanyInfoResponse(
                info.getId(),
                info.getName(),
                info.getDescription(),
                info.getUpdateDate(),
                info.getValue());
    }
}
