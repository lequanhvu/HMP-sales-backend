package com.hmp.sales.common.util;

import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;

/**
 * Tiện ích làm sạch (Sanitize) nội dung HTML từ Rich Text Editor (Quill.js)
 * trước khi lưu vào cơ sở dữ liệu nhằm ngăn chặn triệt để lỗ hổng XSS.
 */
public final class HtmlSanitizerUtils {

    private static final Safelist PRODUCT_DESCRIPTION_SAFELIST = new Safelist()
            .addTags(
                    "p", "br", "strong", "b", "em", "i", "u", "s", "strike",
                    "sub", "sup", "h1", "h2", "h3", "h4", "h5", "h6",
                    "ul", "ol", "li", "blockquote", "pre", "code", "span", "a",
                    "table", "thead", "tbody", "tfoot", "tr", "th", "td", "colgroup", "col", "caption"
            )
            .addAttributes(":all", "class")
            .addAttributes("td", "colspan", "rowspan")
            .addAttributes("th", "colspan", "rowspan")
            .addAttributes("a", "href", "target", "rel")
            .addProtocols("a", "href", "http", "https", "mailto");

    private HtmlSanitizerUtils() {
        throw new UnsupportedOperationException("Lớp tiện ích không thể khởi tạo instance.");
    }

    /**
     * Làm sạch chuỗi HTML mô tả sản phẩm, loại bỏ toàn bộ thẻ/thuộc tính nguy hiểm
     * như {@code <script>}, {@code onclick}, {@code onerror}, {@code javascript:}.
     *
     * @param rawHtml chuỗi HTML hoặc văn bản thuần từ client
     * @return chuỗi HTML đã được làm sạch an toàn, hoặc {@code null} nếu đầu vào là {@code null}
     */
    public static String sanitizeProductDescription(String rawHtml) {
        if (rawHtml == null) {
            return null;
        }
        String trimmed = rawHtml.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        String cleaned = Jsoup.clean(trimmed, PRODUCT_DESCRIPTION_SAFELIST);
        // Nếu Quill chỉ trả về đoạn rỗng (<p><br></p>) thì coi như mô tả trống
        String textOnly = Jsoup.parse(cleaned).text().trim();
        if (textOnly.isEmpty()) {
            return "";
        }
        return cleaned;
    }
}
