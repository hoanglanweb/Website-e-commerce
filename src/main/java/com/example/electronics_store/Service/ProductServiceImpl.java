package com.example.electronics_store.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.electronics_store.Model.Product;
import com.example.electronics_store.Model.ProductCardDTO;
import com.example.electronics_store.Model.ProductDetailDTO;
import com.example.electronics_store.Model.ProductImage;
import com.example.electronics_store.Model.ProductSpecification;
import com.example.electronics_store.Repository.ProductImageRepository;
import com.example.electronics_store.Repository.ProductRepository;
import com.example.electronics_store.Repository.ProductReviewRepository;
import com.example.electronics_store.Repository.ProductSpecificationRepository;

@Service
public class ProductServiceImpl implements ProductService {

    private static final Set<String> STOP_WORDS = Set.of(
            "LAPTOP", "MAY", "TINH", "CARD", "GPU", "CPU", "CHIP", "DO", "HOA", "CHOI", "GAME");

    private static final BigDecimal PRICE_30M = new BigDecimal("30000000");
    private static final BigDecimal PRICE_70M = new BigDecimal("70000000");

    private final ProductRepository productRepository;
    private final ProductImageRepository productImageRepository;
    private final ProductSpecificationRepository productSpecificationRepository;
    private final ProductReviewRepository productReviewRepository;

    public ProductServiceImpl(
            ProductRepository productRepository,
            ProductImageRepository productImageRepository,
            ProductSpecificationRepository productSpecificationRepository,
            ProductReviewRepository productReviewRepository) {
        this.productRepository = productRepository;
        this.productImageRepository = productImageRepository;
        this.productSpecificationRepository = productSpecificationRepository;
        this.productReviewRepository = productReviewRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductCardDTO> getAllActiveProductCards() {
        List<ProductCardDTO> cards = productRepository.findAllActiveProductCards();
        attachReviewCountsAndStocks(cards);
        return cards;
    }

    @Override
    @Transactional(readOnly = true)
    public ProductDetailDTO getProductDetailBySlug(String slug) {
        Product product = productRepository.findBySlug(slug)
                .filter(p -> Boolean.TRUE.equals(p.getStatus()))
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy sản phẩm: " + slug));

        List<ProductImage> productImages = productImageRepository
                .findByProductIdOrderByDisplayOrderAsc(product.getId());
        if (productImages != null && !productImages.isEmpty()) {
            productImages.sort((a, b) -> {
                boolean aPrimary = Boolean.TRUE.equals(a.getPrimary());
                boolean bPrimary = Boolean.TRUE.equals(b.getPrimary());
                if (aPrimary != bPrimary) {
                    return aPrimary ? -1 : 1;
                }
                int orderA = a.getDisplayOrder() != null ? a.getDisplayOrder() : Integer.MAX_VALUE;
                int orderB = b.getDisplayOrder() != null ? b.getDisplayOrder() : Integer.MAX_VALUE;
                return Integer.compare(orderA, orderB);
            });
        }

        List<ProductDetailDTO.ImageItemDTO> combinedImages = new ArrayList<>();
        List<ProductDetailDTO.ImageItemDTO> extraGalleryImages = new ArrayList<>();
        Set<String> seenImageUrls = new LinkedHashSet<>();

        if (productImages != null) {
            for (int i = 0; i < productImages.size(); i++) {
                ProductImage pImg = productImages.get(i);
                if (pImg.getImageUrl() == null || pImg.getImageUrl().isBlank()) {
                    continue;
                }
                String cleanUrl = pImg.getImageUrl().trim();
                if (!seenImageUrls.add(cleanUrl)) {
                    continue;
                }

                boolean isPrimaryImg = Boolean.TRUE.equals(pImg.getPrimary()) || combinedImages.isEmpty();
                String alt = (pImg.getAltText() != null && !pImg.getAltText().isBlank())
                        ? pImg.getAltText()
                        : product.getProductName() + " - Hình ảnh " + (i + 1);

                ProductDetailDTO.ImageItemDTO imgDto = new ProductDetailDTO.ImageItemDTO(cleanUrl, alt, isPrimaryImg);
                combinedImages.add(imgDto);

                if (combinedImages.size() > 1) {
                    extraGalleryImages.add(imgDto);
                }
            }
        }

        int totalStock = product.getStockQuantity() != null ? Math.max(0, product.getStockQuantity()) : 0;
        String rawDesc = product.getDescription() != null ? product.getDescription().trim() : "";
        String formattedDesc = rawDesc.replace("\r\n", "\n").replace("\n", "<br/>");

        List<String> parsedHighlights = Collections.emptyList();
        if (product.getHighlights() != null && !product.getHighlights().isBlank()) {
            parsedHighlights = product.getHighlights().lines()
                    .map(String::trim)
                    .map(line -> line.replaceFirst("^[-•*+]\\s*", ""))
                    .filter(line -> !line.isEmpty())
                    .toList();
        }
        ProductDetailDTO dto = new ProductDetailDTO();
        dto.setProductId(product.getId());
        dto.setProductCode(product.getProductCode());
        dto.setProductName(product.getProductName());
        dto.setSlug(product.getSlug());
        dto.setConfigurationSummary(product.getConfigurationSummary());
        dto.setShortDescription(!rawDesc.isEmpty() ? rawDesc : product.getConfigurationSummary());
        dto.setDescription(formattedDesc);
        dto.setHighlights(product.getHighlights());
        dto.setHighlightList(parsedHighlights);
        dto.setIntroduction(formattedDesc);
        dto.setBrandName(product.getBrand() != null ? product.getBrand().getBrandName() : "");
        dto.setCategoryName(product.getCategory() != null ? product.getCategory().getCategoryName() : "");
        dto.setBasePrice(product.getBasePrice());
        dto.setStockQuantity(totalStock);

        dto.setSelectedSku(product.getProductCode());
        dto.setSelectedConfiguration(product.getConfigurationSummary());
        dto.setDisplayPrice(product.getBasePrice());
        dto.setVariants(List.of());
        dto.setSections(List.of());

        dto.setImages(combinedImages);
        dto.setExtraImages(extraGalleryImages);

        List<ProductSpecification> specs = productSpecificationRepository.findAllByProductIdSorted(product.getId());

        List<ProductCardDTO> allCards = productRepository.findAllActiveProductCards();
        attachReviewCountsAndStocks(allCards);

        BigDecimal currentPrice = dto.getDisplayPrice() != null ? dto.getDisplayPrice() : BigDecimal.ZERO;
        boolean isCurrentGaming = isGamingProduct(product.getProductName());
        String currentSegment = resolvePriceSegment(currentPrice);

        List<ProductCardDTO> otherModels = allCards.stream()
                .filter(c -> c.getProductId() != null && !c.getProductId().equals(product.getId()))
                .filter(c -> isGamingProduct(c.getProductName()) == isCurrentGaming)
                .filter(c -> c.getPrice() != null && currentSegment.equals(resolvePriceSegment(c.getPrice())))
                .toList();

        List<ProductCardDTO> higherModels = otherModels.stream()
                .filter(c -> c.getPrice().compareTo(currentPrice) > 0)
                .sorted(Comparator.comparing(ProductCardDTO::getPrice))
                .limit(2)
                .toList();

        List<ProductCardDTO> lowerModels = otherModels.stream()
                .filter(c -> c.getPrice().compareTo(currentPrice) < 0)
                .sorted(Comparator.comparing(ProductCardDTO::getPrice).reversed())
                .limit(2)
                .toList();

        List<ProductCardDTO> combined = new ArrayList<>();
        if (higherModels.isEmpty()) {
            combined.addAll(otherModels.stream()
                    .filter(c -> c.getPrice().compareTo(currentPrice) < 0)
                    .sorted(Comparator.comparing(ProductCardDTO::getPrice).reversed())
                    .limit(3)
                    .toList());
        } else if (lowerModels.isEmpty()) {
            combined.addAll(otherModels.stream()
                    .filter(c -> c.getPrice().compareTo(currentPrice) > 0)
                    .sorted(Comparator.comparing(ProductCardDTO::getPrice))
                    .limit(3)
                    .toList());
        } else {
            combined.addAll(higherModels);
            combined.add(lowerModels.get(0));
        }

        dto.setRecommendedProducts(combined);

        Map<Long, ProductCardDTO> relatedMap = new LinkedHashMap<>();
        for (ProductCardDTO card : allCards) {
            if (card.getProductId() != null && !card.getProductId().equals(product.getId())) {
                relatedMap.putIfAbsent(card.getProductId(), card);
            }
            if (relatedMap.size() >= 4) {
                break;
            }
        }
        dto.setRelatedProducts(new ArrayList<>(relatedMap.values()));

        List<ProductDetailDTO.SpecItemDTO> highlightSpecs = specs.stream()
                .filter(s -> Boolean.TRUE.equals(s.getHighlight()))
                .sorted(Comparator.comparing(ProductSpecification::getDisplayOrder))
                .map(s -> new ProductDetailDTO.SpecItemDTO(s.getSpecName(), s.getSpecValue()))
                .toList();
        dto.setHighlightSpecs(highlightSpecs);

        List<ProductDetailDTO.SpecItemDTO> allSpecItems = specs.stream()
                .sorted(Comparator.comparing(ProductSpecification::getDisplayOrder))
                .map(s -> new ProductDetailDTO.SpecItemDTO(s.getSpecName(), s.getSpecValue()))
                .toList();

        List<ProductDetailDTO.SpecGroupDTO> specGroups = allSpecItems.isEmpty()
                ? List.of()
                : List.of(new ProductDetailDTO.SpecGroupDTO("Thông số kỹ thuật", allSpecItems));
        dto.setSpecGroups(specGroups);

        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProductCardDTO> searchProducts(
            String brand,
            String category,
            String keyword,
            String sort,
            int page,
            int size) {

        int safePage = Math.max(page, 0);
        int safeSize = Math.max(size, 1);

        String brandFilter = (brand == null || brand.isBlank() || "ALL".equalsIgnoreCase(brand))
                ? null
                : brand.trim();
        String categoryFilter = (category == null || category.isBlank() || "ALL".equalsIgnoreCase(category))
                ? null
                : category.trim();

        String[] tokens = parseHardwareTokens(keyword);
        Page<ProductCardDTO> pageResult;

        if ("price_asc".equalsIgnoreCase(sort) || "price_desc".equalsIgnoreCase(sort)) {
            Sort priceSort = "price_asc".equalsIgnoreCase(sort)
                    ? Sort.by(Sort.Direction.ASC, "p.basePrice")
                    : Sort.by(Sort.Direction.DESC, "p.basePrice");

            Pageable pageable = PageRequest.of(safePage, safeSize, priceSort);
            pageResult = productRepository.searchSmartProductCards(
                    brandFilter, categoryFilter, tokens[0], tokens[1], tokens[2], pageable);
        } else {
            Sort defaultSort = Sort.by(Sort.Direction.DESC, "p.id");
            List<ProductCardDTO> allMatching = new ArrayList<>(
                    productRepository.searchSmartProductCards(
                            brandFilter, categoryFilter, tokens[0], tokens[1], tokens[2], Pageable.unpaged())
                            .getContent());

            allMatching.sort(Comparator
                    .comparing((ProductCardDTO card) -> isAccessoryCard(card) ? 1 : 0)
                    .thenComparing(card -> card.getProductId() != null ? card.getProductId() : 0L,
                            Comparator.reverseOrder()));

            int total = allMatching.size();
            int fromIndex = Math.min(safePage * safeSize, total);
            int toIndex = Math.min(fromIndex + safeSize, total);
            List<ProductCardDTO> content = allMatching.subList(fromIndex, toIndex);

            pageResult = new PageImpl<>(
                    content,
                    PageRequest.of(safePage, safeSize, defaultSort),
                    total);
        }

        attachReviewCountsAndStocks(pageResult.getContent());
        return pageResult;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductCardDTO> getSearchSuggestions(String keyword) {
        if (keyword == null || keyword.trim().length() < 2) {
            return List.of();
        }
        String[] tokens = parseHardwareTokens(keyword);
        Pageable pageable = PageRequest.of(0, 12, Sort.by(Sort.Direction.DESC, "p.id"));

        List<ProductCardDTO> suggestions = new ArrayList<>(productRepository
                .searchSmartProductCards(null, null, tokens[0], tokens[1], tokens[2], pageable)
                .getContent());

        suggestions.sort(Comparator
                .comparing((ProductCardDTO card) -> isAccessoryCard(card) ? 1 : 0)
                .thenComparing(card -> card.getProductId() != null ? card.getProductId() : 0L,
                        Comparator.reverseOrder()));

        List<ProductCardDTO> topSix = suggestions.stream().limit(6).toList();
        attachReviewCountsAndStocks(topSix);
        return topSix;
    }

    private boolean isAccessoryCard(ProductCardDTO card) {
        if (card == null) {
            return false;
        }
        String combined = ((card.getCategoryName() != null ? card.getCategoryName() : "") + " "
                + (card.getProductName() != null ? card.getProductName() : ""))
                .toLowerCase();

        return combined.contains("phụ kiện")
                || combined.contains("phu kien")
                || combined.contains("accessory")
                || combined.contains("chuột")
                || combined.contains("bàn phím")
                || combined.contains("tai nghe")
                || combined.contains("balo")
                || combined.contains("sạc")
                || combined.contains("hub")
                || combined.contains("tản nhiệt")
                || combined.contains("giá đỡ")
                || combined.contains("webcam");
    }

    private void attachReviewCountsAndStocks(List<ProductCardDTO> cards) {
        if (cards == null || cards.isEmpty()) {
            return;
        }
        Map<Long, Long> reviewCountMap = productReviewRepository.countReviewsGroupedByProduct()
                .stream()
                .collect(Collectors.toMap(
                        ProductReviewRepository.ProductReviewCountProjection::getProductId,
                        ProductReviewRepository.ProductReviewCountProjection::getReviewCount,
                        (a, b) -> a));

        Map<Long, Integer> productStockMap = productRepository.findAll()
                .stream()
                .filter(p -> p.getId() != null)
                .collect(Collectors.toMap(
                        Product::getId,
                        p -> p.getStockQuantity() != null ? Math.max(0, p.getStockQuantity()) : 0,
                        (a, b) -> a));

        for (ProductCardDTO card : cards) {
            card.setReviewCount(reviewCountMap.getOrDefault(card.getProductId(), 0L));
            card.setStockQuantity(productStockMap.getOrDefault(card.getProductId(), 0));
        }
    }

    private String[] parseHardwareTokens(String rawKeyword) {
        String[] result = new String[] { null, null, null };
        if (rawKeyword == null || rawKeyword.isBlank()) {
            return result;
        }

        String normalized = rawKeyword.trim().toUpperCase()
                .replaceAll("(RTX|GTX|RX)(\\d+)", "$1 $2");

        List<String> validTokens = Arrays.stream(normalized.split("[\\s\\-/_,]+"))
                .filter(t -> !t.isBlank())
                .filter(t -> !STOP_WORDS.contains(t))
                .distinct()
                .limit(3)
                .toList();

        for (int i = 0; i < validTokens.size(); i++) {
            result[i] = validTokens.get(i);
        }
        return result;
    }

    private String resolvePriceSegment(BigDecimal price) {
        if (price == null || price.compareTo(PRICE_30M) < 0) {
            return "MID_RANGE";
        }
        if (price.compareTo(PRICE_70M) < 0) {
            return "HIGH_END";
        }
        return "ULTRA_PREMIUM";
    }

    private boolean isGamingProduct(String productName) {
        if (productName == null) {
            return false;
        }
        String upper = productName.toUpperCase();
        return upper.contains("CYBORG") || upper.contains("KATANA") || upper.contains("RAIDER")
                || upper.contains("NITRO") || upper.contains("PREDATOR")
                || upper.contains("LOQ") || upper.contains("LEGION")
                || upper.contains("TUF") || upper.contains("ROG");
    }
}