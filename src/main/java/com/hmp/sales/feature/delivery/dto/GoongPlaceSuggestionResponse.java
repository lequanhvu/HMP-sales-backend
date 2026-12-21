package com.hmp.sales.feature.delivery.dto;

/**
 * DTO phản hồi một mục gợi ý địa điểm từ Goong Place Autocomplete.
 *
 * @param placeId       mã định danh địa điểm của Goong (dùng để truy vấn Place Detail)
 * @param description   chuỗi địa chỉ đầy đủ hiển thị cho người dùng
 * @param mainText      tên địa danh chính (ví dụ: Chợ Thái Giang, Trường Tiểu học...)
 * @param secondaryText thông tin hành chính phụ (ví dụ: Xã Thái Giang, Huyện Thái Thụy...)
 */
public record GoongPlaceSuggestionResponse(
        String placeId,
        String description,
        String mainText,
        String secondaryText
) {}
