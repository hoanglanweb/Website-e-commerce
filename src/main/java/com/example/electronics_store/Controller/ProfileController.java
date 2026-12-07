package com.example.electronics_store.Controller;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.Principal;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.electronics_store.Model.Order;
import com.example.electronics_store.Model.Payment;
import com.example.electronics_store.Model.Product;
import com.example.electronics_store.Model.RecentlyViewedItemDTO;
import com.example.electronics_store.Model.User;
import com.example.electronics_store.Repository.OrderRepository;
import com.example.electronics_store.Repository.PaymentRepository;
import com.example.electronics_store.Repository.ProductRepository;
import com.example.electronics_store.Repository.UserRepository;
import com.example.electronics_store.Service.RecentlyViewedService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Controller
public class ProfileController {

    private static final Set<String> VALID_TABS = Set.of(
            "orders", "payments", "shipping", "recently-viewed", "membership");

    private final UserRepository userRepository;
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final ProductRepository productRepository;
    private final RecentlyViewedService recentlyViewedService;

    public ProfileController(UserRepository userRepository,
            OrderRepository orderRepository,
            PaymentRepository paymentRepository,
            ProductRepository productRepository,
            RecentlyViewedService recentlyViewedService) {
        this.userRepository = userRepository;
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.productRepository = productRepository;
        this.recentlyViewedService = recentlyViewedService;
    }

    @GetMapping("/profile")
    public String viewProfile(@RequestParam(name = "tab", defaultValue = "orders") String tab,
            Principal principal,
            HttpServletRequest request,
            Model model) {
        if (principal == null) {
            return "redirect:/login?loginRequired=true";
        }

        String activeTab = VALID_TABS.contains(tab) ? tab : "orders";
        String email = principal.getName();
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy tài khoản: " + email));

        List<Order> orders = orderRepository.findByUserIdOrderByCreatedAtDesc(user.getId());
        List<Payment> payments = paymentRepository.findByUser_IdOrderByPaidAtDesc(user.getId());
        List<RecentlyViewedService.ViewedEntry> recentlyViewed = recentlyViewedService.getEntries(request);

        List<RecentlyViewedItemDTO> recentlyViewedItems = recentlyViewed.stream()
                .map(entry -> {
                    if ("PRODUCT".equalsIgnoreCase(entry.type())) {
                        return productRepository.findById(entry.id())
                                .map(p -> {
                                    String slugOrId = (p.getSlug() != null && !p.getSlug().isBlank())
                                            ? p.getSlug()
                                            : String.valueOf(p.getId());

                                    String subtitle = resolveBrandName(p);
                                    String imageUrl = resolveProductImageUrl(p);

                                    return new RecentlyViewedItemDTO(
                                            p.getId(),
                                            "PRODUCT",
                                            p.getProductName(),
                                            subtitle,
                                            imageUrl,
                                            p.getBasePrice(),
                                            "/products/" + slugOrId);
                                })
                                .orElseGet(() -> new RecentlyViewedItemDTO(
                                        entry.id(),
                                        entry.type(),
                                        "Sản phẩm #" + entry.id(),
                                        entry.type(),
                                        null,
                                        null,
                                        "/products/" + entry.id()));
                    }

                    return new RecentlyViewedItemDTO(
                            entry.id(),
                            entry.type(),
                            "Phụ kiện #" + entry.id(),
                            entry.type(),
                            null,
                            null,
                            "/accessories/" + entry.id());
                })
                .toList();

        BigDecimal totalSpent = payments.stream()
                .filter(p -> !"FAILED".equalsIgnoreCase(p.getPaymentStatus())
                        && !"CANCELLED".equalsIgnoreCase(p.getPaymentStatus())
                        && p.getAmount() != null)
                .map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        long rewardPoints = totalSpent.divide(BigDecimal.valueOf(10_000), RoundingMode.DOWN).longValue();
        String membershipTier = resolveTier(totalSpent);
        String studentVerificationStatus = (user.getStudentStatus() != null && !user.getStudentStatus().isBlank())
                ? user.getStudentStatus().trim().toUpperCase()
                : "NONE";

        model.addAttribute("activeTab", activeTab);
        model.addAttribute("user", user);
        model.addAttribute("userEmail", user.getEmail());
        model.addAttribute("orders", orders);
        model.addAttribute("payments", payments);
        model.addAttribute("recentlyViewed", recentlyViewed);
        model.addAttribute("recentlyViewedItems", recentlyViewedItems);
        model.addAttribute("totalSpent", totalSpent);
        model.addAttribute("rewardPoints", rewardPoints);
        model.addAttribute("membershipTier", membershipTier);
        model.addAttribute("studentVerificationStatus", studentVerificationStatus);

        return "Auth/User";
    }

    @PostMapping("/profile/student-register")
    public String registerStudent(
            @RequestParam("fullName") String fullName,
            @RequestParam("schoolEmail") String schoolEmail,
            @RequestParam("studentCode") String studentCode,
            @RequestParam("schoolName") String schoolName,
            @RequestParam("courseYear") String courseYear,
            @RequestParam("major") String major,
            @RequestParam("studentCardImage") MultipartFile studentCardImage,
            Principal principal,
            RedirectAttributes redirectAttributes) {

        if (principal == null) {
            return "redirect:/login?loginRequired=true";
        }

        String cleanSchoolEmail = schoolEmail != null ? schoolEmail.trim().toLowerCase() : "";
        if (!cleanSchoolEmail.contains(".edu")) {
            redirectAttributes.addFlashAttribute("studentError",
                    "Email trường học phải có định dạng .edu (ví dụ @edu.vn hoặc @edu.com).");
            return "redirect:/profile?tab=membership";
        }

        if (studentCardImage == null || studentCardImage.isEmpty()) {
            redirectAttributes.addFlashAttribute("studentError",
                    "Vui lòng tải lên hình ảnh thẻ học sinh / sinh viên.");
            return "redirect:/profile?tab=membership";
        }

        try {
            User user = userRepository.findByEmail(principal.getName())
                    .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy tài khoản: " + principal.getName()));

            Path uploadDir = Paths.get("uploads", "student-cards");
            Files.createDirectories(uploadDir);

            String originalName = studentCardImage.getOriginalFilename();
            String ext = (originalName != null && originalName.contains("."))
                    ? originalName.substring(originalName.lastIndexOf('.')).toLowerCase()
                    : ".jpg";
            if (!List.of(".jpg", ".jpeg", ".png", ".webp").contains(ext)) {
                ext = ".jpg";
            }

            String savedFileName = UUID.randomUUID() + ext;
            Files.copy(studentCardImage.getInputStream(), uploadDir.resolve(savedFileName),
                    StandardCopyOption.REPLACE_EXISTING);

            user.setStudentFullName(fullName.trim());
            user.setSchoolEmail(cleanSchoolEmail);
            user.setStudentCode(studentCode.trim().toUpperCase());
            user.setSchoolName(schoolName.trim());
            user.setCourseYear(courseYear.trim());
            user.setMajor(major.trim());
            user.setStudentCardImage("/uploads/student-cards/" + savedFileName);
            user.setStudentStatus("PENDING");

            userRepository.save(user);
            redirectAttributes.addFlashAttribute("studentSuccess",
                    "Đã gửi hồ sơ đăng ký Học sinh – Sinh viên. Hệ thống sẽ xét duyệt trong thời gian sớm nhất!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("studentError",
                    "Không thể lưu hồ sơ đăng ký: " + e.getMessage());
        }

        return "redirect:/profile?tab=membership";
    }

    @PostMapping("/profile/recently-viewed/clear")
    public String clearRecentlyViewed(HttpServletResponse response) {
        recentlyViewedService.clear(response);
        return "redirect:/profile?tab=recently-viewed";
    }

    private String resolveBrandName(Product p) {
        if (p.getBrand() == null) {
            return "Laptop";
        }
        for (String methodName : List.of("getBrandName", "getName")) {
            try {
                Object val = p.getBrand().getClass().getMethod(methodName).invoke(p.getBrand());
                if (val != null && !val.toString().isBlank()) {
                    return val.toString();
                }
            } catch (Exception ignored) {
            }
        }
        return "Laptop";
    }

    private String resolveProductImageUrl(Product p) {
        for (String methodName : List.of("getThumbnail", "getImageUrl", "getThumbnailUrl", "getImage")) {
            try {
                Object val = p.getClass().getMethod(methodName).invoke(p);
                if (val != null && !val.toString().isBlank()) {
                    String raw = val.toString().trim().replace("\\", "/");
                    if (raw.startsWith("http://") || raw.startsWith("https://") || raw.startsWith("/")) {
                        return raw;
                    }
                    if (raw.startsWith("uploads/")) {
                        return "/" + raw;
                    }
                    return "/uploads/img/" + raw;
                }
            } catch (Exception ignored) {
            }
        }

        List<Path> roots = List.of(
                Path.of("uploads/img"),
                Path.of("src/main/resources/static/uploads/img"));

        List<Path> allFiles = new java.util.ArrayList<>();
        for (Path root : roots) {
            if (Files.isDirectory(root)) {
                try (var stream = Files.walk(root)) {
                    stream.filter(Files::isRegularFile)
                            .filter(path -> {
                                String lower = path.getFileName().toString().toLowerCase();
                                return lower.endsWith(".png") || lower.endsWith(".jpg")
                                        || lower.endsWith(".jpeg") || lower.endsWith(".webp")
                                        || lower.endsWith(".jfif") || lower.endsWith(".avif");
                            })
                            .forEach(allFiles::add);
                } catch (Exception ignored) {
                }
            }
        }

        if (allFiles.isEmpty()) {
            return null;
        }

        List<String> keys = new java.util.ArrayList<>();
        if (p.getProductCode() != null && !p.getProductCode().isBlank()) {
            keys.add(p.getProductCode().trim().toLowerCase());
        }
        if (p.getSlug() != null && !p.getSlug().isBlank()) {
            keys.add(p.getSlug().trim().toLowerCase());
        }
        if (p.getId() != null) {
            keys.add(String.valueOf(p.getId()));
        }

        for (String key : keys) {
            for (Path file : allFiles) {
                String fileName = file.getFileName().toString();
                String baseName = fileName.contains(".")
                        ? fileName.substring(0, fileName.lastIndexOf('.')).toLowerCase()
                        : fileName.toLowerCase();
                if (baseName.equals(key)) {
                    return toWebUploadsUrl(file);
                }
            }
        }

        for (String key : keys) {
            if (key.matches("\\d+")) {
                continue;
            }
            String normalizedKey = key.replaceAll("[^a-z0-9]", "");
            for (Path file : allFiles) {
                String lowerName = file.getFileName().toString().toLowerCase();
                String normalizedName = lowerName.replaceAll("[^a-z0-9]", "");
                if (lowerName.contains(key) || (!normalizedKey.isBlank() && normalizedName.contains(normalizedKey))) {
                    return toWebUploadsUrl(file);
                }
            }
        }

        if (p.getProductName() != null && !p.getProductName().isBlank()) {
            String[] tokens = p.getProductName().toLowerCase().split("[^a-z0-9]+");
            for (String token : tokens) {
                if (token.length() < 4 || List.of("asus", "acer", "lenovo", "gaming", "laptop").contains(token)) {
                    continue;
                }
                for (Path file : allFiles) {
                    String lowerName = file.getFileName().toString().toLowerCase();
                    if (lowerName.contains(token)) {
                        return toWebUploadsUrl(file);
                    }
                }
            }
        }

        return null;
    }

    private String toWebUploadsUrl(Path file) {
        String normalized = file.toString().replace("\\", "/");
        int idx = normalized.indexOf("uploads/img/");
        if (idx >= 0) {
            return "/" + normalized.substring(idx);
        }
        return "/uploads/img/" + file.getFileName().toString();
    }

    private String resolveTier(BigDecimal spent) {
        if (spent == null)
            return "Member";
        if (spent.compareTo(BigDecimal.valueOf(50_000_000)) >= 0)
            return "VIP Member";
        if (spent.compareTo(BigDecimal.valueOf(15_000_000)) >= 0)
            return "Gold Member";
        if (spent.compareTo(BigDecimal.valueOf(3_000_000)) >= 0)
            return "Silver Member";
        return "Member";
    }
}