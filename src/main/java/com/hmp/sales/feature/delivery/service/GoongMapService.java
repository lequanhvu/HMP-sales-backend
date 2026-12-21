package com.hmp.sales.feature.delivery.service;

import com.hmp.sales.feature.delivery.dto.GoongLocationResponse;
import com.hmp.sales.feature.delivery.dto.GoongPlaceSuggestionResponse;

import java.util.List;
import java.util.Optional;

/**
 * Dịch vụ tích hợp Goong Map REST API phục vụ gợi ý địa điểm (Autocomplete),
 * lấy tọa độ chi tiết (Place Detail) và giải mã địa chỉ nông thôn đa tầng (Forward Geocode).
 * <p>
 * Toàn bộ khóa {@code GOONG_API_KEY} được bảo mật tại máy chủ, kết hợp bộ nhớ đệm Redis
 * và giới hạn tần suất theo IP (Rate Limiting) nhằm tiết kiệm tối đa quota request.
 */
public interface GoongMapService {

    /**
     * Gợi ý danh sách địa điểm theo từ khóa người dùng đang nhập, ưu tiên quanh tâm đại lý.
     *
     * @param input        chuỗi địa chỉ cần gợi ý
     * @param sessionToken mã phiên Autocomplete (UUID) để gom nhóm phiên truy vấn trên Goong
     * @param clientIp     địa chỉ IP người gọi phục vụ kiểm soát Rate Limit
     * @return danh sách địa điểm gợi ý (rỗng nếu chưa cấu hình key hoặc không có kết quả)
     */
    List<GoongPlaceSuggestionResponse> autocompletePlaces(String input, String sessionToken, String clientIp);

    /**
     * Lấy tọa độ chính xác từ {@code placeId} mà khách hàng đã chọn từ danh sách gợi ý.
     *
     * @param placeId      mã định danh địa điểm của Goong
     * @param sessionToken mã phiên Autocomplete kết thúc lượt tìm kiếm
     * @param clientIp     địa chỉ IP người gọi phục vụ kiểm soát Rate Limit
     * @return {@link Optional} chứa tọa độ địa điểm nếu tìm thấy
     */
    Optional<GoongLocationResponse> getPlaceDetail(String placeId, String sessionToken, String clientIp);

    /**
     * Định vị tọa độ từ tổ hợp địa chỉ chi tiết và 3 cấp hành chính (Xã, Huyện, Tỉnh)
     * với cơ chế Fallback đa tầng cho khu vực nông thôn (Chi tiết -> Tâm Xã -> Tâm Huyện).
     *
     * @param detail   địa chỉ chi tiết (thôn, xóm, chợ, trường học...)
     * @param ward     tên Phường / Xã / Thị trấn
     * @param district tên Quận / Huyện / Thị xã
     * @param province tên Tỉnh / Thành phố
     * @param clientIp địa chỉ IP người gọi phục vụ kiểm soát Rate Limit
     * @return {@link Optional} chứa tọa độ tìm được kèm thông tin cấp fallback
     */
    Optional<GoongLocationResponse> geocodeWithFallback(
            String detail,
            String ward,
            String district,
            String province,
            String clientIp
    );
}
