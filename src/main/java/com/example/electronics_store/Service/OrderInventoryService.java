package com.example.electronics_store.Service;

import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.electronics_store.Model.Order;
import com.example.electronics_store.Model.OrderItem;
import com.example.electronics_store.Repository.OrderRepository;
import com.example.electronics_store.Repository.ProductRepository;

@Service
public class OrderInventoryService {

    private static final Set<String> DELIVERED_LIKE_STATUSES = Set.of("DELIVERED", "COMPLETED");

    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;

    public OrderInventoryService(ProductRepository productRepository,
                                 OrderRepository orderRepository) {
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
    }

    @Transactional
    public void syncStockOnStatusChange(Order orderParam, String oldStatus, String newStatus) {
        if (orderParam == null || orderParam.getId() == null) return;

        Order order = orderRepository.findByIdWithItems(orderParam.getId())
                .orElse(orderParam);

        String next = newStatus != null ? newStatus.trim().toUpperCase() : "PENDING";

        if (DELIVERED_LIKE_STATUSES.contains(next)) {
            if (!order.isStockDeducted()) {
                deductStockForOrder(order);
                order.setStockDeducted(true);
                orderRepository.save(order);
            }
        } else if ("CANCELLED".equals(next)) {
            if (order.isStockDeducted()) {
                restoreStockForOrder(order);
                order.setStockDeducted(false);
                orderRepository.save(order);
            }
        }
    }

    private void deductStockForOrder(Order order) {
        if (order.getItems() == null || order.getItems().isEmpty()) {
            return;
        }

        for (OrderItem item : order.getItems()) {
            int qty = item.getQuantity() != null ? item.getQuantity() : 0;
            if (qty <= 0) continue;

            if (item.getProduct() != null && item.getProduct().getId() != null) {
                int updated = productRepository.decreaseStockIfEnough(item.getProduct().getId(), qty);
                if (updated == 0) {
                    throw new IllegalStateException(
                            "Sản phẩm không đủ tồn kho cho đơn " + order.getOrderCode()
                    );
                }
            }
        }
    }

    private void restoreStockForOrder(Order order) {
        if (order.getItems() == null || order.getItems().isEmpty()) {
            return;
        }

        for (OrderItem item : order.getItems()) {
            int qty = item.getQuantity() != null ? item.getQuantity() : 0;
            if (qty <= 0) continue;

            if (item.getProduct() != null && item.getProduct().getId() != null) {
                productRepository.increaseStock(item.getProduct().getId(), qty);
            }
        }
    }
}