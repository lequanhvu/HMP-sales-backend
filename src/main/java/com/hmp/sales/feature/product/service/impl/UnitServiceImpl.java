package com.hmp.sales.feature.product.service.impl;

import com.hmp.sales.common.exception.BusinessRuleException;
import com.hmp.sales.common.exception.ResourceNotFoundException;
import com.hmp.sales.common.util.AuditValueUtils;
import com.hmp.sales.common.util.SecurityUtils;
import com.hmp.sales.common.util.VietnameseStringUtils;
import com.hmp.sales.feature.product.dto.UnitRequest;
import com.hmp.sales.feature.product.dto.UnitResponse;
import com.hmp.sales.feature.product.entity.Unit;
import com.hmp.sales.feature.product.entity.UnitStatus;
import com.hmp.sales.feature.product.repository.UnitRepository;
import com.hmp.sales.feature.product.service.UnitService;
import com.hmp.sales.feature.systemlog.event.SystemAuditEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Triển khai nghiệp vụ quản lý đơn vị tính bán hàng (Unit) cho Admin.
 */
@Slf4j
@Service
public class UnitServiceImpl implements UnitService {

    private final UnitRepository unitRepository;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * Khởi tạo UnitServiceImpl với repository đơn vị tính và publisher phát sự kiện kiểm toán.
     *
     * @param unitRepository repository quản lý đơn vị tính
     * @param eventPublisher publisher phát sự kiện kiểm toán hệ thống
     */
    @Autowired
    public UnitServiceImpl(UnitRepository unitRepository,
                           @Autowired(required = false) ApplicationEventPublisher eventPublisher) {
        this.unitRepository = unitRepository;
        this.eventPublisher = eventPublisher;
    }

    private void publishAuditEvent(SystemAuditEvent event) {
        if (eventPublisher != null) {
            eventPublisher.publishEvent(event);
        }
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public Page<UnitResponse> searchUnits(String keyword, String status, int page, int size) {
        UnitStatus unitStatus = parseStatus(status);
        var pageable = PageRequest.of(page, size, Sort.by("unitName").ascending());
        String normalizedKeyword = VietnameseStringUtils.toUnaccentLowerCase(keyword);
        if (normalizedKeyword == null) {
            normalizedKeyword = "";
        }
        return unitRepository.searchUnits(normalizedKeyword, unitStatus, pageable)
                .map(UnitResponse::fromEntity);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public UnitResponse getUnitById(Long unitId) {
        return UnitResponse.fromEntity(findActiveUnit(unitId));
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public UnitResponse createUnit(UnitRequest request) {
        if (unitRepository.existsByUnitNameAndIsDeletedFalse(request.unitName())) {
            throw new BusinessRuleException("Tên đơn vị tính '" + request.unitName() + "' đã tồn tại.");
        }
        Unit unit = Unit.builder().unitName(request.unitName()).build();
        unit = unitRepository.save(unit);
        log.info("[UnitService] Tạo đơn vị tính: {} (ID={})", unit.getUnitName(), unit.getId());
        Long actorId = SecurityUtils.extractCurrentUserId();
        publishAuditEvent(SystemAuditEvent.withChange(actorId, "UNIT_CREATED", "UNIT", unit.getId(),
                "Tạo đơn vị tính: " + unit.getUnitName(),
                null,
                AuditValueUtils.toJson(Map.of("unitName", unit.getUnitName(), "status", unit.getStatus().name()))));
        return UnitResponse.fromEntity(unit);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public UnitResponse updateUnit(Long unitId, UnitRequest request) {
        Unit unit = findActiveUnit(unitId);
        String oldName = unit.getUnitName();
        if (unitRepository.existsByUnitNameAndIsDeletedFalseAndIdNot(request.unitName(), unitId)) {
            throw new BusinessRuleException("Tên đơn vị tính '" + request.unitName() + "' đã tồn tại.");
        }
        unit.setUnitName(request.unitName());
        Unit saved = unitRepository.save(unit);
        Long actorId = SecurityUtils.extractCurrentUserId();
        publishAuditEvent(SystemAuditEvent.withChange(actorId, "UNIT_UPDATED", "UNIT", unitId,
                "Cập nhật đơn vị tính: " + saved.getUnitName(),
                AuditValueUtils.toJson(Map.of("unitName", oldName)),
                AuditValueUtils.toJson(Map.of("unitName", saved.getUnitName()))));
        return UnitResponse.fromEntity(saved);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public UnitResponse lockUnit(Long unitId) {
        Unit unit = findActiveUnit(unitId);
        if (unitRepository.hasActivePrices(unitId)) {
            throw new BusinessRuleException("Không thể khóa đơn vị tính vì còn bảng giá sản phẩm đang liên kết.");
        }
        unit.setStatus(UnitStatus.LOCKED);
        Unit saved = unitRepository.save(unit);
        Long actorId = SecurityUtils.extractCurrentUserId();
        publishAuditEvent(SystemAuditEvent.withChange(actorId, "UNIT_LOCKED", "UNIT", unitId,
                "Khóa đơn vị tính: " + saved.getUnitName(),
                AuditValueUtils.toJson(Map.of("status", "ACTIVE")),
                AuditValueUtils.toJson(Map.of("status", "LOCKED"))));
        return UnitResponse.fromEntity(saved);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public UnitResponse unlockUnit(Long unitId) {
        Unit unit = findActiveUnit(unitId);
        unit.setStatus(UnitStatus.ACTIVE);
        Unit saved = unitRepository.save(unit);
        Long actorId = SecurityUtils.extractCurrentUserId();
        publishAuditEvent(SystemAuditEvent.withChange(actorId, "UNIT_UNLOCKED", "UNIT", unitId,
                "Mở khóa đơn vị tính: " + saved.getUnitName(),
                AuditValueUtils.toJson(Map.of("status", "LOCKED")),
                AuditValueUtils.toJson(Map.of("status", "ACTIVE"))));
        return UnitResponse.fromEntity(saved);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public void deleteUnit(Long unitId) {
        Unit unit = findActiveUnit(unitId);
        if (unitRepository.hasActivePrices(unitId)) {
            throw new BusinessRuleException("Không thể xóa đơn vị tính vì còn bảng giá sản phẩm đang liên kết.");
        }
        String originalName = unit.getUnitName();
        String oldStatus = unit.getStatus() != null ? unit.getStatus().name() : "ACTIVE";
        unit.setUnitName(MasterDataUtils.appendDeletedUuid(originalName, 50));
        unit.setIsDeleted(true);
        unitRepository.save(unit);
        Long actorId = SecurityUtils.extractCurrentUserId();
        publishAuditEvent(SystemAuditEvent.withChange(actorId, "UNIT_DELETED", "UNIT", unitId,
                "Xóa mềm đơn vị tính: " + originalName,
                AuditValueUtils.toJson(Map.of("unitName", originalName, "status", oldStatus)),
                null));
        log.info("[UnitService] Xóa mềm đơn vị tính ID={}", unitId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public List<UnitResponse> getActiveUnits() {
        return unitRepository.findByStatusAndIsDeletedFalseOrderByUnitNameAsc(UnitStatus.ACTIVE)
                .stream().map(UnitResponse::fromEntity).collect(Collectors.toList());
    }

    private Unit findActiveUnit(Long unitId) {
        return unitRepository.findByIdAndIsDeletedFalse(unitId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn vị tính ID: " + unitId));
    }

    private UnitStatus parseStatus(String status) {
        if (status == null || status.isBlank()) return null;
        try { return UnitStatus.valueOf(status.toUpperCase()); }
        catch (IllegalArgumentException e) { return null; }
    }
}
