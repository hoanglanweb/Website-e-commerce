package com.example.electronics_store.Repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.example.electronics_store.Model.CartItem;

@Repository
public interface CartItemRepository extends JpaRepository<CartItem, Long> {

    Optional<CartItem> findByCartIdAndProductId(Long cartId, Long productId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM CartItem ci WHERE ci.cart.id = :cartId")
    void deleteByCartId(@Param("cartId") Long cartId);

    @Query("""
            SELECT ci
            FROM CartItem ci
            JOIN FETCH ci.product p
            LEFT JOIN FETCH p.brand
            LEFT JOIN FETCH p.category
            WHERE ci.cart.id = :cartId
            ORDER BY ci.id DESC
            """)
    List<CartItem> findAllDetailedByCartId(@Param("cartId") Long cartId);
}