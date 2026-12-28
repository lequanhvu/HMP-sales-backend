package com.hmp.sales.feature.file.controller;

import com.hmp.sales.common.exception.GlobalExceptionHandler;
import com.hmp.sales.feature.file.dto.FileUploadResponse;
import com.hmp.sales.feature.file.dto.PresignedUploadResponse;
import com.hmp.sales.feature.file.service.FileStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
@DisplayName("FileUploadController Unit Tests")
class FileUploadControllerTest {

    private MockMvc mockMvc;

    @Mock
    private FileStorageService fileStorageService;

    @InjectMocks
    private FileUploadController fileUploadController;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(fileUploadController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("POST /api/v1/files/upload - Tải ảnh lên thành công trả về 200 OK")
    void uploadFile_success_returns200() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "mau-xanh.png",
                "image/png",
                new byte[]{1, 2, 3}
        );

        FileUploadResponse response = new FileUploadResponse(
                "https://pub-test.r2.dev/colors/uuid-123.png",
                "mau-xanh.png",
                "uuid-123.png",
                "image/png",
                3L
        );

        when(fileStorageService.uploadImage(any(), eq("colors"))).thenReturn(response);

        mockMvc.perform(multipart("/api/v1/files/upload")
                        .file(file)
                        .param("folder", "colors"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.message").value("Tải tệp lên thành công."))
                .andExpect(jsonPath("$.data.fileUrl").value("https://pub-test.r2.dev/colors/uuid-123.png"))
                .andExpect(jsonPath("$.data.originalName").value("mau-xanh.png"))
                .andExpect(jsonPath("$.data.contentType").value("image/png"))
                .andExpect(jsonPath("$.data.size").value(3));
    }

    @Test
    @DisplayName("POST /api/v1/files/upload - Gửi từ 2 tệp trở lên ném 400 Bad Request")
    void uploadFile_multipleFiles_returns400() throws Exception {
        MockMultipartFile file1 = new MockMultipartFile("file", "mau1.png", "image/png", new byte[]{1});
        MockMultipartFile file2 = new MockMultipartFile("file", "mau2.png", "image/png", new byte[]{2});

        mockMvc.perform(multipart("/api/v1/files/upload")
                        .file(file1)
                        .file(file2)
                        .param("folder", "colors"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.statusCode").value(400))
                .andExpect(jsonPath("$.message").value("Mỗi lần tải lên chỉ được phép chọn tối đa 1 tệp tin."));
    }

    @Test
    @DisplayName("POST /api/v1/files/presigned-urls - Cấp danh sách Presigned PUT URL thành công")
    void generatePresignedUploadUrls_success_returns200() throws Exception {
        PresignedUploadResponse item = new PresignedUploadResponse(
                "https://r2.example.com/products/uuid.webp?X-Amz-Signature=123",
                "https://pub-test.r2.dev/products/uuid.webp",
                "products/uuid.webp",
                "anh-ton.webp",
                "image/webp",
                300L,
                Map.of("Content-Type", "image/webp", "Cache-Control", "public, max-age=31536000, immutable")
        );
        when(fileStorageService.generatePresignedUploadUrls(anyList())).thenReturn(List.of(item));

        String body = """
                {
                  "files": [
                    {
                      "fileName": "anh-ton.webp",
                      "contentType": "image/webp",
                      "fileSize": 150000,
                      "folder": "products"
                    }
                  ]
                }
                """;

        mockMvc.perform(post("/api/v1/files/presigned-urls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.data[0].uploadUrl").value("https://r2.example.com/products/uuid.webp?X-Amz-Signature=123"))
                .andExpect(jsonPath("$.data[0].fileUrl").value("https://pub-test.r2.dev/products/uuid.webp"))
                .andExpect(jsonPath("$.data[0].expiresInSeconds").value(300));
    }
}

