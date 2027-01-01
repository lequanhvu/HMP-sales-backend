package com.hmp.sales.feature.product.service.impl;

import com.hmp.sales.common.exception.BusinessRuleException;
import com.hmp.sales.common.exception.ResourceNotFoundException;
import com.hmp.sales.common.util.AuditValueUtils;
import com.hmp.sales.common.util.HtmlSanitizerUtils;
import com.hmp.sales.common.util.SecurityUtils;
import com.hmp.sales.common.util.HtmlSanitizerUtils;
import com.hmp.sales.common.util.SecurityUtils;
import com.hmp.sales.common.util.VietnameseStringUtils;
import com.hmp.sales.config.AppProperties;
import com.hmp.sales.feature.category.entity.Category;
import com.hmp.sales.feature.category.repository.CategoryRepository;
import com.hmp.sales.feature.file.dto.FileUploadResponse;
import com.hmp.sales.feature.file.service.FileStorageService;
import com.hmp.sales.feature.product.dto.*;
import com.hmp.sales.feature.product.entity.*;
import com.hmp.sales.feature.product.repository.*;
import com.hmp.sales.feature.product.service.ProductRecommendationCacheService;
import com.hmp.sales.feature.product.service.ProductService;
import com.hmp.sales.feature.product.service.ProductTypeService;
import com.hmp.sales.feature.search.dto.SearchResourceType;
import com.hmp.sales.feature.search.event.SearchIndexInvalidationEvent;
import com.hmp.sales.feature.search.repository.UserProductSearchHistoryRepository;
import com.hmp.sales.feature.systemlog.event.SystemAuditEvent;
import com.hmp.sales.feature.user.repository.UserRepository;
import com.hmp.sales.security.PermissionEvaluationService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.web.multipart.MultipartFile;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/**
 * Triển khai nghiệp vụ quản lý sản phẩm tôn sóng và biến thể sản phẩm.
 * <p>
 * Điểm đáng chú ý:
 * <ul>
 *   <li>Kiểm soát hiển thị giá động qua {@link PermissionEvaluationService} với quyền {@code PRODUCT_PRICE_VIEW}.</li>
 *   <li>Không cho phép sortBy=price khi thiếu quyền (tránh rò rỉ giá gián tiếp qua thứ tự).</li>
 *   <li>Ràng buộc tối đa 1 ảnh chính và 10 ảnh phụ được kiểm tra nghiêm ngặt.</li>
 *   <li>Xóa mềm sản phẩm cascade sang variants và images; chỉ chặn khi có đơn hàng dở dang.</li>
 * </ul>
 */
@Slf4j
@Service
public class ProductServiceImpl implements ProductService {

    private static final int DEFAULT_MAX_TOTAL_IMAGES = 11;
    private static final int DEFAULT_MAX_SECONDARY_IMAGES = 10;
    private static final int DEFAULT_MAX_PRIMARY_IMAGES = 1;
    private static final ExecutorService R2_UPLOAD_EXECUTOR = Executors.newFixedThreadPool(4);

    @Autowired(required = false)
    private TransactionTemplate transactionTemplate;
    private static final String ALLOWED_SORT_FIELDS_WITHOUT_PRICE = "productName,createdAt";
    private static final int MAX_KEYWORD_TOKENS = 8;
    private static final int MIN_KEYWORD_TOKEN_LENGTH = 2;

    private final ProductRepository productRepository;
    private final ProductImageRepository productImageRepository;
    private final ProductVariantRepository productVariantRepository;
    private final ProductColorRepository productColorRepository;
    private final ProductPriceRepository productPriceRepository;
    private final CategoryRepository categoryRepository;
    private final BrandRepository brandRepository;
    private final ColorRepository colorRepository;
    private final UnitRepository unitRepository;
    private final UserRepository userRepository;
    private final PermissionEvaluationService permissionEvaluationService;
    private final AppProperties appProperties;
    private final FileStorageService fileStorageService;
    private ApplicationEventPublisher eventPublisher;
    private FeaturedProductRepository featuredProductRepository;
    private ProductTypeService productTypeService;
    private UserProductSearchHistoryRepository userProductSearchHistoryRepository;
    private ProductStatsRepository productStatsRepository;
    private ProductRecommendationCacheService recommendationCacheService;

    @Autowired(required = false)
    public void setUserProductSearchHistoryRepository(UserProductSearchHistoryRepository userProductSearchHistoryRepository) {
        this.userProductSearchHistoryRepository = userProductSearchHistoryRepository;
    }

    @Autowired(required = false)
    public void setProductStatsRepository(ProductStatsRepository productStatsRepository) {
        this.productStatsRepository = productStatsRepository;
    }

    @Autowired(required = false)
    public void setRecommendationCacheService(ProductRecommendationCacheService recommendationCacheService) {
        this.recommendationCacheService = recommendationCacheService;
    }

    @Autowired(required = false)
    public void setEventPublisher(ApplicationEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

    @Autowired(required = false)
    public void setFeaturedProductRepository(FeaturedProductRepository featuredProductRepository) {
        this.featuredProductRepository = featuredProductRepository;
    }

    @Autowired(required = false)
    public void setProductTypeService(ProductTypeService productTypeService) {
        this.productTypeService = productTypeService;
    }

    private void publishSearchInvalidation(Long targetId, SearchIndexInvalidationEvent.Operation op) {
        if (eventPublisher != null) {
            try {
                eventPublisher.publishEvent(new SearchIndexInvalidationEvent(SearchResourceType.PRODUCT, targetId, op));
            } catch (Exception e) {
                log.debug("[ProductService] Không thể bắn event search index sync: {}", e.getMessage());
            }
        }
    }

    private void publishAuditEvent(SystemAuditEvent event) {
        if (eventPublisher != null) {
            eventPublisher.publishEvent(event);
        }
    }

    /**
     * Khởi tạo ProductServiceImpl với đầy đủ các dependency, lưu trữ đám mây và cấu hình ứng dụng.
     */
    @Autowired
    public ProductServiceImpl(
            ProductRepository productRepository,
            ProductImageRepository productImageRepository,
            ProductVariantRepository productVariantRepository,
            ProductColorRepository productColorRepository,
            ProductPriceRepository productPriceRepository,
            CategoryRepository categoryRepository,
            BrandRepository brandRepository,
            ColorRepository colorRepository,
            UnitRepository unitRepository,
            UserRepository userRepository,
            PermissionEvaluationService permissionEvaluationService,
            @Autowired(required = false) AppProperties appProperties,
            @Autowired(required = false) FileStorageService fileStorageService) {
        this.productRepository = productRepository;
        this.productImageRepository = productImageRepository;
        this.productVariantRepository = productVariantRepository;
        this.productColorRepository = productColorRepository;
        this.productPriceRepository = productPriceRepository;
        this.categoryRepository = categoryRepository;
        this.brandRepository = brandRepository;
        this.colorRepository = colorRepository;
        this.unitRepository = unitRepository;
        this.userRepository = userRepository;
        this.permissionEvaluationService = permissionEvaluationService;
        this.appProperties = appProperties;
        this.fileStorageService = fileStorageService;
    }

    /**
     * Khởi tạo ProductServiceImpl với FileStorageService phục vụ unit tests.
     */
    public ProductServiceImpl(
            ProductRepository productRepository,
            ProductImageRepository productImageRepository,
            ProductVariantRepository productVariantRepository,
            ProductColorRepository productColorRepository,
            ProductPriceRepository productPriceRepository,
            CategoryRepository categoryRepository,
            BrandRepository brandRepository,
            ColorRepository colorRepository,
            UnitRepository unitRepository,
            UserRepository userRepository,
            PermissionEvaluationService permissionEvaluationService,
            FileStorageService fileStorageService) {
        this(productRepository, productImageRepository, productVariantRepository, productColorRepository,
                productPriceRepository, categoryRepository, brandRepository, colorRepository, unitRepository,
                userRepository, permissionEvaluationService, null, fileStorageService);
    }

    /**
     * Khởi tạo ProductServiceImpl không kèm AppProperties và FileStorageService (dùng cho tests hoặc fallback).
     */
    public ProductServiceImpl(
            ProductRepository productRepository,
            ProductImageRepository productImageRepository,
            ProductVariantRepository productVariantRepository,
            ProductColorRepository productColorRepository,
            ProductPriceRepository productPriceRepository,
            CategoryRepository categoryRepository,
            BrandRepository brandRepository,
            ColorRepository colorRepository,
            UnitRepository unitRepository,
            UserRepository userRepository,
            PermissionEvaluationService permissionEvaluationService) {
        this(productRepository, productImageRepository, productVariantRepository, productColorRepository,
                productPriceRepository, categoryRepository, brandRepository, colorRepository, unitRepository,
                userRepository, permissionEvaluationService, null, null);
    }

    private int getMaxSecondaryImages() {
        if (appProperties != null && appProperties.product() != null && appProperties.product().maxSecondaryImages() > 0) {
            return appProperties.product().maxSecondaryImages();
        }
        return DEFAULT_MAX_SECONDARY_IMAGES;
    }

    private int getMaxPrimaryImages() {
        if (appProperties != null && appProperties.product() != null && appProperties.product().maxPrimaryImages() > 0) {
            return appProperties.product().maxPrimaryImages();
        }
        return DEFAULT_MAX_PRIMARY_IMAGES;
    }

    private int getMaxTotalImages() {
        return getMaxPrimaryImages() + getMaxSecondaryImages();
    }

    /**
     * {@inheritDoc}
     * <p>
     * Bảo vệ rò rỉ giá gián tiếp: chặn sortBy=price khi caller thiếu quyền PRODUCT_PRICE_VIEW.
     */
    @Override
    @Transactional(readOnly = true)
    public Page<ProductSummaryResponse> searchProducts(ProductFilterParams params) {
        boolean priceVisible = permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW");

        // Chặn sắp xếp theo giá khi không có quyền (tránh rò rỉ gián tiếp)
        if ("price".equalsIgnoreCase(params.sortBy()) && !priceVisible) {
            throw new BusinessRuleException("Không thể sắp xếp theo giá khi chưa được cấp quyền xem giá sản phẩm.");
        }

        if (isRecommendedSort(params.sortBy())) {
            boolean hasKeyword = params.productName() != null && !params.productName().isBlank();
            boolean hasCategory = params.categoryName() != null && !params.categoryName().isBlank();
            boolean hasBrand = params.brandId() != null;

            if (hasKeyword && !hasCategory && !hasBrand
                    && (params.status() == null || params.status() == ProductStatus.ACTIVE)) {
                return searchProductsWithCategoryExpansion(params, priceVisible);
            }

            if (!hasKeyword && !hasCategory && !hasBrand
                    && (params.status() == null || params.status() == ProductStatus.ACTIVE)) {
                return getPersonalizedOrGuestProducts(params, priceVisible);
            }

            Pageable fallbackPageable = PageRequest.of(
                    params.page(), params.size(), Sort.by(Sort.Direction.DESC, "createdAt"));
            return productRepository.findAll(buildProductSearchSpec(params), fallbackPageable)
                    .map(p -> ProductSummaryResponse.fromEntity(p, priceVisible));
        }

        String sortField = resolveSortField(params.sortBy());
        Sort.Direction direction = "desc".equalsIgnoreCase(params.sortDirection())
                ? Sort.Direction.DESC : Sort.Direction.ASC;
        Pageable pageable = PageRequest.of(params.page(), params.size(), Sort.by(direction, sortField));

        Specification<Product> spec = buildProductSearchSpec(params);
        return productRepository.findAll(spec, pageable)
                .map(p -> ProductSummaryResponse.fromEntity(p, priceVisible));
    }

    private boolean isRecommendedSort(String sortBy) {
        return sortBy == null || sortBy.isBlank() || "recommended".equalsIgnoreCase(sortBy);
    }

    /**
     * Tìm kiếm theo từ khóa:
     * <ul>
     *   <li>Ưu tiên 1: sản phẩm khớp nguyên cụm từ khóa.</li>
     *   <li>Ưu tiên 2: sản phẩm cùng danh mục với các sản phẩm ở ưu tiên 1.</li>
     *   <li>Ưu tiên 3: sản phẩm chứa các từ đơn lẻ tách từ chuỗi từ khóa (xếp theo số từ khớp giảm dần).</li>
     * </ul>
     */
    private Page<ProductSummaryResponse> searchProductsWithCategoryExpansion(
            ProductFilterParams params, boolean priceVisible) {
        String normalized = VietnameseStringUtils.toUnaccentLowerCase(params.productName());
        String pattern = "%" + normalized + "%";

        List<Long> tier1Ids = safeList(productRepository.findActiveIdsByKeywordUnaccent(pattern));
        LinkedHashSet<Long> orderedIds = new LinkedHashSet<>(tier1Ids);

        if (!tier1Ids.isEmpty()) {
            List<Long> categoryIds = safeList(productRepository.findCategoryIdsByProductIds(tier1Ids));
            if (!categoryIds.isEmpty()) {
                List<Long> tier2Ids = safeList(productRepository.findActiveIdsByCategoryIdInExcludingIds(categoryIds, tier1Ids));
                orderedIds.addAll(tier2Ids);
            }
        }

        List<String> tokens = extractSearchTokens(normalized);
        if (!tokens.isEmpty()) {
            orderedIds.addAll(findTier3SingleWordProductIds(tokens, orderedIds));
        }

        if (orderedIds.isEmpty()) {
            return Page.empty(PageRequest.of(params.page(), params.size()));
        }

        return paginateRankedIds(new ArrayList<>(orderedIds), params.page(), params.size(), priceVisible);
    }

    /**
     * Tách chuỗi từ khóa đã chuẩn hóa thành các từ đơn lẻ hợp lệ (tối thiểu 2 ký tự, tối đa 8 từ).
     * Trả về danh sách rỗng nếu chỉ có 0-1 từ vì Ưu tiên 1 đã phủ trường hợp đó.
     */
    private List<String> extractSearchTokens(String normalizedKeyword) {
        if (normalizedKeyword == null || normalizedKeyword.isBlank()) {
            return List.of();
        }
        LinkedHashSet<String> tokens = new LinkedHashSet<>();
        for (String raw : normalizedKeyword.trim().split("\\s+")) {
            if (raw.length() >= MIN_KEYWORD_TOKEN_LENGTH) {
                tokens.add(raw);
                if (tokens.size() >= MAX_KEYWORD_TOKENS) {
                    break;
                }
            }
        }
        return tokens.size() <= 1 ? List.of() : new ArrayList<>(tokens);
    }

    /**
     * Tìm các sản phẩm ACTIVE chứa ít nhất một từ đơn lẻ trong {@code tokens} (loại trừ {@code excludedIds})
     * và sắp xếp theo số từ khớp giảm dần, sau đó mới nhất trước.
     */
    private List<Long> findTier3SingleWordProductIds(List<String> tokens, Set<Long> excludedIds) {
        Specification<Product> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("isDeleted"), false));
            predicates.add(cb.equal(root.get("status"), ProductStatus.ACTIVE));

            if (excludedIds != null && !excludedIds.isEmpty()) {
                predicates.add(cb.not(root.get("id").in(excludedIds)));
            }

            Join<Product, Brand> brandJoin = root.join("brand", JoinType.LEFT);
            Join<Product, Category> categoryJoin = root.join("category", JoinType.LEFT);

            List<Predicate> tokenPredicates = new ArrayList<>(tokens.size());
            for (String token : tokens) {
                String likePattern = "%" + token + "%";
                Predicate matchProduct = cb.like(root.get("productNameUnaccent"), likePattern);
                Predicate matchBrand = cb.and(
                        cb.isNotNull(brandJoin.get("id")),
                        cb.equal(brandJoin.get("isDeleted"), false),
                        cb.like(cb.lower(brandJoin.get("brandNameUnaccent")), likePattern)
                );
                Predicate matchCategory = cb.and(
                        cb.isNotNull(categoryJoin.get("id")),
                        cb.equal(categoryJoin.get("isDeleted"), false),
                        cb.like(cb.lower(categoryJoin.get("categoryNameUnaccent")), likePattern)
                );
                tokenPredicates.add(cb.or(matchProduct, matchBrand, matchCategory));
            }
            predicates.add(cb.or(tokenPredicates.toArray(new Predicate[0])));
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        List<Product> candidates = safeList(productRepository.findAll(spec));
        if (candidates.isEmpty()) {
            return List.of();
        }

        Map<Long, Integer> matchCounts = new HashMap<>(candidates.size());
        for (Product product : candidates) {
            String searchableText = buildNormalizedSearchableText(product);
            int count = 0;
            for (String token : tokens) {
                if (searchableText.contains(token)) {
                    count++;
                }
            }
            matchCounts.put(product.getId(), count);
        }

        List<Product> sorted = new ArrayList<>(candidates);
        sorted.sort(Comparator
                .comparingInt((Product p) -> matchCounts.getOrDefault(p.getId(), 0))
                .reversed()
                .thenComparing(Product::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(Product::getId));

        return sorted.stream().map(Product::getId).toList();
    }

    private String buildNormalizedSearchableText(Product product) {
        StringBuilder sb = new StringBuilder();
        appendSearchablePart(sb, product.getProductNameUnaccent(), product.getProductName());
        if (product.getBrand() != null && !Boolean.TRUE.equals(product.getBrand().getIsDeleted())) {
            appendSearchablePart(sb, product.getBrand().getBrandNameUnaccent(), product.getBrand().getBrandName());
        }
        if (product.getCategory() != null && !Boolean.TRUE.equals(product.getCategory().getIsDeleted())) {
            appendSearchablePart(sb, product.getCategory().getCategoryNameUnaccent(), product.getCategory().getCategoryName());
        }
        return sb.toString();
    }

    private void appendSearchablePart(StringBuilder sb, String unaccentValue, String fallbackValue) {
        String value = (unaccentValue != null && !unaccentValue.isBlank())
                ? unaccentValue.toLowerCase()
                : VietnameseStringUtils.toUnaccentLowerCase(fallbackValue);
        if (!value.isEmpty()) {
            if (!sb.isEmpty()) {
                sb.append(' ');
            }
            sb.append(value);
        }
    }

    /**
     * Xếp hạng danh sách sản phẩm theo người dùng (tìm kiếm gần nhất -> đặt hàng gần nhất -> khác)
     * hoặc theo khách vãng lai/khách mới (nổi bật -> mua nhiều nhất -> khác), kết hợp Redis cache.
     */
    private Page<ProductSummaryResponse> getPersonalizedOrGuestProducts(
            ProductFilterParams params, boolean priceVisible) {
        Long currentUserId = SecurityUtils.extractCurrentUserId();
        List<Long> rankedIds = null;

        if (currentUserId != null) {
            if (recommendationCacheService != null) {
                rankedIds = recommendationCacheService.getUserProductIds(currentUserId);
            }
            if (rankedIds == null) {
                List<Long> recentSearchIds = userProductSearchHistoryRepository != null
                        ? safeList(userProductSearchHistoryRepository.findRecentActiveProductIdsByUserId(currentUserId))
                        : List.of();
                List<Long> recentOrderIds = safeList(productRepository.findRecentOrderedActiveProductIds(currentUserId));

                if (recentSearchIds.isEmpty() && recentOrderIds.isEmpty()) {
                    rankedIds = getOrComputeGuestRankedIds();
                } else {
                    LinkedHashSet<Long> deduplicated = new LinkedHashSet<>();
                    deduplicated.addAll(recentSearchIds);
                    deduplicated.addAll(recentOrderIds);
                    deduplicated.addAll(safeList(productRepository.findAllActiveProductIdsOrderByCreatedAtDesc()));
                    rankedIds = new ArrayList<>(deduplicated);
                    if (recommendationCacheService != null) {
                        recommendationCacheService.saveUserProductIds(currentUserId, rankedIds);
                    }
                }
            }
        } else {
            rankedIds = getOrComputeGuestRankedIds();
        }

        return paginateRankedIds(rankedIds, params.page(), params.size(), priceVisible);
    }

    private List<Long> getOrComputeGuestRankedIds() {
        if (recommendationCacheService != null) {
            List<Long> cached = recommendationCacheService.getGuestProductIds();
            if (cached != null) {
                return cached;
            }
        }

        LinkedHashSet<Long> deduplicated = new LinkedHashSet<>();
        if (featuredProductRepository != null) {
            deduplicated.addAll(safeList(featuredProductRepository.findActiveFeaturedProductIds()));
        }
        if (productStatsRepository != null) {
            deduplicated.addAll(safeList(productStatsRepository.findMostOrderedActiveProductIds()));
        }
        deduplicated.addAll(safeList(productRepository.findAllActiveProductIdsOrderByCreatedAtDesc()));

        List<Long> result = new ArrayList<>(deduplicated);
        if (recommendationCacheService != null) {
            recommendationCacheService.saveGuestProductIds(result);
        }
        return result;
    }

    private Page<ProductSummaryResponse> paginateRankedIds(
            List<Long> rankedIds, int page, int size, boolean priceVisible) {
        Pageable pageable = PageRequest.of(page, size);
        if (rankedIds == null || rankedIds.isEmpty()) {
            return Page.empty(pageable);
        }

        int total = rankedIds.size();
        int fromIndex = page * size;
        if (fromIndex >= total) {
            return new PageImpl<>(List.of(), pageable, total);
        }
        int toIndex = Math.min(fromIndex + size, total);
        List<Long> pageIds = rankedIds.subList(fromIndex, toIndex);

        List<Product> fetched = safeList(productRepository.findAllByIdInWithDetails(pageIds));
        Map<Long, Product> productById = new HashMap<>();
        for (Product product : fetched) {
            productById.put(product.getId(), product);
        }

        List<ProductSummaryResponse> content = new ArrayList<>(pageIds.size());
        for (Long id : pageIds) {
            Product product = productById.get(id);
            if (product != null) {
                content.add(ProductSummaryResponse.fromEntity(product, priceVisible));
            }
        }

        return new PageImpl<>(content, pageable, total);
    }

    private <T> List<T> safeList(List<T> list) {
        return list == null ? List.of() : list;
    }

    /**
     * Tạo {@link Specification} tìm kiếm sản phẩm theo tiêu chí lọc.
     *
     * @param request tiêu chí tìm kiếm
     * @return Specification dùng cho JPA query
     */
    private Specification<Product> buildProductSearchSpec(ProductFilterParams request) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // 1. Luôn lọc sản phẩm chưa bị xóa mềm
            predicates.add(cb.equal(root.get("isDeleted"), false));

            // 2. Tìm kiếm theo tên sản phẩm, tên thương hiệu hoặc tên danh mục (không phân biệt dấu và hoa thường)
            if (request.productName() != null && !request.productName().isBlank()) {
                String normalizedProductName = VietnameseStringUtils.toUnaccentLowerCase(request.productName());
                String likePattern = "%" + normalizedProductName + "%";
                Join<Product, Brand> brandJoin = root.join("brand", JoinType.LEFT);
                Join<Product, Category> categorySearchJoin = root.join("category", JoinType.LEFT);
                predicates.add(cb.or(
                    cb.like(root.get("productNameUnaccent"), likePattern),
                    cb.and(
                        cb.equal(brandJoin.get("isDeleted"), false),
                        cb.like(cb.lower(brandJoin.get("brandNameUnaccent")), likePattern)
                    ),
                    cb.and(
                        cb.equal(categorySearchJoin.get("isDeleted"), false),
                        cb.like(cb.lower(categorySearchJoin.get("categoryNameUnaccent")), likePattern)
                    )
                ));
            }

            // 3. Tìm kiếm theo tên danh mục (không phân biệt dấu và hoa thường)
            if (request.categoryName() != null && !request.categoryName().isBlank()) {
                Join<Product, Category> categoryJoin = root.join("category", JoinType.LEFT);
                String normalizedCategoryName = VietnameseStringUtils.toUnaccentLowerCase(request.categoryName());
                predicates.add(cb.like(
                    cb.lower(categoryJoin.get("categoryNameUnaccent")),
                    "%" + normalizedCategoryName + "%"
                ));
            }

            // 4. Lọc theo trạng thái
            if (request.status() != null) {
                predicates.add(cb.equal(root.get("status"), request.status()));
            }

            // 5. Lọc theo thương hiệu
            if (request.brandId() != null) {
                predicates.add(cb.equal(root.get("brand").get("id"), request.brandId()));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public ProductDetailResponse getProductDetail(Long productId) {
        boolean priceVisible = permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW");
        Product product = findProductById(productId);
        return ProductDetailResponse.fromEntity(product, priceVisible);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public ProductDetailResponse getProductDetailForManager(Long productId) {
        boolean priceVisible = permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW");
        Product product = findProductById(productId);
        return ProductDetailResponse.fromEntity(product, priceVisible);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public ProductDetailResponse createProduct(Long categoryId, ProductCreateRequest request, Long managerId) {
        Product product = createProductInternal(categoryId, request, managerId, true);
        boolean priceVisible = permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW");
        return ProductDetailResponse.fromEntity(product, priceVisible);
    }

    private Product createProductInternal(Long categoryId, ProductCreateRequest request, Long managerId, boolean emitAudit) {
        Category category = categoryRepository.findByIdAndIsDeletedFalse(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy danh mục ID: " + categoryId));

        var manager = userRepository.findById(managerId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng ID: " + managerId));

        if (request.productTypeId() == null) {
            throw new BusinessRuleException("Loại sản phẩm không được để trống.");
        }
        if (request.variants() == null || request.variants().isEmpty()) {
            throw new BusinessRuleException("Sản phẩm phải có ít nhất 1 biến thể.");
        }

        ProductType productType = null;
        if (productTypeService != null) {
            productType = productTypeService.getById(request.productTypeId());
        }

        Brand brand = null;
        if (request.brandId() != null) {
            brand = brandRepository.findByIdAndIsDeletedFalse(request.brandId())
                    .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thương hiệu ID: " + request.brandId()));
        }

        Product product = Product.builder()
                .productName(request.productName())
                .description(HtmlSanitizerUtils.sanitizeProductDescription(request.description()))
                .category(category)
                .brand(brand)
                .productType(productType)
                .createdBy(manager)
                .build();
        product = productRepository.save(product);

        // Khởi tạo các biến thể ban đầu
        List<ProductVariant> createdVariants = new ArrayList<>();
        for (ProductVariantRequest varReq : request.variants()) {
            createdVariants.add(createVariantInternal(product, varReq));
        }

        // Khởi tạo ảnh có sẵn nếu có (không phát audit riêng để gộp chung vào PRODUCT_CREATED)
        if (request.images() != null && !request.images().isEmpty()) {
            uploadProductImagesInternal(product.getId(), request.images(), false);
        }

        log.info("[ProductService] Tạo sản phẩm '{}' (ID={}) trong danh mục ID={}", product.getProductName(), product.getId(), categoryId);
        publishSearchInvalidation(product.getId(), SearchIndexInvalidationEvent.Operation.UPSERT);
        // Reload để có full children
        product = findProductById(product.getId());
        if (emitAudit) {
            publishProductCreatedAudit(managerId, product, createdVariants);
        }
        return product;
    }

    private void publishProductCreatedAudit(Long managerId, Product product, List<ProductVariant> fallbackVariants) {
        List<ProductVariant> variants = (product.getVariants() != null && !product.getVariants().isEmpty())
                ? product.getVariants()
                : fallbackVariants;
        List<ProductImage> images = productImageRepository.findByProductIdAndIsDeletedFalseOrderByDisplayOrderAsc(product.getId());
        if ((images == null || images.isEmpty()) && product.getImages() != null && !product.getImages().isEmpty()) {
            images = product.getImages();
        }
        ProductCreateAuditSnapshot createSnapshot = ProductCreateAuditSnapshot.from(product, variants, images);
        publishAuditEvent(SystemAuditEvent.withChange(managerId, "PRODUCT_CREATED", "PRODUCT", product.getId(),
                "Tạo sản phẩm: " + product.getProductName(),
                null,
                AuditValueUtils.toJson(createSnapshot)));
    }

    /** {@inheritDoc} */
    @Override
    public ProductDetailResponse createProduct(Long categoryId, ProductCreateRequest request,
                                                MultipartFile primaryImage, List<MultipartFile> secondaryImages,
                                                Long managerId) {
        List<MultipartFile> validSecondary = secondaryImages == null ? List.of()
                : secondaryImages.stream().filter(f -> f != null && !f.isEmpty()).toList();
        int maxSecondary = getMaxSecondaryImages();
        if (validSecondary.size() > maxSecondary) {
            throw new BusinessRuleException("Số lượng ảnh phụ tải lên một lần không được vượt quá " + maxSecondary + " ảnh.");
        }

        boolean hasPrimary = primaryImage != null && !primaryImage.isEmpty();
        List<MultipartFile> allToUpload = new ArrayList<>();
        if (hasPrimary) {
            allToUpload.add(primaryImage);
        }
        allToUpload.addAll(validSecondary);

        // Tải ảnh lên R2 song song bên ngoài transaction DB để không giữ connection pool
        List<FileUploadResponse> uploaded = allToUpload.isEmpty() ? List.of() : uploadFilesInParallel(allToUpload);

        List<ProductImageUploadRequest> imageRequests = new ArrayList<>(uploaded.size());
        int idx = 0;
        if (hasPrimary && idx < uploaded.size()) {
            imageRequests.add(new ProductImageUploadRequest(uploaded.get(idx++).fileUrl(), true, 0));
        }
        int order = 1;
        while (idx < uploaded.size()) {
            imageRequests.add(new ProductImageUploadRequest(uploaded.get(idx++).fileUrl(), false, order++));
        }

        return executeInTransaction(() -> {
            Product created = createProductInternal(categoryId, request, managerId, false);
            Long productId = created.getId();

            if (!imageRequests.isEmpty()) {
                uploadProductImagesInternal(productId, imageRequests, false);
            }

            Product reloaded = findProductById(productId);
            List<ProductVariant> variants = productVariantRepository.findByProductIdAndIsDeletedFalse(productId);
            publishProductCreatedAudit(managerId, reloaded, variants);
            boolean priceVisible = permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW");
            return ProductDetailResponse.fromEntity(reloaded, priceVisible);
        });
    }

    /** {@inheritDoc} */
    @Override
    public ProductDetailResponse createProduct(Long categoryId, ProductCreateUploadRequest request, Long managerId) {
        if (request == null) {
            throw new BusinessRuleException("Dữ liệu tạo sản phẩm không được để trống.");
        }
        if (request.allPrimaryImages().size() > getMaxPrimaryImages()) {
            throw new BusinessRuleException("Mỗi sản phẩm chỉ được phép có tối đa 1 ảnh đại diện.");
        }
        int maxSecondary = getMaxSecondaryImages();
        if (request.allSecondaryImages().size() > maxSecondary) {
            throw new BusinessRuleException("Số lượng ảnh phụ tải lên một lần không được vượt quá " + maxSecondary + " ảnh.");
        }
        ProductCreateRequest resolvedRequest = request.toProductCreateRequest();
        return createProduct(categoryId, resolvedRequest, request.resolvePrimaryImage(), request.allSecondaryImages(), managerId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public ProductDetailResponse updateProduct(Long productId, ProductUpdateRequest request) {
        Product product = findProductById(productId);
        ProductUpdateAuditSnapshot oldSnapshot = ProductUpdateAuditSnapshot.fromEntity(product);

        if (request.productName() != null && !request.productName().isBlank()) {
            product.setProductName(request.productName().trim());
        }
        if (request.description() != null) {
            product.setDescription(HtmlSanitizerUtils.sanitizeProductDescription(request.description()));
        }
        if (Boolean.TRUE.equals(request.clearBrand())) {
            product.setBrand(null);
        } else if (request.brandId() != null) {
            Brand brand = brandRepository.findByIdAndIsDeletedFalse(request.brandId())
                    .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thương hiệu ID: " + request.brandId()));
            product.setBrand(brand);
        }
        if (request.categoryId() != null) {
            Category category = categoryRepository.findByIdAndIsDeletedFalse(request.categoryId())
                    .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy danh mục ID: " + request.categoryId()));
            product.setCategory(category);
        }
        if (request.productTypeId() != null && productTypeService != null) {
            ProductType productType = productTypeService.getById(request.productTypeId());
            product.setProductType(productType);
        }

        product = productRepository.save(product);
        ProductUpdateAuditSnapshot newSnapshot = ProductUpdateAuditSnapshot.fromEntity(product);
        publishSearchInvalidation(product.getId(), SearchIndexInvalidationEvent.Operation.UPSERT);
        Long actorId = SecurityUtils.extractCurrentUserId();
        publishAuditEvent(SystemAuditEvent.withChange(actorId, "PRODUCT_UPDATED", "PRODUCT", productId,
                "Cập nhật sản phẩm: " + product.getProductName(),
                AuditValueUtils.toJson(oldSnapshot),
                AuditValueUtils.toJson(newSnapshot)));
        boolean priceVisible = permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW");
        return ProductDetailResponse.fromEntity(product, priceVisible);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public ProductDetailResponse lockProduct(Long productId) {
        Product product = findProductById(productId);
        product.setStatus(ProductStatus.INACTIVE);
        product = productRepository.save(product);
        publishSearchInvalidation(productId, SearchIndexInvalidationEvent.Operation.DELETE);
        Long actorId = SecurityUtils.extractCurrentUserId();
        publishAuditEvent(SystemAuditEvent.withChange(actorId, "PRODUCT_LOCKED", "PRODUCT", productId,
                "Khóa sản phẩm: " + product.getProductName(),
                AuditValueUtils.toJson(Map.of("status", "ACTIVE")),
                AuditValueUtils.toJson(Map.of("status", "INACTIVE"))));
        boolean priceVisible = permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW");
        return ProductDetailResponse.fromEntity(product, priceVisible);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public ProductDetailResponse unlockProduct(Long productId) {
        Product product = findProductById(productId);
        product.setStatus(ProductStatus.ACTIVE);
        product = productRepository.save(product);
        publishSearchInvalidation(productId, SearchIndexInvalidationEvent.Operation.UPSERT);
        Long actorId = SecurityUtils.extractCurrentUserId();
        publishAuditEvent(SystemAuditEvent.withChange(actorId, "PRODUCT_UNLOCKED", "PRODUCT", productId,
                "Mở khóa sản phẩm: " + product.getProductName(),
                AuditValueUtils.toJson(Map.of("status", "INACTIVE")),
                AuditValueUtils.toJson(Map.of("status", "ACTIVE"))));
        boolean priceVisible = permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW");
        return ProductDetailResponse.fromEntity(product, priceVisible);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public void deleteProduct(Long productId) {
        Product product = findProductById(productId);
        if (productRepository.hasIncompleteOrders(productId)) {
            throw new BusinessRuleException(
                    "Không thể xóa sản phẩm vì đang có đơn hàng chưa hoàn thành chứa sản phẩm này.");
        }
        // Cascade soft-delete sang images và variants
        productImageRepository.softDeleteByProductId(productId);
        productVariantRepository.softDeleteByProductId(productId);
        if (featuredProductRepository != null) {
            featuredProductRepository.softDeleteByProductId(productId);
        }
        product.setIsDeleted(true);
        productRepository.save(product);
        publishSearchInvalidation(productId, SearchIndexInvalidationEvent.Operation.DELETE);
        Long actorId = SecurityUtils.extractCurrentUserId();
        publishAuditEvent(SystemAuditEvent.of(actorId, "PRODUCT_DELETED", "PRODUCT", productId,
                "Xóa mềm sản phẩm: " + product.getProductName()));
        log.info("[ProductService] Xóa mềm sản phẩm ID={}", productId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public List<ProductImageResponse> uploadProductImages(Long productId, List<ProductImageUploadRequest> requests) {
        return uploadProductImagesInternal(productId, requests, true);
    }

    private List<ProductImageResponse> uploadProductImagesInternal(Long productId, List<ProductImageUploadRequest> requests, boolean emitAudit) {
        if (requests == null || requests.isEmpty()) {
            throw new BusinessRuleException("Danh sách ảnh tải lên không được để trống.");
        }
        Product product = findProductById(productId);

        int maxSecondary = getMaxSecondaryImages();
        int maxPrimary = getMaxPrimaryImages();
        int maxTotal = getMaxTotalImages();

        if (requests.size() > maxSecondary) {
            throw new BusinessRuleException("Số lượng ảnh tải lên một lần không được vượt quá " + maxSecondary + " ảnh.");
        }

        long primaryRequestsCount = requests.stream().filter(r -> Boolean.TRUE.equals(r.isPrimary())).count();
        if (primaryRequestsCount > maxPrimary) {
            throw new BusinessRuleException("Không thể tải lên nhiều hơn " + maxPrimary + " ảnh đại diện trong cùng một lần.");
        }

        if (primaryRequestsCount > 0) {
            long existingPrimaryCount = productImageRepository.countByProductIdAndIsPrimaryTrueAndIsDeletedFalse(productId);
            if (existingPrimaryCount + primaryRequestsCount > maxPrimary) {
                throw new BusinessRuleException("Sản phẩm đã có ảnh đại diện. Vui lòng xóa ảnh đại diện cũ trước.");
            }
        }

        long secondaryRequestsCount = requests.size() - primaryRequestsCount;
        long existingSecondaryCount = productImageRepository.countByProductIdAndIsPrimaryFalseAndIsDeletedFalse(productId);
        if (existingSecondaryCount + secondaryRequestsCount > maxSecondary) {
            throw new BusinessRuleException("Sản phẩm đã đủ tối đa " + maxSecondary + " ảnh phụ.");
        }

        long existingTotalImages = productImageRepository.countByProductIdAndIsDeletedFalse(productId);
        if (existingTotalImages + requests.size() > maxTotal) {
            throw new BusinessRuleException("Sản phẩm đã đủ tối đa " + maxTotal + " ảnh.");
        }

        List<ProductImage> oldImages = productImageRepository.findByProductIdAndIsDeletedFalseOrderByDisplayOrderAsc(productId);
        ProductImageAuditSnapshot oldImageSnapshot = ProductImageAuditSnapshot.fromImages(oldImages);

        List<ProductImage> imagesToSave = requests.stream()
                .map(req -> ProductImage.builder()
                        .product(product)
                        .imageUrl(req.imageUrl())
                        .isPrimary(Boolean.TRUE.equals(req.isPrimary()))
                        .displayOrder(req.displayOrder() != null ? req.displayOrder() : 0)
                        .build())
                .toList();

        List<ProductImage> savedImages = productImageRepository.saveAll(imagesToSave);
        log.info("[ProductService] Đã tải lên {} ảnh cho sản phẩm ID={}", savedImages.size(), productId);

        if (primaryRequestsCount > 0) {
            publishSearchInvalidation(productId, SearchIndexInvalidationEvent.Operation.UPSERT);
        }

        List<ProductImage> combinedImages = new ArrayList<>(oldImages);
        combinedImages.addAll(savedImages);
        ProductImageAuditSnapshot newImageSnapshot = ProductImageAuditSnapshot.fromImages(combinedImages);

        if (emitAudit) {
            Long actorId = SecurityUtils.extractCurrentUserId();
            publishAuditEvent(SystemAuditEvent.withChange(actorId, "PRODUCT_IMAGES_UPLOADED", "PRODUCT", productId,
                    "Tải lên " + savedImages.size() + " ảnh cho sản phẩm #" + productId,
                    AuditValueUtils.toJson(oldImageSnapshot),
                    AuditValueUtils.toJson(newImageSnapshot)));
        }
        return savedImages.stream().map(ProductImageResponse::fromEntity).toList();
    }

    /** {@inheritDoc} */
    @Override
    public List<ProductImageResponse> uploadProductImages(Long productId, List<MultipartFile> imageFiles,
                                                           Boolean isPrimary, Integer startDisplayOrder) {
        return uploadProductImagesInternal(productId, imageFiles, isPrimary, startDisplayOrder, true);
    }

    private List<ProductImageResponse> uploadProductImagesInternal(Long productId, List<MultipartFile> imageFiles,
                                                                   Boolean isPrimary, Integer startDisplayOrder,
                                                                   boolean emitAudit) {
        if (imageFiles == null || imageFiles.isEmpty()) {
            throw new BusinessRuleException("Danh sách tệp ảnh tải lên không được để trống.");
        }

        List<MultipartFile> validFiles = imageFiles.stream()
                .filter(f -> f != null && !f.isEmpty())
                .toList();

        if (validFiles.isEmpty()) {
            throw new BusinessRuleException("Danh sách tệp ảnh tải lên không được để trống.");
        }

        if (fileStorageService == null) {
            throw new BusinessRuleException("Dịch vụ lưu trữ tệp chưa sẵn sàng để xử lý ảnh tải lên.");
        }

        findProductById(productId);
        int maxSecondary = getMaxSecondaryImages();
        int maxPrimary = getMaxPrimaryImages();
        int maxTotal = getMaxTotalImages();

        if (validFiles.size() > maxSecondary) {
            throw new BusinessRuleException("Số lượng ảnh tải lên một lần không được vượt quá " + maxSecondary + " ảnh.");
        }

        boolean primary = Boolean.TRUE.equals(isPrimary);
        if (primary && validFiles.size() > maxPrimary) {
            throw new BusinessRuleException("Không thể tải lên nhiều hơn " + maxPrimary + " ảnh đại diện trong cùng một lần.");
        }

        long existingTotal = productImageRepository.countByProductIdAndIsDeletedFalse(productId);
        if (existingTotal + validFiles.size() > maxTotal) {
            throw new BusinessRuleException("Sản phẩm đã đủ tối đa " + maxTotal + " ảnh.");
        }

        if (primary) {
            long existingPrimary = productImageRepository.countByProductIdAndIsPrimaryTrueAndIsDeletedFalse(productId);
            if (existingPrimary + validFiles.size() > maxPrimary) {
                throw new BusinessRuleException("Sản phẩm đã có ảnh đại diện. Vui lòng xóa ảnh đại diện cũ trước.");
            }
        } else {
            long existingSecondary = productImageRepository.countByProductIdAndIsPrimaryFalseAndIsDeletedFalse(productId);
            if (existingSecondary + validFiles.size() > maxSecondary) {
                throw new BusinessRuleException("Sản phẩm đã đủ tối đa " + maxSecondary + " ảnh phụ.");
            }
        }

        // Upload song song lên R2 ngoài transaction DB
        List<FileUploadResponse> uploads = uploadFilesInParallel(validFiles);
        List<ProductImageUploadRequest> requests = new ArrayList<>(uploads.size());
        int currentOrder = startDisplayOrder != null ? startDisplayOrder : (int) existingTotal;
        for (FileUploadResponse upload : uploads) {
            requests.add(new ProductImageUploadRequest(upload.fileUrl(), primary, currentOrder++));
        }

        return executeInTransaction(() -> uploadProductImagesInternal(productId, requests, emitAudit));
    }

    /** {@inheritDoc} */
    @Override
    public List<ProductImageResponse> uploadProductImages(Long productId, ProductImageBatchUploadRequest request) {
        if (request == null) {
            throw new BusinessRuleException("Dữ liệu danh sách ảnh sản phẩm không được để trống.");
        }
        List<MultipartFile> resolvedFiles = request.resolveFiles();
        if (Boolean.TRUE.equals(request.isPrimary()) && resolvedFiles.size() > getMaxPrimaryImages()) {
            throw new BusinessRuleException("Không thể tải lên nhiều hơn " + getMaxPrimaryImages() + " ảnh đại diện trong cùng một lần.");
        }
        int maxSecondary = getMaxSecondaryImages();
        if (resolvedFiles.size() > maxSecondary) {
            throw new BusinessRuleException("Số lượng ảnh tải lên một lần không được vượt quá " + maxSecondary + " ảnh.");
        }
        return uploadProductImages(productId, resolvedFiles, request.isPrimary(), request.startDisplayOrder());
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public ProductImageResponse uploadProductImage(Long productId, ProductImageUploadRequest request) {
        return uploadProductImages(productId, List.of(request)).get(0);
    }

    /** {@inheritDoc} */
    @Override
    public ProductImageResponse uploadProductImage(Long productId, MultipartFile imageFile, String imageUrl,
                                                    Boolean isPrimary, Integer displayOrder) {
        String resolvedImageUrl = imageUrl;
        if (imageFile != null && !imageFile.isEmpty()) {
            if (fileStorageService == null) {
                throw new BusinessRuleException("Dịch vụ lưu trữ tệp chưa sẵn sàng để xử lý ảnh tải lên.");
            }
            findProductById(productId);
            boolean primary = Boolean.TRUE.equals(isPrimary);
            int maxSecondary = getMaxSecondaryImages();
            int maxPrimary = getMaxPrimaryImages();
            int maxTotal = getMaxTotalImages();

            long existingTotal = productImageRepository.countByProductIdAndIsDeletedFalse(productId);
            if (existingTotal + 1 > maxTotal) {
                throw new BusinessRuleException("Sản phẩm đã đủ tối đa " + maxTotal + " ảnh.");
            }

            if (primary) {
                long existingPrimary = productImageRepository.countByProductIdAndIsPrimaryTrueAndIsDeletedFalse(productId);
                if (existingPrimary + 1 > maxPrimary) {
                    throw new BusinessRuleException("Sản phẩm đã có ảnh đại diện. Vui lòng xóa ảnh đại diện cũ trước.");
                }
            } else {
                long existingSecondary = productImageRepository.countByProductIdAndIsPrimaryFalseAndIsDeletedFalse(productId);
                if (existingSecondary + 1 > maxSecondary) {
                    throw new BusinessRuleException("Sản phẩm đã đủ tối đa " + maxSecondary + " ảnh phụ.");
                }
            }

            FileUploadResponse uploadResponse = fileStorageService.uploadImage(imageFile, "products");
            resolvedImageUrl = uploadResponse.fileUrl();
        }

        if (resolvedImageUrl == null || resolvedImageUrl.isBlank()) {
            throw new BusinessRuleException("Vui lòng tải lên tệp ảnh hoặc cung cấp đường dẫn URL ảnh.");
        }

        int order = displayOrder != null ? displayOrder : 0;
        ProductImageUploadRequest uploadReq = new ProductImageUploadRequest(resolvedImageUrl, Boolean.TRUE.equals(isPrimary), order);
        return executeInTransaction(() -> uploadProductImagesInternal(productId, List.of(uploadReq), true).get(0));
    }

    private <T> T executeInTransaction(Supplier<T> action) {
        if (transactionTemplate != null) {
            return transactionTemplate.execute(status -> action.get());
        }
        return action.get();
    }

    private List<FileUploadResponse> uploadFilesInParallel(List<MultipartFile> files) {
        if (fileStorageService == null) {
            throw new BusinessRuleException("Dịch vụ lưu trữ tệp chưa sẵn sàng để xử lý ảnh tải lên.");
        }
        if (files.size() == 1) {
            return List.of(fileStorageService.uploadImage(files.get(0), "products"));
        }

        List<CompletableFuture<FileUploadResponse>> futures = files.stream()
                .map(file -> CompletableFuture.supplyAsync(
                        () -> fileStorageService.uploadImage(file, "products"), R2_UPLOAD_EXECUTOR))
                .toList();

        try {
            return futures.stream().map(CompletableFuture::join).toList();
        } catch (CompletionException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof RuntimeException runtimeEx) {
                throw runtimeEx;
            }
            throw new BusinessRuleException("Lỗi khi tải ảnh lên lưu trữ đám mây: " + ex.getMessage());
        }
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public ProductImageResponse uploadProductImage(Long productId, ProductImageUploadMultipartRequest request) {
        if (request == null) {
            throw new BusinessRuleException("Dữ liệu ảnh sản phẩm không được để trống.");
        }
        List<MultipartFile> uploadedFiles = request.allUploadedFiles();
        if (uploadedFiles.size() > 1) {
            throw new BusinessRuleException("Mỗi lần tải lên chỉ được phép chọn tối đa 1 tệp ảnh. Vui lòng sử dụng API tải lên hàng loạt nếu muốn tải nhiều ảnh.");
        }
        return uploadProductImage(productId, request.resolveFile(), request.imageUrl(), request.isPrimary(), request.displayOrder());
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public void deleteProductImages(Long productId, List<Long> imageIds) {
        if (imageIds == null || imageIds.isEmpty()) {
            throw new BusinessRuleException("Danh sách ID ảnh cần xóa không được để trống.");
        }
        findProductById(productId); // validate product exists

        List<ProductImage> images = productImageRepository.findByProductIdAndIdInAndIsDeletedFalse(productId, imageIds);
        if (images.isEmpty()) {
            throw new ResourceNotFoundException("Không tìm thấy ảnh hợp lệ của sản phẩm để xóa.");
        }

        List<ProductImage> oldImages = productImageRepository.findByProductIdAndIsDeletedFalseOrderByDisplayOrderAsc(productId);
        ProductImageAuditSnapshot oldImageSnapshot = ProductImageAuditSnapshot.fromImages(oldImages);

        boolean hadPrimary = images.stream().anyMatch(img -> Boolean.TRUE.equals(img.getIsPrimary()));
        productImageRepository.softDeleteByProductIdAndIds(productId, imageIds);

        if (hadPrimary) {
            publishSearchInvalidation(productId, SearchIndexInvalidationEvent.Operation.UPSERT);
        }

        Set<Long> deletedIds = new LinkedHashSet<>(imageIds);
        List<ProductImage> remainingImages = oldImages.stream()
                .filter(img -> !deletedIds.contains(img.getId()))
                .toList();
        ProductImageAuditSnapshot newImageSnapshot = ProductImageAuditSnapshot.fromImages(remainingImages);

        Long actorId = SecurityUtils.extractCurrentUserId();
        publishAuditEvent(SystemAuditEvent.withChange(actorId, "PRODUCT_IMAGES_DELETED", "PRODUCT", productId,
                "Xóa " + images.size() + " ảnh của sản phẩm #" + productId,
                AuditValueUtils.toJson(oldImageSnapshot),
                AuditValueUtils.toJson(newImageSnapshot)));
        log.info("[ProductService] Đã xóa mềm {} ảnh cho sản phẩm ID={}", images.size(), productId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public void deleteProductImage(Long productId, Long imageId) {
        deleteProductImages(productId, List.of(imageId));
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public ProductVariantResponse addVariant(Long productId, ProductVariantRequest request) {
        Product product = findProductById(productId);
        ProductVariant variant = createVariantInternal(product, request);
        ProductVariantAuditSnapshot newSnapshot = ProductVariantAuditSnapshot.fromEntity(variant);
        Long actorId = SecurityUtils.extractCurrentUserId();
        publishAuditEvent(SystemAuditEvent.withChange(actorId, "VARIANT_ADDED", "PRODUCT_VARIANT", variant.getId(),
                "Thêm biến thể '" + variant.getVariantName() + "' cho sản phẩm #" + productId,
                null,
                AuditValueUtils.toJson(newSnapshot)));
        boolean priceVisible = permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW");
        return ProductVariantResponse.fromEntity(variant, priceVisible);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public ProductVariantResponse updateVariant(Long productId, Long variantId, ProductVariantRequest request) {
        findProductById(productId);
        ProductVariant variant = productVariantRepository.findByIdAndIsDeletedFalse(variantId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy biến thể ID: " + variantId));
        ProductVariantAuditSnapshot oldSnapshot = ProductVariantAuditSnapshot.fromEntity(variant);

        if (request.variantName() != null) variant.setVariantName(request.variantName());
        if (request.variantCode() != null) variant.setVariantCode(request.variantCode());
        if (request.typeValue() != null) variant.setTypeValue(request.typeValue());
        if (request.thickness() != null) variant.setThickness(request.thickness());
        if (request.width() != null) variant.setWidth(request.width());

        variant = productVariantRepository.save(variant);

        // Cập nhật bảng giá nếu có
        if (request.prices() != null) {
            updatePricesForVariant(variant, request.prices());
        }

        // Cập nhật màu sắc nếu có
        if (request.colorIds() != null) {
            updateColorsForVariant(variant, request.colorIds());
        }

        // Reload variant để đồng bộ cả prices và colors mới nhất
        variant = productVariantRepository.findByIdAndIsDeletedFalse(variantId).orElse(variant);
        ProductVariantAuditSnapshot newSnapshot = ProductVariantAuditSnapshot.fromEntity(variant);

        Long actorId = SecurityUtils.extractCurrentUserId();
        publishAuditEvent(SystemAuditEvent.withChange(actorId, "VARIANT_UPDATED", "PRODUCT_VARIANT", variantId,
                "Cập nhật biến thể '" + variant.getVariantName() + "' của sản phẩm #" + productId,
                AuditValueUtils.toJson(oldSnapshot),
                AuditValueUtils.toJson(newSnapshot)));

        boolean priceVisible = permissionEvaluationService.hasPermission("PRODUCT_PRICE_VIEW");
        return ProductVariantResponse.fromEntity(variant, priceVisible);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public void deleteVariant(Long productId, Long variantId) {
        findProductById(productId);
        ProductVariant variant = productVariantRepository.findByIdAndIsDeletedFalse(variantId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy biến thể ID: " + variantId));
        ProductVariantAuditSnapshot oldSnapshot = ProductVariantAuditSnapshot.fromEntity(variant);
        productColorRepository.softDeleteByVariantId(variantId);
        productPriceRepository.softDeleteByVariantId(variantId);
        variant.setIsDeleted(true);
        productVariantRepository.save(variant);
        Long actorId = SecurityUtils.extractCurrentUserId();
        publishAuditEvent(SystemAuditEvent.withChange(actorId, "VARIANT_DELETED", "PRODUCT_VARIANT", variantId,
                "Xóa mềm biến thể '" + variant.getVariantName() + "' của sản phẩm #" + productId,
                AuditValueUtils.toJson(oldSnapshot),
                null));
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public ProductVariantResponse lockVariant(Long productId, Long variantId) {
        findProductById(productId);
        ProductVariant variant = productVariantRepository.findByIdAndIsDeletedFalse(variantId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy biến thể ID: " + variantId));
        variant.setStatus(VariantStatus.INACTIVE);
        variant = productVariantRepository.save(variant);
        Long actorId = SecurityUtils.extractCurrentUserId();
        publishAuditEvent(SystemAuditEvent.withChange(actorId, "VARIANT_LOCKED", "PRODUCT_VARIANT", variantId,
                "Khóa biến thể '" + variant.getVariantName() + "' của sản phẩm #" + productId,
                AuditValueUtils.toJson(Map.of("status", "ACTIVE")),
                AuditValueUtils.toJson(Map.of("status", "INACTIVE"))));
        boolean priceVisible = permissionEvaluationService.canViewProductPrice();
        return ProductVariantResponse.fromEntity(variant, priceVisible);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public ProductVariantResponse unlockVariant(Long productId, Long variantId) {
        findProductById(productId);
        ProductVariant variant = productVariantRepository.findByIdAndIsDeletedFalse(variantId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy biến thể ID: " + variantId));
        variant.setStatus(VariantStatus.ACTIVE);
        variant = productVariantRepository.save(variant);
        Long actorId = SecurityUtils.extractCurrentUserId();
        publishAuditEvent(SystemAuditEvent.withChange(actorId, "VARIANT_UNLOCKED", "PRODUCT_VARIANT", variantId,
                "Mở khóa biến thể '" + variant.getVariantName() + "' của sản phẩm #" + productId,
                AuditValueUtils.toJson(Map.of("status", "INACTIVE")),
                AuditValueUtils.toJson(Map.of("status", "ACTIVE"))));
        boolean priceVisible = permissionEvaluationService.canViewProductPrice();
        return ProductVariantResponse.fromEntity(variant, priceVisible);
    }

    // -------------------------------------------------------------------------
    // Helper methods
    // -------------------------------------------------------------------------

    /**
     * Tìm sản phẩm theo ID và chưa bị xóa mềm.
     *
     * @param productId ID sản phẩm cần tìm
     * @return entity sản phẩm
     * @throws ResourceNotFoundException nếu không tìm thấy
     */
    private Product findProductById(Long productId) {
        return productRepository.findByIdAndIsDeletedFalse(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy sản phẩm ID: " + productId));
    }

    /**
     * Tạo biến thể sản phẩm nội bộ kèm màu sắc và bảng giá trong transaction.
     *
     * @param product entity sản phẩm cha
     * @param request payload biến thể
     * @return entity biến thể vừa tạo
     */
    private ProductVariant createVariantInternal(Product product, ProductVariantRequest request) {
        ProductVariant variant = ProductVariant.builder()
                .product(product)
                .variantCode(request.variantCode())
                .variantName(request.variantName())
                .typeValue(request.typeValue())
                .thickness(request.thickness())
                .width(request.width())
                .build();
        variant = productVariantRepository.save(variant);

        // Gán màu sắc nếu có
        if (request.colorIds() != null && !request.colorIds().isEmpty()) {
            updateColorsForVariant(variant, request.colorIds());
        }

        // Gán bảng giá nếu có
        if (request.prices() != null && !request.prices().isEmpty()) {
            updatePricesForVariant(variant, request.prices());
        }

        return variant;
    }

    /**
     * Cập nhật màu sắc liên kết của biến thể theo cơ chế ghi đè hoàn toàn danh sách cũ.
     * <p>
     * Đồng bộ cả bản ghi trong cơ sở dữ liệu lẫn collection {@code variant.getColors()} trong bộ nhớ
     * để tránh xung đột L1 Cache / {@code CascadeType.ALL} của Hibernate.
     *
     * @param variant  biến thể cần cập nhật màu
     * @param colorIds danh sách ID màu sắc mới
     */
    private void updateColorsForVariant(ProductVariant variant, List<Long> colorIds) {
        Set<Long> targetColorIds = new LinkedHashSet<>();
        if (colorIds != null) {
            for (Long colorId : colorIds) {
                if (colorId != null) {
                    targetColorIds.add(colorId);
                }
            }
        }

        List<ProductColor> existingColors = productColorRepository.findByVariantId(variant.getId());
        Map<Long, ProductColor> existingByColorId = new LinkedHashMap<>();
        for (ProductColor pc : existingColors) {
            Long existingColorId = pc.getId() != null ? pc.getId().getColorId()
                    : (pc.getColor() != null ? pc.getColor().getId() : null);
            if (existingColorId != null) {
                existingByColorId.put(existingColorId, pc);
            }
        }

        List<ProductColor> updatedColors = new ArrayList<>();

        for (ProductColor existing : existingColors) {
            Long existingColorId = existing.getId() != null ? existing.getId().getColorId()
                    : (existing.getColor() != null ? existing.getColor().getId() : null);
            if (existingColorId != null && !targetColorIds.contains(existingColorId)) {
                if (!Boolean.TRUE.equals(existing.getIsDeleted())) {
                    existing.setIsDeleted(true);
                    productColorRepository.save(existing);
                }
                updatedColors.add(existing);
            }
        }

        for (Long colorId : targetColorIds) {
            ProductColor existing = existingByColorId.get(colorId);
            if (existing != null) {
                if (Boolean.TRUE.equals(existing.getIsDeleted())) {
                    existing.setIsDeleted(false);
                    existing = productColorRepository.save(existing);
                }
                updatedColors.add(existing);
            } else {
                Color color = colorRepository.findByIdAndIsDeletedFalse(colorId)
                        .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy màu sắc ID: " + colorId));
                ProductColorId pcId = new ProductColorId(variant.getId(), colorId);
                ProductColor pc = ProductColor.builder()
                        .id(pcId).variant(variant).color(color).isDeleted(false).build();
                updatedColors.add(productColorRepository.save(pc));
            }
        }

        if (variant.getColors() == null) {
            variant.setColors(new ArrayList<>());
        } else {
            variant.getColors().clear();
        }
        variant.getColors().addAll(updatedColors);
    }

    /**
     * Cập nhật bảng giá của biến thể theo cơ chế đồng bộ danh sách giá hiện có.
     * <p>
     * Đồng bộ cả bản ghi trong cơ sở dữ liệu lẫn collection {@code variant.getPrices()} trong bộ nhớ
     * bằng entity được quản lý bởi Persistence Context (tránh bulk JPQL {@code softDeleteByVariantId}
     * làm lệch L1 Cache khiến Hibernate bỏ qua câu lệnh {@code UPDATE} khi giá không đổi).
     *
     * @param variant entity biến thể
     * @param prices  map từ unitId → price (VND integer)
     */
    private void updatePricesForVariant(ProductVariant variant, Map<Long, Integer> prices) {
        Map<Long, Integer> targetPrices = new LinkedHashMap<>();
        if (prices != null) {
            for (Map.Entry<Long, Integer> entry : prices.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    targetPrices.put(entry.getKey(), entry.getValue());
                }
            }
        }

        List<ProductPrice> existingPrices = productPriceRepository.findByVariantId(variant.getId());
        Map<Long, ProductPrice> existingByUnitId = new LinkedHashMap<>();
        for (ProductPrice pp : existingPrices) {
            Long existingUnitId = pp.getId() != null ? pp.getId().getUnitId()
                    : (pp.getUnit() != null ? pp.getUnit().getId() : null);
            if (existingUnitId != null) {
                existingByUnitId.put(existingUnitId, pp);
            }
        }

        List<ProductPrice> updatedPrices = new ArrayList<>();

        for (ProductPrice existing : existingPrices) {
            Long existingUnitId = existing.getId() != null ? existing.getId().getUnitId()
                    : (existing.getUnit() != null ? existing.getUnit().getId() : null);
            if (existingUnitId != null && !targetPrices.containsKey(existingUnitId)) {
                if (!Boolean.TRUE.equals(existing.getIsDeleted())) {
                    existing.setIsDeleted(true);
                    productPriceRepository.save(existing);
                }
                updatedPrices.add(existing);
            }
        }

        for (Map.Entry<Long, Integer> entry : targetPrices.entrySet()) {
            Long unitId = entry.getKey();
            Integer priceValue = entry.getValue();
            ProductPrice existing = existingByUnitId.get(unitId);
            if (existing != null) {
                existing.setPrice(priceValue);
                existing.setIsDeleted(false);
                existing = productPriceRepository.save(existing);
                updatedPrices.add(existing);
            } else {
                Unit unit = unitRepository.findByIdAndIsDeletedFalse(unitId)
                        .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn vị tính ID: " + unitId));
                ProductPriceId ppId = new ProductPriceId(variant.getId(), unitId);
                ProductPrice pp = ProductPrice.builder()
                        .id(ppId).variant(variant).unit(unit).price(priceValue).isDeleted(false).build();
                updatedPrices.add(productPriceRepository.save(pp));
            }
        }

        if (variant.getPrices() == null) {
            variant.setPrices(new ArrayList<>());
        } else {
            variant.getPrices().clear();
        }
        variant.getPrices().addAll(updatedPrices);
    }

    /**
     * Phân giải trường sắp xếp từ request parameter sang tên field entity hợp lệ.
     *
     * @param sortBy trường sắp xếp từ request
     * @return tên field entity tương ứng
     */
    private String resolveSortField(String sortBy) {
        if (sortBy == null || sortBy.isBlank()) return "createdAt";
        return switch (sortBy.toLowerCase()) {
            case "productname", "name" -> "productName";
            case "createdat" -> "createdAt";
            default -> "createdAt";
        };
    }
}
