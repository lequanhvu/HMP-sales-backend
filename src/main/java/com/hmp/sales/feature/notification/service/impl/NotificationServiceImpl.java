package com.hmp.sales.feature.notification.service.impl;

import com.hmp.sales.common.exception.ResourceNotFoundException;
import com.hmp.sales.common.response.PageResponse;
import com.hmp.sales.feature.notification.dto.MarkAllReadResponse;
import com.hmp.sales.feature.notification.dto.NotificationResponse;
import com.hmp.sales.feature.notification.dto.UnreadCountResponse;
import com.hmp.sales.feature.notification.entity.Notification;
import com.hmp.sales.feature.notification.entity.NotificationType;
import com.hmp.sales.feature.notification.event.OrderStatusChangedEvent;
import com.hmp.sales.feature.notification.external.ExternalNotificationProvider;
import com.hmp.sales.feature.notification.repository.NotificationRepository;
import com.hmp.sales.feature.notification.service.NotificationPlatformService;
import com.hmp.sales.feature.notification.service.NotificationService;
import com.hmp.sales.feature.order.entity.OrderStatus;
import com.hmp.sales.feature.user.entity.User;
import com.hmp.sales.feature.user.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Triển khai nghiệp vụ của {@link NotificationService}.
 * Quản lý tra cứu, cập nhật trạng thái đọc của thông báo và lắng nghe sự kiện đơn hàng để phân phát thông báo.
 */
@Service
@Slf4j
public class NotificationServiceImpl implements NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final List<ExternalNotificationProvider> externalProviders;
    private final NotificationPlatformService notificationPlatformService;

    /**
     * Khởi tạo NotificationServiceImpl với các dependencies cần thiết.
     *
     * @param notificationRepository      repository quản lý Notification
     * @param userRepository              repository quản lý User
     * @param externalProviders           danh sách các nhà cung cấp thông báo ngoại vi
     * @param notificationPlatformService service kiểm tra trạng thái bật/tắt kênh thông báo
     */
    @Autowired
    public NotificationServiceImpl(
            NotificationRepository notificationRepository,
            UserRepository userRepository,
            List<ExternalNotificationProvider> externalProviders,
            @Autowired(required = false) NotificationPlatformService notificationPlatformService
    ) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.externalProviders = externalProviders;
        this.notificationPlatformService = notificationPlatformService;
    }

    /**
     * Constructor tương thích ngược cho unit test cũ.
     */
    public NotificationServiceImpl(
            NotificationRepository notificationRepository,
            UserRepository userRepository,
            List<ExternalNotificationProvider> externalProviders
    ) {
        this(notificationRepository, userRepository, externalProviders, null);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> getOwnNotifications(Long userId, Pageable pageable) {
        Page<Notification> page = notificationRepository
                .findByUser_IdAndIsDeletedFalseOrderByCreatedAtDesc(userId, pageable);
        Page<NotificationResponse> dtoPage = page.map(NotificationResponse::fromEntity);
        return PageResponse.from(dtoPage);
    }

    @Override
    @Transactional(readOnly = true)
    public UnreadCountResponse countUnread(Long userId) {
        long count = notificationRepository.countByUser_IdAndIsReadFalseAndIsDeletedFalse(userId);
        return new UnreadCountResponse(count);
    }

    @Override
    @Transactional
    public NotificationResponse markAsRead(Long userId, Long notificationId) {
        Notification notification = notificationRepository
                .findByNotificationIdAndUser_IdAndIsDeletedFalse(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Thông báo", notificationId));

        if (!notification.isRead()) {
            notification.setRead(true);
            notification.setReadAt(Instant.now());
            notification = notificationRepository.save(notification);
        }

        return NotificationResponse.fromEntity(notification);
    }

    @Override
    @Transactional
    public MarkAllReadResponse markAllAsRead(Long userId) {
        int updated = notificationRepository.markAllAsRead(userId, Instant.now());
        return new MarkAllReadResponse(updated);
    }

    @Override
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onOrderStatusChanged(OrderStatusChangedEvent event) {
        try {
            NotificationType type = resolveNotificationType(event.fromStatus(), event.toStatus());
            if (type == null) {
                log.debug("Bỏ qua sự kiện đổi trạng thái đơn hàng không nằm trong danh mục thông báo: {}", event);
                return;
            }

            User customer = userRepository.findById(event.customerId()).orElse(null);
            if (customer == null) {
                log.warn("Không tìm thấy khách hàng ID={} để gửi thông báo đơn hàng ID={}",
                        event.customerId(), event.orderId());
                return;
            }

            String title = resolveTitle(type);
            String message = resolveMessage(type, event.orderId());

            Notification notification = new Notification(
                    customer,
                    type,
                    title,
                    message,
                    "ORDER",
                    event.orderId()
            );

            notificationRepository.save(notification);
            log.info("Đã tạo thông báo in-app thành công cho khách hàng ID={}, orderId={}, type={}",
                    customer.getId(), event.orderId(), type);

            dispatchExternal(customer.getId(), title, message, type);
        } catch (Exception e) {
            log.error("Lỗi khi xử lý tạo thông báo cho sự kiện OrderStatusChangedEvent: {}", event, e);
        }
    }

    /**
     * Xác định loại thông báo {@link NotificationType} tương ứng với trạng thái chuyển đổi của đơn hàng.
     *
     * @param fromStatus trạng thái trước khi chuyển
     * @param toStatus   trạng thái mới của đơn hàng
     * @return NotificationType tương ứng, hoặc null nếu không cấu hình thông báo
     */
    private NotificationType resolveNotificationType(OrderStatus fromStatus, OrderStatus toStatus) {
        if (fromStatus == OrderStatus.CANCELLED) {
            return NotificationType.ORDER_RESTORED;
        }
        return switch (toStatus) {
            case PENDING -> NotificationType.ORDER_CREATED;
            case CONFIRMED -> NotificationType.ORDER_CONFIRMED;
            case PROCESSING -> NotificationType.ORDER_PROCESSING;
            case SHIPPING -> NotificationType.ORDER_SHIPPING;
            case COMPLETED -> NotificationType.ORDER_COMPLETED;
            case CANCELLED -> NotificationType.ORDER_CANCELLED;
            default -> null;
        };
    }

    /**
     * Xác định tiêu đề thông báo theo loại thông báo.
     */
    private String resolveTitle(NotificationType type) {
        return switch (type) {
            case ORDER_CREATED -> "Đặt hàng thành công";
            case ORDER_CONFIRMED -> "Đơn hàng đã được xác nhận";
            case ORDER_PROCESSING -> "Đơn hàng đang được chuẩn bị";
            case ORDER_SHIPPING -> "Đơn hàng đang được giao";
            case ORDER_COMPLETED -> "Đơn hàng đã hoàn thành";
            case ORDER_CANCELLED -> "Đơn hàng đã bị hủy";
            case ORDER_RESTORED -> "Đơn hàng đã được khôi phục";
        };
    }

    /**
     * Tạo nội dung thông báo chuẩn hóa theo loại thông báo và mã đơn hàng.
     */
    private String resolveMessage(NotificationType type, Long orderId) {
        return switch (type) {
            case ORDER_CREATED -> String.format(
                    "Đơn hàng #%d đã được tạo thành công và đang chờ Quản lý xác nhận giá.",
                    orderId);
            case ORDER_CONFIRMED -> String.format(
                    "Đơn hàng #%d đã được Quản lý xác nhận giá. Vào đây để xem chi tiết và hủy trong vòng 30 phút nếu không đồng ý.",
                    orderId);
            case ORDER_PROCESSING -> String.format(
                    "Đơn hàng #%d đang được chuẩn bị. Chúng tôi sẽ thông báo khi hàng sẵn sàng giao.",
                    orderId);
            case ORDER_SHIPPING -> String.format(
                    "Đơn hàng #%d đang trên đường giao đến bạn.",
                    orderId);
            case ORDER_COMPLETED -> String.format(
                    "Đơn hàng #%d đã được giao thành công. Cảm ơn bạn đã mua hàng!",
                    orderId);
            case ORDER_CANCELLED -> String.format(
                    "Đơn hàng #%d đã bị hủy.",
                    orderId);
            case ORDER_RESTORED -> String.format(
                    "Đơn hàng #%d đã được khôi phục thành công.",
                    orderId);
        };
    }

    /**
     * Điều phối gửi thông báo qua các nhà cung cấp bên ngoài (Zalo, SMS, Email).
     * <p>
     * Quy tắc ưu tiên:
     * <ul>
     *   <li>Nhóm Zalo &amp; SMS: nếu cả 2 cùng bật thì ưu tiên gửi Zalo trước; chỉ fallback sang SMS khi Zalo thất bại (ví dụ chưa đăng ký Zalo). Nếu chỉ bật 1 kênh thì chỉ gửi qua kênh đó.</li>
     *   <li>Nhóm Email: hoạt động độc lập, bật thì gửi, tắt thì bỏ qua.</li>
     * </ul>
     */
    private void dispatchExternal(Long userId, String title, String message, NotificationType type) {
        if (externalProviders == null || externalProviders.isEmpty()) {
            return;
        }

        if (notificationPlatformService == null) {
            for (ExternalNotificationProvider provider : externalProviders) {
                trySend(provider, userId, title, message, type);
            }
            return;
        }

        Map<String, ExternalNotificationProvider> providerMap = externalProviders.stream()
                .collect(Collectors.toMap(
                        p -> p.channelCode().toUpperCase(),
                        Function.identity(),
                        (first, second) -> first));

        boolean zaloEnabled = notificationPlatformService.isPlatformEnabled("ZALO");
        boolean smsEnabled = notificationPlatformService.isPlatformEnabled("SMS");
        boolean emailEnabled = notificationPlatformService.isPlatformEnabled("EMAIL");

        if (zaloEnabled && smsEnabled) {
            ExternalNotificationProvider zaloProvider = providerMap.get("ZALO");
            boolean zaloSent = zaloProvider != null && trySend(zaloProvider, userId, title, message, type);
            if (!zaloSent) {
                ExternalNotificationProvider smsProvider = providerMap.get("SMS");
                if (smsProvider != null) {
                    trySend(smsProvider, userId, title, message, type);
                }
            }
        } else if (zaloEnabled) {
            ExternalNotificationProvider zaloProvider = providerMap.get("ZALO");
            if (zaloProvider != null) {
                trySend(zaloProvider, userId, title, message, type);
            }
        } else if (smsEnabled) {
            ExternalNotificationProvider smsProvider = providerMap.get("SMS");
            if (smsProvider != null) {
                trySend(smsProvider, userId, title, message, type);
            }
        }

        if (emailEnabled) {
            ExternalNotificationProvider emailProvider = providerMap.get("EMAIL");
            if (emailProvider != null) {
                trySend(emailProvider, userId, title, message, type);
            }
        }
    }

    private boolean trySend(ExternalNotificationProvider provider, Long userId, String title, String message, NotificationType type) {
        try {
            provider.send(userId, title, message, type);
            return true;
        } catch (Exception ex) {
            log.error("Nhà cung cấp thông báo ngoại vi {} thất bại cho userId={}: {}",
                    provider.getClass().getSimpleName(), userId, ex.getMessage());
            return false;
        }
    }
}
