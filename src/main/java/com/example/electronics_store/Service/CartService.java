package com.example.electronics_store.Service;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.electronics_store.Model.Accessory;
import com.example.electronics_store.Model.Cart;
import com.example.electronics_store.Model.CartItem;
import com.example.electronics_store.Model.CartItemDTO;
import com.example.electronics_store.Model.Product;
import com.example.electronics_store.Model.ProductImage;
import com.example.electronics_store.Model.User;
import com.example.electronics_store.Repository.AccessoryRepository;
import com.example.electronics_store.Repository.CartItemRepository;
import com.example.electronics_store.Repository.CartRepository;
import com.example.electronics_store.Repository.ProductImageRepository;
import com.example.electronics_store.Repository.ProductRepository;
import com.example.electronics_store.Repository.UserRepository;

@Service
public class CartService {

    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final ProductImageRepository productImageRepository;
    private final AccessoryRepository accessoryRepository;

    public CartService(CartRepository cartRepository,
                       CartItemRepository cartItemRepository,
                       UserRepository userRepository,
                       ProductRepository productRepository,
                       ProductImageRepository productImageRepository,
                       AccessoryRepository accessoryRepository) {
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.productImageRepository = productImageRepository;
        this.accessoryRepository = accessoryRepository;
    }

    private Cart getOrCreateCart(String userEmail) {
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy tài khoản: " + userEmail));

        return cartRepository.findByUserId(user.getId())
                .orElseGet(() -> {
                    Cart newCart = new Cart();
                    newCart.setUser(user);
                    return cartRepository.save(newCart);
                });
    }

    private String normalizeImageUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return "/uploads/img/H1M-014VN.webp";
        }
        String trimmed = rawUrl.trim();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://") || trimmed.startsWith("data:")) {
            return trimmed;
        }
        return "/uploads/img/" + trimmed.replaceFirst("^/?uploads/img/", "");
    }

    @Transactional
    public void addToCart(String userEmail, Long productId, int quantity) {
        if (userEmail == null || productId == null || quantity <= 0) return;

        Cart cart = getOrCreateCart(userEmail);
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new IllegalArgumentException("Sản phẩm không tồn tại."));

        CartItem item = cartItemRepository.findByCartIdAndProductId(cart.getId(), productId)
                .orElse(null);

        if (item != null) {
            item.setQuantity(item.getQuantity() + quantity);
        } else {
            item = new CartItem();
            item.setCart(cart);
            item.setProduct(product);
            item.setQuantity(quantity);
        }
        cartItemRepository.save(item);
    }

    @Transactional
    public void addAccessoryToCart(String userEmail, Long accessoryId, int quantity) {
        if (userEmail == null || accessoryId == null || quantity <= 0) return;

        Cart cart = getOrCreateCart(userEmail);
        Accessory accessory = accessoryRepository.findById(accessoryId)
                .orElseThrow(() -> new IllegalArgumentException("Phụ kiện không tồn tại."));

        int availableStock = accessory.getStockQuantity() != null ? accessory.getStockQuantity() : 0;
        if (availableStock <= 0) {
            throw new IllegalStateException("Phụ kiện hiện đã hết hàng.");
        }

        int safeQty = Math.min(quantity, availableStock);

        // Nếu CartItem có field accessoryId và CartItemRepository có findByCartIdAndAccessoryId(Long cartId, Long accessoryId):
        // CartItem existing = cartItemRepository.findByCartIdAndAccessoryId(cart.getId(), accessoryId).orElse(null);
        // if (existing != null) {
        //     existing.setQuantity(Math.min(availableStock, existing.getQuantity() + safeQty));
        //     cartItemRepository.save(existing);
        //     return;
        // }

        CartItem item = new CartItem();
        item.setCart(cart);
        item.setQuantity(safeQty);
        // Nếu CartItem có setter setAccessoryId(Long): item.setAccessoryId(accessory.getId());
        cartItemRepository.save(item);
    }

    @Transactional
    public void updateQuantity(String userEmail, Long productId, int quantity) {
        if (userEmail == null || productId == null) return;

        Cart cart = getOrCreateCart(userEmail);
        CartItem item = cartItemRepository.findByCartIdAndProductId(cart.getId(), productId)
                .orElse(null);
        if (item == null) return;

        if (quantity <= 0) {
            cartItemRepository.delete(item);
        } else {
            item.setQuantity(quantity);
            cartItemRepository.save(item);
        }
    }

    @Transactional
    public void removeItem(String userEmail, Long productId) {
        if (userEmail == null || productId == null) return;

        Cart cart = getOrCreateCart(userEmail);
        CartItem item = cartItemRepository.findByCartIdAndProductId(cart.getId(), productId)
                .orElse(null);
        if (item != null) {
            cartItemRepository.delete(item);
        }
    }

    @Transactional
    public void clearCart(String userEmail) {
        if (userEmail == null) return;

        Cart cart = getOrCreateCart(userEmail);
        cartItemRepository.deleteByCartId(cart.getId());
    }

    @Transactional(readOnly = true)
    public List<CartItemDTO> getCartItems(String userEmail) {
        if (userEmail == null) return Collections.emptyList();

        User user = userRepository.findByEmail(userEmail).orElse(null);
        if (user == null) return Collections.emptyList();

        Cart cart = cartRepository.findByUserId(user.getId()).orElse(null);
        if (cart == null) return Collections.emptyList();

        List<CartItem> items = cartItemRepository.findAllDetailedByCartId(cart.getId());

        return items.stream()
                .filter(ci -> ci.getProduct() != null)
                .map(ci -> {
                    Product p = ci.getProduct();

                    BigDecimal originalPrice = p.getBasePrice();
                    BigDecimal unitPrice = p.getBasePrice();
                    String config = p.getConfigurationSummary();
                    String brandName = p.getBrand() != null ? p.getBrand().getBrandName() : "";

                    String rawImageUrl = productImageRepository.findByProductIdAndPrimaryTrue(p.getId())
                            .map(ProductImage::getImageUrl)
                            .orElseGet(() -> {
                                List<ProductImage> imgs = productImageRepository.findByProductIdOrderByDisplayOrderAsc(p.getId());
                                return !imgs.isEmpty() ? imgs.get(0).getImageUrl() : null;
                            });
                    String imageUrl = normalizeImageUrl(rawImageUrl);

                    return new CartItemDTO(
                            ci.getId(),
                            null,
                            p.getId(),
                            brandName,
                            p.getProductName(),
                            p.getSlug(),
                            p.getProductCode(),
                            p.getProductName(),
                            config,
                            imageUrl,
                            originalPrice,
                            unitPrice != null ? unitPrice : BigDecimal.ZERO,
                            ci.getQuantity()
                    );
                }).toList();
    }

    @Transactional(readOnly = true)
    public int getTotalQuantity(String userEmail) {
        return getCartItems(userEmail).stream()
                .mapToInt(CartItemDTO::getQuantity)
                .sum();
    }

    @Transactional(readOnly = true)
    public BigDecimal getTotalAmount(String userEmail) {
        return getCartItems(userEmail).stream()
                .map(CartItemDTO::getSubtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Transactional(readOnly = true)
    public BigDecimal getTotalSavings(String userEmail) {
        return getCartItems(userEmail).stream()
                .map(item -> item.getSavingsPerUnit().multiply(BigDecimal.valueOf(item.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}