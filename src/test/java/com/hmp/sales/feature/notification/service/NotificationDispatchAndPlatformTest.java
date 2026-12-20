package com.hmp.sales.feature.notification.service;

import com.hmp.sales.common.exception.BusinessRuleException;
import com.hmp.sales.feature.notification.dto.NotificationPlatformResponse;
import com.hmp.sales.feature.notification.dto.NotificationPlatformUpdateRequest;
import com.hmp.sales.feature.notification.entity.Notification;
import com.hmp.sales.feature.notification.entity.NotificationPlatform;
import com.hmp.sales.feature.notification.entity.NotificationType;
import com.hmp.sales.feature.notification.event.OrderStatusChangedEvent;
import com.hmp.sales.feature.notification.external.ExternalNotificationProvider;
import com.hmp.sales.feature.notification.repository.NotificationPlatformRepository;
import com.hmp.sales.feature.notification.repository.NotificationRepository;
import com.hmp.sales.feature.notification.service.impl.NotificationPlatformServiceImpl;
import com.hmp.sales.feature.notification.service.impl.NotificationServiceImpl;
import com.hmp.sales.feature.order.entity.OrderStatus;
import com.hmp.sales.feature.otp.service.PhoneOtpService;
import com.hmp.sales.feature.systemlog.event.SystemAuditEvent;
import com.hmp.sales.feature.user.dto.UpdateProfileRequest;
import com.hmp.sales.feature.user.entity.Role;
import com.hmp.sales.feature.user.entity.RoleCode;
import com.hmp.sales.feature.user.entity.User;
import com.hmp.sales.feature.user.repository.UserRepository;
import com.hmp.sales.feature.user.service.impl.UserProfileServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationDispatchAndPlatformTest {

    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private NotificationPlatformRepository platformRepository;
    @Mock
    private NotificationPlatformService platformService;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private PhoneOtpService phoneOtpService;

    @Mock
    private ExternalNotificationProvider zaloProvider;
    @Mock
    private ExternalNotificationProvider smsProvider;
    @Mock
    private ExternalNotificationProvider emailProvider;

    private NotificationServiceImpl notificationService;
    private User customer;

    @BeforeEach
    void setUp() {
        lenient().when(zaloProvider.channelCode()).thenReturn("ZALO");
        lenient().when(smsProvider.channelCode()).thenReturn("SMS");
        lenient().when(emailProvider.channelCode()).thenReturn("EMAIL");

        notificationService = new NotificationServiceImpl(
                notificationRepository,
                userRepository,
                List.of(zaloProvider, smsProvider, emailProvider),
                platformService);

        customer = User.builder()
                .id(100L)
                .fullName("Khách A")
                .email("khacha@hmp.vn")
                .phone("0901234567")
                .role(Role.builder().roleCode(RoleCode.CUSTOMER).build())
                .isDeleted(false)
                .build();
    }

    @Test
    @DisplayName("Zalo và SMS cùng bật, Zalo thành công -> không gửi SMS")
    void dispatch_bothZaloAndSmsEnabled_zaloSucceeds_skipsSms() {
        when(userRepository.findById(100L)).thenReturn(Optional.of(customer));
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));
        when(platformService.isPlatformEnabled("ZALO")).thenReturn(true);
        when(platformService.isPlatformEnabled("SMS")).thenReturn(true);
        when(platformService.isPlatformEnabled("EMAIL")).thenReturn(false);

        notificationService.onOrderStatusChanged(new OrderStatusChangedEvent(1L, 100L, null, OrderStatus.PENDING, 100L));

        verify(zaloProvider).send(any(), any(), any(), any());
        verify(smsProvider, never()).send(any(), any(), any(), any());
        verify(emailProvider, never()).send(any(), any(), any(), any());
    }

    @Test
    @DisplayName("Zalo và SMS cùng bật, Zalo thất bại -> fallback gửi SMS")
    void dispatch_bothZaloAndSmsEnabled_zaloFails_fallbacksToSms() {
        when(userRepository.findById(100L)).thenReturn(Optional.of(customer));
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));
        when(platformService.isPlatformEnabled("ZALO")).thenReturn(true);
        when(platformService.isPlatformEnabled("SMS")).thenReturn(true);
        when(platformService.isPlatformEnabled("EMAIL")).thenReturn(true);
        doThrow(new RuntimeException("Chưa đăng ký Zalo")).when(zaloProvider).send(any(), any(), any(), any());

        notificationService.onOrderStatusChanged(new OrderStatusChangedEvent(1L, 100L, null, OrderStatus.PENDING, 100L));

        verify(zaloProvider).send(any(), any(), any(), any());
        verify(smsProvider).send(any(), any(), any(), any());
        verify(emailProvider).send(any(), any(), any(), any());
    }

    @Test
    @DisplayName("Chỉ bật Email, tắt Zalo và SMS -> chỉ gửi Email độc lập")
    void dispatch_onlyEmailEnabled_sendsOnlyEmail() {
        when(userRepository.findById(100L)).thenReturn(Optional.of(customer));
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));
        when(platformService.isPlatformEnabled("ZALO")).thenReturn(false);
        when(platformService.isPlatformEnabled("SMS")).thenReturn(false);
        when(platformService.isPlatformEnabled("EMAIL")).thenReturn(true);

        notificationService.onOrderStatusChanged(new OrderStatusChangedEvent(1L, 100L, null, OrderStatus.PENDING, 100L));

        verify(zaloProvider, never()).send(any(), any(), any(), any());
        verify(smsProvider, never()).send(any(), any(), any(), any());
        verify(emailProvider).send(any(), any(), any(), any());
    }

    @Test
    @DisplayName("NotificationPlatformServiceImpl cập nhật trạng thái và ghi SystemAuditEvent")
    void updatePlatform_success_publishesAuditEvent() {
        NotificationPlatform sms = NotificationPlatform.builder()
                .id(1L).code("SMS").name("Tin nhắn SMS").enabled(false).build();
        when(platformRepository.findByCodeIgnoreCase("SMS")).thenReturn(Optional.of(sms));
        when(platformRepository.save(any(NotificationPlatform.class))).thenAnswer(inv -> inv.getArgument(0));

        NotificationPlatformServiceImpl service = new NotificationPlatformServiceImpl(platformRepository, eventPublisher);
        NotificationPlatformResponse response = service.updatePlatform(
                "SMS", new NotificationPlatformUpdateRequest(true, null, null), 1L);

        assertThat(response.enabled()).isTrue();
        verify(eventPublisher).publishEvent(any(SystemAuditEvent.class));
    }

    @Test
    @DisplayName("Khi tắt kênh SMS, UserProfileServiceImpl cho phép lưu SĐT trực tiếp không cần OTP")
    void updateProfile_smsDisabled_savesPhoneWithoutOtp() {
        when(userRepository.findById(100L)).thenReturn(Optional.of(customer));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(platformService.isPlatformEnabled("SMS")).thenReturn(false);

        UserProfileServiceImpl profileService = new UserProfileServiceImpl(
                userRepository, phoneOtpService, eventPublisher, platformService);

        var result = profileService.updateProfile(100L, new UpdateProfileRequest(null, "0987654321"));

        assertThat(result.phone()).isEqualTo("0987654321");
        verify(phoneOtpService, never()).isVerified(any());
    }

    @Test
    @DisplayName("Khi bật kênh SMS, UserProfileServiceImpl bắt buộc xác thực OTP trước khi đổi SĐT")
    void updateProfile_smsEnabled_requiresOtp() {
        when(userRepository.findById(100L)).thenReturn(Optional.of(customer));
        when(platformService.isPlatformEnabled("SMS")).thenReturn(true);
        when(phoneOtpService.isVerified("0987654321")).thenReturn(false);

        UserProfileServiceImpl profileService = new UserProfileServiceImpl(
                userRepository, phoneOtpService, eventPublisher, platformService);

        assertThatThrownBy(() -> profileService.updateProfile(100L, new UpdateProfileRequest(null, "0987654321")))
                .isInstanceOf(BusinessRuleException.class);
    }
}
