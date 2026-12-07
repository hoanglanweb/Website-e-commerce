package com.example.electronics_store.Controller;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.ResponseStatus;

import com.example.electronics_store.Model.Accessory;
import com.example.electronics_store.Model.ProductCardDTO;
import com.example.electronics_store.Repository.BrandRepository;
import com.example.electronics_store.Repository.CategoryRepository;
import com.example.electronics_store.Service.HomeService;
import com.example.electronics_store.Repository.AccessoryRepository;

@Controller
public class HomeController {

        private final HomeService homeService;
        private final CategoryRepository categoryRepository;
        private final BrandRepository brandRepository;
        private final AccessoryRepository accessoryRepository;

        public HomeController(HomeService homeService,
                        CategoryRepository categoryRepository,
                        BrandRepository brandRepository,
                        AccessoryRepository accessoryRepository) {
                this.homeService = homeService;
                this.categoryRepository = categoryRepository;
                this.brandRepository = brandRepository;
                this.accessoryRepository = accessoryRepository;
        }

        @GetMapping("/")
        public String home(
                        @RequestParam(value = "brand", required = false) String brand,
                        @RequestParam(value = "category", required = false) String category,
                        @RequestParam(value = "keyword", required = false) String keyword,
                        @RequestParam(value = "sort", required = false, defaultValue = "default") String sort,
                        @RequestParam(value = "page", defaultValue = "1") int page,
                        Model model) {

                int safePage = Math.max(page, 1);
                String normalizedBrand = (brand != null && !brand.isBlank()) ? brand.trim().toUpperCase() : "ALL";
                String normalizedCategory = (category != null && !category.isBlank()) ? category.trim() : "ALL";
                String normalizedKeyword = (keyword != null && !keyword.isBlank()) ? keyword.trim() : "";
                String normalizedSort = (sort != null && !sort.isBlank()) ? sort.trim().toLowerCase() : "default";
                int pageSize = 8;

                Page<ProductCardDTO> productPage = homeService.getHomeProducts(
                                normalizedBrand, normalizedCategory, normalizedKeyword, normalizedSort, safePage - 1,
                                pageSize);

                model.addAttribute("products", productPage.getContent());
                model.addAttribute("currentPage", safePage);
                model.addAttribute("totalPages", productPage.getTotalPages());
                model.addAttribute("totalItems", productPage.getTotalElements());
                model.addAttribute("selectedBrand", normalizedBrand);
                model.addAttribute("selectedCategory", normalizedCategory);
                model.addAttribute("keyword", normalizedKeyword);
                model.addAttribute("selectedSort", normalizedSort);
                model.addAttribute("categories", categoryRepository.findAll());
                model.addAttribute("brands", brandRepository.findAll());

                return "Home";
        }

        @GetMapping("/accessories")
        public String accessoriesPage(
                        @RequestParam(value = "type", required = false) String type,
                        @RequestParam(value = "brand", required = false) String brand,
                        @RequestParam(value = "keyword", required = false) String keyword,
                        Model model) {

                List<String> accessoryTypes = List.of(
                                "Chuột", "Bàn phím", "Tai nghe", "Đế tản nhiệt",
                                "Balo", "Hub chuyển đổi", "Sạc & Cáp", "Bàn di chuột",
                                "Giá đỡ laptop", "Webcam");

                String cleanType = (type != null && !type.isBlank() && !"ALL".equalsIgnoreCase(type)) ? type.trim()
                                : null;
                String cleanBrand = (brand != null && !brand.isBlank() && !"ALL".equalsIgnoreCase(brand)) ? brand.trim()
                                : null;
                String cleanKeyword = (keyword != null && !keyword.isBlank()) ? keyword.trim() : null;

                List<Accessory> list = accessoryRepository.searchAccessories(cleanKeyword);

                if (cleanType != null) {
                        String lowerType = cleanType.toLowerCase();
                        list = list.stream()
                                        .filter(a -> (a.getConfigurationSummary() != null && a.getConfigurationSummary()
                                                        .toLowerCase().contains(lowerType))
                                                        || (a.getProductName() != null && a.getProductName()
                                                                        .toLowerCase().contains(lowerType)))
                                        .toList();
                }

                if (cleanBrand != null) {
                        String lowerBrand = cleanBrand.toLowerCase();
                        list = list.stream()
                                        .filter(a -> (a.getProductName() != null
                                                        && a.getProductName().toLowerCase().contains(lowerBrand))
                                                        || (a.getConfigurationSummary() != null
                                                                        && a.getConfigurationSummary().toLowerCase()
                                                                                        .contains(lowerBrand)))
                                        .toList();
                }

                model.addAttribute("accessories", list);
                model.addAttribute("accessoryTypes", accessoryTypes);
                model.addAttribute("brands", brandRepository.findAll());
                model.addAttribute("selectedType", cleanType != null ? cleanType : "ALL");
                model.addAttribute("selectedBrand", cleanBrand != null ? cleanBrand : "ALL");
                model.addAttribute("keyword", cleanKeyword);
                model.addAttribute("activeNav", "accessories");
                return "Accessory/accessory";
        }

        @GetMapping("/accessory-detail/{id}")
        public String accessoryDetail(@PathVariable("id") Long id, Model model) {
                Accessory accessory = accessoryRepository.findById(id)
                                .orElse(null);

                if (accessory == null || (accessory.getStatus() != null && !accessory.getStatus())) {
                        return "redirect:/accessories";
                }

                // Lấy tối đa 4 phụ kiện gợi ý khác (trừ sản phẩm hiện tại)
                List<Accessory> relatedAccessories = accessoryRepository.searchAccessories(null).stream()
                                .filter(item -> !item.getId().equals(accessory.getId()))
                                .limit(4)
                                .toList();

                model.addAttribute("accessory", accessory);
                model.addAttribute("relatedAccessories", relatedAccessories);
                model.addAttribute("activeNav", "accessories");
                return "Accessory/accessory-detail";
        }

        @GetMapping("/api/search-suggestions")
        @ResponseBody
        public List<java.util.Map<String, Object>> searchSuggestions(@RequestParam("keyword") String keyword) {
                return homeService.getSearchSuggestions(keyword).stream()
                                .map(dto -> {
                                        java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
                                        m.put("slug", dto.getSlug());
                                        m.put("variantId", dto.getVariantId());
                                        m.put("productName", dto.getProductName());
                                        m.put("configurationSummary", dto.getConfigurationSummary());
                                        m.put("price", dto.getPrice());
                                        m.put("imageUrl", dto.getImageUrl());
                                        return m;
                                })
                                .toList();
        }

        @GetMapping("/access-denied")
        @ResponseStatus(HttpStatus.FORBIDDEN)
        public String accessDenied() {
                return "access-denied";
        }
}