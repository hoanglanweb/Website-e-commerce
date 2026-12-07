package com.example.electronics_store.Controller;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.Principal;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.electronics_store.Model.CartItemDTO;
import com.example.electronics_store.Model.CheckoutDTO;
import com.example.electronics_store.Model.Order;
import com.example.electronics_store.Model.User;
import com.example.electronics_store.Model.Voucher;
import com.example.electronics_store.Repository.UserRepository;
import com.example.electronics_store.Repository.VoucherRepository;
import com.example.electronics_store.Service.CartService;
import com.example.electronics_store.Service.OrderService;

@Controller
@RequestMapping("/checkout")
public class CheckoutController {

    private static final BigDecimal STUDENT_DISCOUNT_RATE = new BigDecimal("0.10");
    private static final BigDecimal STUDENT_MAX_DISCOUNT = new BigDecimal("1000000");

    private final CartService cartService;
    private final OrderService orderService;
    private final UserRepository userRepository;
    private final VoucherRepository voucherRepository;

    public CheckoutController(CartService cartService,
                              OrderService orderService,
                              UserRepository userRepository,
                              VoucherRepository voucherRepository) {
        this.cartService = cartService;
        this.orderService = orderService;
        this.userRepository = userRepository;
        this.voucherRepository = voucherRepository;
    }

    private boolean isApprovedStudent(User user) {
        return user != null
                && user.getStudentStatus() != null
                && "APPROVED".equalsIgnoreCase(user.getStudentStatus().trim());
    }

    private BigDecimal calculateStudentDiscount(boolean approvedStudent, BigDecimal subtotal) {
        if (!approvedStudent || subtotal == null || subtotal.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal tenPercent = subtotal
                .multiply(STUDENT_DISCOUNT_RATE)
                .setScale(0, RoundingMode.HALF_UP);
        return tenPercent.min(STUDENT_MAX_DISCOUNT).min(subtotal);
    }

    // Hiển thị trang Thanh toán
    @GetMapping
    public String showCheckoutPage(
            @RequestParam(value = "voucherCode", required = false) String voucherCode,
            Principal principal,
            Model model) {

        if (principal == null) {
            return "redirect:/login?loginRequired=true";
        }

        String email = principal.getName();
        List<CartItemDTO> items = cartService.getCartItems(email);
        if (items.isEmpty()) {
            return "redirect:/cart";
        }

        User currentUser = userRepository.findByEmail(email).orElse(null);

        CheckoutDTO form;
        if (model.containsAttribute("checkoutForm")) {
            form = (CheckoutDTO) model.getAttribute("checkoutForm");
        } else {
            form = new CheckoutDTO();
            if (currentUser != null) {
                form.setRecipientName(currentUser.getFullName());
                form.setRecipientPhone(currentUser.getPhone());
            }
        }

        BigDecimal rawSubtotal = cartService.getTotalAmount(email);
        BigDecimal subtotal = rawSubtotal != null ? rawSubtotal : BigDecimal.ZERO;
        boolean approvedStudent = isApprovedStudent(currentUser);
        BigDecimal studentDiscount = calculateStudentDiscount(approvedStudent, subtotal);

        BigDecimal voucherDiscount = BigDecimal.ZERO;
        boolean voucherValid = false;
        String voucherMessage = null;

        if (voucherCode != null && !voucherCode.isBlank()) {
            String cleanCode = voucherCode.trim().toUpperCase();
            form.setApplyVoucher(true);
            form.setVoucherCode(cleanCode);

            Voucher voucher = voucherRepository.findByCodeIgnoreCase(cleanCode).orElse(null);
            if (voucher == null) {
                voucherMessage = "Mã voucher \"" + cleanCode + "\" không tồn tại.";
            } else if (!voucher.isValidForOrder(subtotal)) {
                voucherMessage = "Mã voucher \"" + cleanCode + "\" không khả dụng hoặc chưa đạt giá trị đơn tối thiểu.";
            } else {
                BigDecimal remainingAfterStudent = subtotal.subtract(studentDiscount).max(BigDecimal.ZERO);
                voucherDiscount = voucher.calculateDiscount(subtotal).min(remainingAfterStudent);
                voucherValid = true;
                voucherMessage = "Đã áp dụng mã " + voucher.getCode() + ".";
            }
        }

        BigDecimal finalTotal = subtotal
                .subtract(studentDiscount)
                .subtract(voucherDiscount)
                .max(BigDecimal.ZERO);

        model.addAttribute("checkoutForm", form);
        model.addAttribute("cartItems", items);
        model.addAttribute("totalQuantity", cartService.getTotalQuantity(email));
        model.addAttribute("subtotal", subtotal);
        model.addAttribute("isApprovedStudent", approvedStudent);
        model.addAttribute("studentVerificationStatus",
                currentUser != null && currentUser.getStudentStatus() != null ? currentUser.getStudentStatus() : "NONE");
        model.addAttribute("studentDiscount", studentDiscount);
        model.addAttribute("voucherDiscount", voucherDiscount);
        model.addAttribute("voucherValid", voucherValid);
        model.addAttribute("voucherMessage", voucherMessage);
        model.addAttribute("totalAmount", finalTotal);
        model.addAttribute("availableVouchers", voucherRepository.findAllAvailable(LocalDateTime.now()));
        return "Checkout/Checkout";
    }

    // Xử lý xác nhận đặt hàng
    @PostMapping
    public String processCheckout(
            @ModelAttribute("checkoutForm") CheckoutDTO checkoutForm,
            Principal principal,
            RedirectAttributes redirectAttributes) {

        if (principal == null) {
            return "redirect:/login?loginRequired=true";
        }

        try {
            Order createdOrder = orderService.placeOrder(principal.getName(), checkoutForm);
            return "redirect:/checkout/success/" + createdOrder.getOrderCode();
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("checkoutError", e.getMessage());
            redirectAttributes.addFlashAttribute("checkoutForm", checkoutForm);
            return "redirect:/checkout";
        }
    }

    // Trang thông báo Đặt hàng thành công
    @GetMapping("/success/{orderCode}")
    public String showOrderSuccess(
            @PathVariable("orderCode") String orderCode,
            Principal principal,
            Model model) {

        if (principal == null) {
            return "redirect:/login";
        }

        try {
            Order order = orderService.getOrderByCodeForUser(orderCode, principal.getName());
            model.addAttribute("order", order);
            return "Checkout/OrderSuccess";
        } catch (IllegalArgumentException e) {
            return "redirect:/";
        }
    }
}