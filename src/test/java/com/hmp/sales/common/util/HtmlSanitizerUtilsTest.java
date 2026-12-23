package com.hmp.sales.common.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Kiểm thử đơn vị cho {@link HtmlSanitizerUtils}.
 */
class HtmlSanitizerUtilsTest {

    @Test
    @DisplayName("Cho phép các thẻ định dạng an toàn của Quill (in đậm, cỡ chữ, gạch đầu dòng)")
    void sanitizeProductDescription_allowsSafeQuillTags() {
        String input = "<h2 class=\"ql-align-center\">Tôn Hoa Sen</h2>"
                + "<p><strong class=\"ql-size-large\">Độ dày:</strong> 0.45mm</p>"
                + "<ul><li>Chống ăn mòn</li><li>Bảo hành 10 năm</li></ul>";

        String result = HtmlSanitizerUtils.sanitizeProductDescription(input);

        assertTrue(result.contains("<strong>Độ dày:</strong>") || result.contains("ql-size-large"));
        assertTrue(result.contains("<ul>"));
        assertTrue(result.contains("<li>Chống ăn mòn</li>"));
        assertTrue(result.contains("ql-align-center"));
    }

    @Test
    @DisplayName("Cho phép các thẻ bảng (table, tr, th, td) trong mô tả sản phẩm")
    void sanitizeProductDescription_allowsTableTags() {
        String tableHtml = "<table><thead><tr><th>Tên màu</th><th>Mã màu</th></tr></thead>"
                + "<tbody><tr><td>Đỏ đậm</td><td>BRL01</td></tr></tbody></table>";

        String result = HtmlSanitizerUtils.sanitizeProductDescription(tableHtml);

        assertTrue(result.contains("<table>"));
        assertTrue(result.contains("<th>Tên màu</th>"));
        assertTrue(result.contains("<td>Đỏ đậm</td>"));
    }

    @Test
    @DisplayName("Loại bỏ thẻ script, thuộc tính sự kiện onclick/onerror và javascript: URL")
    void sanitizeProductDescription_stripsXssPayloads() {
        String malicious = "<p onclick=\"alert(1)\">Mô tả</p>"
                + "<script>alert('xss')</script>"
                + "<img src=\"x\" onerror=\"alert(2)\">"
                + "<a href=\"javascript:alert(3)\">Link độc</a>";

        String result = HtmlSanitizerUtils.sanitizeProductDescription(malicious);

        assertFalse(result.contains("<script"));
        assertFalse(result.contains("onclick"));
        assertFalse(result.contains("onerror"));
        assertFalse(result.contains("javascript:"));
        assertTrue(result.contains("Mô tả"));
    }

    @Test
    @DisplayName("Quill empty paragraph (<p><br></p>) -> trả về chuỗi rỗng")
    void sanitizeProductDescription_emptyQuillParagraph_returnsEmpty() {
        assertEquals("", HtmlSanitizerUtils.sanitizeProductDescription("<p><br></p>"));
        assertEquals("", HtmlSanitizerUtils.sanitizeProductDescription("   "));
        assertNull(HtmlSanitizerUtils.sanitizeProductDescription(null));
    }
}
