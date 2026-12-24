package com.hmp.sales.feature.product.service;

import com.hmp.sales.common.exception.BusinessRuleException;
import com.hmp.sales.common.exception.ResourceNotFoundException;
import com.hmp.sales.feature.category.entity.Category;
import com.hmp.sales.feature.category.repository.CategoryRepository;
import com.hmp.sales.feature.file.dto.FileUploadResponse;
import com.hmp.sales.feature.file.service.FileStorageService;
import com.hmp.sales.feature.product.dto.*;
import com.hmp.sales.feature.product.entity.*;
import com.hmp.sales.feature.product.repository.*;
import com.hmp.sales.feature.product.service.impl.ProductServiceImpl;
import com.hmp.sales.feature.user.entity.User;
import org.springframework.context.ApplicationEventPublisher;
import com.hmp.sales.feature.user.repository.UserRepository;
import com.hmp.sales.security.PermissionEvaluationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Unit tests cho {@link ProductServiceImpl}.
 * Kiểm thử quy tắc hiển thị giá bảo vệ qua PRODUCT_PRICE_VIEW,
 * giới hạn 11 ảnh, kiểm tra đơn hàng dở dang khi xóa mềm.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("ProductServiceImpl Unit Tests")
class ProductServiceImplTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private ProductVariantRepository productVariantRepository;

    @Mock
    private ProductImageRepository productImageRepository;

    @Mock
    private ProductColorRepository productColorRepository;

    @Mock
    private ProductPriceRepository productPriceRepository;

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private BrandRepository brandRepository;

    @Mock
    private UnitRepository unitRepository;

    @Mock
    private ColorRepository colorRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private PermissionEvaluationService permissionEvaluationService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private FileStorageService fileStorageService;

    @Mock
    private ProductTypeService productTypeService;

    @InjectMocks
    private ProductServiceImpl productService;

    private Product product;
    private Category category;
    private Brand brand;
    private ProductType productType;
    private User manager;

    @BeforeEach
    void setUp() {
        productService.setProductTypeService(productTypeService);
        manager = User.builder().id(1L).fullName("Manager Test").build();

        productType = ProductType.builder()
                .id(1L)
                .code("ROOFING_SHEET")
                .name("Tôn lợp mái")
                .build();

        category = Category.builder()
                .id(10L)
                .categoryName("Tôn sóng vuông")
                .isDeleted(false)
                .build();

        brand = Brand.builder()
                .id(5L)
                .brandName("Tôn Hoa Sen")
                .isDeleted(false)
                .build();

        product = Product.builder()
                .id(100L)
                .productName("Tôn Hoa Sen 11 sóng")
                .status(ProductStatus.ACTIVE)
                .category(category)
                .brand(brand)
                .createdBy(manager)
                .isDeleted(false)
                .images(new ArrayList<>())
                .variants(new ArrayList<>())
                .build();
    }

    @Test
    @DisplayName("searchProducts - Có quyền PRODUCT_PRICE_VIEW -> priceVisible = true")
    void searchProducts_withPermission_priceVisibleIsTrue() {
        when(permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW")).thenReturn(true);
        when(productRepository.findAll(any(org.springframework.data.jpa.domain.Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(product)));

        ProductFilterParams params = new ProductFilterParams(null, null, null, "createdAt", "asc", 0, 10);
        Page<ProductSummaryResponse> result = productService.searchProducts(params);

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).priceVisible()).isTrue();
    }

    @Test
    @DisplayName("searchProducts - Không có quyền PRODUCT_PRICE_VIEW -> priceVisible = false")
    void searchProducts_withoutPermission_priceVisibleIsFalse() {
        when(permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW")).thenReturn(false);
        when(productRepository.findAll(any(org.springframework.data.jpa.domain.Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(product)));

        ProductFilterParams params = new ProductFilterParams(null, null, null, "createdAt", "asc", 0, 10);
        Page<ProductSummaryResponse> result = productService.searchProducts(params);

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).priceVisible()).isFalse();
    }

    @Test
    @DisplayName("searchProducts - Thiếu quyền mà sortBy=price -> ném BusinessRuleException (chặn rò rỉ giá)")
    void searchProducts_sortByPrice_withoutPermission_throwsException() {
        when(permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW")).thenReturn(false);

        ProductFilterParams params = new ProductFilterParams(null, null, null, "price", "asc", 0, 10);

        assertThatThrownBy(() -> productService.searchProducts(params))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Không thể sắp xếp theo giá khi chưa được cấp quyền xem giá");
    }

    @Test
    @DisplayName("getProductDetail - Thiếu quyền xem giá thì prices trong variant bị null")
    void getProductDetail_withoutPermission_hidesPrices() {
        ProductVariant variant = ProductVariant.builder()
                .id(200L)
                .product(product)
                .variantCode("VAR-01")
                .variantName("Biến thể 1")
                .status(VariantStatus.ACTIVE)
                .isDeleted(false)
                .colors(new ArrayList<>())
                .prices(new ArrayList<>())
                .build();
        product.getVariants().add(variant);

        when(productRepository.findByIdAndIsDeletedFalse(100L)).thenReturn(Optional.of(product));
        when(permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW")).thenReturn(false);

        ProductDetailResponse detail = productService.getProductDetail(100L);

        assertThat(detail.priceVisible()).isFalse();
        assertThat(detail.variants().get(0).prices()).isNull();
    }

    @Test
    @DisplayName("uploadProductImage - Vượt quá 11 ảnh ném BusinessRuleException")
    void uploadProductImage_exceeds11Images_throwsException() {
        when(productRepository.findByIdAndIsDeletedFalse(100L)).thenReturn(Optional.of(product));
        when(productImageRepository.countByProductIdAndIsDeletedFalse(100L)).thenReturn(11L);

        ProductImageUploadRequest req = new ProductImageUploadRequest("https://img.com/extra.png", false, 12);

        assertThatThrownBy(() -> productService.uploadProductImage(100L, req))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("đã đủ tối đa 11 ảnh");
    }

    @Test
    @DisplayName("uploadProductImage - Thêm ảnh chính thứ 2 khi đã có ảnh chính ném BusinessRuleException")
    void uploadProductImage_duplicatePrimary_throwsException() {
        when(productRepository.findByIdAndIsDeletedFalse(100L)).thenReturn(Optional.of(product));
        when(productImageRepository.countByProductIdAndIsPrimaryTrueAndIsDeletedFalse(100L)).thenReturn(1L);

        ProductImageUploadRequest req = new ProductImageUploadRequest("https://img.com/primary2.png", true, 0);

        assertThatThrownBy(() -> productService.uploadProductImage(100L, req))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("đã có ảnh đại diện");
    }

    @Test
    @DisplayName("deleteProduct - Đang có đơn hàng dở dang ném BusinessRuleException (409)")
    void deleteProduct_incompleteOrder_throwsException() {
        when(productRepository.findByIdAndIsDeletedFalse(100L)).thenReturn(Optional.of(product));
        when(productRepository.hasIncompleteOrders(100L)).thenReturn(true);

        assertThatThrownBy(() -> productService.deleteProduct(100L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("đơn hàng chưa hoàn thành");
    }

    @Test
    @DisplayName("deleteProduct - Không có đơn dở dang thực hiện xóa mềm thành công")
    void deleteProduct_noIncompleteOrder_softDeletes() {
        when(productRepository.findByIdAndIsDeletedFalse(100L)).thenReturn(Optional.of(product));
        when(productRepository.hasIncompleteOrders(100L)).thenReturn(false);

        productService.deleteProduct(100L);

        assertThat(product.getIsDeleted()).isTrue();
        verify(productRepository).save(product);
        verify(productVariantRepository).softDeleteByProductId(100L);
        verify(productImageRepository).softDeleteByProductId(100L);
    }

    @Test
    @DisplayName("lockProduct và unlockProduct - Cập nhật trạng thái sản phẩm")
    void lockAndUnlockProduct_updatesStatus() {
        when(productRepository.findByIdAndIsDeletedFalse(100L)).thenReturn(Optional.of(product));
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));
        when(permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW")).thenReturn(true);

        ProductDetailResponse locked = productService.lockProduct(100L);
        assertThat(locked.status()).isEqualTo(ProductStatus.INACTIVE);

        ProductDetailResponse unlocked = productService.unlockProduct(100L);
        assertThat(unlocked.status()).isEqualTo(ProductStatus.ACTIVE);
    }

    @Test
    @DisplayName("uploadProductImages - Tải lên danh sách nhiều ảnh phụ thành công")
    void uploadProductImages_success() {
        when(productRepository.findByIdAndIsDeletedFalse(100L)).thenReturn(Optional.of(product));
        when(productImageRepository.countByProductIdAndIsPrimaryFalseAndIsDeletedFalse(100L)).thenReturn(2L);
        when(productImageRepository.countByProductIdAndIsDeletedFalse(100L)).thenReturn(3L);

        List<ProductImageUploadRequest> requests = List.of(
                new ProductImageUploadRequest("https://img.com/p1.png", false, 1),
                new ProductImageUploadRequest("https://img.com/p2.png", false, 2)
        );

        when(productImageRepository.saveAll(anyList())).thenAnswer(inv -> {
            List<ProductImage> list = inv.getArgument(0);
            long id = 500L;
            for (ProductImage pi : list) {
                pi.setId(id++);
            }
            return list;
        });

        List<ProductImageResponse> responses = productService.uploadProductImages(100L, requests);

        assertThat(responses).hasSize(2);
        assertThat(responses.get(0).imageUrl()).isEqualTo("https://img.com/p1.png");
        assertThat(responses.get(1).imageUrl()).isEqualTo("https://img.com/p2.png");
    }

    @Test
    @DisplayName("uploadProductImages - Danh sách vượt quá 10 ảnh ném BusinessRuleException")
    void uploadProductImages_exceeds10ListSize_throwsException() {
        when(productRepository.findByIdAndIsDeletedFalse(100L)).thenReturn(Optional.of(product));

        List<ProductImageUploadRequest> requests = new java.util.ArrayList<>();
        for (int i = 0; i < 11; i++) {
            requests.add(new ProductImageUploadRequest("https://img.com/" + i + ".png", false, i));
        }

        assertThatThrownBy(() -> productService.uploadProductImages(100L, requests))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("vượt quá 10 ảnh");
    }

    @Test
    @DisplayName("uploadProductImages - Có nhiều hơn 1 ảnh chính ném BusinessRuleException")
    void uploadProductImages_multiplePrimary_throwsException() {
        when(productRepository.findByIdAndIsDeletedFalse(100L)).thenReturn(Optional.of(product));

        List<ProductImageUploadRequest> requests = List.of(
                new ProductImageUploadRequest("https://img.com/p1.png", true, 1),
                new ProductImageUploadRequest("https://img.com/p2.png", true, 2)
        );

        assertThatThrownBy(() -> productService.uploadProductImages(100L, requests))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("nhiều hơn 1 ảnh đại diện");
    }

    @Test
    @DisplayName("deleteProductImages - Xóa danh sách ảnh thành công")
    void deleteProductImages_success() {
        when(productRepository.findByIdAndIsDeletedFalse(100L)).thenReturn(Optional.of(product));

        ProductImage img1 = ProductImage.builder().id(501L).product(product).isDeleted(false).build();
        ProductImage img2 = ProductImage.builder().id(502L).product(product).isDeleted(false).build();

        when(productImageRepository.findByProductIdAndIdInAndIsDeletedFalse(100L, List.of(501L, 502L)))
                .thenReturn(List.of(img1, img2));

        productService.deleteProductImages(100L, List.of(501L, 502L));

        verify(productImageRepository).softDeleteByProductIdAndIds(100L, List.of(501L, 502L));
    }

    @Test
    @DisplayName("deleteProductImages - Danh sách rỗng ném BusinessRuleException")
    void deleteProductImages_emptyList_throwsException() {
        assertThatThrownBy(() -> productService.deleteProductImages(100L, List.of()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("không được để trống");
    }

    @Test
    @DisplayName("uploadProductImage - Tải 1 tệp ảnh trực tiếp lên Cloudflare R2 thành công")
    void uploadProductImage_withFile_success() {
        when(productRepository.findByIdAndIsDeletedFalse(100L)).thenReturn(Optional.of(product));
        when(productImageRepository.countByProductIdAndIsDeletedFalse(100L)).thenReturn(2L);
        when(productImageRepository.countByProductIdAndIsPrimaryFalseAndIsDeletedFalse(100L)).thenReturn(1L);

        MockMultipartFile file = new MockMultipartFile("image", "test.png", "image/png", new byte[]{1, 2, 3});
        when(fileStorageService.uploadImage(file, "products")).thenReturn(
                new FileUploadResponse("https://r2.cdn.com/products/test-uuid.png", "test.png", "test-uuid.png", "image/png", 3L)
        );

        when(productImageRepository.saveAll(anyList())).thenAnswer(inv -> {
            List<ProductImage> list = inv.getArgument(0);
            list.get(0).setId(999L);
            return list;
        });

        ProductImageResponse response = productService.uploadProductImage(100L, file, null, false, 3);

        assertThat(response).isNotNull();
        assertThat(response.imageUrl()).isEqualTo("https://r2.cdn.com/products/test-uuid.png");
        verify(fileStorageService).uploadImage(file, "products");
    }

    @Test
    @DisplayName("uploadProductImage - Tải tệp ảnh khi FileStorageService chưa bật ném BusinessRuleException")
    void uploadProductImage_withFile_serviceNull_throwsException() {
        ProductServiceImpl serviceWithoutStorage = new ProductServiceImpl(
                productRepository, productImageRepository, productVariantRepository,
                productColorRepository, productPriceRepository, categoryRepository,
                brandRepository, colorRepository, unitRepository, userRepository,
                permissionEvaluationService, null, null
        );

        MockMultipartFile file = new MockMultipartFile("image", "test.png", "image/png", new byte[]{1, 2, 3});

        assertThatThrownBy(() -> serviceWithoutStorage.uploadProductImage(100L, file, null, false, 0))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Dịch vụ lưu trữ tệp chưa sẵn sàng");
    }

    @Test
    @DisplayName("uploadProductImages - Tải hàng loạt tệp ảnh trực tiếp lên Cloudflare R2 thành công")
    void uploadProductImages_withFiles_success() {
        when(productRepository.findByIdAndIsDeletedFalse(100L)).thenReturn(Optional.of(product));
        when(productImageRepository.countByProductIdAndIsDeletedFalse(100L)).thenReturn(1L);
        when(productImageRepository.countByProductIdAndIsPrimaryFalseAndIsDeletedFalse(100L)).thenReturn(1L);

        MockMultipartFile file1 = new MockMultipartFile("images", "p1.png", "image/png", new byte[]{1, 2});
        MockMultipartFile file2 = new MockMultipartFile("images", "p2.png", "image/png", new byte[]{3, 4});

        when(fileStorageService.uploadImage(file1, "products")).thenReturn(
                new FileUploadResponse("https://r2.cdn.com/products/uuid1.png", "p1.png", "uuid1.png", "image/png", 2L)
        );
        when(fileStorageService.uploadImage(file2, "products")).thenReturn(
                new FileUploadResponse("https://r2.cdn.com/products/uuid2.png", "p2.png", "uuid2.png", "image/png", 2L)
        );

        when(productImageRepository.saveAll(anyList())).thenAnswer(inv -> {
            List<ProductImage> list = inv.getArgument(0);
            long id = 600L;
            for (ProductImage pi : list) {
                pi.setId(id++);
            }
            return list;
        });

        List<ProductImageResponse> responses = productService.uploadProductImages(
                100L, List.of(file1, file2), false, 2);

        assertThat(responses).hasSize(2);
        assertThat(responses.get(0).imageUrl()).isEqualTo("https://r2.cdn.com/products/uuid1.png");
        assertThat(responses.get(1).imageUrl()).isEqualTo("https://r2.cdn.com/products/uuid2.png");
    }

    @Test
    @DisplayName("uploadProductImages - Danh sách tệp ảnh rỗng ném BusinessRuleException")
    void uploadProductImages_withFiles_emptyList_throwsException() {
        assertThatThrownBy(() -> productService.uploadProductImages(100L, List.of(), false, 0))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("không được để trống");
    }

    @Test
    @DisplayName("createProduct - Kèm tệp ảnh đại diện và ảnh phụ tạo thành công trong 1 bước")
    void createProduct_withFiles_success() {
        when(categoryRepository.findByIdAndIsDeletedFalse(10L)).thenReturn(Optional.of(category));
        when(userRepository.findById(1L)).thenReturn(Optional.of(manager));
        when(brandRepository.findByIdAndIsDeletedFalse(5L)).thenReturn(Optional.of(brand));
        when(productRepository.save(any(Product.class))).thenReturn(product);
        when(productRepository.findByIdAndIsDeletedFalse(100L)).thenReturn(Optional.of(product));
        when(permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW")).thenReturn(true);

        MockMultipartFile primaryFile = new MockMultipartFile("primaryImage", "main.png", "image/png", new byte[]{1});
        MockMultipartFile secondaryFile = new MockMultipartFile("secondaryImages", "sub.png", "image/png", new byte[]{2});

        when(fileStorageService.uploadImage(primaryFile, "products")).thenReturn(
                new FileUploadResponse("https://r2.cdn.com/products/main.png", "main.png", "uuid-main.png", "image/png", 1L)
        );
        when(fileStorageService.uploadImage(secondaryFile, "products")).thenReturn(
                new FileUploadResponse("https://r2.cdn.com/products/sub.png", "sub.png", "uuid-sub.png", "image/png", 1L)
        );

        when(productTypeService.getById(1L)).thenReturn(productType);
        when(productVariantRepository.save(any(ProductVariant.class))).thenAnswer(inv -> inv.getArgument(0));
        when(productImageRepository.saveAll(anyList())).thenAnswer(inv -> {
            List<ProductImage> list = inv.getArgument(0);
            return list;
        });

        ProductVariantRequest defaultVariant = new ProductVariantRequest(
                "V-01", "11 sóng 0.40mm", "11 sóng", new BigDecimal("0.40"), null, List.of(), Map.of());
        ProductCreateRequest req = new ProductCreateRequest(
                "Tôn Hoa Sen 11 sóng", "Mô tả", 5L, 1L, List.of(defaultVariant), List.of());
        ProductDetailResponse response = productService.createProduct(
                10L, req, primaryFile, List.of(secondaryFile), 1L);

        assertThat(response).isNotNull();
        assertThat(response.productName()).isEqualTo("Tôn Hoa Sen 11 sóng");
        verify(fileStorageService).uploadImage(primaryFile, "products");
        verify(fileStorageService).uploadImage(secondaryFile, "products");
    }

    @Test
    @DisplayName("createProduct - Dùng ProductCreateUploadRequest thành công")
    void createProduct_withUploadRequest_success() {
        when(categoryRepository.findByIdAndIsDeletedFalse(10L)).thenReturn(Optional.of(category));
        when(brandRepository.findByIdAndIsDeletedFalse(5L)).thenReturn(Optional.of(brand));
        when(userRepository.findById(1L)).thenReturn(Optional.of(manager));
        when(productRepository.save(any(Product.class))).thenReturn(product);
        when(productRepository.findByIdAndIsDeletedFalse(100L)).thenReturn(Optional.of(product));
        when(permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW")).thenReturn(true);

        MockMultipartFile primaryFile = new MockMultipartFile("primaryImage", "main2.png", "image/png", new byte[]{1});
        when(fileStorageService.uploadImage(primaryFile, "products")).thenReturn(
                new FileUploadResponse("https://r2.cdn.com/products/main2.png", "main2.png", "uuid-main2.png", "image/png", 1L)
        );

        when(productTypeService.getById(1L)).thenReturn(productType);
        when(productVariantRepository.save(any(ProductVariant.class))).thenAnswer(inv -> inv.getArgument(0));
        when(productImageRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        ProductVariantRequest defaultVariant = new ProductVariantRequest(
                "V-01", "11 sóng 0.40mm", "11 sóng", new BigDecimal("0.40"), null, List.of(), Map.of());
        ProductCreateUploadRequest uploadReq = new ProductCreateUploadRequest(
                null, "Tôn Hoa Sen 11 sóng", "Mô tả", 5L, 1L,
                List.of(defaultVariant), null, List.of(primaryFile), null, List.of());
        ProductDetailResponse response = productService.createProduct(10L, uploadReq, 1L);

        assertThat(response).isNotNull();
        assertThat(response.productName()).isEqualTo("Tôn Hoa Sen 11 sóng");
        verify(fileStorageService).uploadImage(primaryFile, "products");
    }

    @Test
    @DisplayName("uploadProductImage - Dùng ProductImageUploadMultipartRequest thành công")
    void uploadProductImage_withMultipartRequest_success() {
        when(productRepository.findByIdAndIsDeletedFalse(100L)).thenReturn(Optional.of(product));
        when(productImageRepository.countByProductIdAndIsPrimaryTrueAndIsDeletedFalse(100L)).thenReturn(0L);
        when(productImageRepository.countByProductIdAndIsDeletedFalse(100L)).thenReturn(0L);

        MockMultipartFile file = new MockMultipartFile("image", "new-img.png", "image/png", new byte[]{1, 2});
        when(fileStorageService.uploadImage(file, "products")).thenReturn(
                new FileUploadResponse("https://r2.cdn.com/products/new-img.png", "new-img.png", "uuid-new-img.png", "image/png", 2L)
        );

        when(productImageRepository.saveAll(anyList())).thenAnswer(inv -> {
            List<ProductImage> list = inv.getArgument(0);
            return list;
        });

        ProductImageUploadMultipartRequest req = new ProductImageUploadMultipartRequest(file, true, 0);
        ProductImageResponse response = productService.uploadProductImage(100L, req);

        assertThat(response).isNotNull();
        assertThat(response.imageUrl()).isEqualTo("https://r2.cdn.com/products/new-img.png");
        assertThat(response.isPrimary()).isTrue();
    }

    @Test
    @DisplayName("uploadProductImages - Dùng ProductImageBatchUploadRequest thành công")
    void uploadProductImages_withBatchRequest_success() {
        when(productRepository.findByIdAndIsDeletedFalse(100L)).thenReturn(Optional.of(product));
        when(productImageRepository.countByProductIdAndIsPrimaryFalseAndIsDeletedFalse(100L)).thenReturn(0L);
        when(productImageRepository.countByProductIdAndIsDeletedFalse(100L)).thenReturn(0L);

        MockMultipartFile file1 = new MockMultipartFile("images", "batch1.png", "image/png", new byte[]{1});
        when(fileStorageService.uploadImage(file1, "products")).thenReturn(
                new FileUploadResponse("https://r2.cdn.com/products/batch1.png", "batch1.png", "uuid-batch1.png", "image/png", 1L)
        );

        when(productImageRepository.saveAll(anyList())).thenAnswer(inv -> {
            List<ProductImage> list = inv.getArgument(0);
            return list;
        });

        ProductImageBatchUploadRequest req = new ProductImageBatchUploadRequest(List.of(file1), false, 1);
        List<ProductImageResponse> responses = productService.uploadProductImages(100L, req);

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).imageUrl()).isEqualTo("https://r2.cdn.com/products/batch1.png");
    }

    @Test
    @DisplayName("uploadProductImage - ProductImageUploadMultipartRequest có từ 2 ảnh trở lên ném BusinessRuleException")
    void uploadProductImage_withMultipartRequest_moreThanOneFile_throwsException() {
        MockMultipartFile file1 = new MockMultipartFile("image", "img1.png", "image/png", new byte[]{1});
        MockMultipartFile file2 = new MockMultipartFile("image", "img2.png", "image/png", new byte[]{2});

        ProductImageUploadMultipartRequest req = new ProductImageUploadMultipartRequest(
                List.of(file1, file2), null, null, null, null, false, 0);

        assertThatThrownBy(() -> productService.uploadProductImage(100L, req))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Mỗi lần tải lên chỉ được phép chọn tối đa 1 tệp ảnh. Vui lòng sử dụng API tải lên hàng loạt nếu muốn tải nhiều ảnh.");
    }

    @Test
    @DisplayName("createProduct - ProductCreateUploadRequest có nhiều hơn 1 ảnh đại diện ném BusinessRuleException")
    void createProduct_withUploadRequest_multiplePrimaryImages_throwsException() {
        MockMultipartFile primary1 = new MockMultipartFile("primaryImage", "main1.png", "image/png", new byte[]{1});
        MockMultipartFile primary2 = new MockMultipartFile("primaryImage", "main2.png", "image/png", new byte[]{2});

        ProductCreateUploadRequest req = new ProductCreateUploadRequest(
                null, "Sản phẩm", "Mô tả", 5L, 1L, null, null,
                List.of(primary1, primary2), null, List.of());

        assertThatThrownBy(() -> productService.createProduct(10L, req, 1L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Mỗi sản phẩm chỉ được phép có tối đa 1 ảnh đại diện.");
    }

    @Test
    @DisplayName("createProduct - ProductCreateUploadRequest có nhiều hơn 10 ảnh phụ ném BusinessRuleException")
    void createProduct_withUploadRequest_moreThan10SecondaryImages_throwsException() {
        MockMultipartFile primary = new MockMultipartFile("primaryImage", "main.png", "image/png", new byte[]{1});
        List<MultipartFile> secondaryList = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            secondaryList.add(new MockMultipartFile("secondaryImages", "sub" + i + ".png", "image/png", new byte[]{1}));
        }

        ProductCreateUploadRequest req = new ProductCreateUploadRequest(
                null, "Sản phẩm", "Mô tả", 5L, 1L, null, null,
                List.of(primary), null, secondaryList);

        assertThatThrownBy(() -> productService.createProduct(10L, req, 1L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Số lượng ảnh phụ tải lên một lần không được vượt quá 10 ảnh.");
    }

    @Test
    @DisplayName("uploadProductImages - ProductImageBatchUploadRequest có nhiều hơn 10 ảnh ném BusinessRuleException")
    void uploadProductImages_withBatchRequest_moreThan10Files_throwsException() {
        List<MultipartFile> files = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            files.add(new MockMultipartFile("images", "batch" + i + ".png", "image/png", new byte[]{1}));
        }

        ProductImageBatchUploadRequest req = new ProductImageBatchUploadRequest(
                files, null, null, null, false, 0);

        assertThatThrownBy(() -> productService.uploadProductImages(100L, req))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Số lượng ảnh tải lên một lần không được vượt quá 10 ảnh.");
    }

    @Test
    @DisplayName("addVariant - Lưu biến thể thành công kèm khổ rộng (width)")
    void addVariant_withWidth_success() {
        when(productRepository.findByIdAndIsDeletedFalse(100L)).thenReturn(Optional.of(product));
        when(productVariantRepository.save(any(ProductVariant.class))).thenAnswer(inv -> {
            ProductVariant pv = inv.getArgument(0);
            pv.setId(500L);
            return pv;
        });
        when(permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW")).thenReturn(true);

        ProductVariantRequest req = new ProductVariantRequest(
                "VAR-W1", "Tôn 11 sóng khổ 1070", "11 sóng vuông",
                new BigDecimal("0.45"), new BigDecimal("1070.000"), List.of(), Map.of());

        ProductVariantResponse resp = productService.addVariant(100L, req);

        assertThat(resp).isNotNull();
        assertThat(resp.variantName()).isEqualTo("Tôn 11 sóng khổ 1070");
        assertThat(resp.thickness()).isEqualTo(new BigDecimal("0.45"));
        assertThat(resp.width()).isEqualTo(new BigDecimal("1070.000"));
        verify(productVariantRepository).save(any(ProductVariant.class));
    }

    @Test
    @DisplayName("updateVariant - Cập nhật khổ rộng (width) của biến thể thành công")
    void updateVariant_withWidth_success() {
        when(productRepository.findByIdAndIsDeletedFalse(100L)).thenReturn(Optional.of(product));
        ProductVariant existing = ProductVariant.builder()
                .id(500L)
                .product(product)
                .variantCode("VAR-OLD")
                .variantName("Biến thể cũ")
                .thickness(new BigDecimal("0.40"))
                .width(new BigDecimal("1000"))
                .status(VariantStatus.ACTIVE)
                .isDeleted(false)
                .colors(new ArrayList<>())
                .prices(new ArrayList<>())
                .build();

        when(productVariantRepository.findByIdAndIsDeletedFalse(500L)).thenReturn(Optional.of(existing));
        when(productVariantRepository.save(any(ProductVariant.class))).thenAnswer(inv -> inv.getArgument(0));
        when(permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW")).thenReturn(true);

        ProductVariantRequest req = new ProductVariantRequest(
                "VAR-NEW", "Biến thể mới", "9 sóng vuông",
                new BigDecimal("0.50"), new BigDecimal("1070.500"), null, null);

        ProductVariantResponse resp = productService.updateVariant(100L, 500L, req);

        assertThat(resp.width()).isEqualTo(new BigDecimal("1070.500"));
        assertThat(resp.thickness()).isEqualTo(new BigDecimal("0.50"));
        assertThat(resp.typeValue()).isEqualTo("9 sóng vuông");
    }

    @Test
    @DisplayName("updateVariant - Danh sách màu mới ghi đè hoàn toàn danh sách màu cũ")
    void updateVariant_overwriteColors_replacesOldColorsWithNewColors() {
        when(productRepository.findByIdAndIsDeletedFalse(100L)).thenReturn(Optional.of(product));

        Color color1 = Color.builder().id(1L).colorName("Đỏ đậm").status(ColorStatus.ACTIVE).isDeleted(false).build();
        Color color2 = Color.builder().id(2L).colorName("Xanh ngọc").status(ColorStatus.ACTIVE).isDeleted(false).build();
        Color color3 = Color.builder().id(3L).colorName("Xanh rêu").status(ColorStatus.ACTIVE).isDeleted(false).build();

        ProductVariant existing = ProductVariant.builder()
                .id(500L)
                .product(product)
                .variantCode("VAR-OLD")
                .variantName("Biến thể cũ")
                .status(VariantStatus.ACTIVE)
                .isDeleted(false)
                .colors(new ArrayList<>())
                .prices(new ArrayList<>())
                .build();

        ProductColor pc1 = ProductColor.builder()
                .id(new ProductColorId(500L, 1L))
                .variant(existing)
                .color(color1)
                .isDeleted(false)
                .build();
        ProductColor pc2 = ProductColor.builder()
                .id(new ProductColorId(500L, 2L))
                .variant(existing)
                .color(color2)
                .isDeleted(false)
                .build();
        existing.getColors().addAll(List.of(pc1, pc2));

        when(productVariantRepository.findByIdAndIsDeletedFalse(500L)).thenReturn(Optional.of(existing));
        when(productVariantRepository.save(any(ProductVariant.class))).thenAnswer(inv -> inv.getArgument(0));
        when(productColorRepository.findByVariantId(500L)).thenReturn(List.of(pc1, pc2));
        when(colorRepository.findByIdAndIsDeletedFalse(3L)).thenReturn(Optional.of(color3));
        when(productColorRepository.save(any(ProductColor.class))).thenAnswer(inv -> inv.getArgument(0));
        when(permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW")).thenReturn(true);

        ProductVariantRequest req = new ProductVariantRequest(
                null, "Biến thể cũ", null, null, null, List.of(2L, 3L), null);

        ProductVariantResponse resp = productService.updateVariant(100L, 500L, req);

        assertThat(pc1.getIsDeleted()).isTrue();
        assertThat(pc2.getIsDeleted()).isFalse();
        assertThat(resp.colors()).containsExactly("Xanh ngọc", "Xanh rêu");
    }

    @Test
    @DisplayName("updateVariant - Truyền colorIds rỗng sẽ xóa mềm toàn bộ màu cũ")
    void updateVariant_emptyColorIds_clearsAllExistingColors() {
        when(productRepository.findByIdAndIsDeletedFalse(100L)).thenReturn(Optional.of(product));

        Color color1 = Color.builder().id(1L).colorName("Đỏ đậm").status(ColorStatus.ACTIVE).isDeleted(false).build();
        ProductVariant existing = ProductVariant.builder()
                .id(500L)
                .product(product)
                .variantCode("VAR-OLD")
                .variantName("Biến thể cũ")
                .status(VariantStatus.ACTIVE)
                .isDeleted(false)
                .colors(new ArrayList<>())
                .prices(new ArrayList<>())
                .build();

        ProductColor pc1 = ProductColor.builder()
                .id(new ProductColorId(500L, 1L))
                .variant(existing)
                .color(color1)
                .isDeleted(false)
                .build();
        existing.getColors().add(pc1);

        when(productVariantRepository.findByIdAndIsDeletedFalse(500L)).thenReturn(Optional.of(existing));
        when(productVariantRepository.save(any(ProductVariant.class))).thenAnswer(inv -> inv.getArgument(0));
        when(productColorRepository.findByVariantId(500L)).thenReturn(List.of(pc1));
        when(productColorRepository.save(any(ProductColor.class))).thenAnswer(inv -> inv.getArgument(0));
        when(permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW")).thenReturn(true);

        ProductVariantRequest req = new ProductVariantRequest(
                null, "Biến thể cũ", null, null, null, List.of(), null);

        ProductVariantResponse resp = productService.updateVariant(100L, 500L, req);

        assertThat(pc1.getIsDeleted()).isTrue();
        assertThat(resp.colors()).isEmpty();
    }

    @Test
    @DisplayName("updateVariant - Giữ nguyên đơn giá không làm mất giá cũ (không gọi bulk softDelete)")
    void updateVariant_unchangedPrices_keepsExistingPricesWithoutBulkSoftDelete() {
        when(productRepository.findByIdAndIsDeletedFalse(100L)).thenReturn(Optional.of(product));

        Unit unitMet = Unit.builder().id(1L).unitName("m").status(UnitStatus.ACTIVE).isDeleted(false).build();
        ProductVariant existing = ProductVariant.builder()
                .id(500L)
                .product(product)
                .variantName("Biến thể 1")
                .status(VariantStatus.ACTIVE)
                .isDeleted(false)
                .colors(new ArrayList<>())
                .prices(new ArrayList<>())
                .build();

        ProductPrice existingPrice = ProductPrice.builder()
                .id(new ProductPriceId(500L, 1L))
                .variant(existing)
                .unit(unitMet)
                .price(120000)
                .isDeleted(false)
                .build();
        existing.getPrices().add(existingPrice);

        when(productVariantRepository.findByIdAndIsDeletedFalse(500L)).thenReturn(Optional.of(existing));
        when(productVariantRepository.save(any(ProductVariant.class))).thenAnswer(inv -> inv.getArgument(0));
        when(productPriceRepository.findByVariantId(500L)).thenReturn(List.of(existingPrice));
        when(productPriceRepository.save(any(ProductPrice.class))).thenAnswer(inv -> inv.getArgument(0));
        when(permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW")).thenReturn(true);

        ProductVariantRequest req = new ProductVariantRequest(
                null, "Biến thể 1", null, null, null, null, Map.of(1L, 120000));

        ProductVariantResponse resp = productService.updateVariant(100L, 500L, req);

        verify(productPriceRepository, never()).softDeleteByVariantId(any());
        assertThat(existingPrice.getIsDeleted()).isFalse();
        assertThat(existingPrice.getPrice()).isEqualTo(120000);
        assertThat(resp.prices()).hasSize(1);
        assertThat(resp.prices().get(0).price()).isEqualTo(120000);
    }

    @Test
    @DisplayName("updateVariant - Cập nhật bảng giá đồng bộ thêm mới, giữ lại và xóa mềm giá cũ bị bỏ")
    void updateVariant_overwritePrices_updatesReusesAndSoftDeletesRemoved() {
        when(productRepository.findByIdAndIsDeletedFalse(100L)).thenReturn(Optional.of(product));

        Unit unitMet = Unit.builder().id(1L).unitName("m").status(UnitStatus.ACTIVE).isDeleted(false).build();
        Unit unitTam = Unit.builder().id(2L).unitName("tấm").status(UnitStatus.ACTIVE).isDeleted(false).build();
        ProductVariant existing = ProductVariant.builder()
                .id(500L)
                .product(product)
                .variantName("Biến thể 1")
                .status(VariantStatus.ACTIVE)
                .isDeleted(false)
                .colors(new ArrayList<>())
                .prices(new ArrayList<>())
                .build();

        ProductPrice priceMet = ProductPrice.builder()
                .id(new ProductPriceId(500L, 1L))
                .variant(existing)
                .unit(unitMet)
                .price(100000)
                .isDeleted(false)
                .build();
        existing.getPrices().add(priceMet);

        when(productVariantRepository.findByIdAndIsDeletedFalse(500L)).thenReturn(Optional.of(existing));
        when(productVariantRepository.save(any(ProductVariant.class))).thenAnswer(inv -> inv.getArgument(0));
        when(productPriceRepository.findByVariantId(500L)).thenReturn(List.of(priceMet));
        when(unitRepository.findByIdAndIsDeletedFalse(2L)).thenReturn(Optional.of(unitTam));
        when(productPriceRepository.save(any(ProductPrice.class))).thenAnswer(inv -> inv.getArgument(0));
        when(permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW")).thenReturn(true);

        ProductVariantRequest req = new ProductVariantRequest(
                null, "Biến thể 1", null, null, null, null, Map.of(2L, 350000));

        ProductVariantResponse resp = productService.updateVariant(100L, 500L, req);

        assertThat(priceMet.getIsDeleted()).isTrue();
        assertThat(resp.prices()).hasSize(1);
        assertThat(resp.prices().get(0).unitName()).isEqualTo("tấm");
        assertThat(resp.prices().get(0).price()).isEqualTo(350000);
    }

    @Test
    @DisplayName("updateVariant - Truyền prices rỗng sẽ xóa mềm toàn bộ giá cũ")
    void updateVariant_emptyPrices_clearsAllExistingPrices() {
        when(productRepository.findByIdAndIsDeletedFalse(100L)).thenReturn(Optional.of(product));

        Unit unitMet = Unit.builder().id(1L).unitName("m").status(UnitStatus.ACTIVE).isDeleted(false).build();
        ProductVariant existing = ProductVariant.builder()
                .id(500L)
                .product(product)
                .variantName("Biến thể 1")
                .status(VariantStatus.ACTIVE)
                .isDeleted(false)
                .colors(new ArrayList<>())
                .prices(new ArrayList<>())
                .build();

        ProductPrice priceMet = ProductPrice.builder()
                .id(new ProductPriceId(500L, 1L))
                .variant(existing)
                .unit(unitMet)
                .price(100000)
                .isDeleted(false)
                .build();
        existing.getPrices().add(priceMet);

        when(productVariantRepository.findByIdAndIsDeletedFalse(500L)).thenReturn(Optional.of(existing));
        when(productVariantRepository.save(any(ProductVariant.class))).thenAnswer(inv -> inv.getArgument(0));
        when(productPriceRepository.findByVariantId(500L)).thenReturn(List.of(priceMet));
        when(productPriceRepository.save(any(ProductPrice.class))).thenAnswer(inv -> inv.getArgument(0));
        when(permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW")).thenReturn(true);

        ProductVariantRequest req = new ProductVariantRequest(
                null, "Biến thể 1", null, null, null, null, Map.of());

        ProductVariantResponse resp = productService.updateVariant(100L, 500L, req);

        assertThat(priceMet.getIsDeleted()).isTrue();
        assertThat(resp.prices()).isEmpty();
    }

    @Test
    @DisplayName("createProduct - Thiếu productTypeId ném BusinessRuleException")
    void createProduct_missingProductTypeId_throwsBusinessRuleException() {
        when(categoryRepository.findByIdAndIsDeletedFalse(10L)).thenReturn(Optional.of(category));
        when(userRepository.findById(1L)).thenReturn(Optional.of(manager));

        ProductVariantRequest v = new ProductVariantRequest("V-1", "Biến thể 1", null, null, null, null, null);
        ProductCreateRequest req = new ProductCreateRequest("Sản phẩm mới", "Mô tả", 5L, null, List.of(v), List.of());

        assertThatThrownBy(() -> productService.createProduct(10L, req, 1L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Loại sản phẩm không được để trống.");
    }

    @Test
    @DisplayName("createProduct - Danh sách biến thể rỗng ném BusinessRuleException")
    void createProduct_emptyVariants_throwsBusinessRuleException() {
        when(categoryRepository.findByIdAndIsDeletedFalse(10L)).thenReturn(Optional.of(category));
        when(userRepository.findById(1L)).thenReturn(Optional.of(manager));

        ProductCreateRequest req = new ProductCreateRequest("Sản phẩm mới", "Mô tả", 5L, 1L, List.of(), List.of());

        assertThatThrownBy(() -> productService.createProduct(10L, req, 1L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Sản phẩm phải có ít nhất 1 biến thể.");
    }

    @Test
    @DisplayName("createProduct - Dùng variantsJson trong ProductCreateUploadRequest thành công")
    void createProduct_withUploadRequestVariantsJson_success() {
        when(categoryRepository.findByIdAndIsDeletedFalse(10L)).thenReturn(Optional.of(category));
        when(brandRepository.findByIdAndIsDeletedFalse(5L)).thenReturn(Optional.of(brand));
        when(userRepository.findById(1L)).thenReturn(Optional.of(manager));
        when(productTypeService.getById(1L)).thenReturn(productType);
        when(productRepository.save(any(Product.class))).thenReturn(product);
        when(productVariantRepository.save(any(ProductVariant.class))).thenAnswer(inv -> inv.getArgument(0));
        when(productRepository.findByIdAndIsDeletedFalse(100L)).thenReturn(Optional.of(product));
        when(permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW")).thenReturn(true);

        String variantsJson = "[{\"variantCode\":\"V-JSON\",\"variantName\":\"Biến thể JSON\",\"thickness\":0.45}]";
        ProductCreateUploadRequest uploadReq = new ProductCreateUploadRequest(
                null, "Tôn JSON", "Mô tả", 5L, 1L, null, variantsJson, null, null, null);

        ProductDetailResponse response = productService.createProduct(10L, uploadReq, 1L);
        assertThat(response).isNotNull();
        verify(productVariantRepository).save(any(ProductVariant.class));
    }

    @Test
    @DisplayName("updateProduct - Cập nhật productTypeId thành công")
    void updateProduct_withProductTypeId_success() {
        ProductType gutterType = ProductType.builder().id(2L).code("GUTTER").name("Máng xối").build();
        when(productRepository.findByIdAndIsDeletedFalse(100L)).thenReturn(Optional.of(product));
        when(productTypeService.getById(2L)).thenReturn(gutterType);
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));
        when(permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW")).thenReturn(true);

        ProductUpdateRequest req = new ProductUpdateRequest(null, null, null, null, 2L);
        ProductDetailResponse response = productService.updateProduct(100L, req);

        assertThat(response.productType()).isNotNull();
        assertThat(response.productType().id()).isEqualTo(2L);
        assertThat(response.productType().code()).isEqualTo("GUTTER");
    }
}
