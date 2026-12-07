package com.example.electronics_store.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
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

import com.example.electronics_store.Model.Brand;
import com.example.electronics_store.Model.Product;
import com.example.electronics_store.Model.ProductCardDTO;
import com.example.electronics_store.Repository.BrandRepository;
import com.example.electronics_store.Repository.ProductRepository;
import com.example.electronics_store.Repository.ProductReviewRepository;

@Service
public class HomeService {

    private final ProductRepository productRepository;
    private final ProductReviewRepository productReviewRepository;
    private final BrandRepository brandRepository;

    private static final Set<String> STOP_WORDS = Set.of(
            "LAPTOP", "MAY", "TINH", "CARD", "GPU", "CPU", "CHIP", "DO", "HOA", "CHOI", "GAME");

    public HomeService(
            ProductRepository productRepository,
            ProductReviewRepository productReviewRepository,
            BrandRepository brandRepository) {
        this.productRepository = productRepository;
        this.productReviewRepository = productReviewRepository;
        this.brandRepository = brandRepository;
    }

    @Transactional(readOnly = true)
    public List<Brand> getActiveBrands() {
        return brandRepository.findAll().stream()
                .filter(b -> b.getStatus() == null || Boolean.TRUE.equals(b.getStatus()))
                .sorted(Comparator.comparing(
                        b -> b.getBrandName() != null ? b.getBrandName().toLowerCase() : ""))
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<ProductCardDTO> getHomeProducts(String brand, String category, String keyword, String sort, int page,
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

        Page<ProductCardDTO> pageResult;

        if ("price_asc".equalsIgnoreCase(sort) || "price_desc".equalsIgnoreCase(sort)) {
            Sort priceSort = "price_asc".equalsIgnoreCase(sort)
                    ? Sort.by(Sort.Direction.ASC, "p.basePrice")
                    : Sort.by(Sort.Direction.DESC, "p.basePrice");

            Pageable pageable = PageRequest.of(safePage, safeSize, priceSort);
            pageResult = productRepository.searchSmartProductCards(
                    brandFilter, categoryFilter, tokens[0], tokens[1], tokens[2], pageable);
        } else {
            Sort defaultSort = Sort.by(Sort.Order.desc("p.id"));
            List<ProductCardDTO> allMatching = new ArrayList<>(
                    productRepository.searchSmartProductCards(
                            brandFilter, categoryFilter, tokens[0], tokens[1], tokens[2], Pageable.unpaged())
                            .getContent());

            allMatching.sort(Comparator
                    .comparing((ProductCardDTO card) -> isAccessoryCard(card) ? 1 : 0)
                    .thenComparing(card -> card.getProductId() != null ? card.getProductId() : 0L, Comparator.reverseOrder()));

            int total = allMatching.size();
            int fromIndex = Math.min(safePage * safeSize, total);
            int toIndex = Math.min(fromIndex + safeSize, total);
            List<ProductCardDTO> content = allMatching.subList(fromIndex, toIndex);

            pageResult = new PageImpl<>(
                    content,
                    PageRequest.of(safePage, safeSize, defaultSort),
                    total);
        }

        for (ProductCardDTO card : pageResult.getContent()) {
            if (card.getProductId() != null) {
                card.setReviewCount(reviewCountMap.getOrDefault(card.getProductId(), 0L));
                card.setStockQuantity(productStockMap.getOrDefault(card.getProductId(), 0));
            }
        }

        return pageResult;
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

    @Transactional(readOnly = true)
    public List<ProductCardDTO> getSearchSuggestions(String keyword) {
        if (keyword == null || keyword.trim().length() < 2) {
            return List.of();
        }
        String[] tokens = parseHardwareTokens(keyword);

        return productRepository
                .searchSmartProductCards(null, null, tokens[0], tokens[1], tokens[2], PageRequest.of(0, 30))
                .getContent()
                .stream()
                .sorted(Comparator.comparing((ProductCardDTO card) -> isAccessoryCard(card) ? 1 : 0))
                .collect(Collectors.toMap(
                        ProductCardDTO::getProductId,
                        card -> card,
                        (first, duplicate) -> first,
                        LinkedHashMap::new))
                .values()
                .stream()
                .limit(6)
                .toList();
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
}