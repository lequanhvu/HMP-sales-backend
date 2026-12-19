package com.hmp.sales.feature.debt.service;

import com.hmp.sales.common.exception.BusinessRuleException;
import com.hmp.sales.common.exception.InvalidOrderStateException;
import com.hmp.sales.common.exception.ResourceNotFoundException;
import com.hmp.sales.common.exception.UnauthorizedOperationException;
import com.hmp.sales.feature.debt.dto.CreateDebtRequest;
import com.hmp.sales.feature.debt.dto.DebtDetailResponse;
import com.hmp.sales.feature.debt.dto.RecordDebtPaymentRequest;
import com.hmp.sales.feature.debt.dto.UpdateDebtPaymentRequest;
import com.hmp.sales.feature.debt.entity.CustomerDebt;
import com.hmp.sales.feature.debt.entity.DebtPayment;
import com.hmp.sales.feature.debt.entity.PaymentMethod;
import com.hmp.sales.feature.debt.repository.CustomerDebtRepository;
import com.hmp.sales.feature.debt.repository.DebtPaymentRepository;
import com.hmp.sales.feature.debt.service.impl.DebtServiceImpl;
import com.hmp.sales.feature.file.dto.FileUploadResponse;
import com.hmp.sales.feature.file.service.FileStorageService;
import com.hmp.sales.feature.order.entity.Order;
import com.hmp.sales.feature.order.entity.OrderStatus;
import com.hmp.sales.feature.order.repository.OrderRepository;
import com.hmp.sales.feature.systemlog.event.SystemAuditEvent;
import com.hmp.sales.feature.user.entity.User;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import com.hmp.sales.feature.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("DebtServiceImpl Unit Tests")
class DebtServiceImplTest {

    @Mock
    private CustomerDebtRepository customerDebtRepository;

    @Mock
    private DebtPaymentRepository debtPaymentRepository;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private FileStorageService fileStorageService;

    private DebtServiceImpl debtService;

    private User staff;
    private User customer;
    private User otherCustomer;
    private Order order;
    private CustomerDebt debt;

    @BeforeEach
    void setUp() {
        debtService = new DebtServiceImpl(
                customerDebtRepository,
                debtPaymentRepository,
                orderRepository,
                userRepository,
                eventPublisher,
                fileStorageService
        );

        staff = User.builder().id(2L).fullName("Quản lý A").build();
        customer = User.builder().id(10L).fullName("Nguyễn Văn Khách").phone("0987654321").build();
        otherCustomer = User.builder().id(99L).fullName("Khách Khác").phone("0911111111").build();

        order = Order.builder()
                .id(10025L)
                .customer(customer)
                .status(OrderStatus.CONFIRMED)
                .totalAmount(5_000_000L)
                .isDeleted(false)
                .build();

        debt = CustomerDebt.builder()
                .id(1L)
                .order(order)
                .customer(customer)
                .originalAmount(5_000_000L)
                .paidAmount(1_000_000L)
                .remainingAmount(4_000_000L)
                .isCompleted(false)
                .createdAt(Instant.now())
                .isDeleted(false)
                .build();
    }

    @Test
    @DisplayName("createDebt - Khởi tạo thành công với paidAmount = 0")
    void createDebt_zeroPaid_success() {
        when(orderRepository.findByIdAndIsDeletedFalse(10025L)).thenReturn(Optional.of(order));
        when(customerDebtRepository.existsByOrderIdAndIsDeletedFalse(10025L)).thenReturn(false);
        when(userRepository.findById(2L)).thenReturn(Optional.of(staff));
        when(customerDebtRepository.save(any(CustomerDebt.class))).thenAnswer(inv -> {
            CustomerDebt d = inv.getArgument(0);
            d.setId(1L);
            return d;
        });
        when(debtPaymentRepository.findByDebtIdAndIsDeletedFalseOrderByPaymentDateDescIdDesc(1L)).thenReturn(List.of());

        CreateDebtRequest request = new CreateDebtRequest(10025L, null, 0L, null, null, null);
        DebtDetailResponse response = debtService.createDebt(2L, request);

        assertThat(response.originalAmount()).isEqualTo(5_000_000L);
        assertThat(response.paidAmount()).isEqualTo(0L);
        assertThat(response.remainingAmount()).isEqualTo(5_000_000L);
        assertThat(response.isCompleted()).isFalse();
        assertThat(response.completeAt()).isNull();
    }

    @Test
    @DisplayName("createDebt - Khởi tạo với paidAmount > 0 tự động tạo bản ghi thanh toán ban đầu")
    void createDebt_withInitialPaidAmount_createsPaymentHistory() {
        when(orderRepository.findByIdAndIsDeletedFalse(10025L)).thenReturn(Optional.of(order));
        when(customerDebtRepository.existsByOrderIdAndIsDeletedFalse(10025L)).thenReturn(false);
        when(userRepository.findById(2L)).thenReturn(Optional.of(staff));
        when(customerDebtRepository.save(any(CustomerDebt.class))).thenAnswer(inv -> {
            CustomerDebt d = inv.getArgument(0);
            d.setId(1L);
            return d;
        });
        when(debtPaymentRepository.findByDebtIdAndIsDeletedFalseOrderByPaymentDateDescIdDesc(1L)).thenReturn(List.of());

        CreateDebtRequest request = new CreateDebtRequest(
                10025L, 5_000_000L, 1_500_000L, PaymentMethod.BANK_TRANSFER, "Đặt cọc", null);
        DebtDetailResponse response = debtService.createDebt(2L, request);

        assertThat(response.paidAmount()).isEqualTo(1_500_000L);
        assertThat(response.remainingAmount()).isEqualTo(3_500_000L);
        assertThat(response.isCompleted()).isFalse();
        verify(debtPaymentRepository).save(any(DebtPayment.class));
    }

    @Test
    @DisplayName("createDebt - Khởi tạo paidAmount == originalAmount tự động đánh dấu đã tất toán")
    void createDebt_fullInitialPaid_marksCompleted() {
        when(orderRepository.findByIdAndIsDeletedFalse(10025L)).thenReturn(Optional.of(order));
        when(customerDebtRepository.existsByOrderIdAndIsDeletedFalse(10025L)).thenReturn(false);
        when(userRepository.findById(2L)).thenReturn(Optional.of(staff));
        when(customerDebtRepository.save(any(CustomerDebt.class))).thenAnswer(inv -> {
            CustomerDebt d = inv.getArgument(0);
            d.setId(1L);
            return d;
        });
        when(debtPaymentRepository.findByDebtIdAndIsDeletedFalseOrderByPaymentDateDescIdDesc(1L)).thenReturn(List.of());

        CreateDebtRequest request = new CreateDebtRequest(
                10025L, 5_000_000L, 5_000_000L, PaymentMethod.CASH, "Thanh toán đủ", null);
        DebtDetailResponse response = debtService.createDebt(2L, request);

        assertThat(response.remainingAmount()).isEqualTo(0L);
        assertThat(response.isCompleted()).isTrue();
        assertThat(response.completeAt()).isNotNull();
    }

    @Test
    @DisplayName("createDebt - Từ chối khi đơn hàng đã bị hủy")
    void createDebt_cancelledOrder_throwsInvalidOrderStateException() {
        order.setStatus(OrderStatus.CANCELLED);
        when(orderRepository.findByIdAndIsDeletedFalse(10025L)).thenReturn(Optional.of(order));

        CreateDebtRequest request = new CreateDebtRequest(10025L, null, 0L, null, null, null);

        assertThatThrownBy(() -> debtService.createDebt(2L, request))
                .isInstanceOf(InvalidOrderStateException.class)
                .hasMessageContaining("hủy");
    }

    @Test
    @DisplayName("createDebt - Từ chối khi paidAmount ban đầu lớn hơn originalAmount")
    void createDebt_paidExceedsOriginal_throwsBusinessRuleException() {
        when(orderRepository.findByIdAndIsDeletedFalse(10025L)).thenReturn(Optional.of(order));
        when(customerDebtRepository.existsByOrderIdAndIsDeletedFalse(10025L)).thenReturn(false);

        CreateDebtRequest request = new CreateDebtRequest(10025L, 5_000_000L, 6_000_000L, PaymentMethod.CASH, null, null);

        assertThatThrownBy(() -> debtService.createDebt(2L, request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("vượt quá");
    }

    @Test
    @DisplayName("recordPayment - Ghi nhận thanh toán cuối cùng kèm ảnh R2 tự động tất toán")
    void recordPayment_finalPaymentWithImage_marksCompleted() {
        MockMultipartFile file = new MockMultipartFile("image", "bill.jpg", "image/jpeg", new byte[]{1, 2, 3});
        when(customerDebtRepository.findByIdAndIsDeletedFalse(1L)).thenReturn(Optional.of(debt));
        when(userRepository.findById(2L)).thenReturn(Optional.of(staff));
        when(fileStorageService.uploadImage(eq(file), eq("debts")))
                .thenReturn(new FileUploadResponse("https://cdn.hmp.vn/debts/bill.jpg", "debts/bill.jpg", "bill.jpg", "image/jpeg", 3L));
        when(customerDebtRepository.save(any(CustomerDebt.class))).thenAnswer(inv -> inv.getArgument(0));
        when(debtPaymentRepository.findByDebtIdAndIsDeletedFalseOrderByPaymentDateDescIdDesc(1L)).thenReturn(List.of());

        RecordDebtPaymentRequest request = new RecordDebtPaymentRequest(
                4_000_000L, PaymentMethod.BANK_TRANSFER, "Tất toán", null, List.of(file), null);

        DebtDetailResponse response = debtService.recordPayment(2L, 1L, request);

        assertThat(response.paidAmount()).isEqualTo(5_000_000L);
        assertThat(response.remainingAmount()).isEqualTo(0L);
        assertThat(response.isCompleted()).isTrue();
        assertThat(response.completeAt()).isNotNull();
        verify(debtPaymentRepository).save(any(DebtPayment.class));
    }

    @Test
    @DisplayName("recordPayment - Từ chối khi số tiền thanh toán vượt quá số nợ còn lại")
    void recordPayment_exceedsRemaining_throwsBusinessRuleException() {
        when(customerDebtRepository.findByIdAndIsDeletedFalse(1L)).thenReturn(Optional.of(debt));

        RecordDebtPaymentRequest request = new RecordDebtPaymentRequest(
                4_500_000L, PaymentMethod.CASH, null, null);

        assertThatThrownBy(() -> debtService.recordPayment(2L, 1L, request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("vượt quá số nợ còn lại");
    }

    @Test
    @DisplayName("recordPayment - Từ chối khi công nợ đã tất toán")
    void recordPayment_alreadyCompleted_throwsInvalidOrderStateException() {
        debt.setIsCompleted(true);
        debt.setRemainingAmount(0L);
        when(customerDebtRepository.findByIdAndIsDeletedFalse(1L)).thenReturn(Optional.of(debt));

        RecordDebtPaymentRequest request = new RecordDebtPaymentRequest(100_000L, PaymentMethod.CASH, null, null);

        assertThatThrownBy(() -> debtService.recordPayment(2L, 1L, request))
                .isInstanceOf(InvalidOrderStateException.class)
                .hasMessageContaining("tất toán");
    }

    @Test
    @DisplayName("getMyDebtDetail - Khách hàng xem công nợ của mình thành công")
    void getMyDebtDetail_owner_success() {
        when(customerDebtRepository.findByIdAndIsDeletedFalse(1L)).thenReturn(Optional.of(debt));
        when(debtPaymentRepository.findByDebtIdAndIsDeletedFalseOrderByPaymentDateDescIdDesc(1L)).thenReturn(List.of());

        DebtDetailResponse response = debtService.getMyDebtDetail(10L, 1L);

        assertThat(response.debtId()).isEqualTo(1L);
        assertThat(response.userId()).isEqualTo(10L);
    }

    @Test
    @DisplayName("getMyDebtDetail - Khách hàng xem công nợ của người khác bị từ chối 403")
    void getMyDebtDetail_otherCustomer_throwsUnauthorizedOperationException() {
        when(customerDebtRepository.findByIdAndIsDeletedFalse(1L)).thenReturn(Optional.of(debt));

        assertThatThrownBy(() -> debtService.getMyDebtDetail(otherCustomer.getId(), 1L))
                .isInstanceOf(UnauthorizedOperationException.class);
    }

    @Test
    @DisplayName("getManagerDebtDetail - Không tìm thấy công nợ ném ResourceNotFoundException")
    void getManagerDebtDetail_notFound_throwsResourceNotFoundException() {
        when(customerDebtRepository.findByIdAndIsDeletedFalse(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> debtService.getManagerDebtDetail(999L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("getManagerDebts - Từ chối khi updatedFrom lớn hơn updatedTo")
    void getManagerDebts_invalidDateRange_throwsBusinessRuleException() {
        assertThatThrownBy(() -> debtService.getManagerDebts(
                null, null, null,
                LocalDate.of(2026, 12, 31),
                LocalDate.of(2026, 12, 1),
                org.springframework.data.domain.PageRequest.of(0, 10)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("getMyDebtByOrderId - Khách hàng xem công nợ theo đơn hàng của mình thành công")
    void getMyDebtByOrderId_owner_success() {
        when(customerDebtRepository.findByOrderIdAndIsDeletedFalse(10025L)).thenReturn(Optional.of(debt));
        when(debtPaymentRepository.findByDebtIdAndIsDeletedFalseOrderByPaymentDateDescIdDesc(1L)).thenReturn(List.of());

        DebtDetailResponse response = debtService.getMyDebtByOrderId(10L, 10025L);

        assertThat(response.debtId()).isEqualTo(1L);
        assertThat(response.orderId()).isEqualTo(10025L);
    }

    @Test
    @DisplayName("getMyDebtByOrderId - Khách hàng xem công nợ đơn hàng người khác bị từ chối 403")
    void getMyDebtByOrderId_otherCustomer_throwsUnauthorizedOperationException() {
        when(customerDebtRepository.findByOrderIdAndIsDeletedFalse(10025L)).thenReturn(Optional.of(debt));

        assertThatThrownBy(() -> debtService.getMyDebtByOrderId(otherCustomer.getId(), 10025L))
                .isInstanceOf(UnauthorizedOperationException.class);
    }

    @Test
    @DisplayName("updatePayment - Chỉnh sửa giao dịch thanh toán thành công, tính lại công nợ và ghi SystemAuditEvent")
    void updatePayment_validRequest_successAndPublishesAudit() {
        DebtPayment existingPayment = DebtPayment.builder()
                .id(10L)
                .debt(debt)
                .amount(1_000_000L)
                .paymentMethod(PaymentMethod.CASH)
                .note("Thu lần 1")
                .isDeleted(false)
                .build();

        when(customerDebtRepository.findByIdAndIsDeletedFalse(1L)).thenReturn(Optional.of(debt));
        when(debtPaymentRepository.findByIdAndDebtIdAndIsDeletedFalse(10L, 1L)).thenReturn(Optional.of(existingPayment));
        when(debtPaymentRepository.save(any(DebtPayment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(customerDebtRepository.save(any(CustomerDebt.class))).thenAnswer(inv -> inv.getArgument(0));
        when(debtPaymentRepository.findByDebtIdAndIsDeletedFalseOrderByPaymentDateDescIdDesc(1L))
                .thenReturn(List.of(existingPayment));

        UpdateDebtPaymentRequest request = new UpdateDebtPaymentRequest(
                2_000_000L, PaymentMethod.BANK_TRANSFER, "Sửa lại số tiền chuyển khoản", null);
        DebtDetailResponse response = debtService.updatePayment(2L, 1L, 10L, request);

        assertThat(response.paidAmount()).isEqualTo(2_000_000L);
        assertThat(response.remainingAmount()).isEqualTo(3_000_000L);
        assertThat(response.isCompleted()).isFalse();

        ArgumentCaptor<SystemAuditEvent> captor = ArgumentCaptor.forClass(SystemAuditEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        SystemAuditEvent event = captor.getValue();
        assertThat(event.action()).isEqualTo("DEBT_PAYMENT_UPDATED");
        assertThat(event.oldValue()).contains("\"lastPaymentAmount\":1000000");
        assertThat(event.newValue()).contains("\"lastPaymentAmount\":2000000");
    }

    @Test
    @DisplayName("updatePayment - Từ chối khi tổng số tiền đã thanh toán sau điều chỉnh vượt quá nợ gốc")
    void updatePayment_exceedsOriginalAmount_throwsBusinessRuleException() {
        DebtPayment existingPayment = DebtPayment.builder()
                .id(10L)
                .debt(debt)
                .amount(1_000_000L)
                .isDeleted(false)
                .build();

        when(customerDebtRepository.findByIdAndIsDeletedFalse(1L)).thenReturn(Optional.of(debt));
        when(debtPaymentRepository.findByIdAndDebtIdAndIsDeletedFalse(10L, 1L)).thenReturn(Optional.of(existingPayment));

        UpdateDebtPaymentRequest request = new UpdateDebtPaymentRequest(6_000_000L, null, null, null);

        assertThatThrownBy(() -> debtService.updatePayment(2L, 1L, 10L, request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("vượt quá số tiền nợ gốc");
    }
}
