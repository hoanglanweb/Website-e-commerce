package com.example.electronics_store.Controller;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import com.example.electronics_store.Model.ProductCardDTO;
import com.example.electronics_store.Model.ProductDetailDTO;
import com.example.electronics_store.Model.ProductReview;
import com.example.electronics_store.Repository.BrandRepository;
import com.example.electronics_store.Repository.CategoryRepository;
import com.example.electronics_store.Service.ProductReviewService;
import com.example.electronics_store.Service.ProductService;
import com.example.electronics_store.Service.RecentlyViewedService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Controller
@RequestMapping("/products")
public class ProductController {

    private final ProductService productService;
    private final ProductReviewService reviewService;
    private final RecentlyViewedService recentlyViewedService;
    private final CategoryRepository categoryRepository;
    private final BrandRepository brandRepository;

    public ProductController(ProductService productService,
            ProductReviewService reviewService,
            RecentlyViewedService recentlyViewedService,
            CategoryRepository categoryRepository,
            BrandRepository brandRepository) {
        this.productService = productService;
        this.reviewService = reviewService;
        this.recentlyViewedService = recentlyViewedService;
        this.categoryRepository = categoryRepository;
        this.brandRepository = brandRepository;
    }

    @GetMapping("/{slug}")
    public String viewProductDetail(
            @PathVariable("slug") String slug,
            @RequestParam(value = "variantId", required = false) Long variantId,
            HttpServletRequest request,
            HttpServletResponse response,
            Model model) {
        try {
            ProductDetailDTO productDetail = productService.getProductDetailBySlug(slug);
            model.addAttribute("product", productDetail);

            recentlyViewedService.recordView(request, response, productDetail.getProductId(), "PRODUCT");

            List<ProductReview> reviews = reviewService.getReviewsByProductId(productDetail.getProductId());
            double avg = reviews.isEmpty()
                    ? 0.0
                    : reviews.stream().mapToInt(ProductReview::getRating).average().orElse(0.0);

            model.addAttribute("reviews", reviews);
            model.addAttribute("reviewCount", reviews.size());
            model.addAttribute("averageRating", String.format("%.1f", avg));

            return "ProductDetails/Productdetails";
        } catch (IllegalArgumentException | IllegalStateException e) {
            return "redirect:/";
        }
    }

    @GetMapping("/search")
    public String searchProducts(
            @RequestParam(value = "brand", required = false) String brand,
            @RequestParam(value = "category", required = false) String category,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "sort", required = false, defaultValue = "default") String sort,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "12") int size,
            Model model) {

        int safePage = Math.max(page, 1);
        int safeSize = Math.max(size, 1);
        String normalizedBrand = (brand != null && !brand.isBlank()) ? brand.trim().toUpperCase() : "ALL";
        String normalizedCategory = (category != null && !category.isBlank()) ? category.trim() : "ALL";
        String normalizedKeyword = (keyword != null && !keyword.isBlank()) ? keyword.trim() : "";
        String normalizedSort = (sort != null && !sort.isBlank()) ? sort.trim().toLowerCase() : "default";

        Page<ProductCardDTO> resultPage = productService.searchProducts(
                normalizedBrand, normalizedCategory, normalizedKeyword, normalizedSort, safePage - 1, safeSize);

        model.addAttribute("products", resultPage.getContent());
        model.addAttribute("resultPage", resultPage);
        model.addAttribute("currentPage", safePage);
        model.addAttribute("totalPages", resultPage.getTotalPages());
        model.addAttribute("totalItems", resultPage.getTotalElements());
        model.addAttribute("selectedBrand", normalizedBrand);
        model.addAttribute("selectedCategory", normalizedCategory);
        model.addAttribute("keyword", normalizedKeyword);
        model.addAttribute("selectedSort", normalizedSort);
        model.addAttribute("categories", categoryRepository.findAll());
        model.addAttribute("brands", brandRepository.findAll());

        return "Home";
    }

    @GetMapping("/api/search-suggestions")
    @ResponseBody
    public List<ProductCardDTO> searchSuggestions(@RequestParam("keyword") String keyword) {
        return productService.getSearchSuggestions(keyword);
    }
}