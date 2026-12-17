package com.hmp.sales.feature.user.service.impl;

import com.hmp.sales.common.exception.ResourceNotFoundException;
import com.hmp.sales.common.util.AuditValueUtils;
import com.hmp.sales.feature.systemlog.event.SystemAuditEvent;
import com.hmp.sales.feature.user.dto.AddressAuditSnapshot;
import com.hmp.sales.feature.user.dto.AddressRequest;
import com.hmp.sales.feature.user.dto.AddressResponse;
import com.hmp.sales.feature.user.entity.AddressStatus;
import com.hmp.sales.feature.user.entity.CustomerAddress;
import com.hmp.sales.feature.user.entity.User;
import com.hmp.sales.feature.user.repository.CustomerAddressRepository;
import com.hmp.sales.feature.user.repository.UserRepository;
import com.hmp.sales.feature.user.service.CustomerAddressService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Triển khai dịch vụ quản lý sổ địa chỉ giao nhận hàng của khách hàng (CustomerAddressService).
 */
@Slf4j
@Service
public class CustomerAddressServiceImpl implements CustomerAddressService {

    private final CustomerAddressRepository customerAddressRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * Khởi tạo CustomerAddressServiceImpl với các phụ thuộc cần thiết.
     *
     * @param customerAddressRepository repository địa chỉ khách hàng
     * @param userRepository            repository người dùng
     * @param eventPublisher            publisher phát sự kiện nhật ký hệ thống
     */
    @Autowired
    public CustomerAddressServiceImpl(CustomerAddressRepository customerAddressRepository,
                                      UserRepository userRepository,
                                      @Autowired(required = false) ApplicationEventPublisher eventPublisher) {
        this.customerAddressRepository = customerAddressRepository;
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
    }

    /**
     * Constructor tương thích cho unit test không truyền eventPublisher.
     */
    public CustomerAddressServiceImpl(CustomerAddressRepository customerAddressRepository,
                                      UserRepository userRepository) {
        this(customerAddressRepository, userRepository, null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AddressResponse> getAddresses(Long userId) {
        return customerAddressRepository
                .findByCustomerIdAndIsDeletedFalseOrderByIsDefaultDescCreatedAtDesc(userId)
                .stream()
                .map(AddressResponse::fromEntity)
                .toList();
    }

    @Override
    @Transactional
    public AddressResponse createAddress(Long userId, AddressRequest request) {
        User user = findActiveUser(userId);

        long activeCount = customerAddressRepository.countByCustomerIdAndIsDeletedFalse(userId);
        boolean shouldBeDefault = Boolean.TRUE.equals(request.isDefault()) || activeCount == 0;

        if (shouldBeDefault) {
            customerAddressRepository.resetDefaultAddress(userId);
        }

        CustomerAddress address = CustomerAddress.builder()
                .customer(user)
                .addressLine(request.address().trim())
                .province(request.province() != null && !request.province().isBlank() ? request.province().trim() : null)
                .district(request.district() != null && !request.district().isBlank() ? request.district().trim() : null)
                .ward(request.ward() != null && !request.ward().isBlank() ? request.ward().trim() : null)
                .latitude(request.latitude())
                .longitude(request.longitude())
                .isDefault(shouldBeDefault)
                .status(AddressStatus.ACTIVE)
                .isDeleted(false)
                .build();

        CustomerAddress saved = customerAddressRepository.save(address);
        if (eventPublisher != null) {
            eventPublisher.publishEvent(SystemAuditEvent.withChange(
                    userId, "ADDRESS_CREATED", "ADDRESS", saved.getId(),
                    "Thêm địa chỉ giao nhận hàng mới",
                    null,
                    AuditValueUtils.toJson(AddressAuditSnapshot.fromEntity(saved))));
        }
        log.info("[CustomerAddressService] Đã thêm địa chỉ ID: {} cho khách hàng ID: {}", saved.getId(), userId);
        return AddressResponse.fromEntity(saved);
    }

    @Override
    @Transactional
    public AddressResponse updateAddress(Long userId, Long addressId, AddressRequest request) {
        CustomerAddress address = findAddress(addressId, userId);
        AddressAuditSnapshot oldSnapshot = AddressAuditSnapshot.fromEntity(address);

        if (Boolean.TRUE.equals(request.isDefault())) {
            customerAddressRepository.resetDefaultAddress(userId);
            address.setIsDefault(true);
        } else if (Boolean.FALSE.equals(request.isDefault()) && Boolean.TRUE.equals(address.getIsDefault())) {
            address.setIsDefault(false);
        }

        if (request.address() != null && !request.address().isBlank()) {
            address.setAddressLine(request.address().trim());
        }
        if (request.province() != null) {
            address.setProvince(request.province().isBlank() ? null : request.province().trim());
        }
        if (request.district() != null) {
            address.setDistrict(request.district().isBlank() ? null : request.district().trim());
        }
        if (request.ward() != null) {
            address.setWard(request.ward().isBlank() ? null : request.ward().trim());
        }
        if (request.latitude() != null) {
            address.setLatitude(request.latitude());
        }
        if (request.longitude() != null) {
            address.setLongitude(request.longitude());
        }

        CustomerAddress saved = customerAddressRepository.save(address);
        if (eventPublisher != null) {
            eventPublisher.publishEvent(SystemAuditEvent.withChange(
                    userId, "ADDRESS_UPDATED", "ADDRESS", saved.getId(),
                    "Cập nhật địa chỉ giao nhận hàng #" + saved.getId(),
                    AuditValueUtils.toJson(oldSnapshot),
                    AuditValueUtils.toJson(AddressAuditSnapshot.fromEntity(saved))));
        }
        log.info("[CustomerAddressService] Đã cập nhật địa chỉ ID: {} cho khách hàng ID: {}", saved.getId(), userId);
        return AddressResponse.fromEntity(saved);
    }

    @Override
    @Transactional
    public void deleteAddress(Long userId, Long addressId) {
        CustomerAddress address = findAddress(addressId, userId);
        AddressAuditSnapshot oldSnapshot = AddressAuditSnapshot.fromEntity(address);

        boolean wasDefault = Boolean.TRUE.equals(address.getIsDefault());

        address.setIsDeleted(true);
        address.setStatus(AddressStatus.INACTIVE);
        address.setIsDefault(false);
        customerAddressRepository.save(address);

        if (eventPublisher != null) {
            eventPublisher.publishEvent(SystemAuditEvent.withChange(
                    userId, "ADDRESS_DELETED", "ADDRESS", addressId,
                    "Xóa mềm địa chỉ giao nhận hàng #" + addressId,
                    AuditValueUtils.toJson(oldSnapshot),
                    null));
        }

        if (wasDefault) {
            customerAddressRepository.findFirstByCustomerIdAndIsDeletedFalseOrderByCreatedAtDesc(userId)
                    .ifPresent(nextDefault -> {
                        nextDefault.setIsDefault(true);
                        customerAddressRepository.save(nextDefault);
                        log.info("[CustomerAddressService] Đã tự động chọn địa chỉ ID: {} làm mặc định mới cho khách hàng ID: {}",
                                nextDefault.getId(), userId);
                    });
        }

        log.info("[CustomerAddressService] Đã xóa mềm địa chỉ ID: {} của khách hàng ID: {}", addressId, userId);
    }

    private User findActiveUser(Long userId) {
        if (userId == null) {
            throw new ResourceNotFoundException("Không tìm thấy người dùng");
        }
        return userRepository.findById(userId)
                .filter(u -> !Boolean.TRUE.equals(u.getIsDeleted()))
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng ID: " + userId));
    }

    private CustomerAddress findAddress(Long addressId, Long userId) {
        if (addressId == null || userId == null) {
            throw new ResourceNotFoundException("Không tìm thấy địa chỉ");
        }
        return customerAddressRepository.findByIdAndCustomerIdAndIsDeletedFalse(addressId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy địa chỉ ID: " + addressId));
    }
}

