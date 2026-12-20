package com.hmp.sales.feature.notification.external;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hmp.sales.common.util.AuditValueUtils;
import com.hmp.sales.config.AppProperties;
import com.hmp.sales.feature.notification.entity.NotificationType;
import com.hmp.sales.feature.user.entity.User;
import com.hmp.sales.feature.user.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.HashMap;
import java.util.Map;

/**
 * Khung nhà cung cấp gửi thông báo đơn hàng qua SMS (cổng eSMS.vn).
 * <p>
 * Thông số API Key, Secret Key và Brandname được nạp từ {@code app.sms} trong {@code application-local.yaml}.
 * Việc bật/tắt kênh SMS được điều phối động qua bảng {@code notification_platforms}.
 */
@Component
@Slf4j
public class SmsNotificationProvider implements ExternalNotificationProvider {

    private static final String ESMS_URL = "http://rest.esms.vn/MainService.svc/json/SendMultipleMessage_V4_post_json";
    private static final String SUCCESS_CODE = "100";

    private final UserRepository userRepository;
    private final AppProperties appProperties;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    /**
     * Khởi tạo SmsNotificationProvider với RestClient mặc định.
     *
     * @param userRepository repository truy vấn người dùng
     * @param appProperties  cấu hình ứng dụng chứa thông số eSMS
     * @param objectMapper   đối tượng phân giải JSON
     */
    @Autowired
    public SmsNotificationProvider(
            UserRepository userRepository,
            AppProperties appProperties,
            @Autowired(required = false) ObjectMapper objectMapper) {
        this(userRepository, appProperties, RestClient.create(),
                objectMapper != null ? objectMapper : new ObjectMapper());
    }

    /**
     * Khởi tạo SmsNotificationProvider với RestClient tùy chỉnh (hỗ trợ kiểm thử).
     *
     * @param userRepository repository truy vấn người dùng
     * @param appProperties  cấu hình ứng dụng
     * @param restClient     HTTP RestClient
     * @param objectMapper   đối tượng phân giải JSON
     */
    public SmsNotificationProvider(
            UserRepository userRepository,
            AppProperties appProperties,
            RestClient restClient,
            ObjectMapper objectMapper) {
        this.userRepository = userRepository;
        this.appProperties = appProperties;
        this.restClient = restClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public String channelCode() {
        return "SMS";
    }

    /**
     * Gửi tin nhắn SMS thông báo trạng thái đơn hàng qua eSMS.vn.
     *
     * @param userId  ID người nhận
     * @param title   tiêu đề thông báo
     * @param message nội dung thông báo
     * @param type    loại thông báo
     */
    @Override
    public void send(Long userId, String title, String message, NotificationType type) {
        User user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            log.warn("[SMS-Notification] Không tìm thấy người dùng ID={} để gửi SMS", userId);
            return;
        }

        String phone = user.getPhone();
        if (phone == null || phone.isBlank()) {
            log.warn("[SMS-Notification] Người dùng ID={} chưa có số điện thoại để gửi SMS", userId);
            return;
        }

        AppProperties.SmsProperties smsProps = appProperties.sms();
        if (smsProps == null || smsProps.apiKey() == null || smsProps.apiKey().isBlank()
                || smsProps.secretKey() == null || smsProps.secretKey().isBlank()) {
            log.warn("[SMS-Notification] Chưa cấu hình api-key/secret-key cho eSMS trong application-local.yaml. Bỏ qua gửi SMS tới userId={}",
                    userId);
            return;
        }

        String brandname = smsProps.brandname() != null ? smsProps.brandname().trim() : "";
        boolean hasBrandname = !brandname.isEmpty();
        String smsType = hasBrandname ? "2" : "8";
        String content = "[HMP] " + title + ": " + message;

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("ApiKey", smsProps.apiKey());
        requestBody.put("SecretKey", smsProps.secretKey());
        requestBody.put("Content", content);
        requestBody.put("Phone", phone.trim());
        requestBody.put("SmsType", smsType);
        if (hasBrandname) {
            requestBody.put("Brandname", brandname);
        }

        String maskedPhone = AuditValueUtils.maskPhone(phone);
        try {
            log.info("[SMS-Notification] Bắt đầu gửi SMS tới phone={}, type={}", maskedPhone, type);
            String responseStr = restClient.post()
                    .uri(ESMS_URL)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(requestBody)
                    .retrieve()
                    .body(String.class);

            if (responseStr == null || responseStr.isBlank()) {
                throw new IllegalStateException("Phản hồi rỗng từ cổng eSMS");
            }

            JsonNode responseJson = objectMapper.readTree(responseStr);
            String codeResult = responseJson.path("CodeResult").asText();
            if (!SUCCESS_CODE.equals(codeResult)) {
                String errorMessage = responseJson.path("ErrorMessage").asText("");
                throw new IllegalStateException("eSMS trả về mã lỗi " + codeResult + ": " + errorMessage);
            }

            log.info("[SMS-Notification] Gửi SMS thành công tới phone={}, SMSID={}",
                    maskedPhone, responseJson.path("SMSID").asText("N/A"));
        } catch (Exception ex) {
            log.error("[SMS-Notification] Gửi SMS thất bại cho userId={}, phone={}: {}",
                    userId, maskedPhone, ex.getMessage());
            throw new RuntimeException("Gửi SMS thông báo thất bại", ex);
        }
    }
}
