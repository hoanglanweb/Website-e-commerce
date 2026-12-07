package com.example.electronics_store.Controller;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.electronics_store.Model.Accessory;
import com.example.electronics_store.Model.Brand;
import com.example.electronics_store.Model.Category;
import com.example.electronics_store.Model.Order;
import com.example.electronics_store.Model.OrderItem;
import com.example.electronics_store.Model.Product;
import com.example.electronics_store.Model.ProductActivityDTO;
import com.example.electronics_store.Model.ProductDetailDTO;
import com.example.electronics_store.Model.ProductImage;
import com.example.electronics_store.Model.ProductSpecification;
import com.example.electronics_store.Model.StockImport;
import com.example.electronics_store.Model.User;
import com.example.electronics_store.Model.Voucher;
import com.example.electronics_store.Repository.AccessoryRepository;
import com.example.electronics_store.Repository.BrandRepository;
import com.example.electronics_store.Repository.CategoryRepository;
import com.example.electronics_store.Repository.OrderRepository;
import com.example.electronics_store.Repository.ProductImageRepository;
import com.example.electronics_store.Repository.ProductRepository;
import com.example.electronics_store.Repository.ProductSpecificationRepository;
import com.example.electronics_store.Repository.StockImportRepository;
import com.example.electronics_store.Repository.UserRepository;
import com.example.electronics_store.Service.OrderInventoryService;
import com.example.electronics_store.Service.RevenueExportService;
import com.example.electronics_store.Repository.VoucherRepository;

@Controller
@RequestMapping({ "/admin", "/Admin/admin" })
public class AdminController {

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final BrandRepository brandRepository;
    private final ProductSpecificationRepository productSpecificationRepository;
    private final ProductImageRepository productImageRepository;
    private final UserRepository userRepository;
    private final RevenueExportService revenueExportService;
    private final StockImportRepository stockImportRepository;
    private final OrderInventoryService orderInventoryService;
    private final AccessoryRepository accessoryRepository;
    private final VoucherRepository voucherRepository;
    public AdminController(
            OrderRepository orderRepository,
            ProductRepository productRepository,
            CategoryRepository categoryRepository,
            BrandRepository brandRepository,
            ProductSpecificationRepository productSpecificationRepository,
            ProductImageRepository productImageRepository,
            UserRepository userRepository,
            RevenueExportService revenueExportService,
            StockImportRepository stockImportRepository,
            OrderInventoryService orderInventoryService,
            AccessoryRepository accessoryRepository,
            VoucherRepository voucherRepository) {
        this.orderRepository = orderRepository;
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.brandRepository = brandRepository;
        this.productSpecificationRepository = productSpecificationRepository;
        this.productImageRepository = productImageRepository;
        this.userRepository = userRepository;
        this.revenueExportService = revenueExportService;
        this.stockImportRepository = stockImportRepository;
        this.orderInventoryService = orderInventoryService;
        this.accessoryRepository = accessoryRepository;
        this.voucherRepository = voucherRepository;
    }

    @GetMapping({ "", "/" })
    public String adminDashboard(Model model) {
        List<Order> allOrders = orderRepository.findAll();
        List<Product> allProducts = productRepository.findAll();

        LocalDate today = LocalDate.now();
        LocalDate startOfWeek = today.with(java.time.DayOfWeek.MONDAY);
        LocalDate startOfMonth = today.withDayOfMonth(1);
        int firstMonthOfQuarter = ((today.getMonthValue() - 1) / 3) * 3 + 1;
        LocalDate startOfQuarter = LocalDate.of(today.getYear(), firstMonthOfQuarter, 1);
        LocalDate startOfYear = LocalDate.of(today.getYear(), 1, 1);

        List<Order> validOrders = allOrders.stream()
                .filter(o -> o.getOrderStatus() == null
                        || !"CANCELLED".equalsIgnoreCase(o.getOrderStatus().toString().trim()))
                .toList();

        BigDecimal revenueDay = sumRevenueFrom(validOrders, today.atStartOfDay());
        BigDecimal revenueWeek = sumRevenueFrom(validOrders, startOfWeek.atStartOfDay());
        BigDecimal revenueMonth = sumRevenueFrom(validOrders, startOfMonth.atStartOfDay());
        BigDecimal revenueQuarter = sumRevenueFrom(validOrders, startOfQuarter.atStartOfDay());
        BigDecimal revenueYear = sumRevenueFrom(validOrders, startOfYear.atStartOfDay());

        long pendingOrders = countByStatus(allOrders, "PENDING");
        long confirmedOrders = countByStatus(allOrders, "CONFIRMED");
        long shippingOrders = countByStatus(allOrders, "SHIPPING");
        long completedOrders = countByStatus(allOrders, "COMPLETED", "DELIVERED", "PAID");
        long cancelledOrders = countByStatus(allOrders, "CANCELLED");
        long totalOrders = allOrders.size();

        String completionRate = totalOrders > 0
                ? String.format(java.util.Locale.US, "%.1f", (completedOrders * 100.0) / totalOrders)
                : "0.0";

        long totalProducts = allProducts.size();
        long activeProducts = allProducts.stream()
                .filter(p -> Boolean.TRUE.equals(p.getStatus()))
                .count();
        long hiddenProducts = totalProducts - activeProducts;

        List<Long> weekChartData = new java.util.ArrayList<>();
        for (int i = 0; i < 7; i++) {
            LocalDate d = startOfWeek.plusDays(i);
            long sum = validOrders.stream()
                    .filter(o -> o.getCreatedAt() != null && o.getCreatedAt().toLocalDate().equals(d))
                    .map(o -> o.getTotalAmount() != null ? o.getTotalAmount().longValue() : 0L)
                    .reduce(0L, Long::sum);
            weekChartData.add(sum);
        }

        long[] monthWeeks = new long[4];
        for (Order o : validOrders) {
            if (o.getCreatedAt() == null)
                continue;
            LocalDate d = o.getCreatedAt().toLocalDate();
            if (!d.isBefore(startOfMonth) && d.getMonth() == today.getMonth() && d.getYear() == today.getYear()) {
                int idx = Math.min((d.getDayOfMonth() - 1) / 7, 3);
                monthWeeks[idx] += (o.getTotalAmount() != null ? o.getTotalAmount().longValue() : 0L);
            }
        }

        List<String> quarterLabels = new java.util.ArrayList<>();
        List<Long> quarterChartData = new java.util.ArrayList<>();
        for (int m = 0; m < 3; m++) {
            int monthVal = firstMonthOfQuarter + m;
            quarterLabels.add("Tháng " + monthVal);
            long sum = validOrders.stream()
                    .filter(o -> o.getCreatedAt() != null
                            && o.getCreatedAt().getYear() == today.getYear()
                            && o.getCreatedAt().getMonthValue() == monthVal)
                    .map(o -> o.getTotalAmount() != null ? o.getTotalAmount().longValue() : 0L)
                    .reduce(0L, Long::sum);
            quarterChartData.add(sum);
        }

        List<Order> recentOrders = allOrders.stream()
                .sorted(Comparator.comparing(Order::getId, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(5)
                .toList();

        List<Product> recentProducts = allProducts.stream()
                .sorted(Comparator.comparing(Product::getId, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(5)
                .toList();

        model.addAttribute("revenueDay", revenueDay);
        model.addAttribute("revenueWeek", revenueWeek);
        model.addAttribute("revenueMonth", revenueMonth);
        model.addAttribute("revenueQuarter", revenueQuarter);
        model.addAttribute("revenueYear", revenueYear);

        model.addAttribute("pendingOrders", pendingOrders);
        model.addAttribute("confirmedOrders", confirmedOrders);
        model.addAttribute("shippingOrders", shippingOrders);
        model.addAttribute("completedOrders", completedOrders);
        model.addAttribute("cancelledOrders", cancelledOrders);
        model.addAttribute("totalOrders", totalOrders);
        model.addAttribute("completionRate", completionRate);

        model.addAttribute("totalProducts", totalProducts);
        model.addAttribute("activeProducts", activeProducts);
        model.addAttribute("hiddenProducts", hiddenProducts);

        model.addAttribute("weekChartJson", weekChartData.toString());
        model.addAttribute("monthChartJson", java.util.Arrays.toString(monthWeeks));
        model.addAttribute("quarterChartJson", quarterChartData.toString());
        model.addAttribute("quarterLabels", String.join(",", quarterLabels));

        model.addAttribute("recentOrders", recentOrders);
        model.addAttribute("recentProducts", recentProducts);

        return "Admin/admin";
    }

    
    @GetMapping("/revenue/export")
    public ResponseEntity<byte[]> exportRevenue(
            @RequestParam(value = "period", defaultValue = "MONTH") String period,
            @RequestParam(value = "format", defaultValue = "pdf") String format) {

        String normalizedPeriod = period != null ? period.trim().toUpperCase() : "MONTH";
        String dateStamp = LocalDate.now().toString();

        if ("excel".equalsIgnoreCase(format)) {
            byte[] excelBytes = revenueExportService.exportRevenueExcel(normalizedPeriod);
            String filename = "bao-cao-doanh-thu-" + normalizedPeriod.toLowerCase() + "-" + dateStamp + ".xlsx";

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                    .contentType(MediaType.parseMediaType(
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(excelBytes);
        }

        byte[] pdfBytes = revenueExportService.exportRevenuePdf(normalizedPeriod);
        String filename = "bao-cao-doanh-thu-" + normalizedPeriod.toLowerCase() + "-" + dateStamp + ".pdf";

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdfBytes);
    }





    @GetMapping("/products")
    @Transactional(readOnly = true)
    public String adminProducts(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false, defaultValue = "ALL") String status,
            @RequestParam(value = "page", required = false, defaultValue = "1") int page,
            @RequestParam(value = "size", required = false, defaultValue = "10") int size,
            Model model) {

        List<Product> allProducts = productRepository.findAll();
        String kw = (keyword != null) ? keyword.trim().toLowerCase() : "";
        String st = (status != null && !status.isBlank()) ? status.trim().toUpperCase() : "ALL";

        List<Product> filtered = allProducts.stream()
                .filter(p -> {
                    boolean isActive = Boolean.TRUE.equals(p.getStatus());
                    boolean matchStatus = "ALL".equals(st)
                            || ("ACTIVE".equals(st) && isActive)
                            || ("HIDDEN".equals(st) && !isActive);
                    if (!matchStatus) {
                        return false;
                    }
                    if (kw.isEmpty()) {
                        return true;
                    }
                    String name = p.getProductName() != null ? p.getProductName().toLowerCase() : "";
                    String code = p.getProductCode() != null ? p.getProductCode().toLowerCase() : "";
                    String summary = p.getConfigurationSummary() != null ? p.getConfigurationSummary().toLowerCase()
                            : "";
                    return name.contains(kw) || code.contains(kw) || summary.contains(kw);
                })
                .toList();

        Map<Long, String> productImageMap = new HashMap<>();
        for (ProductImage img : productImageRepository.findAll()) {
            if (img.getProduct() != null && img.getProduct().getId() != null
                    && img.getImageUrl() != null && !img.getImageUrl().isBlank()) {
                productImageMap.putIfAbsent(img.getProduct().getId(), img.getImageUrl().trim());
            }
        }

        java.time.format.DateTimeFormatter timeFormatter = java.time.format.DateTimeFormatter
                .ofPattern("dd/MM/yyyy HH:mm");

        List<ProductActivityDTO> recentCreatedProducts = allProducts.stream()
                .filter(p -> p.getCreatedAt() != null)
                .sorted(java.util.Comparator.comparing(Product::getCreatedAt).reversed())
                .limit(6)
                .map(p -> new ProductActivityDTO(
                        p.getId(),
                        p.getProductName(),
                        p.getCreatedAt().format(timeFormatter)))
                .toList();

        List<ProductActivityDTO> recentUpdatedProducts = allProducts.stream()
                .filter(p -> p.getUpdatedAt() != null)
                .filter(p -> p.getCreatedAt() == null || !p.getUpdatedAt().isEqual(p.getCreatedAt()))
                .sorted(java.util.Comparator.comparing(Product::getUpdatedAt).reversed())
                .limit(6)
                .map(p -> new ProductActivityDTO(
                        p.getId(),
                        p.getProductName(),
                        p.getUpdatedAt().format(timeFormatter)))
                .toList();

        int safeSize = Math.max(1, size);
        int totalItems = filtered.size();
        int totalPages = Math.max(1, (int) Math.ceil((double) totalItems / safeSize));
        int currentPage = Math.min(Math.max(1, page), totalPages);
        int fromIndex = (currentPage - 1) * safeSize;
        int toIndex = Math.min(fromIndex + safeSize, totalItems);
        List<Product> pagedProducts = totalItems == 0 ? List.of() : filtered.subList(fromIndex, toIndex);

        Map<Long, Integer> productStockMap = new HashMap<>();
        for (Product p : pagedProducts) {
            if (p.getId() != null) {
                int totalStock = p.getStockQuantity() != null ? Math.max(0, p.getStockQuantity()) : 0;
                productStockMap.put(p.getId(), totalStock);
            }
        }

        long activeCount = allProducts.stream().filter(p -> Boolean.TRUE.equals(p.getStatus())).count();
        long hiddenCount = allProducts.size() - activeCount;

        model.addAttribute("products", pagedProducts);
        model.addAttribute("productCount", totalItems);
        model.addAttribute("totalProducts", allProducts.size());
        model.addAttribute("activeProducts", activeCount);
        model.addAttribute("hiddenProducts", hiddenCount);
        model.addAttribute("currentPage", currentPage);
        model.addAttribute("pageSize", safeSize);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("keyword", keyword);
        model.addAttribute("selectedStatus", st);
        model.addAttribute("productImageMap", productImageMap);
        model.addAttribute("recentCreatedProducts", recentCreatedProducts);
        model.addAttribute("recentUpdatedProducts", recentUpdatedProducts);
        model.addAttribute("productStockMap", productStockMap);

        return "Admin/admin-product";
    }

    @GetMapping("/products/new")
    @Transactional(readOnly = true)
    public String newProductForm(
            @RequestParam(value = "fromStockId", required = false) Long fromStockId,
            Model model) {

        List<Product> stockProducts = productRepository.findAll();
        Product selectedStock = (fromStockId != null)
                ? productRepository.findById(fromStockId).orElse(new Product())
                : new Product();

        int currentStockQty = selectedStock.getStockQuantity() != null
                ? Math.max(0, selectedStock.getStockQuantity())
                : 0;

        StockImport latestImport = null;
        if (selectedStock.getId() != null) {
            latestImport = stockImportRepository
                    .findFirstByProduct_IdOrderByImportedAtDescIdDesc(selectedStock.getId())
                    .orElse(null);
        }

        BigDecimal referenceCost = (latestImport != null && latestImport.getImportPrice() != null
                && latestImport.getImportPrice().compareTo(BigDecimal.ZERO) > 0)
                        ? latestImport.getImportPrice()
                        : ((selectedStock.getBasePrice() != null
                                && selectedStock.getBasePrice().compareTo(BigDecimal.ZERO) > 0)
                                        ? estimateImportPriceFromSellPrice(selectedStock.getBasePrice(), 0.15)
                                        : BigDecimal.valueOf(20_000_000));

        model.addAttribute("product", selectedStock);
        model.addAttribute("stockProducts", stockProducts);
        model.addAttribute("currentStockQty", currentStockQty);
        model.addAttribute("stockQuantity", currentStockQty);
        model.addAttribute("referenceCost", referenceCost);
        model.addAttribute("suggestedSell12", calculateSuggestedSellPrice(referenceCost, 0.12));
        model.addAttribute("suggestedSell15", calculateSuggestedSellPrice(referenceCost, 0.15));
        model.addAttribute("brands", brandRepository.findAll());
        model.addAttribute("categories", categoryRepository.findAll());

        return "Admin/admin-product-form";
    }

    @GetMapping("/products/{id}/edit")
    @Transactional(readOnly = true)
    public String editProductForm(@PathVariable Long id, Model model) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy sản phẩm #" + id));

        if (product.getCategory() == null) {
            product.setCategory(new Category());
        }
        if (product.getBrand() == null) {
            product.setBrand(new Brand());
        }

        List<ProductSpecification> specs = productSpecificationRepository.findAllByProductIdSorted(id);
        model.addAttribute("specGpu", findSpecValue(specs, "Loại card đồ họa"));
        model.addAttribute("specRamCapacity", findSpecValue(specs, "Dung lượng RAM"));
        model.addAttribute("specRamType", findSpecValue(specs, "Loại RAM"));
        model.addAttribute("specRamSlots", findSpecValue(specs, "Số khe ram"));
        model.addAttribute("specStorage", findSpecValue(specs, "Ổ cứng"));
        model.addAttribute("specDisplayTech", findSpecValue(specs, "Công nghệ màn hình"));
        model.addAttribute("specOs", findSpecValue(specs, "Hệ điều hành khi ra mắt"));
        model.addAttribute("specCpu", findSpecValue(specs, "Loại CPU"));
        model.addAttribute("specDisplaySize", findSpecValue(specs, "Kích thước màn hình"));
        model.addAttribute("specDisplayResolution", findSpecValue(specs, "Độ phân giải màn hình"));
        model.addAttribute("specBattery", findSpecValue(specs, "Pin"));
        model.addAttribute("specPorts", findSpecValue(specs, "Cổng giao tiếp"));

        int currentStock = product.getStockQuantity() != null ? Math.max(0, product.getStockQuantity()) : 0;

        String primaryImageUrl = "";
        List<String> galleryList = new ArrayList<>();
        List<ProductImage> images = productImageRepository.findByProductIdOrderByDisplayOrderAsc(id);
        if (images != null) {
            for (ProductImage img : images) {
                String url = img.getImageUrl();
                if (url == null || url.isBlank()) {
                    continue;
                }
                String cleanName = url.trim().replaceFirst("^/?uploads/img/", "");

                if (Boolean.TRUE.equals(img.getPrimary()) && primaryImageUrl.isEmpty()) {
                    primaryImageUrl = cleanName;
                } else if (!Boolean.TRUE.equals(img.getPrimary()) && !galleryList.contains(cleanName)) {
                    galleryList.add(cleanName);
                }
            }
        }
        String highlightsValue = product.getHighlights() != null ? product.getHighlights() : "";
        String descriptionValue = product.getDescription() != null ? product.getDescription() : "";

        BigDecimal referenceCost = (product.getBasePrice() != null
                && product.getBasePrice().compareTo(BigDecimal.ZERO) > 0)
                        ? estimateImportPriceFromSellPrice(product.getBasePrice(), 0.15)
                        : BigDecimal.valueOf(20_000_000);

        model.addAttribute("product", product);
        model.addAttribute("stockProducts", productRepository.findAll());
        model.addAttribute("referenceCost", referenceCost);
        model.addAttribute("suggestedSell12", calculateSuggestedSellPrice(referenceCost, 0.12));
        model.addAttribute("suggestedSell15", calculateSuggestedSellPrice(referenceCost, 0.15));
        model.addAttribute("categories", categoryRepository.findAll(Sort.by(Sort.Direction.ASC, "id")));
        model.addAttribute("brands", brandRepository.findAll(Sort.by(Sort.Direction.ASC, "id")));
        model.addAttribute("highlights", "");
        model.addAttribute("introOverview", "");
        model.addAttribute("detailedReview", "");
        model.addAttribute("primaryImageUrl", primaryImageUrl);
        model.addAttribute("galleryImageUrls", String.join("\n", galleryList));
        model.addAttribute("stockQuantity", currentStock);
        model.addAttribute("highlights", highlightsValue);
        model.addAttribute("description", descriptionValue);

        return "Admin/admin-product-form";
    }

    @PostMapping("/products/save")
    @Transactional
    public String saveProduct(
            @ModelAttribute("product") Product product,
            @RequestParam(value = "stockQuantity", required = false) Integer stockQuantity,
            @RequestParam(value = "highlights", required = false) String highlights,
            @RequestParam(value = "specGpu", required = false) String specGpu,
            @RequestParam(value = "specRamCapacity", required = false) String specRamCapacity,
            @RequestParam(value = "specRamType", required = false) String specRamType,
            @RequestParam(value = "specRamSlots", required = false) String specRamSlots,
            @RequestParam(value = "specStorage", required = false) String specStorage,
            @RequestParam(value = "specDisplayTech", required = false) String specDisplayTech,
            @RequestParam(value = "specOs", required = false) String specOs,
            @RequestParam(value = "specCpu", required = false) String specCpu,
            @RequestParam(value = "specDisplaySize", required = false) String specDisplaySize,
            @RequestParam(value = "specDisplayResolution", required = false) String specDisplayResolution,
            @RequestParam(value = "specBattery", required = false) String specBattery,
            @RequestParam(value = "specPorts", required = false) String specPorts,
            @RequestParam(value = "primaryImageFile", required = false) MultipartFile primaryImageFile,
            @RequestParam(value = "primaryImageUrl", required = false) String primaryImageUrl,
            @RequestParam(value = "galleryImageFiles", required = false) List<MultipartFile> galleryImageFiles,
            @RequestParam(value = "galleryImageUrls", required = false) String galleryImageUrls,
            RedirectAttributes ra) {

        boolean isNew = (product.getId() == null);
        java.time.LocalDateTime now = java.time.LocalDateTime.now();

        if (!isNew) {
            productRepository.findById(product.getId()).ifPresent(existing -> {
                if (product.getCreatedAt() == null) {
                    product.setCreatedAt(existing.getCreatedAt() != null ? existing.getCreatedAt() : now);
                }
                if (stockQuantity == null && product.getStockQuantity() == null) {
                    product.setStockQuantity(existing.getStockQuantity() != null ? existing.getStockQuantity() : 0);
                }
                if (product.getDescription() == null) {
                    product.setDescription(existing.getDescription());
                }
                if (highlights == null) {
                    product.setHighlights(existing.getHighlights());
                }
            });
        } else if (product.getCreatedAt() == null) {
            product.setCreatedAt(now);
        }

        product.setUpdatedAt(now);

        if (product.getSlug() == null || product.getSlug().isBlank()) {
            product.setSlug(toSlug(product.getProductName()));
        } else {
            product.setSlug(toSlug(product.getSlug()));
        }
        if (product.getStatus() == null) {
            product.setStatus(true);
        }

        if (stockQuantity != null) {
            product.setStockQuantity(Math.max(0, stockQuantity));
        } else if (product.getStockQuantity() == null) {
            product.setStockQuantity(0);
        }

        if (product.getConfigurationSummary() == null || product.getConfigurationSummary().isBlank()) {
            String ramCombined = joinNonBlank(" ", specRamCapacity, specRamType);
            String displayCombined = joinNonBlank(" - ", specDisplaySize, specDisplayResolution);
            String autoSummary = buildFallbackSummary(specCpu, specGpu, ramCombined, specStorage, displayCombined);
            if (!autoSummary.isBlank()) {
                product.setConfigurationSummary(autoSummary);
            }
        }
        if (highlights != null) {
            String normalizedHighlights = highlights.replace("\r\n", "\n").trim();
            product.setHighlights(normalizedHighlights.isEmpty() ? null : normalizedHighlights);
        }

        if (product.getDescription() != null) {
            String normalizedDesc = product.getDescription().replace("\r\n", "\n").trim();
            product.setDescription(normalizedDesc.isEmpty() ? null : normalizedDesc);
        }
        
        Product savedProduct = productRepository.save(product);

        Map<String, String> specMap = buildSpecMap(
                specGpu, specRamCapacity, specRamType, specRamSlots, specStorage,
                specDisplayTech, specOs, specCpu, specDisplaySize, specDisplayResolution,
                specBattery, specPorts);

        List<String> imageUrls = new ArrayList<>();
        try {
            java.nio.file.Path uploadDir = java.nio.file.Paths.get("uploads/img");
            java.nio.file.Path staticUploadDir = java.nio.file.Paths.get("src/main/resources/static/uploads/img");
            if (!java.nio.file.Files.exists(uploadDir)) {
                java.nio.file.Files.createDirectories(uploadDir);
            }

            String resolvedPrimary = null;
            if (primaryImageFile != null && !primaryImageFile.isEmpty()) {
                String originalName = org.springframework.util.StringUtils.cleanPath(
                        java.util.Objects.requireNonNull(primaryImageFile.getOriginalFilename()));
                byte[] bytes = primaryImageFile.getBytes();
                java.nio.file.Files.write(uploadDir.resolve(originalName), bytes);
                if (java.nio.file.Files.exists(staticUploadDir)) {
                    java.nio.file.Files.write(staticUploadDir.resolve(originalName), bytes);
                }
                resolvedPrimary = originalName;
            } else if (primaryImageUrl != null && !primaryImageUrl.isBlank()) {
                resolvedPrimary = primaryImageUrl.trim().replaceFirst("^/?uploads/img/", "");
            }

            if (resolvedPrimary != null && !resolvedPrimary.isBlank()) {
                imageUrls.add(resolvedPrimary);
            }

            List<String> parsedTextUrls = parseImageUrls(null, galleryImageUrls);
            for (String url : parsedTextUrls) {
                String cleanName = url.trim().replaceFirst("^/?uploads/img/", "");
                if (!cleanName.isEmpty() && !imageUrls.contains(cleanName)) {
                    imageUrls.add(cleanName);
                }
            }

            if (galleryImageFiles != null) {
                for (MultipartFile file : galleryImageFiles) {
                    if (file != null && !file.isEmpty()) {
                        String originalName = org.springframework.util.StringUtils.cleanPath(
                                java.util.Objects.requireNonNull(file.getOriginalFilename()));
                        byte[] bytes = file.getBytes();
                        java.nio.file.Files.write(uploadDir.resolve(originalName), bytes);
                        if (java.nio.file.Files.exists(staticUploadDir)) {
                            java.nio.file.Files.write(staticUploadDir.resolve(originalName), bytes);
                        }
                        if (!imageUrls.contains(originalName)) {
                            imageUrls.add(originalName);
                        }
                    }
                }
            }
        } catch (java.io.IOException e) {
            ra.addFlashAttribute("adminError", "Lỗi khi lưu hình ảnh vào thư mục uploads/img/: " + e.getMessage());
            return "redirect:/admin/products";
        }

        saveExtendedDetails(savedProduct, specMap, imageUrls);

        ra.addFlashAttribute("adminSuccess",
                (isNew ? "Đã thêm sản phẩm: " : "Đã cập nhật sản phẩm: ") + savedProduct.getProductName());
        return "redirect:/admin/products";
    }

    @PostMapping("/products/{id}/toggle-status")
    public String toggleProductStatus(@PathVariable Long id, RedirectAttributes ra) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy sản phẩm #" + id));
        boolean isCurrentlyActive = Boolean.TRUE.equals(product.getStatus());
        boolean nextStatus = !isCurrentlyActive;
        product.setStatus(nextStatus);
        productRepository.save(product);
        ra.addFlashAttribute("adminSuccess",
                "Sản phẩm \"" + product.getProductName() + "\" -> " + (nextStatus ? "Hiển thị" : "Đang ẩn"));
        return "redirect:/admin/products";
    }

    @PostMapping("/products/preview")
    @Transactional(readOnly = true)
    public String previewProduct(
            @ModelAttribute("product") Product product,
            @RequestParam(value = "stockQuantity", required = false) Integer stockQuantity,
            @RequestParam(value = "specGpu", required = false) String specGpu,
            @RequestParam(value = "specRamCapacity", required = false) String specRamCapacity,
            @RequestParam(value = "specRamType", required = false) String specRamType,
            @RequestParam(value = "specRamSlots", required = false) String specRamSlots,
            @RequestParam(value = "specStorage", required = false) String specStorage,
            @RequestParam(value = "specDisplayTech", required = false) String specDisplayTech,
            @RequestParam(value = "specOs", required = false) String specOs,
            @RequestParam(value = "specCpu", required = false) String specCpu,
            @RequestParam(value = "specDisplaySize", required = false) String specDisplaySize,
            @RequestParam(value = "specDisplayResolution", required = false) String specDisplayResolution,
            @RequestParam(value = "specBattery", required = false) String specBattery,
            @RequestParam(value = "specPorts", required = false) String specPorts,
            @RequestParam(value = "highlights", required = false) String highlights,
            @RequestParam(value = "introOverview", required = false) String introOverview,
            @RequestParam(value = "detailedReview", required = false) String detailedReview,
            @RequestParam(value = "primaryImageFile", required = false) MultipartFile primaryImageFile,
            @RequestParam(value = "primaryImageUrl", required = false) String primaryImageUrl,
            @RequestParam(value = "galleryImageFiles", required = false) List<MultipartFile> galleryImageFiles,
            @RequestParam(value = "galleryImageUrls", required = false) String galleryImageUrls,
            Model model) throws java.io.IOException {

        ProductDetailDTO dto = new ProductDetailDTO();
        dto.setProductId(product.getId() != null ? product.getId() : 0L);
        dto.setProductCode(product.getProductCode() != null && !product.getProductCode().isBlank()
                ? product.getProductCode()
                : "PREVIEW-SKU");
        dto.setProductName(product.getProductName() != null && !product.getProductName().isBlank()
                ? product.getProductName()
                : "Tên sản phẩm xem trước");
        dto.setSlug(product.getSlug() != null && !product.getSlug().isBlank()
                ? product.getSlug()
                : toSlug(dto.getProductName()));
        dto.setBasePrice(product.getBasePrice());
        dto.setDisplayPrice(product.getBasePrice());
        dto.setStockQuantity(stockQuantity != null ? Math.max(0, stockQuantity) : 0);
        dto.setSelectedSku(dto.getProductCode());
        dto.setSelectedVariantId(0L);

        if (product.getBrand() != null && product.getBrand().getId() != null) {
            brandRepository.findById(product.getBrand().getId())
                    .ifPresent(b -> dto.setBrandName(b.getBrandName()));
        }
        if (dto.getBrandName() == null)
            dto.setBrandName("THƯƠNG HIỆU");

        if (product.getCategory() != null && product.getCategory().getId() != null) {
            categoryRepository.findById(product.getCategory().getId())
                    .ifPresent(c -> dto.setCategoryName(c.getCategoryName()));
        }
        if (dto.getCategoryName() == null)
            dto.setCategoryName("Laptop");

        String summary = product.getConfigurationSummary();
        if (summary == null || summary.isBlank()) {
            String ramCombined = joinNonBlank(" ", specRamCapacity, specRamType);
            String displayCombined = joinNonBlank(" - ", specDisplaySize, specDisplayResolution);
            summary = buildFallbackSummary(specCpu, specGpu, ramCombined, specStorage, displayCombined);
        }
        dto.setConfigurationSummary(summary);
        dto.setShortDescription(summary);

        List<ProductDetailDTO.ImageItemDTO> previewImages = new ArrayList<>();
        if (primaryImageFile != null && !primaryImageFile.isEmpty()) {
            String base64 = toBase64DataUri(primaryImageFile);
            previewImages.add(new ProductDetailDTO.ImageItemDTO(base64, dto.getProductName(), true));
        } else if (primaryImageUrl != null && !primaryImageUrl.isBlank()) {
            String raw = primaryImageUrl.trim();
            String resolved = (raw.startsWith("http") || raw.startsWith("data:"))
                    ? raw
                    : "/uploads/img/" + raw.replaceFirst("^/?uploads/img/", "");
            previewImages.add(new ProductDetailDTO.ImageItemDTO(resolved, dto.getProductName(), true));
        }

        for (String url : parseImageUrls(null, galleryImageUrls)) {
            String raw = url.trim();
            if (!raw.isEmpty()) {
                String resolved = (raw.startsWith("http") || raw.startsWith("data:"))
                        ? raw
                        : "/uploads/img/" + raw.replaceFirst("^/?uploads/img/", "");
                previewImages.add(
                        new ProductDetailDTO.ImageItemDTO(resolved, dto.getProductName(), previewImages.isEmpty()));
            }
        }

        if (galleryImageFiles != null) {
            for (MultipartFile file : galleryImageFiles) {
                if (file != null && !file.isEmpty()) {
                    previewImages.add(new ProductDetailDTO.ImageItemDTO(
                            toBase64DataUri(file), dto.getProductName(), previewImages.isEmpty()));
                }
            }
        }

        dto.setImages(previewImages);
        dto.setExtraImages(previewImages.size() > 1 ? previewImages.subList(1, previewImages.size()) : List.of());

        Map<String, String> specMap = buildSpecMap(
                specGpu, specRamCapacity, specRamType, specRamSlots, specStorage,
                specDisplayTech, specOs, specCpu, specDisplaySize, specDisplayResolution,
                specBattery, specPorts);

        List<ProductDetailDTO.SpecItemDTO> specItems = specMap.entrySet().stream()
                .map(e -> new ProductDetailDTO.SpecItemDTO(e.getKey(), e.getValue()))
                .toList();
        dto.setHighlightSpecs(specItems);
        dto.setSpecGroups(specItems.isEmpty()
                ? List.of()
                : List.of(new ProductDetailDTO.SpecGroupDTO("Thông số kỹ thuật", specItems)));

        if (highlights != null && !highlights.isBlank()) {
            List<String> hlList = java.util.Arrays.stream(highlights.split("\\r?\\n"))
                    .map(line -> line.replaceFirst("^[-•*]\\s*", "").trim())
                    .filter(s -> !s.isEmpty())
                    .toList();
            dto.setHighlightList(hlList);
        } else {
            dto.setHighlightList(List.of());
        }

        dto.setIntroductionTitle("Giới thiệu " + dto.getProductName());
        dto.setIntroduction(introOverview != null ? introOverview.trim() : "");

        if (detailedReview != null && !detailedReview.isBlank()) {
            dto.setSections(List.of(new ProductDetailDTO.SectionItemDTO(
                    "Đánh giá chi tiết thiết kế & trải nghiệm thực tế " + dto.getProductName(),
                    detailedReview.trim(),
                    null)));
        } else {
            dto.setSections(List.of());
        }

        dto.setVariants(List.of());
        dto.setRecommendedProducts(List.of());
        dto.setRelatedProducts(List.of());

        model.addAttribute("product", dto);
        model.addAttribute("reviews", List.of());
        model.addAttribute("reviewCount", 0);
        model.addAttribute("averageRating", "0.0");
        model.addAttribute("isPreviewMode", true);

        return "ProductDetails/Productdetails";
    }




    @GetMapping("/orders")
    @Transactional(readOnly = true)
    public String listOrders(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false, defaultValue = "ALL") String status,
            Model model) {

        List<Order> allOrders = orderRepository.findAll(
                org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.DESC, "id"));

        String kw = (keyword != null) ? keyword.trim().toLowerCase() : "";
        String st = (status != null && !status.isBlank()) ? status.trim().toUpperCase() : "ALL";

        List<Order> filteredOrders = allOrders.stream()
                .filter(o -> {
                    boolean matchStatus = "ALL".equals(st) || st.equalsIgnoreCase(String.valueOf(o.getOrderStatus()));
                    if (!matchStatus) {
                        return false;
                    }
                    if (kw.isEmpty()) {
                        return true;
                    }
                    String code = o.getOrderCode() != null ? o.getOrderCode().toLowerCase() : "";
                    String name = o.getRecipientName() != null ? o.getRecipientName().toLowerCase() : "";
                    String phone = o.getRecipientPhone() != null ? o.getRecipientPhone().toLowerCase() : "";
                    return code.contains(kw) || name.contains(kw) || phone.contains(kw);
                })
                .toList();

        List<Order> newOrders = new ArrayList<>();
        List<Order> shippingOrdersList = new ArrayList<>();
        List<Order> doneOrders = new ArrayList<>();

        for (Order ord : filteredOrders) {
            String ordSt = ord.getOrderStatus() != null
                    ? ord.getOrderStatus().trim().toUpperCase()
                    : "PENDING";

            if ("SHIPPING".equals(ordSt)) {
                shippingOrdersList.add(ord);
            } else if ("DELIVERED".equals(ordSt) || "COMPLETED".equals(ordSt) || "CANCELLED".equals(ordSt)) {
                doneOrders.add(ord);
            } else {
                newOrders.add(ord);
            }
        }

        long pendingCount = allOrders.stream()
                .filter(o -> "PENDING".equalsIgnoreCase(String.valueOf(o.getOrderStatus())))
                .count();

        long shippingCount = allOrders.stream()
                .filter(o -> "SHIPPING".equalsIgnoreCase(String.valueOf(o.getOrderStatus())))
                .count();

        java.math.BigDecimal totalRevenue = allOrders.stream()
                .filter(o -> isPaidOrderStatus(o.getOrderStatus()))
                .map(o -> o.getTotalAmount() != null ? o.getTotalAmount() : java.math.BigDecimal.ZERO)
                .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);

        java.util.Map<Long, String> productImageMap = new java.util.HashMap<>();
        for (ProductImage img : productImageRepository.findAll()) {
            Long pId = (img.getProduct() != null) ? img.getProduct().getId() : null;
            String url = img.getImageUrl();
            if (pId != null && url != null && !url.isBlank()) {
                productImageMap.putIfAbsent(pId, url.trim());
            }
        }

        java.util.Map<Long, String> orderItemsJsonMap = new java.util.HashMap<>();
        java.util.Map<Long, String> deliveryDateMap = new java.util.HashMap<>();
        java.time.format.DateTimeFormatter dateTimeFmt = java.time.format.DateTimeFormatter
                .ofPattern("dd/MM/yyyy HH:mm");
        java.time.format.DateTimeFormatter dateOnlyFmt = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");

        for (Order order : filteredOrders) {
            if (order.getId() != null) {
                String stUpper = order.getOrderStatus() != null
                        ? order.getOrderStatus().trim().toUpperCase()
                        : "PENDING";
                boolean isDeliveredOrDone = "DELIVERED".equals(stUpper) || "COMPLETED".equals(stUpper);

                String formattedDate = "—";
                if (isDeliveredOrDone) {
                    Object rawDate = extractDateValue(order,
                            "getDeliveredAt", "getDeliveryDate", "getCompletedAt", "getUpdatedAt", "getCreatedAt");
                    if (rawDate instanceof java.time.LocalDateTime ldt) {
                        formattedDate = ldt.format(dateTimeFmt);
                    } else if (rawDate instanceof java.time.LocalDate ld) {
                        formattedDate = ld.format(dateOnlyFmt);
                    } else if (rawDate instanceof java.util.Date d) {
                        formattedDate = new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm").format(d);
                    } else if (rawDate != null) {
                        formattedDate = rawDate.toString();
                    }
                }
                deliveryDateMap.put(order.getId(), formattedDate);
            }

            List<java.util.Map<String, Object>> itemList = new ArrayList<>();

            if (order.getItems() != null) {
                for (OrderItem item : order.getItems()) {
                    Product p = item.getProduct();
                    Long prodId = (p != null) ? p.getId() : null;

                    String code = (item.getSku() != null && !item.getSku().isBlank())
                            ? item.getSku().trim()
                            : (p != null && p.getProductCode() != null && !p.getProductCode().isBlank()
                                    ? p.getProductCode().trim()
                                    : (prodId != null ? "PROD-" + prodId : ""));

                    String name = (item.getProductName() != null && !item.getProductName().isBlank())
                            ? item.getProductName().trim()
                            : (p != null && p.getProductName() != null
                                    ? p.getProductName()
                                    : "Sản phẩm");

                    String specs;
                    if (p != null && p.getConfigurationSummary() != null
                            && !p.getConfigurationSummary().isBlank()) {
                        specs = p.getConfigurationSummary().trim();
                    } else if (item.getVariantName() != null && !item.getVariantName().isBlank()) {
                        specs = item.getVariantName().trim();
                    } else {
                        specs = "Đang cập nhật thông số";
                    }

                    java.util.Map<String, Object> dto = new java.util.LinkedHashMap<>();
                    dto.put("imageUrl", prodId != null ? productImageMap.get(prodId) : null);
                    dto.put("productCode", code);
                    dto.put("productName", name);
                    dto.put("quantity", item.getQuantity() != null ? item.getQuantity() : 1);
                    dto.put("specs", specs);
                    dto.put("unitPrice", item.getUnitPrice());

                    itemList.add(dto);
                }
            }

            orderItemsJsonMap.put(order.getId(), toJsonArray(itemList));
        }

        model.addAttribute("orders", filteredOrders);
        model.addAttribute("newOrders", newOrders);
        model.addAttribute("shippingOrdersList", shippingOrdersList);
        model.addAttribute("doneOrders", doneOrders);
        model.addAttribute("totalOrders", allOrders.size());
        model.addAttribute("pendingOrders", pendingCount);
        model.addAttribute("shippingOrders", shippingCount);
        model.addAttribute("totalRevenue", totalRevenue);
        model.addAttribute("keyword", keyword);
        model.addAttribute("selectedStatus", st);
        model.addAttribute("orderItemsJsonMap", orderItemsJsonMap);
        model.addAttribute("deliveryDateMap", deliveryDateMap);

        return "Admin/admin-order";
    }

    @PostMapping("/orders/{id}/status")
    @Transactional
    public String updateOrderStatus(
            @PathVariable Long id,
            @RequestParam String orderStatus,
            @RequestParam(required = false) String shippingStatus,
            @RequestParam(required = false) String shippingCarrier,
            @RequestParam(required = false) String trackingCode,
            @RequestParam(required = false) String shippingNote,
            RedirectAttributes ra) {

        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy đơn hàng #" + id));

        String oldStatus = order.getOrderStatus() != null
                ? order.getOrderStatus().trim().toUpperCase()
                : "PENDING";

        String newStatus = normalizeStatus(orderStatus);
        if (!java.util.Set.of("PENDING", "CONFIRMED", "SHIPPING", "PAID", "DELIVERED", "COMPLETED", "CANCELLED")
                .contains(newStatus)) {
            ra.addFlashAttribute("adminError", "Trạng thái không hợp lệ: " + newStatus);
            return "redirect:/admin/orders";
        }

        try {
            orderInventoryService.syncStockOnStatusChange(order, oldStatus, newStatus);
        } catch (IllegalStateException ex) {
            ra.addFlashAttribute("adminError", ex.getMessage());
            return "redirect:/admin/orders";
        }

        order.setOrderStatus(newStatus);

        if (shippingStatus != null && !shippingStatus.isBlank()) {
            order.setShippingStatus(shippingStatus.trim().toUpperCase());
        } else if (!"PAID".equals(newStatus)) {
            order.setShippingStatus(mapOrderStatusToShippingStatus(newStatus));
        }

        if (shippingCarrier != null) {
            order.setShippingCarrier(shippingCarrier.isBlank() ? null : shippingCarrier.trim());
        }
        if (trackingCode != null) {
            order.setTrackingCode(trackingCode.isBlank() ? null : trackingCode.trim());
        }
        if (shippingNote != null) {
            order.setShippingNote(shippingNote.isBlank() ? null : shippingNote.trim());
        }

        orderRepository.save(order);
        ra.addFlashAttribute("adminSuccess", "Đã cập nhật đơn " + order.getOrderCode() + " -> " + newStatus);
        return "redirect:/admin/orders";
    }

    @PostMapping("/orders/bulk-status")
    @Transactional
    public String bulkUpdateOrderStatus(
            @RequestParam(value = "ids", required = false) List<Long> ids,
            @RequestParam("orderStatus") String orderStatus,
            RedirectAttributes ra) {

        String newStatus = orderStatus.trim().toUpperCase();
        if (!java.util.Set.of("PENDING", "CONFIRMED", "SHIPPING", "DELIVERED", "COMPLETED", "CANCELLED")
                .contains(newStatus)) {
            ra.addFlashAttribute("adminError", "Trạng thái không hợp lệ.");
            return "redirect:/admin/orders";
        }
        if (ids == null || ids.isEmpty()) {
            ra.addFlashAttribute("adminError", "Bạn chưa chọn đơn nào.");
            return "redirect:/admin/orders";
        }

        int updated = 0;
        int skipped = 0;

        try {
            for (Order order : orderRepository.findAllById(ids)) {
                String oldStatus = order.getOrderStatus() != null
                        ? order.getOrderStatus().trim().toUpperCase()
                        : "PENDING";

                if ("CANCELLED".equals(oldStatus) || newStatus.equals(oldStatus)) {
                    skipped++;
                    continue;
                }

                orderInventoryService.syncStockOnStatusChange(order, oldStatus, newStatus);
                order.setOrderStatus(newStatus);
                order.setShippingStatus(mapOrderStatusToShippingStatus(newStatus));
                orderRepository.save(order);
                updated++;
            }
        } catch (IllegalStateException ex) {
            ra.addFlashAttribute("adminError", ex.getMessage());
            return "redirect:/admin/orders";
        }

        ra.addFlashAttribute("adminSuccess",
                "Đã cập nhật " + updated + " đơn" + (skipped > 0 ? ", bỏ qua " + skipped + " đơn" : ""));
        return "redirect:/admin/orders";
    }



    @GetMapping("/categories")
    public String catalogPage(Model model) {
        List<Brand> brands = brandRepository.findAll(
                org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.ASC, "id"));
        List<Category> categories = categoryRepository.findAll(
                org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.ASC, "id"));

        model.addAttribute("brands", brands);
        model.addAttribute("categories", categories);
        return "Admin/admin-catalog";
    }

    @PostMapping("/categories/save")
    public String saveCategory(
            @RequestParam(value = "id", required = false) Long id,
            @RequestParam("categoryName") String categoryName,
            @RequestParam(value = "slug", required = false) String slug,
            @RequestParam(value = "status", required = false, defaultValue = "true") Boolean status,
            RedirectAttributes ra) {

        String cleanName = categoryName != null ? categoryName.trim() : "";
        if (cleanName.isEmpty()) {
            ra.addFlashAttribute("adminError", "Tên danh mục không được để trống.");
            return "redirect:/admin/categories";
        }

        Category category = (id != null)
                ? categoryRepository.findById(id).orElse(new Category())
                : new Category();

        String finalSlug = (slug != null && !slug.isBlank())
                ? toSlug(slug.trim())
                : toSlug(cleanName);

        category.setCategoryName(cleanName);
        category.setSlug(finalSlug);
        category.setStatus(Boolean.TRUE.equals(status));

        categoryRepository.save(category);
        ra.addFlashAttribute("adminSuccess",
                (id != null ? "Đã cập nhật danh mục: " : "Đã thêm danh mục: ") + cleanName);
        return "redirect:/admin/categories";
    }

    @PostMapping("/categories/{id}/delete")
    public String deleteCategory(@PathVariable Long id, RedirectAttributes ra) {
        try {
            if (!categoryRepository.existsById(id)) {
                ra.addFlashAttribute("adminError", "Không tìm thấy danh mục #" + id);
                return "redirect:/admin/categories";
            }
            categoryRepository.deleteById(id);
            ra.addFlashAttribute("adminSuccess", "Đã xóa danh mục #" + id);
        } catch (Exception ex) {
            ra.addFlashAttribute("adminError",
                    "Không thể xóa danh mục #" + id + " vì đang có sản phẩm thuộc danh mục này.");
        }
        return "redirect:/admin/categories";
    }




    @PostMapping("/brands/save")
    public String saveBrand(
            @RequestParam(value = "id", required = false) Long id,
            @RequestParam("brandName") String brandName,
            @RequestParam(value = "slug", required = false) String slug,
            @RequestParam(value = "logo", required = false) String logo,
            @RequestParam(value = "description", required = false) String description,
            @RequestParam(value = "status", required = false, defaultValue = "true") Boolean status,
            RedirectAttributes ra) {

        String cleanName = brandName != null ? brandName.trim() : "";
        if (cleanName.isEmpty()) {
            ra.addFlashAttribute("adminError", "Tên hãng không được để trống.");
            return "redirect:/admin/categories";
        }

        Brand brand = (id != null)
                ? brandRepository.findById(id).orElse(new Brand())
                : new Brand();

        String finalSlug = (slug != null && !slug.isBlank())
                ? toSlug(slug.trim())
                : toSlug(cleanName);

        brand.setBrandName(cleanName);
        brand.setSlug(finalSlug);
        brand.setLogo(logo != null && !logo.isBlank() ? logo.trim() : null);
        brand.setDescription(description != null && !description.isBlank() ? description.trim() : null);
        brand.setStatus(Boolean.TRUE.equals(status));

        brandRepository.save(brand);
        ra.addFlashAttribute("adminSuccess", (id != null ? "Đã cập nhật hãng: " : "Đã thêm hãng: ") + cleanName);
        return "redirect:/admin/categories";
    }

    @PostMapping("/brands/{id}/delete")
    public String deleteBrand(@PathVariable Long id, RedirectAttributes ra) {
        try {
            if (!brandRepository.existsById(id)) {
                ra.addFlashAttribute("adminError", "Không tìm thấy hãng #" + id);
                return "redirect:/admin/categories";
            }
            brandRepository.deleteById(id);
            ra.addFlashAttribute("adminSuccess", "Đã xóa hãng #" + id);
        } catch (Exception ex) {
            ra.addFlashAttribute("adminError", "Không thể xóa hãng #" + id + " vì đang có sản phẩm sử dụng.");
        }
        return "redirect:/admin/categories";
    }



    @GetMapping("/accessories")
    public String adminAccessoriesPage(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "type", required = false) String type,
            @RequestParam(value = "brand", required = false) String brand,
            @RequestParam(value = "status", required = false) String status,
            Model model) {

        List<String> accessoryTypes = List.of(
                "Chuột", "Bàn phím", "Tai nghe", "Đế tản nhiệt",
                "Balo", "Hub chuyển đổi", "Sạc & Cáp", "Bàn di chuột",
                "Giá đỡ laptop", "Webcam"
        );

        List<Accessory> allAccessories = accessoryRepository.findAll();
        long totalCount = allAccessories.size();
        long activeCount = allAccessories.stream()
                .filter(a -> a.getStatus() == null || Boolean.TRUE.equals(a.getStatus()))
                .count();
        long hiddenCount = totalCount - activeCount;

        model.addAttribute("accessories", allAccessories);
        model.addAttribute("accessoryTypes", accessoryTypes);
        model.addAttribute("brands", brandRepository.findAll());
        model.addAttribute("totalAccessories", totalCount);
        model.addAttribute("activeAccessories", activeCount);
        model.addAttribute("hiddenAccessories", hiddenCount);
        model.addAttribute("keyword", keyword);
        model.addAttribute("selectedType", (type != null && !type.isBlank()) ? type : "ALL");
        model.addAttribute("selectedBrand", (brand != null && !brand.isBlank()) ? brand : "ALL");
        model.addAttribute("selectedStatus", (status != null && !status.isBlank()) ? status : "ALL");
        model.addAttribute("activeNav", "accessories");
        return "Admin/admin-accessories";
    }

    @PostMapping("/accessories/save")
    public String saveAccessory(
            @RequestParam(value = "id", required = false) Long id,
            @RequestParam("productCode") String productCode,
            @RequestParam("productName") String productName,
            @RequestParam(value = "brandId", required = false) Long brandId,
            @RequestParam("basePrice") java.math.BigDecimal basePrice,
            @RequestParam(value = "stockQuantity", defaultValue = "0") Integer stockQuantity,
            @RequestParam(value = "configurationSummary", required = false) String configurationSummary,
            @RequestParam(value = "description", required = false) String description,
            @RequestParam(value = "status", defaultValue = "true") Boolean status,
            org.springframework.web.servlet.mvc.support.RedirectAttributes redirectAttributes) {

        try {
            Accessory accessory = (id != null)
                    ? accessoryRepository.findById(id).orElse(new Accessory())
                    : new Accessory();

            java.time.LocalDateTime now = java.time.LocalDateTime.now();
            if (accessory.getId() == null) {
                accessory.setCreatedAt(now);
            }

            String cleanCode = productCode != null ? productCode.trim().toUpperCase() : null;
            String cleanName = productName != null ? productName.trim() : "";

            accessory.setProductCode(cleanCode);
            accessory.setProductName(cleanName);
            accessory.setBrandId(brandId);
            accessory.setBasePrice(basePrice);
            accessory.setStockQuantity(stockQuantity != null ? Math.max(0, stockQuantity) : 0);
            accessory.setConfigurationSummary(configurationSummary != null ? configurationSummary.trim() : null);
            accessory.setDescription(description != null ? description.trim() : null);
            accessory.setStatus(status != null ? status : Boolean.TRUE);
            accessory.setUpdatedAt(now);

            if (accessory.getSlug() == null || accessory.getSlug().isBlank()) {
                String baseSlug = cleanName.toLowerCase()
                        .replaceAll("[àáạảãâầấậẩẫăằắặẳẵ]", "a")
                        .replaceAll("[èéẹẻẽêềếệểễ]", "e")
                        .replaceAll("[ìíịỉĩ]", "i")
                        .replaceAll("[òóọỏõôồốộổỗơờớợởỡ]", "o")
                        .replaceAll("[ùúụủũưừứựửữ]", "u")
                        .replaceAll("[ỳýỵỷỹ]", "y")
                        .replaceAll("đ", "d")
                        .replaceAll("[^a-z0-9\\s-]", "")
                        .trim()
                        .replaceAll("\\s+", "-");
                if (cleanCode != null && !cleanCode.isBlank()) {
                    baseSlug = baseSlug + "-" + cleanCode.toLowerCase();
                }
                accessory.setSlug(baseSlug.isBlank() ? ("accessory-" + System.currentTimeMillis()) : baseSlug);
            }

            accessoryRepository.save(accessory);
            redirectAttributes.addFlashAttribute("adminSuccess",
                    id != null ? "Cập nhật phụ kiện thành công!" : "Thêm phụ kiện thành công!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("adminError", "Lỗi lưu phụ kiện: " + e.getMessage());
        }

        return "redirect:/admin/accessories";
    }

    @PostMapping("/accessories/{id}/toggle-status")
    public String toggleAccessoryStatus(@PathVariable("id") Long id,
                                        org.springframework.web.servlet.mvc.support.RedirectAttributes redirectAttributes) {
        accessoryRepository.findById(id).ifPresent(acc -> {
            boolean current = acc.getStatus() == null || Boolean.TRUE.equals(acc.getStatus());
            acc.setStatus(!current);
            acc.setUpdatedAt(java.time.LocalDateTime.now());
            accessoryRepository.save(acc);
            redirectAttributes.addFlashAttribute("adminSuccess", "Đã đổi trạng thái hiển thị phụ kiện.");
        });
        return "redirect:/admin/accessories";
    }

    @PostMapping("/accessories/{id}/delete")
    public String deleteAccessory(@PathVariable("id") Long id,
                                org.springframework.web.servlet.mvc.support.RedirectAttributes redirectAttributes) {
        try {
            accessoryRepository.deleteById(id);
            redirectAttributes.addFlashAttribute("adminSuccess", "Đã xóa phụ kiện.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("adminError", "Không thể xóa phụ kiện: " + e.getMessage());
        }
        return "redirect:/admin/accessories";
    }





    @GetMapping("/customers")
    public String customersPage(
            @RequestParam(value = "keyword", required = false) String keyword,
            Model model) {

        String kw = (keyword != null) ? keyword.trim().toLowerCase() : "";
        java.util.List<User> allUsers = userRepository.findAll(
                org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.DESC, "id"));

        java.util.List<User> filteredUsers = kw.isEmpty()
                ? allUsers
                : allUsers.stream()
                        .filter(u -> {
                            String fullName = u.getFullName() != null ? u.getFullName().toLowerCase() : "";
                            String email = u.getEmail() != null ? u.getEmail().toLowerCase() : "";
                            String phone = u.getPhone() != null ? u.getPhone().toLowerCase() : "";
                            return fullName.contains(kw) || email.contains(kw) || phone.contains(kw);
                        })
                        .toList();

        model.addAttribute("customers", filteredUsers);
        model.addAttribute("keyword", keyword);
        return "Admin/admin-customer";
    }

    @GetMapping("/payments")
    @Transactional(readOnly = true)
    public String paymentsPage(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false, defaultValue = "ALL") String status,
            @RequestParam(value = "method", required = false, defaultValue = "ALL") String method,
            Model model) {

        List<Order> allOrders = orderRepository.findAllByOrderByCreatedAtDesc();

        String kw = (keyword != null) ? keyword.trim().toLowerCase() : "";
        String st = (status != null && !status.isBlank()) ? status.trim().toUpperCase() : "ALL";
        String mt = (method != null && !method.isBlank()) ? method.trim().toUpperCase() : "ALL";

        List<Order> filteredOrders = allOrders.stream()
                .filter(o -> "ALL".equals(st) || st.equals(normalizeStatus(o.getOrderStatus())))
                .filter(o -> "ALL".equals(mt) || mt.equals(detectPaymentMethod(o)))
                .filter(o -> {
                    if (kw.isEmpty()) {
                        return true;
                    }
                    String code = o.getOrderCode() != null ? o.getOrderCode().toLowerCase() : "";
                    String name = o.getRecipientName() != null ? o.getRecipientName().toLowerCase() : "";
                    String phone = o.getRecipientPhone() != null ? o.getRecipientPhone().toLowerCase() : "";
                    return code.contains(kw) || name.contains(kw) || phone.contains(kw);
                })
                .toList();

        List<Order> paidList = filteredOrders.stream()
                .filter(o -> isPaidOrderStatus(o.getOrderStatus()))
                .toList();
        List<Order> unpaidList = filteredOrders.stream()
                .filter(o -> !isPaidOrderStatus(o.getOrderStatus()))
                .toList();

        List<Order> allPaid = allOrders.stream()
                .filter(o -> isPaidOrderStatus(o.getOrderStatus()))
                .toList();
        List<Order> allCancelled = allOrders.stream()
                .filter(o -> "CANCELLED".equals(normalizeStatus(o.getOrderStatus())))
                .toList();
        List<Order> allPending = allOrders.stream()
                .filter(o -> !isPaidOrderStatus(o.getOrderStatus())
                        && !"CANCELLED".equals(normalizeStatus(o.getOrderStatus())))
                .toList();

        Map<Long, String> orderPaymentMethodMap = new HashMap<>();
        for (Order o : filteredOrders) {
            if (o.getId() != null) {
                orderPaymentMethodMap.put(o.getId(), detectPaymentMethod(o));
            }
        }

        model.addAttribute("paidPayments", paidList);
        model.addAttribute("unpaidPayments", unpaidList);
        model.addAttribute("paymentMethodMap", orderPaymentMethodMap);
        model.addAttribute("totalPayments", allOrders.size());
        model.addAttribute("paidAmount", sumTotal(allPaid));
        model.addAttribute("pendingAmount", sumTotal(allPending));
        model.addAttribute("cancelledAmount", sumTotal(allCancelled));
        model.addAttribute("paidCount", allPaid.size());
        model.addAttribute("pendingCount", allPending.size());
        model.addAttribute("cancelledCount", allCancelled.size());
        model.addAttribute("keyword", keyword != null ? keyword.trim() : "");
        model.addAttribute("selectedStatus", st);
        model.addAttribute("selectedMethod", mt);

        return "Admin/admin-payments";
    }

    @PostMapping("/payments/{id}/status")
    @Transactional
    public String updatePaymentOrderStatus(
            @PathVariable Long id,
            @RequestParam("orderStatus") String orderStatus,
            RedirectAttributes ra) {

        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy đơn hàng #" + id));

        String newStatus = normalizeStatus(orderStatus);
        String oldStatus = normalizeStatus(order.getOrderStatus());

        if (!java.util.Set.of("PENDING", "CONFIRMED", "SHIPPING", "PAID", "DELIVERED", "COMPLETED", "CANCELLED")
                .contains(newStatus)) {
            ra.addFlashAttribute("adminError", "Trạng thái không hợp lệ: " + newStatus);
            return "redirect:/admin/payments";
        }

        if (newStatus.equals(oldStatus)) {
            ra.addFlashAttribute("adminError", "Đơn " + order.getOrderCode() + " chưa thay đổi trạng thái.");
            return "redirect:/admin/payments";
        }

        boolean delivered = "DELIVERED".equals(oldStatus)
                || "COMPLETED".equals(oldStatus)
                || "DELIVERED".equalsIgnoreCase(order.getShippingStatus());
        boolean collecting = "DELIVERED".equals(newStatus) || "PAID".equals(newStatus);

        if (collecting && !delivered && "COD".equals(detectPaymentMethod(order))) {
            ra.addFlashAttribute("codWarningCode", order.getOrderCode());
            ra.addFlashAttribute("codWarningShipping",
                    "SHIPPING".equals(oldStatus) || "SHIPPING".equalsIgnoreCase(order.getShippingStatus()));
            return "redirect:/admin/payments";
        }

        order.setOrderStatus(newStatus);
        if (!"PAID".equals(newStatus)) {
            order.setShippingStatus(mapOrderStatusToShippingStatus(newStatus));
        }
        orderRepository.save(order);

        String label = switch (newStatus) {
            case "PAID", "COMPLETED" -> "Đã thanh toán";
            case "DELIVERED" -> "COD".equals(detectPaymentMethod(order)) ? "Đã thu COD" : "Đã thanh toán";
            case "CANCELLED" -> "Hủy / Hoàn";
            default -> "Chờ thanh toán";
        };

        String message = "Đơn " + order.getOrderCode() + ": " + label;
        String amount = java.text.NumberFormat.getInstance(java.util.Locale.forLanguageTag("vi-VN"))
                .format(order.getTotalAmount() != null ? order.getTotalAmount() : BigDecimal.ZERO) + "đ";

        if (!isPaidOrderStatus(oldStatus) && isPaidOrderStatus(newStatus)) {
            message += ". Đã ghi nhận doanh thu +" + amount;
        } else if (isPaidOrderStatus(oldStatus) && !isPaidOrderStatus(newStatus)) {
            message += ". Đã trừ doanh thu -" + amount;
        }

        ra.addFlashAttribute("adminSuccess", message);
        return "redirect:/admin/payments";
    }




    @GetMapping("/stock")
    @Transactional(readOnly = true)
    public String listStock(Model model) {
        List<Product> allProducts = productRepository.findAll();

        int totalImportedUnits = 0;
        long laptopStockUnits = 0;
        long accessoryStockUnits = 0;

        for (Product p : allProducts) {
            int qty = p.getStockQuantity() != null ? Math.max(0, p.getStockQuantity()) : 0;
            totalImportedUnits += qty;

            if (isAccessoryProduct(p)) {
                accessoryStockUnits += qty;
            } else {
                laptopStockUnits += qty;
            }
        }

        BigDecimal totalImportCapital = allProducts.stream()
                .map(p -> {
                    BigDecimal price = p.getBasePrice() != null ? p.getBasePrice() : BigDecimal.ZERO;
                    int qty = p.getStockQuantity() != null ? Math.max(0, p.getStockQuantity()) : 0;
                    return price.multiply(BigDecimal.valueOf(qty));
                })
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        int totalItems = allProducts.size();

        model.addAttribute("products", allProducts);
        model.addAttribute("stockImports", stockImportRepository.findAllByOrderByImportedAtDesc());
        model.addAttribute("keyword", "");
        model.addAttribute("dateFilter", "");
        model.addAttribute("exactDate", "");
        model.addAttribute("brands", brandRepository.findAll());
        model.addAttribute("categories", categoryRepository.findAll());
        model.addAttribute("totalImportCapital", totalImportCapital);
        model.addAttribute("totalImportedUnits", totalImportedUnits);
        model.addAttribute("laptopStockUnits", laptopStockUnits);
        model.addAttribute("accessoryStockUnits", accessoryStockUnits);

        model.addAttribute("currentPage", 1);
        model.addAttribute("pageSize", Math.max(1, totalItems));
        model.addAttribute("totalPages", 1);
        model.addAttribute("totalItems", totalItems);
        model.addAttribute("startItem", totalItems == 0 ? 0 : 1);
        model.addAttribute("endItem", totalItems);

        return "Admin/admin-stock";
    }

    @GetMapping("/imports")
    @Transactional(readOnly = true)
    public String stockImportPage(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "dateFilter", required = false) String dateFilter,
            @RequestParam(value = "exactDate", required = false) String exactDate,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            Model model) {

        String cleanKeyword = (keyword != null && !keyword.isBlank()) ? keyword.trim().toLowerCase() : "";
        String cleanDateFilter = (dateFilter != null && !dateFilter.isBlank()) ? dateFilter.trim().toLowerCase() : "";
        String cleanExactDate = (exactDate != null && !exactDate.isBlank()) ? exactDate.trim() : "";
        int safeSize = (size == 10 || size == 20 || size == 50) ? size : 10;

        java.time.LocalDate today = java.time.LocalDate.now();
        java.time.LocalDate parsedExactDate = null;
        if (!cleanExactDate.isEmpty()) {
            try {
                parsedExactDate = java.time.LocalDate.parse(cleanExactDate);
            } catch (Exception ignored) {
                parsedExactDate = null;
            }
        }
        final java.time.LocalDate targetExactDate = parsedExactDate;

        List<Product> allProducts = productRepository.findAll();

        int totalImportedUnits = 0;
        long laptopStockUnits = 0;
        long accessoryStockUnits = 0;

        for (Product p : allProducts) {
            int qty = p.getStockQuantity() != null ? Math.max(0, p.getStockQuantity()) : 0;
            totalImportedUnits += qty;

            if (isAccessoryProduct(p)) {
                accessoryStockUnits += qty;
            } else {
                laptopStockUnits += qty;
            }
        }

        BigDecimal totalImportCapital = allProducts.stream()
                .map(p -> {
                    BigDecimal price = p.getBasePrice() != null ? p.getBasePrice() : BigDecimal.ZERO;
                    int qty = p.getStockQuantity() != null ? Math.max(0, p.getStockQuantity()) : 0;
                    return price.multiply(BigDecimal.valueOf(qty));
                })
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<Product> filteredProducts = allProducts.stream()
                .filter(p -> {
                    if (!cleanKeyword.isEmpty()) {
                        String code = p.getProductCode() != null ? p.getProductCode().toLowerCase() : "";
                        String name = p.getProductName() != null ? p.getProductName().toLowerCase() : "";
                        if (!code.contains(cleanKeyword) && !name.contains(cleanKeyword)) {
                            return false;
                        }
                    }

                    java.time.LocalDateTime dt = p.getUpdatedAt() != null ? p.getUpdatedAt() : p.getCreatedAt();

                    if (targetExactDate != null) {
                        return dt != null && dt.toLocalDate().isEqual(targetExactDate);
                    }

                    if (!cleanDateFilter.isEmpty()) {
                        if (dt == null)
                            return false;
                        java.time.LocalDate rowDate = dt.toLocalDate();
                        return switch (cleanDateFilter) {
                            case "today" -> rowDate.isEqual(today);
                            case "3d" -> !rowDate.isBefore(today.minusDays(3)) && !rowDate.isAfter(today);
                            case "7d" -> !rowDate.isBefore(today.minusDays(7)) && !rowDate.isAfter(today);
                            case "15d" -> !rowDate.isBefore(today.minusDays(15)) && !rowDate.isAfter(today);
                            default -> true;
                        };
                    }

                    return true;
                })
                .toList();

        int totalItems = filteredProducts.size();
        int totalPages = Math.max(1, (int) Math.ceil((double) totalItems / safeSize));
        int currentPage = Math.min(Math.max(1, page), totalPages);

        int fromIndex = (currentPage - 1) * safeSize;
        int toIndex = Math.min(fromIndex + safeSize, totalItems);
        List<Product> pageProducts = (totalItems == 0)
                ? List.of()
                : filteredProducts.subList(fromIndex, toIndex);

        model.addAttribute("products", pageProducts);
        model.addAttribute("stockImports", stockImportRepository.findAllByOrderByImportedAtDesc());
        model.addAttribute("keyword", keyword != null ? keyword.trim() : "");
        model.addAttribute("dateFilter", cleanDateFilter);
        model.addAttribute("exactDate", cleanExactDate);
        model.addAttribute("brands", brandRepository.findAll());
        model.addAttribute("categories", categoryRepository.findAll());
        model.addAttribute("totalImportCapital", totalImportCapital);
        model.addAttribute("totalImportedUnits", totalImportedUnits);
        model.addAttribute("laptopStockUnits", laptopStockUnits);
        model.addAttribute("accessoryStockUnits", accessoryStockUnits);

        model.addAttribute("currentPage", currentPage);
        model.addAttribute("pageSize", safeSize);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("totalItems", totalItems);
        model.addAttribute("startItem", totalItems == 0 ? 0 : fromIndex + 1);
        model.addAttribute("endItem", toIndex);

        return "Admin/admin-stock";
    }

    @PostMapping("/imports/create-stock")
    @Transactional
    public String createNewStockItem(
            @RequestParam(value = "receiptCode", required = false) String receiptCode,
            @RequestParam(value = "importDateTime", required = false) String importDateTime,
            @RequestParam("productCode") String productCode,
            @RequestParam("productName") String productName,
            @RequestParam("brandId") Long brandId,
            @RequestParam("categoryId") Long categoryId,
            @RequestParam("listPrice") BigDecimal listPrice,
            @RequestParam("importQuantity") Integer importQuantity,
            @RequestParam(value = "supplier", required = false) String supplier,
            RedirectAttributes ra) {

        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        java.time.LocalDateTime parsedImportedAt = now;
        if (importDateTime != null && !importDateTime.isBlank()) {
            try {
                parsedImportedAt = java.time.LocalDateTime.parse(importDateTime.trim());
            } catch (Exception ignored) {
                parsedImportedAt = now;
            }
        }

        String cleanCode = productCode != null ? productCode.trim().toUpperCase() : "";
        String cleanName = productName != null ? productName.trim() : "";

        if (cleanCode.isEmpty() || cleanName.isEmpty()) {
            ra.addFlashAttribute("adminError", "Mã sản phẩm và tên sản phẩm không được để trống.");
            return "redirect:/admin/imports";
        }

        if (productRepository.existsByProductCodeIgnoreCase(cleanCode)) {
            ra.addFlashAttribute("adminError",
                    "Mã sản phẩm \"" + cleanCode
                            + "\" đã tồn tại. Vui lòng dùng chức năng nhập thêm số lượng hoặc đổi mã khác.");
            return "redirect:/admin/imports";
        }

        if (productRepository.existsByProductNameIgnoreCase(cleanName)) {
            ra.addFlashAttribute("adminError",
                    "Tên sản phẩm \"" + cleanName + "\" đã tồn tại. Vui lòng kiểm tra lại trước khi nhập mới.");
            return "redirect:/admin/imports";
        }

        String finalImportCode = (receiptCode != null && !receiptCode.isBlank())
                ? receiptCode.trim().toUpperCase()
                : String.valueOf(1000000 + new java.util.Random().nextInt(9000000));

        int qty = Math.max(1, importQuantity != null ? importQuantity : 1);
        BigDecimal safePrice = (listPrice != null && listPrice.compareTo(BigDecimal.ZERO) >= 0)
                ? listPrice
                : BigDecimal.ZERO;

        Product product = new Product();
        product.setProductCode(cleanCode);
        product.setProductName(cleanName);
        product.setSlug(toSlug(cleanName) + "-" + (System.currentTimeMillis() % 10000));
        product.setBasePrice(safePrice);
        product.setStockQuantity(qty);
        product.setStatus(false);
        product.setCreatedAt(now);
        product.setUpdatedAt(now);

        brandRepository.findById(brandId).ifPresent(product::setBrand);
        categoryRepository.findById(categoryId).ifPresent(product::setCategory);

        Product savedProduct = productRepository.save(product);

        String cleanSupplier = null;
        if (supplier != null && !supplier.isBlank()) {
            String trimmed = supplier.trim();
            cleanSupplier = trimmed.length() > 150 ? trimmed.substring(0, 150) : trimmed;
        }

        StockImport stockImport = new StockImport();
        stockImport.setImportCode(finalImportCode);
        stockImport.setProductCode(cleanCode);
        stockImport.setProduct(savedProduct);
        stockImport.setImportPrice(safePrice);
        stockImport.setImportQuantity(qty);
        stockImport.setSupplier(cleanSupplier);
        stockImport.setImportedAt(parsedImportedAt);
        stockImportRepository.save(stockImport);

        ra.addFlashAttribute("adminSuccess",
                "Đã lưu phiếu nhập #" + finalImportCode + " (" + savedProduct.getProductName() + " - SL: " + qty
                        + ").");
        return "redirect:/admin/imports";
    }

    @PostMapping("/imports/save")
    @Transactional
    public String addMoreStock(
            @RequestParam("productId") Long productId,
            @RequestParam("importQuantity") Integer importQuantity,
            RedirectAttributes ra) {

        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy sản phẩm"));

        int currentQty = product.getStockQuantity() != null ? product.getStockQuantity() : 0;
        int addedQty = importQuantity != null ? Math.max(0, importQuantity) : 0;

        product.setStockQuantity(currentQty + addedQty);
        product.setUpdatedAt(java.time.LocalDateTime.now());
        productRepository.save(product);

        ra.addFlashAttribute("adminSuccess",
                "Đã nhập bổ sung +" + addedQty + " sp cho \"" + product.getProductName() + "\".");
        return "redirect:/admin/imports";
    }

    @PostMapping("/admin/stock/update")
    public String updateStockInline(
            @RequestParam("productId") Long productId,
            @RequestParam("stockQuantity") Integer stockQuantity,
            @RequestParam(value = "basePrice", required = false) BigDecimal basePrice,
            RedirectAttributes redirectAttributes) {

        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy sản phẩm ID: " + productId));

        product.setStockQuantity(stockQuantity != null ? Math.max(0, stockQuantity) : 0);
        if (basePrice != null && basePrice.compareTo(BigDecimal.ZERO) >= 0) {
            product.setBasePrice(basePrice);
        }
        productRepository.save(product);

        redirectAttributes.addFlashAttribute("successMessage",
                "Đã cập nhật tồn kho cho " + product.getProductName());
        return "redirect:/admin/stock";
    }

    @Transactional
    public void syncProductStock(Long productId) {
        if (productId == null)
            return;

        productRepository.findById(productId).ifPresent(product -> {
            product.setUpdatedAt(java.time.LocalDateTime.now());
            productRepository.save(product);
        });
    }




    @PostMapping("/customers/{id}/student-approve")
    public String approveStudentInCustomer(@PathVariable("id") Long userId,
                                        org.springframework.web.servlet.mvc.support.RedirectAttributes redirectAttributes) {
        userRepository.findById(userId).ifPresentOrElse(u -> {
            u.setStudentStatus("APPROVED");
            userRepository.save(u);
            redirectAttributes.addFlashAttribute("adminSuccess",
                    "Đã duyệt hồ sơ Học sinh – Sinh viên cho tài khoản " + u.getEmail());
        }, () -> redirectAttributes.addFlashAttribute("adminError", "Không tìm thấy tài khoản #" + userId));
        return "redirect:/admin/customers";
    }

    @PostMapping("/customers/{id}/student-reject")
    public String rejectStudentInCustomer(@PathVariable("id") Long userId,
                                        org.springframework.web.servlet.mvc.support.RedirectAttributes redirectAttributes) {
        userRepository.findById(userId).ifPresentOrElse(u -> {
            u.setStudentStatus("REJECTED");
            userRepository.save(u);
            redirectAttributes.addFlashAttribute("adminSuccess",
                    "Đã từ chối hồ sơ Học sinh – Sinh viên của tài khoản " + u.getEmail());
        }, () -> redirectAttributes.addFlashAttribute("adminError", "Không tìm thấy tài khoản #" + userId));
        return "redirect:/admin/customers";
    }



    @GetMapping("/vouchers")
    public String listVouchers(Model model) {
        List<Voucher> vouchers = voucherRepository.findAll(Sort.by(Sort.Direction.DESC, "id"));
        if (!model.containsAttribute("voucherForm")) {
            Voucher defaultVoucher = new Voucher();
            defaultVoucher.setDiscountType("PERCENT");
            defaultVoucher.setUsedCount(0);
            defaultVoucher.setStatus(true);
            defaultVoucher.setStartDate(LocalDateTime.now());
            defaultVoucher.setEndDate(LocalDateTime.now().plusDays(30));
            model.addAttribute("voucherForm", defaultVoucher);
        }
        model.addAttribute("vouchers", vouchers);
        model.addAttribute("now", LocalDateTime.now());
        return "Admin/admin-vouchers";
    }
    @PostMapping("/vouchers/save")
    public String saveVoucher(@ModelAttribute("voucherForm") Voucher form, RedirectAttributes redirectAttributes) {
        try {
            String normalizedCode = form.getCode() != null ? form.getCode().trim().toUpperCase(Locale.ROOT) : "";
            if (normalizedCode.isEmpty()) {
                throw new IllegalArgumentException("Mã voucher không được để trống.");
            }
            if (form.getDiscountValue() == null || form.getDiscountValue().compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Giá trị giảm phải lớn hơn 0.");
            }

            String discountType = form.getDiscountType() != null
                    ? form.getDiscountType().trim().toUpperCase(Locale.ROOT)
                    : "PERCENT";
            if (!"PERCENT".equals(discountType) && !"FIXED".equals(discountType)) {
                throw new IllegalArgumentException("Loại giảm giá chỉ hỗ trợ PERCENT hoặc FIXED.");
            }
            if ("PERCENT".equals(discountType) && form.getDiscountValue().compareTo(BigDecimal.valueOf(100)) > 0) {
                throw new IllegalArgumentException("Giảm theo phần trăm không được vượt quá 100%.");
            }

            LocalDateTime now = LocalDateTime.now();
            LocalDateTime start = form.getStartDate() != null ? form.getStartDate() : now;
            LocalDateTime end = form.getEndDate() != null ? form.getEndDate() : start.plusDays(30);
            if (end.isBefore(start)) {
                throw new IllegalArgumentException("Ngày kết thúc phải sau hoặc bằng ngày bắt đầu.");
            }

            Voucher target;
            if (form.getId() != null) {
                target = voucherRepository.findById(form.getId())
                        .orElseThrow(() -> new IllegalArgumentException("Voucher không tồn tại."));
                if (!normalizedCode.equalsIgnoreCase(target.getCode())
                        && voucherRepository.existsByCodeIgnoreCase(normalizedCode)) {
                    throw new IllegalArgumentException("Mã voucher \"" + normalizedCode + "\" đã tồn tại.");
                }
            } else {
                if (voucherRepository.existsByCodeIgnoreCase(normalizedCode)) {
                    throw new IllegalArgumentException("Mã voucher \"" + normalizedCode + "\" đã tồn tại.");
                }
                target = new Voucher();
                target.setCreatedAt(now);
                target.setUsedCount(0);
            }

            target.setCode(normalizedCode);
            target.setDescription(form.getDescription() != null ? form.getDescription().trim() : "");
            target.setDiscountType(discountType);
            target.setDiscountValue(form.getDiscountValue());
            target.setMaxDiscountAmount("PERCENT".equals(discountType) ? form.getMaxDiscountAmount() : null);
            target.setMinOrderAmount(form.getMinOrderAmount() != null ? form.getMinOrderAmount() : BigDecimal.ZERO);
            target.setUsageLimit(form.getUsageLimit());
            if (target.getUsedCount() == null) {
                target.setUsedCount(0);
            }
            target.setStartDate(start);
            target.setEndDate(end);
            target.setStatus(form.getStatus() != null ? form.getStatus() : Boolean.TRUE);
            target.setUpdatedAt(now);

            voucherRepository.save(target);
            redirectAttributes.addFlashAttribute("voucherSuccess",
                    form.getId() != null ? "Đã cập nhật voucher " + normalizedCode : "Đã tạo voucher " + normalizedCode);
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("voucherError", ex.getMessage());
            redirectAttributes.addFlashAttribute("voucherForm", form);
        }
        return "redirect:/admin/vouchers";
    }
    
    @GetMapping("/vouchers/edit/{id}")
    public String editVoucherForm(@PathVariable("id") Long id, Model model, RedirectAttributes redirectAttributes) {
        Voucher voucher = voucherRepository.findById(id).orElse(null);
        if (voucher == null) {
            redirectAttributes.addFlashAttribute("voucherError", "Không tìm thấy voucher có ID = " + id);
            return "redirect:/admin/vouchers";
        }
        model.addAttribute("voucherForm", voucher);
        model.addAttribute("vouchers", voucherRepository.findAll(Sort.by(Sort.Direction.DESC, "id")));
        model.addAttribute("now", LocalDateTime.now());
        return "Admin/admin-vouchers";
    }

    @PostMapping("/vouchers/toggle/{id}")
    public String toggleStatus(@PathVariable("id") Long id, RedirectAttributes redirectAttributes) {
        Voucher voucher = voucherRepository.findById(id).orElse(null);
        if (voucher != null) {
            boolean current = Boolean.TRUE.equals(voucher.getStatus());
            voucher.setStatus(!current);
            voucher.setUpdatedAt(LocalDateTime.now());
            voucherRepository.save(voucher);
            redirectAttributes.addFlashAttribute("voucherSuccess",
                    "Đã " + (!current ? "kích hoạt" : "tạm khóa") + " voucher " + voucher.getCode());
        }
        return "redirect:/admin/vouchers";
    }

    @PostMapping("/vouchers//delete/{id}")
    public String deleteVoucher(@PathVariable("id") Long id, RedirectAttributes redirectAttributes) {
        if (voucherRepository.existsById(id)) {
            voucherRepository.deleteById(id);
            redirectAttributes.addFlashAttribute("voucherSuccess", "Đã xóa voucher.");
        }
        return "redirect:/admin/vouchers";
    }
    


    private boolean isPaidOrderStatus(String status) {
        if (status == null)
            return false;
        String s = status.trim().toUpperCase();
        return "PAID".equals(s) || "DELIVERED".equals(s) || "COMPLETED".equals(s);
    }

    private String detectPaymentMethod(Order order) {
        if (order == null)
            return "COD";
        String note = order.getShippingNote() != null ? order.getShippingNote().toUpperCase() : "";
        if (note.contains("VNPAY"))
            return "VNPAY";
        if (note.contains("MOMO"))
            return "MOMO";
        if (note.contains("BANK") || note.contains("CHUYEN KHOAN") || note.contains("CHUYỂN KHOẢN")) {
            return "BANK_TRANSFER";
        }
        return "COD";
    }

    private void saveExtendedDetails(
            Product product,
            Map<String, String> specMap,
            List<String> imageUrls) {
        if (product == null || product.getId() == null) {
            return;
        }

        if (specMap != null && !specMap.isEmpty()) {
            List<ProductSpecification> existingSpecs = productSpecificationRepository
                    .findAllByProductIdSorted(product.getId());
            if (existingSpecs != null && !existingSpecs.isEmpty()) {
                productSpecificationRepository.deleteAll(existingSpecs);
                productSpecificationRepository.flush();
            }

            int order = 1;
            for (Map.Entry<String, String> entry : specMap.entrySet()) {
                ProductSpecification spec = new ProductSpecification();
                spec.setProduct(product);
                spec.setSpecName(entry.getKey());
                spec.setSpecValue(entry.getValue());
                spec.setHighlight(true);
                spec.setDisplayOrder(order++);
                productSpecificationRepository.save(spec);
            }
        }

        if (imageUrls != null && !imageUrls.isEmpty()) {
            List<ProductImage> existingImages = productImageRepository.findByProductId(product.getId());
            if (existingImages != null && !existingImages.isEmpty()) {
                productImageRepository.deleteAll(existingImages);
                productImageRepository.flush();
            }

            for (int i = 0; i < imageUrls.size(); i++) {
                String url = imageUrls.get(i);
                boolean isPrimaryImg = (i == 0);
                String alt = isPrimaryImg
                        ? product.getProductName() + " - Ảnh đại diện"
                        : product.getProductName() + " - Góc nhìn chi tiết " + i;

                ProductImage img = new ProductImage();
                img.setProduct(product);
                img.setImageUrl(url);
                img.setAltText(alt);
                img.setDisplayOrder(i + 1);
                img.setPrimary(isPrimaryImg);
                productImageRepository.saveAndFlush(img);
            }
        }
    }

    private void putIfHasText(Map<String, String> map, String key, String value) {
        if (value != null && !value.trim().isEmpty()) {
            map.put(key, value.trim());
        }
    }

    private String buildFallbackSummary(String cpu, String gpu, String ram, String storage, String display) {
        List<String> parts = new ArrayList<>();
        if (cpu != null && !cpu.isBlank())
            parts.add(cpu.trim());
        if (gpu != null && !gpu.isBlank())
            parts.add(gpu.trim());
        if (ram != null && !ram.isBlank())
            parts.add(ram.trim());
        if (storage != null && !storage.isBlank())
            parts.add(storage.trim());
        if (display != null && !display.isBlank())
            parts.add(display.trim());
        return String.join(" | ", parts);
    }

    private List<String> parseImageUrls(String primaryImageUrl, String galleryImageUrls) {
        List<String> urls = new ArrayList<>();

        if (primaryImageUrl != null && !primaryImageUrl.trim().isEmpty()) {
            urls.add(primaryImageUrl.trim());
        }

        if (galleryImageUrls != null && !galleryImageUrls.trim().isEmpty()) {
            for (String token : galleryImageUrls.split("[,\\r\\n]+")) {
                String clean = token.trim();
                if (!clean.isEmpty() && !urls.contains(clean)) {
                    urls.add(clean);
                }
            }
        }

        return urls;
    }

    private String toSlug(String input) {
        if (input == null)
            return "";
        String noAccent = Normalizer.normalize(input, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .replace('đ', 'd')
                .replace('Đ', 'd');
        return noAccent.trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9\\s-]", "")
                .replaceAll("\\s+", "-")
                .replaceAll("-{2,}", "-");
    }

    private String findSpecValue(List<ProductSpecification> specs, String specName) {
        if (specs == null || specs.isEmpty() || specName == null) {
            return "";
        }
        return specs.stream()
                .filter(s -> specName.equalsIgnoreCase(s.getSpecName()))
                .map(ProductSpecification::getSpecValue)
                .filter(v -> v != null && !v.isBlank())
                .findFirst()
                .orElse("");
    }

    private Map<String, String> buildSpecMap(
            String gpu, String ramCapacity, String ramType, String ramSlots, String storage,
            String displayTech, String os, String cpu, String displaySize, String displayResolution,
            String battery, String ports) {
        Map<String, String> map = new LinkedHashMap<>();
        putIfHasText(map, "Loại card đồ họa", gpu);
        putIfHasText(map, "Dung lượng RAM", ramCapacity);
        putIfHasText(map, "Loại RAM", ramType);
        putIfHasText(map, "Số khe ram", ramSlots);
        putIfHasText(map, "Ổ cứng", storage);
        putIfHasText(map, "Công nghệ màn hình", displayTech);
        putIfHasText(map, "Hệ điều hành khi ra mắt", os);
        putIfHasText(map, "Loại CPU", cpu);
        putIfHasText(map, "Kích thước màn hình", displaySize);
        putIfHasText(map, "Độ phân giải màn hình", displayResolution);
        putIfHasText(map, "Pin", battery);
        putIfHasText(map, "Cổng giao tiếp", ports);
        return map;
    }

    private String joinNonBlank(String sep, String a, String b) {
        List<String> parts = new ArrayList<>();
        if (a != null && !a.isBlank())
            parts.add(a.trim());
        if (b != null && !b.isBlank())
            parts.add(b.trim());
        return String.join(sep, parts);
    }

    private String toJsonArray(List<java.util.Map<String, Object>> list) {
        if (list == null || list.isEmpty()) {
            return "[]";
        }
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < list.size(); i++) {
            if (i > 0)
                sb.append(",");
            java.util.Map<String, Object> map = list.get(i);
            sb.append("{");
            int idx = 0;
            for (java.util.Map.Entry<String, Object> entry : map.entrySet()) {
                if (idx > 0)
                    sb.append(",");
                sb.append("\"").append(escapeJson(entry.getKey())).append("\":");
                Object val = entry.getValue();
                if (val == null) {
                    sb.append("null");
                } else if (val instanceof Number || val instanceof Boolean) {
                    sb.append(val);
                } else {
                    sb.append("\"").append(escapeJson(String.valueOf(val))).append("\"");
                }
                idx++;
            }
            sb.append("}");
        }
        sb.append("]");
        return sb.toString();
    }

    private String escapeJson(String s) {
        if (s == null)
            return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    private String toBase64DataUri(MultipartFile file) throws java.io.IOException {
        String contentType = file.getContentType() != null ? file.getContentType() : "image/webp";
        String base64 = java.util.Base64.getEncoder().encodeToString(file.getBytes());
        return "data:" + contentType + ";base64," + base64;
    }

    private BigDecimal sumRevenueFrom(List<Order> orders, java.time.LocalDateTime from) {
        return orders.stream()
                .filter(o -> o.getCreatedAt() != null && !o.getCreatedAt().isBefore(from))
                .map(o -> o.getTotalAmount() != null ? o.getTotalAmount() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private long countByStatus(List<Order> orders, String... statuses) {
        java.util.Set<String> set = java.util.Set.of(statuses);
        return orders.stream()
                .filter(o -> o.getOrderStatus() != null
                        && set.contains(o.getOrderStatus().toString().trim().toUpperCase()))
                .count();
    }

    private String normalizeStatus(Object status) {
        if (status == null || status.toString().isBlank()) {
            return "PENDING";
        }
        return status.toString().trim().toUpperCase();
    }

    private boolean isPaidOrderStatus(Object status) {
        String s = normalizeStatus(status);
        return s.equals("PAID") || s.equals("DELIVERED") || s.equals("COMPLETED");
    }

    private BigDecimal sumTotal(List<Order> orders) {
        return orders.stream()
                .map(o -> o.getTotalAmount() != null ? o.getTotalAmount() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private String mapOrderStatusToShippingStatus(String status) {
        return switch (status) {
            case "CONFIRMED", "PROCESSING", "PACKING", "DA_XAC_NHAN", "CHUAN_BI" -> "PACKING";
            case "SHIPPING", "IN_TRANSIT", "DANG_GIAO" -> "SHIPPING";
            case "DELIVERED", "COMPLETED", "DA_GIAO", "GIAO_THANH_CONG" -> "DELIVERED";
            case "CANCELLED", "CANCELED", "DA_HUY" -> "CANCELLED";
            default -> "PENDING";
        };
    }

    private BigDecimal calculateSuggestedSellPrice(BigDecimal importPrice, double marginRate) {
        if (importPrice == null || importPrice.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal thousand = BigDecimal.valueOf(1000);
        BigDecimal divisor = BigDecimal.ONE.subtract(BigDecimal.valueOf(marginRate));
        return importPrice
                .divide(divisor, 0, java.math.RoundingMode.HALF_UP)
                .divide(thousand, 0, java.math.RoundingMode.HALF_UP)
                .multiply(thousand);
    }

    private BigDecimal estimateImportPriceFromSellPrice(BigDecimal sellPrice, double marginRate) {
        if (sellPrice == null || sellPrice.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal thousand = BigDecimal.valueOf(1000);
        BigDecimal factor = BigDecimal.ONE.subtract(BigDecimal.valueOf(marginRate));
        return sellPrice
                .multiply(factor)
                .divide(thousand, 0, java.math.RoundingMode.HALF_UP)
                .multiply(thousand);
    }

    private Object extractDateValue(Object target, String... getterNames) {
        if (target == null)
            return null;
        for (String methodName : getterNames) {
            try {
                var m = target.getClass().getMethod(methodName);
                Object val = m.invoke(target);
                if (val != null)
                    return val;
            } catch (ReflectiveOperationException ignored) {
            }
        }
        return null;
    }

    private boolean isAccessoryProduct(Product p) {
        if (p == null)
            return false;
        String code = p.getProductCode() != null ? p.getProductCode().trim().toUpperCase() : "";
        if (code.startsWith("ACC-")) {
            return true;
        }
        StringBuilder sb = new StringBuilder();
        if (p.getProductName() != null) {
            sb.append(" ").append(p.getProductName().toLowerCase());
        }
        if (p.getCategory() != null) {
            Object rawCatText = extractDateValue(p.getCategory(),
                    "getCategoryName", "getName", "getSlug", "getCode");
            if (rawCatText != null) {
                sb.append(" ").append(rawCatText.toString().toLowerCase());
            }
        }
        String label = sb.toString();
        return label.contains("phụ kiện") || label.contains("phu kien")
                || label.contains("accessory") || label.contains("chuột")
                || label.contains("bàn phím") || label.contains("tai nghe")
                || label.contains("balo") || label.contains("sạc");
    }
}