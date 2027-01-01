package com.hmp.sales.feature.product.service;

import com.hmp.sales.feature.category.entity.Category;
import com.hmp.sales.feature.category.repository.CategoryRepository;
import com.hmp.sales.feature.product.dto.ProductFilterParams;
import com.hmp.sales.feature.product.dto.ProductSummaryResponse;
import com.hmp.sales.feature.product.entity.Brand;
import com.hmp.sales.feature.product.entity.Product;
import com.hmp.sales.feature.product.entity.ProductStatus;
import com.hmp.sales.feature.product.repository.BrandRepository;
import com.hmp.sales.feature.product.repository.ColorRepository;
import com.hmp.sales.feature.product.repository.FeaturedProductRepository;
import com.hmp.sales.feature.product.repository.ProductColorRepository;
import com.hmp.sales.feature.product.repository.ProductImageRepository;
import com.hmp.sales.feature.product.repository.ProductPriceRepository;
import com.hmp.sales.feature.product.repository.ProductRepository;
import com.hmp.sales.feature.product.repository.ProductStatsRepository;
import com.hmp.sales.feature.product.repository.ProductVariantRepository;
import com.hmp.sales.feature.product.repository.UnitRepository;
import com.hmp.sales.feature.product.service.impl.ProductServiceImpl;
import com.hmp.sales.feature.search.repository.UserProductSearchHistoryRepository;
import com.hmp.sales.feature.user.repository.UserRepository;
import com.hmp.sales.security.PermissionEvaluationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Kiểm thử đơn vị cho tính năng cá nhân hóa danh sách sản phẩm,
 * xếp hạng khách vãng lai, tìm kiếm mở rộng theo danh mục và lọc brandId.
 */
@ExtendWith(MockitoExtension.class)
class ProductPersonalizationAndSearchTest {

    @Mock private ProductRepository productRepository;
    @Mock private ProductImageRepository productImageRepository;
    @Mock private ProductVariantRepository productVariantRepository;
    @Mock private ProductColorRepository productColorRepository;
    @Mock private ProductPriceRepository productPriceRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private BrandRepository brandRepository;
    @Mock private ColorRepository colorRepository;
    @Mock private UnitRepository unitRepository;
    @Mock private UserRepository userRepository;
    @Mock private PermissionEvaluationService permissionEvaluationService;
    @Mock private FeaturedProductRepository featuredProductRepository;
    @Mock private UserProductSearchHistoryRepository searchHistoryRepository;
    @Mock private ProductStatsRepository productStatsRepository;
    @Mock private ProductRecommendationCacheService recommendationCacheService;

    private ProductServiceImpl productService;

    @BeforeEach
    void setUp() {
        productService = new ProductServiceImpl(
                productRepository,
                productImageRepository,
                productVariantRepository,
                productColorRepository,
                productPriceRepository,
                categoryRepository,
                brandRepository,
                colorRepository,
                unitRepository,
                userRepository,
                permissionEvaluationService
        );
        productService.setFeaturedProductRepository(featuredProductRepository);
        productService.setUserProductSearchHistoryRepository(searchHistoryRepository);
        productService.setProductStatsRepository(productStatsRepository);
        productService.setRecommendationCacheService(recommendationCacheService);
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Người dùng đã đăng nhập có lịch sử: ưu tiên tìm kiếm -> đặt hàng -> khác, khử trùng lặp giữ hạng cao nhất")
    void searchProducts_authenticatedUserWithHistory_ranksAndDeduplicates() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("100", null, List.of())
        );
        when(permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW")).thenReturn(false);
        when(recommendationCacheService.getUserProductIds(100L)).thenReturn(null);

        // Sản phẩm 2 xuất hiện ở cả tìm kiếm và đặt hàng -> phải giữ ở vị trí tìm kiếm (đầu tiên)
        when(searchHistoryRepository.findRecentActiveProductIdsByUserId(100L)).thenReturn(List.of(2L, 1L));
        when(productRepository.findRecentOrderedActiveProductIds(100L)).thenReturn(List.of(3L, 2L));
        when(productRepository.findAllActiveProductIdsOrderByCreatedAtDesc()).thenReturn(List.of(4L, 3L, 2L, 1L));

        List<Product> products = List.of(
                buildProduct(1L, "SP 1", 10L),
                buildProduct(2L, "SP 2", 10L),
                buildProduct(3L, "SP 3", 10L),
                buildProduct(4L, "SP 4", 10L)
        );
        when(productRepository.findAllByIdInWithDetails(List.of(2L, 1L, 3L, 4L))).thenReturn(products);

        ProductFilterParams params = new ProductFilterParams(null, null, null, null, "recommended", "asc", 0, 10);
        Page<ProductSummaryResponse> result = productService.searchProducts(params);

        assertEquals(List.of(2L, 1L, 3L, 4L),
                result.getContent().stream().map(ProductSummaryResponse::id).toList());
        assertFalse(result.getContent().get(0).priceVisible());
        verify(recommendationCacheService).saveUserProductIds(100L, List.of(2L, 1L, 3L, 4L));
    }

    @Test
    @DisplayName("Khách vãng lai: ưu tiên nổi bật -> mua nhiều nhất -> khác, khử trùng lặp")
    void searchProducts_guest_ranksFeaturedThenMostOrderedThenOthers() {
        when(permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW")).thenReturn(true);
        when(recommendationCacheService.getGuestProductIds()).thenReturn(null);

        when(featuredProductRepository.findActiveFeaturedProductIds()).thenReturn(List.of(5L));
        when(productStatsRepository.findMostOrderedActiveProductIds()).thenReturn(List.of(5L, 2L));
        when(productRepository.findAllActiveProductIdsOrderByCreatedAtDesc()).thenReturn(List.of(1L, 2L, 5L));

        when(productRepository.findAllByIdInWithDetails(List.of(5L, 2L, 1L))).thenReturn(List.of(
                buildProduct(1L, "SP 1", 10L),
                buildProduct(2L, "SP 2", 10L),
                buildProduct(5L, "SP 5", 10L)
        ));

        ProductFilterParams params = new ProductFilterParams(null, null, null, null, "recommended", "asc", 0, 10);
        Page<ProductSummaryResponse> result = productService.searchProducts(params);

        assertEquals(List.of(5L, 2L, 1L),
                result.getContent().stream().map(ProductSummaryResponse::id).toList());
        assertTrue(result.getContent().get(0).priceVisible());
        verify(recommendationCacheService).saveGuestProductIds(List.of(5L, 2L, 1L));
    }

    @Test
    @DisplayName("Cache hit vẫn kiểm soát quyền PRODUCT_PRICE_VIEW độc lập")
    void searchProducts_guestCacheHit_respectsPricePermission() {
        when(permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW")).thenReturn(false);
        when(recommendationCacheService.getGuestProductIds()).thenReturn(List.of(5L, 2L));
        when(productRepository.findAllByIdInWithDetails(List.of(5L, 2L))).thenReturn(List.of(
                buildProduct(2L, "SP 2", 10L),
                buildProduct(5L, "SP 5", 10L)
        ));

        ProductFilterParams params = new ProductFilterParams(null, null, null, null, "recommended", "asc", 0, 10);
        Page<ProductSummaryResponse> result = productService.searchProducts(params);

        assertEquals(List.of(5L, 2L), result.getContent().stream().map(ProductSummaryResponse::id).toList());
        assertFalse(result.getContent().get(0).priceVisible());
        verify(featuredProductRepository, never()).findActiveFeaturedProductIds();
    }

    @Test
    @DisplayName("Tìm kiếm theo keyword: ưu tiên khớp từ khóa trước, cùng danh mục sau")
    void searchProducts_withKeyword_ranksKeywordMatchBeforeSameCategory() {
        when(permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW")).thenReturn(true);
        when(productRepository.findActiveIdsByKeywordUnaccent("%hoa sen%")).thenReturn(List.of(10L));
        when(productRepository.findCategoryIdsByProductIds(List.of(10L))).thenReturn(List.of(99L));
        when(productRepository.findActiveIdsByCategoryIdInExcludingIds(List.of(99L), List.of(10L)))
                .thenReturn(List.of(11L, 12L));
        when(productRepository.findAllByIdInWithDetails(List.of(10L, 11L, 12L))).thenReturn(List.of(
                buildProduct(12L, "Tôn Đông Á", 99L),
                buildProduct(10L, "Tôn Hoa Sen", 99L),
                buildProduct(11L, "Tôn Nam Kim", 99L)
        ));

        ProductFilterParams params = new ProductFilterParams("Hoa Sen", null, null, null, "recommended", "asc", 0, 10);
        Page<ProductSummaryResponse> result = productService.searchProducts(params);

        assertEquals(List.of(10L, 11L, 12L),
                result.getContent().stream().map(ProductSummaryResponse::id).toList());
    }

    @Test
    @DisplayName("Tìm kiếm theo keyword là tên thương hiệu ('hòa phát'): tìm được sản phẩm của thương hiệu và cùng danh mục")
    void searchProducts_withBrandKeyword_returnsBrandProducts() {
        when(permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW")).thenReturn(true);
        when(productRepository.findActiveIdsByKeywordUnaccent("%hoa phat%")).thenReturn(List.of(30L));
        when(productRepository.findCategoryIdsByProductIds(List.of(30L))).thenReturn(List.of(50L));
        when(productRepository.findActiveIdsByCategoryIdInExcludingIds(List.of(50L), List.of(30L)))
                .thenReturn(List.of(31L));
        when(productRepository.findAllByIdInWithDetails(List.of(30L, 31L))).thenReturn(List.of(
                buildProduct(30L, "Tôn 11 sóng 4 dem", 50L),
                buildProduct(31L, "Tôn 9 sóng", 50L)
        ));

        ProductFilterParams params = new ProductFilterParams("hòa phát", null, null, null, "recommended", "asc", 0, 10);
        Page<ProductSummaryResponse> result = productService.searchProducts(params);

        assertEquals(List.of(30L, 31L),
                result.getContent().stream().map(ProductSummaryResponse::id).toList());
    }

    @Test
    @DisplayName("Tìm kiếm theo keyword là tên danh mục ('máng xối'): tìm được sản phẩm thuộc danh mục đó")
    void searchProducts_withCategoryKeyword_returnsCategoryProducts() {
        when(permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW")).thenReturn(true);
        when(productRepository.findActiveIdsByKeywordUnaccent("%mang xoi%")).thenReturn(List.of(40L));
        when(productRepository.findCategoryIdsByProductIds(List.of(40L))).thenReturn(List.of(60L));
        when(productRepository.findActiveIdsByCategoryIdInExcludingIds(List.of(60L), List.of(40L)))
                .thenReturn(List.of());
        when(productRepository.findAllByIdInWithDetails(List.of(40L))).thenReturn(List.of(
                buildProduct(40L, "Phụ kiện thoát nước", 60L)
        ));

        ProductFilterParams params = new ProductFilterParams("máng xối", null, null, null, "recommended", "asc", 0, 10);
        Page<ProductSummaryResponse> result = productService.searchProducts(params);

        assertEquals(List.of(40L),
                result.getContent().stream().map(ProductSummaryResponse::id).toList());
    }

    @Test
    @DisplayName("updateProduct với clearBrand=true -> xóa thương hiệu khỏi sản phẩm (brand = null)")
    void updateProduct_clearBrand_setsBrandNull() {
        Product existing = buildProduct(70L, "Vít bắn tôn", 10L);
        when(productRepository.findByIdAndIsDeletedFalse(70L)).thenReturn(java.util.Optional.of(existing));
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));
        when(permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW")).thenReturn(true);

        var request = new com.hmp.sales.feature.product.dto.ProductUpdateRequest(
                "Vít bắn tôn", null, null, null, null, true);
        var response = productService.updateProduct(70L, request);

        assertEquals(null, existing.getBrand());
        assertEquals(null, response.brandName());
    }

    @Test
    @DisplayName("Lọc theo brandId: sử dụng Specification và trả kết quả đúng")
    @SuppressWarnings("unchecked")
    void searchProducts_withBrandId_usesSpecification() {
        when(permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW")).thenReturn(true);
        Product p = buildProduct(20L, "Tôn Hoa Sen 11 sóng", 10L);
        when(productRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(p)));

        ProductFilterParams params = new ProductFilterParams(null, null, 3L, null, "recommended", "asc", 0, 10);
        Page<ProductSummaryResponse> result = productService.searchProducts(params);

        assertEquals(1, result.getTotalElements());
        assertEquals(20L, result.getContent().get(0).id());
    }

    @Test
    @DisplayName("Tìm kiếm theo keyword nhiều từ: ưu tiên 1 (cụm từ) -> ưu tiên 2 (cùng danh mục) -> ưu tiên 3 (từ đơn lẻ theo số từ khớp giảm dần)")
    @SuppressWarnings("unchecked")
    void searchProducts_withMultiWordKeyword_ranksTier1Tier2ThenTier3ByMatchCount() {
        when(permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW")).thenReturn(true);
        when(productRepository.findActiveIdsByKeywordUnaccent("%ton lanh hoa sen%")).thenReturn(List.of(10L));
        when(productRepository.findCategoryIdsByProductIds(List.of(10L))).thenReturn(List.of(99L));
        when(productRepository.findActiveIdsByCategoryIdInExcludingIds(List.of(99L), List.of(10L)))
                .thenReturn(List.of(11L));

        // Tier 3 ứng viên: SP 102 khớp 2 từ ("ton", "hoa"), SP 101 chỉ khớp 1 từ ("lanh") -> 102 phải đứng trước 101
        Product tier3OneWord = buildProductWithDetails(101L, "Ống kẽm lạnh", 88L, "Đông Á", "Thép hộp");
        Product tier3TwoWords = buildProductWithDetails(102L, "Tôn màu", 88L, "Hòa Phát", "Phụ kiện hoa văn");
        when(productRepository.findAll(any(Specification.class))).thenReturn(List.of(tier3OneWord, tier3TwoWords));

        when(productRepository.findAllByIdInWithDetails(List.of(10L, 11L, 102L, 101L))).thenReturn(List.of(
                tier3OneWord,
                buildProduct(10L, "Tôn lạnh Hoa Sen", 99L),
                tier3TwoWords,
                buildProduct(11L, "Tôn Đông Á", 99L)
        ));

        ProductFilterParams params = new ProductFilterParams("Tôn lạnh Hoa Sen", null, null, null, "recommended", "asc", 0, 10);
        Page<ProductSummaryResponse> result = productService.searchProducts(params);

        assertEquals(List.of(10L, 11L, 102L, 101L),
                result.getContent().stream().map(ProductSummaryResponse::id).toList());
    }

    @Test
    @DisplayName("Tìm kiếm theo keyword không khớp cụm từ (Tier 1 rỗng): vẫn trả về kết quả Tier 3 chứa từ đơn lẻ")
    @SuppressWarnings("unchecked")
    void searchProducts_whenTier1Empty_returnsTier3SingleWordMatches() {
        when(permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW")).thenReturn(true);
        when(productRepository.findActiveIdsByKeywordUnaccent("%ton lanh 5 song%")).thenReturn(List.of());

        Product p1 = buildProductWithDetails(201L, "Tôn xốp", 55L, "Nam Kim", "Tôn");
        Product p2 = buildProductWithDetails(202L, "Tôn lạnh 9 sóng", 55L, "Hoa Sen", "Tôn");
        when(productRepository.findAll(any(Specification.class))).thenReturn(List.of(p1, p2));
        when(productRepository.findAllByIdInWithDetails(List.of(202L, 201L))).thenReturn(List.of(p1, p2));

        ProductFilterParams params = new ProductFilterParams("tôn lạnh 5 sóng", null, null, null, "recommended", "asc", 0, 10);
        Page<ProductSummaryResponse> result = productService.searchProducts(params);

        // p2 khớp 2 từ ("ton", "lanh"), p1 khớp 1 từ ("ton")
        assertEquals(List.of(202L, 201L),
                result.getContent().stream().map(ProductSummaryResponse::id).toList());
        verify(productRepository, never()).findCategoryIdsByProductIds(any());
    }

    @Test
    @DisplayName("Tìm kiếm theo keyword 1 từ: bỏ qua truy vấn Tier 3 để tránh dư thừa")
    @SuppressWarnings("unchecked")
    void searchProducts_withSingleWordKeyword_skipsTier3() {
        when(permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW")).thenReturn(true);
        when(productRepository.findActiveIdsByKeywordUnaccent("%ton%")).thenReturn(List.of(10L));
        when(productRepository.findCategoryIdsByProductIds(List.of(10L))).thenReturn(List.of(99L));
        when(productRepository.findActiveIdsByCategoryIdInExcludingIds(List.of(99L), List.of(10L)))
                .thenReturn(List.of());
        when(productRepository.findAllByIdInWithDetails(List.of(10L))).thenReturn(List.of(
                buildProduct(10L, "Tôn Hoa Sen", 99L)
        ));

        ProductFilterParams params = new ProductFilterParams("tôn", null, null, null, "recommended", "asc", 0, 10);
        Page<ProductSummaryResponse> result = productService.searchProducts(params);

        assertEquals(List.of(10L), result.getContent().stream().map(ProductSummaryResponse::id).toList());
        verify(productRepository, never()).findAll(any(Specification.class));
    }

    private Product buildProduct(Long id, String name, Long categoryId) {
        return buildProductWithDetails(id, name, categoryId, "Hoa Sen", "Tôn lợp");
    }

    private Product buildProductWithDetails(Long id, String name, Long categoryId, String brandName, String categoryName) {
        Category cat = Category.builder().id(categoryId).categoryName(categoryName).build();
        Brand brand = Brand.builder().id(1L).brandName(brandName).build();
        return Product.builder()
                .id(id)
                .productName(name)
                .category(cat)
                .brand(brand)
                .status(ProductStatus.ACTIVE)
                .isDeleted(false)
                .build();
    }
}
