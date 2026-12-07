package com.example.electronics_store.Controller;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.Principal;
import java.util.List;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.electronics_store.Model.Accessory;
import com.example.electronics_store.Model.CartItemDTO;
import com.example.electronics_store.Model.User;
import com.example.electronics_store.Model.Voucher;
import com.example.electronics_store.Repository.AccessoryRepository;
import com.example.electronics_store.Repository.UserRepository;
import com.example.electronics_store.Repository.VoucherRepository;
import com.example.electronics_store.Service.CartService;

@Controller
@ControllerAdvice
@RequestMapping("/cart")
public class CartController {

    private static final BigDecimal STUDENT_DISCOUNT_RATE = new BigDecimal("0.10");
    private static final BigDecimal STUDENT_MAX_DISCOUNT = new BigDecimal("1000000");

    private final CartService cartService;
    private final UserRepository userRepository;
    private final AccessoryRepository accessoryRepository;
    private final VoucherRepository voucherRepository;

    public CartController(CartService cartService,
            UserRepository userRepository,
            AccessoryRepository accessoryRepository,
            VoucherRepository voucherRepository) {
        this.cartService = cartService;
        this.userRepository = userRepository;
        this.accessoryRepository = accessoryRepository;
        this.voucherRepository = voucherRepository;
    }

    @ModelAttribute("cartCount")
    public int populateCartCount(Principal principal) {
        if (principal == null)
            return 0;
        try {
            return cartService.getTotalQuantity(principal.getName());
        } catch (Exception e) {
            return 0;
        }
    }

    @GetMapping
    public String viewCart(
            @RequestParam(value = "voucherCode", required = false) String voucherCode,
            Principal principal,
            Model model) {

        if (principal == null) {
            return "redirect:/login?loginRequired=true";
        }

        String email = principal.getName();
        List<CartItemDTO> items = cartService.getCartItems(email);
        BigDecimal rawSubtotal = cartService.getTotalAmount(email);
        BigDecimal subtotal = rawSubtotal != null ? rawSubtotal : BigDecimal.ZERO;
        BigDecimal existingSavings = cartService.getTotalSavings(email);

        User currentUser = userRepository.findByEmail(email).orElse(null);
        String svStatus = (currentUser != null && currentUser.getStudentStatus() != null)
                ? currentUser.getStudentStatus().trim().toUpperCase()
                : "NONE";
        boolean isApprovedStudent = "APPROVED".equals(svStatus);

        BigDecimal studentDiscount = calculateStudentDiscount(isApprovedStudent, subtotal);

        // Kiểm tra & tính giảm giá Voucher nếu có voucherCode
        BigDecimal voucherDiscount = BigDecimal.ZERO;
        boolean voucherValid = false;
        String voucherMessage = null;
        String appliedVoucherCode = "";

        if (voucherCode != null && !voucherCode.isBlank()) {
            String cleanCode = voucherCode.trim().toUpperCase();
            appliedVoucherCode = cleanCode;

            Voucher voucher = voucherRepository.findByCodeIgnoreCase(cleanCode).orElse(null);
            if (voucher == null) {
                voucherMessage = "Mã voucher \"" + cleanCode + "\" không tồn tại.";
            } else if (!voucher.isValidForOrder(subtotal)) {
                voucherMessage = "Mã voucher \"" + cleanCode + "\" không khả dụng hoặc chưa đạt giá trị đơn tối thiểu.";
            } else {
                BigDecimal remainingAfterStudent = subtotal.subtract(studentDiscount).max(BigDecimal.ZERO);
                voucherDiscount = voucher.calculateDiscount(subtotal).min(remainingAfterStudent);
                voucherValid = true;
                voucherMessage = "Đã áp dụng mã " + voucher.getCode() + " (-"
                        + String.format("%,.0f", voucherDiscount).replace(',', '.') + "đ).";
            }
        }

        BigDecimal finalTotalAmount = subtotal
                .subtract(studentDiscount)
                .subtract(voucherDiscount)
                .max(BigDecimal.ZERO);

        BigDecimal totalSavings = (existingSavings != null ? existingSavings : BigDecimal.ZERO)
                .add(studentDiscount)
                .add(voucherDiscount);

        model.addAttribute("cartItems", items);
        model.addAttribute("totalQuantity", cartService.getTotalQuantity(email));
        model.addAttribute("subtotal", subtotal);
        model.addAttribute("isApprovedStudent", isApprovedStudent);
        model.addAttribute("studentVerificationStatus", svStatus);
        model.addAttribute("studentDiscount", studentDiscount);

        model.addAttribute("appliedVoucherCode", appliedVoucherCode);
        model.addAttribute("voucherDiscount", voucherDiscount);
        model.addAttribute("voucherValid", voucherValid);
        model.addAttribute("voucherMessage", voucherMessage);
        model.addAttribute("availableVouchers", voucherRepository.findAllAvailable(java.time.LocalDateTime.now()));

        model.addAttribute("totalAmount", finalTotalAmount);
        model.addAttribute("totalSavings", totalSavings);
        return "Cart/Cart";
    }

    @PostMapping("/add-accessory")
    public String addAccessoryToCart(
            @RequestParam("accessoryId") Long accessoryId,
            @RequestParam(value = "quantity", defaultValue = "1") int quantity,
            Principal principal,
            RedirectAttributes redirectAttributes) {

        if (principal == null) {
            redirectAttributes.addFlashAttribute("loginRequiredMessage",
                    "Vui lòng đăng nhập để thêm phụ kiện vào giỏ hàng.");
            return "redirect:/login?loginRequired=true";
        }

        int safeQty = Math.max(1, quantity);
        Accessory accessory = accessoryRepository.findById(accessoryId).orElse(null);
        if (accessory == null) {
            redirectAttributes.addFlashAttribute("cartToastMessage", "Không tìm thấy phụ kiện.");
            return "redirect:/accessories";
        }

        // Nếu CartService có method riêng cho phụ kiện (ví dụ addAccessoryToCart) thì
        // gọi tại đây;
        // nếu chưa có, bạn đổi sang method thêm item tương ứng trong CartService của
        // bạn.
        try {
            cartService.getClass()
                    .getMethod("addAccessoryToCart", String.class, Long.class, int.class)
                    .invoke(cartService, principal.getName(), accessoryId, safeQty);
        } catch (NoSuchMethodException e) {
            redirectAttributes.addFlashAttribute("cartToastMessage",
                    "Vui lòng bổ sung phương thức addAccessoryToCart trong CartService.");
            return "redirect:/accessory-detail/" + accessoryId;
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("cartToastMessage",
                    "Không thể thêm phụ kiện: " + e.getMessage());
            return "redirect:/accessory-detail/" + accessoryId;
        }

        redirectAttributes.addFlashAttribute("cartSuccessMessage",
                "Đã thêm phụ kiện \"" + accessory.getProductName() + "\" vào giỏ hàng!");
        return "redirect:/accessory-detail/" + accessoryId;
    }

    @PostMapping("/add-home")
    public String addToCartFromHome(
            @RequestParam("productId") Long productId,
            @RequestParam(value = "quantity", defaultValue = "1") int quantity,
            Principal principal,
            RedirectAttributes redirectAttributes) {

        if (principal == null) {
            redirectAttributes.addFlashAttribute("loginRequiredMessage",
                    "Vui lòng đăng nhập để thêm sản phẩm vào giỏ hàng.");
            return "redirect:/login?loginRequired=true";
        }

        cartService.addToCart(principal.getName(), productId, quantity);
        redirectAttributes.addFlashAttribute("cartSuccessMessage", "Đã thêm sản phẩm vào giỏ hàng!");
        return "redirect:/";
    }

    @PostMapping("/add-form")
    public String addToCartForm(
            @RequestParam("productId") Long productId,
            @RequestParam("slug") String slug,
            @RequestParam(value = "quantity", defaultValue = "1") int quantity,
            Principal principal,
            RedirectAttributes redirectAttributes) {

        if (principal == null) {
            redirectAttributes.addFlashAttribute("loginRequiredMessage",
                    "Vui lòng đăng nhập để thêm sản phẩm vào giỏ hàng.");
            return "redirect:/login";
        }

        cartService.addToCart(principal.getName(), productId, quantity);
        redirectAttributes.addFlashAttribute("cartSuccessMessage", "Đã thêm sản phẩm vào giỏ hàng!");
        return "redirect:/products/" + slug;
    }

    @PostMapping("/buy-now")
    public String buyNow(
            @RequestParam("productId") Long productId,
            @RequestParam(value = "quantity", defaultValue = "1") int quantity,
            Principal principal,
            RedirectAttributes redirectAttributes) {

        if (principal == null) {
            redirectAttributes.addFlashAttribute("loginRequiredMessage",
                    "Vui lòng đăng nhập để tiến hành mua hàng.");
            return "redirect:/login";
        }

        cartService.addToCart(principal.getName(), productId, quantity);
        return "redirect:/cart";
    }

    @PostMapping("/update")
    public String updateQuantity(
            @RequestParam("productId") Long productId,
            @RequestParam("quantity") int quantity,
            Principal principal,
            RedirectAttributes redirectAttributes) {

        if (principal == null)
            return "redirect:/login";

        cartService.updateQuantity(principal.getName(), productId, quantity);
        redirectAttributes.addFlashAttribute("cartToastMessage", "Đã cập nhật số lượng sản phẩm.");
        return "redirect:/cart";
    }

    @PostMapping("/remove")
    public String removeItem(
            @RequestParam("productId") Long productId,
            Principal principal,
            RedirectAttributes redirectAttributes) {

        if (principal == null)
            return "redirect:/login";

        cartService.removeItem(principal.getName(), productId);
        redirectAttributes.addFlashAttribute("cartToastMessage", "Đã xóa sản phẩm khỏi giỏ hàng.");
        return "redirect:/cart";
    }

    @PostMapping("/clear")
    public String clearCart(Principal principal, RedirectAttributes redirectAttributes) {
        if (principal == null)
            return "redirect:/login";

        cartService.clearCart(principal.getName());
        redirectAttributes.addFlashAttribute("cartToastMessage", "Đã dọn trống giỏ hàng.");
        return "redirect:/cart";
    }

    private BigDecimal calculateStudentDiscount(boolean isApprovedStudent, BigDecimal subtotal) {
        if (!isApprovedStudent || subtotal == null || subtotal.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal tenPercent = subtotal
                .multiply(STUDENT_DISCOUNT_RATE)
                .setScale(0, RoundingMode.HALF_UP);
        return tenPercent.min(STUDENT_MAX_DISCOUNT).min(subtotal);
    }
}