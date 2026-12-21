package com.hmp.sales.feature.debt.service.impl;

import com.hmp.sales.common.exception.BusinessRuleException;
import com.hmp.sales.common.exception.InvalidOrderStateException;
import com.hmp.sales.common.exception.ResourceNotFoundException;
import com.hmp.sales.common.exception.UnauthorizedOperationException;
import com.hmp.sales.common.response.PageResponse;
import com.hmp.sales.common.util.AuditValueUtils;
import com.hmp.sales.common.util.DateUtils;
import com.hmp.sales.feature.debt.dto.CreateDebtRequest;
import com.hmp.sales.feature.debt.dto.DebtAuditSnapshot;
import com.hmp.sales.feature.debt.dto.DebtDetailResponse;
import com.hmp.sales.feature.debt.dto.DebtPaymentResponse;
import com.hmp.sales.feature.debt.dto.DebtStatsResponse;
import com.hmp.sales.feature.debt.dto.DebtSummaryResponse;
import com.hmp.sales.feature.debt.dto.RecordDebtPaymentRequest;
import com.hmp.sales.feature.debt.dto.UpdateDebtPaymentRequest;
import com.hmp.sales.feature.debt.entity.CustomerDebt;
import com.hmp.sales.feature.debt.entity.DebtPayment;
import com.hmp.sales.feature.debt.repository.CustomerDebtRepository;
import com.hmp.sales.feature.debt.repository.CustomerDebtSpecification;
import com.hmp.sales.feature.debt.repository.DebtPaymentRepository;
import com.hmp.sales.feature.debt.service.DebtService;
import com.hmp.sales.feature.file.dto.FileUploadResponse;
import com.hmp.sales.feature.file.service.FileStorageService;
import com.hmp.sales.feature.order.entity.Order;
import com.hmp.sales.feature.order.entity.OrderStatus;
import com.hmp.sales.feature.order.repository.OrderRepository;
import com.hmp.sales.feature.systemlog.event.SystemAuditEvent;
import com.hmp.sales.feature.user.entity.User;
import com.hmp.sales.feature.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Triển khai nghiệp vụ quản lý công nợ khách hàng và lịch sử thanh toán.
 */
@Service
public class DebtServiceImpl implements DebtService {

    private static final String DEBT_IMAGE_FOLDER = "debts";

    private final CustomerDebtRepository customerDebtRepository;
    private final DebtPaymentRepository debtPaymentRepository;
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final FileStorageService fileStorageService;

    /**
     * Khởi tạo DebtServiceImpl với đầy đủ các dependency.
     *
     * @param customerDebtRepository repository công nợ
     * @param debtPaymentRepository  repository lịch sử thanh toán
     * @param orderRepository        repository đơn hàng
     * @param userRepository         repository người dùng
     * @param eventPublisher         publisher phát sự kiện kiểm toán hệ thống
     * @param fileStorageService     service lưu trữ ảnh Cloudflare R2 (tùy chọn)
     */
    @Autowired
    public DebtServiceImpl(
            CustomerDebtRepository customerDebtRepository,
            DebtPaymentRepository debtPaymentRepository,
            OrderRepository orderRepository,
            UserRepository userRepository,
            @Autowired(required = false) ApplicationEventPublisher eventPublisher,
            @Autowired(required = false) FileStorageService fileStorageService) {
        this.customerDebtRepository = customerDebtRepository;
        this.debtPaymentRepository = debtPaymentRepository;
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
        this.fileStorageService = fileStorageService;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public DebtDetailResponse createDebt(Long staffId, CreateDebtRequest request) {
        Order order = orderRepository.findByIdAndIsDeletedFalse(request.orderId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng ID: " + request.orderId()));

        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw new InvalidOrderStateException("Không thể tạo công nợ cho đơn hàng đã bị hủy.");
        }
        if (customerDebtRepository.existsByOrderIdAndIsDeletedFalse(order.getId())) {
            throw new InvalidOrderStateException("Đơn hàng #" + order.getId() + " đã có bản ghi công nợ.");
        }

        Long originalAmount = request.originalAmount() != null ? request.originalAmount() : order.getTotalAmount();
        if (originalAmount == null || originalAmount <= 0L) {
            throw new BusinessRuleException("Không thể tạo công nợ cho đơn hàng chưa được tính giá hợp lệ.");
        }

        long initialPaid = request.paidAmount() != null ? request.paidAmount() : 0L;
        if (initialPaid < 0L) {
            throw new BusinessRuleException("Số tiền đã thanh toán ban đầu không được âm.");
        }
        if (initialPaid > originalAmount) {
            throw new BusinessRuleException("Số tiền đã thanh toán ban đầu không được vượt quá số tiền nợ gốc.");
        }

        User staff = userRepository.findById(staffId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thông tin nhân viên ID: " + staffId));

        long remaining = originalAmount - initialPaid;
        boolean completed = remaining == 0L;
        Instant now = Instant.now();

        CustomerDebt debt = CustomerDebt.builder()
                .order(order)
                .customer(order.getCustomer())
                .originalAmount(originalAmount)
                .paidAmount(initialPaid)
                .remainingAmount(remaining)
                .isCompleted(completed)
                .createdBy(staff)
                .createdAt(now)
                .updatedAt(now)
                .completeAt(completed ? now : null)
                .isDeleted(false)
                .build();

        CustomerDebt savedDebt = customerDebtRepository.save(debt);

        String resolvedEvidence = null;
        if (initialPaid > 0L) {
            resolvedEvidence = resolveEvidenceUrl(request.allUploadedFiles(), request.imageEvidence());
            DebtPayment initialPayment = DebtPayment.builder()
                    .debt(savedDebt)
                    .amount(initialPaid)
                    .paymentDate(now)
                    .paymentMethod(request.paymentMethod())
                    .note(trimToNull(request.note()))
                    .imageEvidence(resolvedEvidence)
                    .createdBy(staff)
                    .isDeleted(false)
                    .build();
            debtPaymentRepository.save(initialPayment);
        }

        if (eventPublisher != null) {
            DebtAuditSnapshot newSnapshot = DebtAuditSnapshot.fromEntity(
                    savedDebt,
                    initialPaid > 0L ? initialPaid : null,
                    initialPaid > 0L && request.paymentMethod() != null ? request.paymentMethod().name() : null,
                    trimToNull(request.note()),
                    resolvedEvidence
            );
            eventPublisher.publishEvent(SystemAuditEvent.withChange(
                    staffId, "DEBT_CREATED", "DEBT", savedDebt.getId(),
                    "Khởi tạo công nợ cho đơn hàng #" + order.getId()
                            + " (Nợ gốc: " + originalAmount + ", Đã trả: " + initialPaid + ")",
                    null,
                    AuditValueUtils.toJson(newSnapshot)));
        }

        return buildDebtDetailResponse(savedDebt);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public PageResponse<DebtSummaryResponse> getManagerDebts(
            String keyword,
            Long orderId,
            Boolean isCompleted,
            LocalDate updatedFrom,
            LocalDate updatedTo,
            Pageable pageable
    ) {
        DateUtils.validateDateRange(updatedFrom, updatedTo);
        Specification<CustomerDebt> spec = CustomerDebtSpecification.forManager(
                keyword, orderId, isCompleted, updatedFrom, updatedTo);
        Page<CustomerDebt> page = customerDebtRepository.findAll(spec, pageable);
        return PageResponse.from(page.map(DebtSummaryResponse::fromEntity));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public DebtStatsResponse getManagerDebtStats(
            String keyword,
            Long orderId,
            Boolean isCompleted,
            LocalDate updatedFrom,
            LocalDate updatedTo
    ) {
        DateUtils.validateDateRange(updatedFrom, updatedTo);
        Specification<CustomerDebt> spec = CustomerDebtSpecification.forManager(
                keyword, orderId, isCompleted, updatedFrom, updatedTo);
        return customerDebtRepository.computeStats(spec);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public DebtDetailResponse getManagerDebtDetail(Long debtId) {
        CustomerDebt debt = customerDebtRepository.findByIdAndIsDeletedFalse(debtId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy công nợ ID: " + debtId));
        return buildDebtDetailResponse(debt);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public DebtDetailResponse getManagerDebtByOrderId(Long orderId) {
        CustomerDebt debt = customerDebtRepository.findByOrderIdAndIsDeletedFalse(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Đơn hàng #" + orderId + " chưa có bản ghi công nợ."));
        return buildDebtDetailResponse(debt);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public DebtDetailResponse recordPayment(Long staffId, Long debtId, RecordDebtPaymentRequest request) {
        CustomerDebt debt = customerDebtRepository.findByIdAndIsDeletedFalse(debtId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy công nợ ID: " + debtId));

        if (Boolean.TRUE.equals(debt.getIsCompleted())) {
            throw new InvalidOrderStateException("Công nợ #" + debtId + " đã được tất toán hoàn toàn.");
        }

        long amount = request.amount();
        if (amount <= 0L) {
            throw new BusinessRuleException("Số tiền thanh toán phải lớn hơn 0.");
        }
        if (amount > debt.getRemainingAmount()) {
            throw new BusinessRuleException(
                    "Số tiền thanh toán (" + amount + ") vượt quá số nợ còn lại (" + debt.getRemainingAmount() + ").");
        }

        User staff = userRepository.findById(staffId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thông tin nhân viên ID: " + staffId));

        DebtAuditSnapshot oldSnapshot = DebtAuditSnapshot.fromEntity(debt);
        String resolvedEvidence = resolveEvidenceUrl(request.allUploadedFiles(), request.imageEvidence());
        Instant now = Instant.now();

        DebtPayment payment = DebtPayment.builder()
                .debt(debt)
                .amount(amount)
                .paymentDate(now)
                .paymentMethod(request.paymentMethod())
                .note(trimToNull(request.note()))
                .imageEvidence(resolvedEvidence)
                .createdBy(staff)
                .isDeleted(false)
                .build();
        debtPaymentRepository.save(payment);

        long updatedPaid = debt.getPaidAmount() + amount;
        long updatedRemaining = debt.getOriginalAmount() - updatedPaid;
        debt.setPaidAmount(updatedPaid);
        debt.setRemainingAmount(updatedRemaining);
        debt.setUpdatedAt(now);

        if (updatedRemaining == 0L) {
            debt.setIsCompleted(true);
            debt.setCompleteAt(now);
        }

        CustomerDebt savedDebt = customerDebtRepository.save(debt);

        if (eventPublisher != null) {
            DebtAuditSnapshot newSnapshot = DebtAuditSnapshot.fromEntity(
                    savedDebt,
                    amount,
                    request.paymentMethod() != null ? request.paymentMethod().name() : null,
                    trimToNull(request.note()),
                    resolvedEvidence
            );
            eventPublisher.publishEvent(SystemAuditEvent.withChange(
                    staffId, "DEBT_PAYMENT_RECORDED", "DEBT", savedDebt.getId(),
                    "Ghi nhận thanh toán " + amount + " VNĐ cho công nợ #" + savedDebt.getId()
                            + " (Còn lại: " + updatedRemaining + " VNĐ)",
                    AuditValueUtils.toJson(oldSnapshot),
                    AuditValueUtils.toJson(newSnapshot)));
        }

        return buildDebtDetailResponse(savedDebt);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public DebtDetailResponse updatePayment(Long staffId, Long debtId, Long paymentId, UpdateDebtPaymentRequest request) {
        CustomerDebt debt = customerDebtRepository.findByIdAndIsDeletedFalse(debtId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy công nợ ID: " + debtId));

        DebtPayment payment = debtPaymentRepository.findByIdAndDebtIdAndIsDeletedFalse(paymentId, debtId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy giao dịch thanh toán ID: " + paymentId + " thuộc công nợ #" + debtId));

        long newAmount = request.amount();
        if (newAmount <= 0L) {
            throw new BusinessRuleException("Số tiền thanh toán phải lớn hơn 0.");
        }

        long oldAmount = payment.getAmount() != null ? payment.getAmount() : 0L;
        long currentPaid = debt.getPaidAmount() != null ? debt.getPaidAmount() : 0L;
        long updatedPaid = currentPaid - oldAmount + newAmount;

        if (updatedPaid < 0L) {
            throw new BusinessRuleException("Tổng số tiền đã thanh toán sau điều chỉnh không hợp lệ.");
        }
        if (updatedPaid > debt.getOriginalAmount()) {
            throw new BusinessRuleException(
                    "Tổng số tiền đã thanh toán (" + updatedPaid + ") vượt quá số tiền nợ gốc (" + debt.getOriginalAmount() + ").");
        }

        DebtAuditSnapshot oldSnapshot = DebtAuditSnapshot.fromEntity(
                debt,
                oldAmount,
                payment.getPaymentMethod() != null ? payment.getPaymentMethod().name() : null,
                payment.getNote(),
                payment.getImageEvidence()
        );

        payment.setAmount(newAmount);
        if (request.paymentMethod() != null) {
            payment.setPaymentMethod(request.paymentMethod());
        }
        if (request.note() != null) {
            payment.setNote(trimToNull(request.note()));
        }

        List<MultipartFile> uploadedFiles = request.allUploadedFiles();
        if (!uploadedFiles.isEmpty() || request.imageEvidence() != null) {
            String resolvedEvidence = resolveEvidenceUrl(uploadedFiles, request.imageEvidence());
            if (resolvedEvidence != null) {
                payment.setImageEvidence(resolvedEvidence);
            }
        }
        debtPaymentRepository.save(payment);

        Instant now = Instant.now();
        long updatedRemaining = debt.getOriginalAmount() - updatedPaid;
        boolean completed = updatedRemaining == 0L;

        debt.setPaidAmount(updatedPaid);
        debt.setRemainingAmount(updatedRemaining);
        debt.setIsCompleted(completed);
        debt.setCompleteAt(completed ? (debt.getCompleteAt() != null ? debt.getCompleteAt() : now) : null);
        debt.setUpdatedAt(now);

        CustomerDebt savedDebt = customerDebtRepository.save(debt);

        if (eventPublisher != null) {
            DebtAuditSnapshot newSnapshot = DebtAuditSnapshot.fromEntity(
                    savedDebt,
                    payment.getAmount(),
                    payment.getPaymentMethod() != null ? payment.getPaymentMethod().name() : null,
                    payment.getNote(),
                    payment.getImageEvidence()
            );
            eventPublisher.publishEvent(SystemAuditEvent.withChange(
                    staffId, "DEBT_PAYMENT_UPDATED", "DEBT", savedDebt.getId(),
                    "Chỉnh sửa giao dịch thanh toán #" + payment.getId() + " của công nợ #" + savedDebt.getId()
                            + " (" + oldAmount + " → " + newAmount + " VNĐ, Còn lại: " + updatedRemaining + " VNĐ)",
                    AuditValueUtils.toJson(oldSnapshot),
                    AuditValueUtils.toJson(newSnapshot)));
        }

        return buildDebtDetailResponse(savedDebt);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public PageResponse<DebtSummaryResponse> getMyDebts(Long customerId, Boolean isCompleted, Pageable pageable) {
        return getMyDebts(customerId, null, isCompleted, null, null, pageable);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public PageResponse<DebtSummaryResponse> getMyDebts(
            Long customerId,
            Long orderId,
            Boolean isCompleted,
            LocalDate updatedFrom,
            LocalDate updatedTo,
            Pageable pageable
    ) {
        DateUtils.validateDateRange(updatedFrom, updatedTo);
        Specification<CustomerDebt> spec = CustomerDebtSpecification.forCustomer(
                customerId, orderId, isCompleted, updatedFrom, updatedTo);
        Page<CustomerDebt> page = customerDebtRepository.findAll(spec, pageable);
        return PageResponse.from(page.map(DebtSummaryResponse::fromEntity));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public DebtStatsResponse getMyDebtStats(
            Long customerId,
            Long orderId,
            Boolean isCompleted,
            LocalDate updatedFrom,
            LocalDate updatedTo
    ) {
        DateUtils.validateDateRange(updatedFrom, updatedTo);
        Specification<CustomerDebt> spec = CustomerDebtSpecification.forCustomer(
                customerId, orderId, isCompleted, updatedFrom, updatedTo);
        return customerDebtRepository.computeStats(spec);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public DebtDetailResponse getMyDebtDetail(Long customerId, Long debtId) {
        CustomerDebt debt = customerDebtRepository.findByIdAndIsDeletedFalse(debtId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy công nợ ID: " + debtId));

        if (debt.getCustomer() == null || !debt.getCustomer().getId().equals(customerId)) {
            throw new UnauthorizedOperationException("Bạn không có quyền xem thông tin công nợ này.");
        }
        return buildDebtDetailResponse(debt);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public DebtDetailResponse getMyDebtByOrderId(Long customerId, Long orderId) {
        CustomerDebt debt = customerDebtRepository.findByOrderIdAndIsDeletedFalse(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Đơn hàng #" + orderId + " chưa có bản ghi công nợ."));

        if (debt.getCustomer() == null || !debt.getCustomer().getId().equals(customerId)) {
            throw new UnauthorizedOperationException("Bạn không có quyền xem thông tin công nợ của đơn hàng này.");
        }
        return buildDebtDetailResponse(debt);
    }

    private DebtDetailResponse buildDebtDetailResponse(CustomerDebt debt) {
        List<DebtPaymentResponse> payments = debtPaymentRepository
                .findByDebtIdAndIsDeletedFalseOrderByPaymentDateDescIdDesc(debt.getId())
                .stream()
                .map(DebtPaymentResponse::fromEntity)
                .toList();
        return DebtDetailResponse.fromEntity(debt, payments);
    }

    private String resolveEvidenceUrl(List<MultipartFile> uploadedFiles, String fallbackUrl) {
        if (uploadedFiles != null && !uploadedFiles.isEmpty()) {
            if (uploadedFiles.size() > 1) {
                throw new BusinessRuleException("Mỗi lần thanh toán chỉ được tải lên tối đa 1 ảnh chứng từ.");
            }
            if (fileStorageService == null) {
                throw new BusinessRuleException("Dịch vụ lưu trữ tệp chưa sẵn sàng để xử lý ảnh chứng từ.");
            }
            FileUploadResponse uploaded = fileStorageService.uploadImage(uploadedFiles.get(0), DEBT_IMAGE_FOLDER);
            return uploaded.fileUrl();
        }
        return trimToNull(fallbackUrl);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
