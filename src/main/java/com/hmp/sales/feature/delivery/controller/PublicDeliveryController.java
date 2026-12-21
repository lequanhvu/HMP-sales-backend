package com.hmp.sales.feature.delivery.controller;

import com.hmp.sales.common.response.ApiSuccessResponse;
import com.hmp.sales.feature.delivery.dto.DeliveryDistanceResponse;
import com.hmp.sales.feature.delivery.dto.GoongLocationResponse;
import com.hmp.sales.feature.delivery.dto.GoongPlaceSuggestionResponse;
import com.hmp.sales.feature.delivery.dto.StoreInfoResponse;
import com.hmp.sales.feature.delivery.service.DeliveryService;
import com.hmp.sales.feature.delivery.service.GoongMapService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

/**
 * Controller công khai cung cấp các API kiểm tra thông tin vị trí xưởng, tính khoảng cách giao hàng
 * và proxy an toàn các dịch vụ tìm kiếm địa chỉ Goong Map (Autocomplete, Place Detail, Forward Geocode).
 */
@RestController
@RequestMapping("/api/v1/delivery")
public class PublicDeliveryController {

    private final DeliveryService deliveryService;
    private final GoongMapService goongMapService;

    /**
     * Khởi tạo PublicDeliveryController với DeliveryService và GoongMapService.
     *
     * @param deliveryService dịch vụ thông tin xưởng và tính khoảng cách
     * @param goongMapService dịch vụ proxy định vị Goong Map
     */
    public PublicDeliveryController(DeliveryService deliveryService, GoongMapService goongMapService) {
        this.deliveryService = deliveryService;
        this.goongMapService = goongMapService;
    }

    /**
     * Lấy thông tin vị trí cơ sở của xưởng sản xuất, bán kính phục vụ tối đa và khóa MapTiles.
     *
     * @return {@link ApiSuccessResponse} chứa {@link StoreInfoResponse}
     */
    @GetMapping("/store-info")
    public ResponseEntity<ApiSuccessResponse<StoreInfoResponse>> getStoreInfo() {
        StoreInfoResponse response = deliveryService.getStoreInfo();
        return ResponseEntity.ok(ApiSuccessResponse.success("Lấy thông tin cơ sở xưởng thành công", response));
    }

    /**
     * Kiểm tra khoảng cách thực tế từ xưởng đến tọa độ người nhận (vĩ độ, kinh độ).
     *
     * @param lat vĩ độ người nhận (latitude)
     * @param lng kinh độ người nhận (longitude)
     * @return {@link ApiSuccessResponse} chứa {@link DeliveryDistanceResponse}
     */
    @GetMapping("/check-distance")
    public ResponseEntity<ApiSuccessResponse<DeliveryDistanceResponse>> checkDistance(
            @RequestParam("lat") BigDecimal lat,
            @RequestParam("lng") BigDecimal lng
    ) {
        DeliveryDistanceResponse response = deliveryService.checkDistance(lat, lng);
        return ResponseEntity.ok(ApiSuccessResponse.success("Kiểm tra khoảng cách giao hàng thành công", response));
    }

    /**
     * Gợi ý danh sách địa điểm Goong Place Autocomplete ưu tiên quanh bán kính đại lý.
     *
     * @param input        từ khóa địa chỉ đang gõ
     * @param sessionToken mã phiên Autocomplete (tùy chọn)
     * @param request      HTTP request để trích xuất IP kiểm soát Rate Limit
     * @return danh sách gợi ý địa điểm
     */
    @GetMapping("/places/autocomplete")
    public ResponseEntity<ApiSuccessResponse<List<GoongPlaceSuggestionResponse>>> autocompletePlaces(
            @RequestParam("input") String input,
            @RequestParam(value = "sessionToken", required = false) String sessionToken,
            HttpServletRequest request
    ) {
        String clientIp = request != null ? request.getRemoteAddr() : "unknown";
        List<GoongPlaceSuggestionResponse> suggestions = goongMapService.autocompletePlaces(input, sessionToken, clientIp);
        return ResponseEntity.ok(ApiSuccessResponse.success("Gợi ý địa điểm thành công", suggestions));
    }

    /**
     * Lấy tọa độ chính xác từ {@code placeId} của Goong Place Detail.
     *
     * @param placeId      mã định danh địa điểm của Goong
     * @param sessionToken mã phiên Autocomplete (tùy chọn)
     * @param request      HTTP request để trích xuất IP kiểm soát Rate Limit
     * @return tọa độ địa điểm (hoặc {@code data = null} nếu không tìm thấy)
     */
    @GetMapping("/places/detail")
    public ResponseEntity<ApiSuccessResponse<GoongLocationResponse>> getPlaceDetail(
            @RequestParam("placeId") String placeId,
            @RequestParam(value = "sessionToken", required = false) String sessionToken,
            HttpServletRequest request
    ) {
        String clientIp = request != null ? request.getRemoteAddr() : "unknown";
        GoongLocationResponse detail = goongMapService.getPlaceDetail(placeId, sessionToken, clientIp).orElse(null);
        return ResponseEntity.ok(ApiSuccessResponse.success("Tra cứu chi tiết địa điểm thành công", detail));
    }

    /**
     * Giải mã tọa độ từ địa chỉ văn bản kèm 3 cấp hành chính (hỗ trợ Fallback đa tầng về tâm Xã/Huyện).
     *
     * @param address  địa chỉ chi tiết (thôn, xóm, số nhà...) hoặc chuỗi địa chỉ đầy đủ
     * @param ward     Phường / Xã / Thị trấn (tùy chọn)
     * @param district Quận / Huyện / Thị xã (tùy chọn)
     * @param province Tỉnh / Thành phố (tùy chọn)
     * @param request  HTTP request để trích xuất IP kiểm soát Rate Limit
     * @return tọa độ tìm được kèm cấp fallback (hoặc {@code data = null} nếu không tìm thấy)
     */
    @GetMapping("/geocode")
    public ResponseEntity<ApiSuccessResponse<GoongLocationResponse>> geocodeAddress(
            @RequestParam(value = "address", required = false, defaultValue = "") String address,
            @RequestParam(value = "ward", required = false, defaultValue = "") String ward,
            @RequestParam(value = "district", required = false, defaultValue = "") String district,
            @RequestParam(value = "province", required = false, defaultValue = "") String province,
            HttpServletRequest request
    ) {
        String clientIp = request != null ? request.getRemoteAddr() : "unknown";
        GoongLocationResponse location = goongMapService
                .geocodeWithFallback(address, ward, district, province, clientIp)
                .orElse(null);
        return ResponseEntity.ok(ApiSuccessResponse.success("Định vị địa chỉ thành công", location));
    }
}
