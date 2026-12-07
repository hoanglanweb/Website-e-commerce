package com.example.electronics_store.Repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.example.electronics_store.Model.Product;
import com.example.electronics_store.Model.ProductCardDTO;

@Repository
public interface ProductRepository extends JpaRepository<Product, Long> {

    Optional<Product> findBySlug(String slug);

    boolean existsByProductCodeIgnoreCase(String productCode);

    boolean existsByProductNameIgnoreCase(String productName);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Product p
            SET p.stockQuantity = COALESCE(p.stockQuantity, 0) - :qty,
                p.updatedAt = CURRENT_TIMESTAMP
            WHERE p.id = :productId
              AND COALESCE(p.stockQuantity, 0) >= :qty
            """)
    int decreaseStockIfEnough(@Param("productId") Long productId, @Param("qty") int qty);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Product p
            SET p.stockQuantity = COALESCE(p.stockQuantity, 0) + :qty,
                p.updatedAt = CURRENT_TIMESTAMP
            WHERE p.id = :productId
            """)
    int increaseStock(@Param("productId") Long productId, @Param("qty") int qty);

    @Query("""
            SELECT new com.example.electronics_store.Model.ProductCardDTO(
                p.id,
                null,
                p.productCode,
                p.productName,
                p.slug,
                p.configurationSummary,
                b.brandName,
                c.categoryName,
                p.basePrice,
                pi.imageUrl,
                pi.altText
            )
            FROM Product p
            LEFT JOIN p.brand b
            LEFT JOIN p.category c
            LEFT JOIN ProductImage pi ON pi.product.id = p.id AND pi.primary = true
            WHERE p.status = true
            ORDER BY p.id DESC
            """)
    List<ProductCardDTO> findAllActiveProductCards();

    @Query(value = """
            SELECT new com.example.electronics_store.Model.ProductCardDTO(
                p.id,
                null,
                p.productCode,
                p.productName,
                p.slug,
                p.configurationSummary,
                b.brandName,
                c.categoryName,
                p.basePrice,
                pi.imageUrl,
                pi.altText
            )
            FROM Product p
            LEFT JOIN p.brand b
            LEFT JOIN p.category c
            LEFT JOIN ProductImage pi ON pi.product.id = p.id AND pi.primary = true
            WHERE p.status = true
              AND (:brandName IS NULL OR UPPER(b.brandName) = UPPER(:brandName))
              AND (:categoryName IS NULL OR UPPER(c.categoryName) LIKE CONCAT('%', UPPER(:categoryName), '%'))
              AND (:kw1 IS NULL OR (
                    UPPER(p.productName) LIKE CONCAT('%', :kw1, '%')
                    OR UPPER(COALESCE(p.configurationSummary, '')) LIKE CONCAT('%', :kw1, '%')
                    OR UPPER(COALESCE(b.brandName, '')) LIKE CONCAT('%', :kw1, '%')
                    OR EXISTS (
                        SELECT 1 FROM ProductSpecification s
                        WHERE s.product.id = p.id AND UPPER(s.specValue) LIKE CONCAT('%', :kw1, '%')
                    )
              ))
              AND (:kw2 IS NULL OR (
                    UPPER(p.productName) LIKE CONCAT('%', :kw2, '%')
                    OR UPPER(COALESCE(p.configurationSummary, '')) LIKE CONCAT('%', :kw2, '%')
                    OR UPPER(COALESCE(b.brandName, '')) LIKE CONCAT('%', :kw2, '%')
                    OR EXISTS (
                        SELECT 1 FROM ProductSpecification s
                        WHERE s.product.id = p.id AND UPPER(s.specValue) LIKE CONCAT('%', :kw2, '%')
                    )
              ))
              AND (:kw3 IS NULL OR (
                    UPPER(p.productName) LIKE CONCAT('%', :kw3, '%')
                    OR UPPER(COALESCE(p.configurationSummary, '')) LIKE CONCAT('%', :kw3, '%')
                    OR UPPER(COALESCE(b.brandName, '')) LIKE CONCAT('%', :kw3, '%')
                    OR EXISTS (
                        SELECT 1 FROM ProductSpecification s
                        WHERE s.product.id = p.id AND UPPER(s.specValue) LIKE CONCAT('%', :kw3, '%')
                    )
              ))
            """, countQuery = """
            SELECT COUNT(p.id)
            FROM Product p
            LEFT JOIN p.brand b
            LEFT JOIN p.category c
            WHERE p.status = true
              AND (:brandName IS NULL OR UPPER(b.brandName) = UPPER(:brandName))
              AND (:categoryName IS NULL OR UPPER(c.categoryName) LIKE CONCAT('%', UPPER(:categoryName), '%'))
              AND (:kw1 IS NULL OR (
                    UPPER(p.productName) LIKE CONCAT('%', :kw1, '%')
                    OR UPPER(COALESCE(p.configurationSummary, '')) LIKE CONCAT('%', :kw1, '%')
                    OR UPPER(COALESCE(b.brandName, '')) LIKE CONCAT('%', :kw1, '%')
                    OR EXISTS (
                        SELECT 1 FROM ProductSpecification s
                        WHERE s.product.id = p.id AND UPPER(s.specValue) LIKE CONCAT('%', :kw1, '%')
                    )
              ))
              AND (:kw2 IS NULL OR (
                    UPPER(p.productName) LIKE CONCAT('%', :kw2, '%')
                    OR UPPER(COALESCE(p.configurationSummary, '')) LIKE CONCAT('%', :kw2, '%')
                    OR UPPER(COALESCE(b.brandName, '')) LIKE CONCAT('%', :kw2, '%')
                    OR EXISTS (
                        SELECT 1 FROM ProductSpecification s
                        WHERE s.product.id = p.id AND UPPER(s.specValue) LIKE CONCAT('%', :kw2, '%')
                    )
              ))
              AND (:kw3 IS NULL OR (
                    UPPER(p.productName) LIKE CONCAT('%', :kw3, '%')
                    OR UPPER(COALESCE(p.configurationSummary, '')) LIKE CONCAT('%', :kw3, '%')
                    OR UPPER(COALESCE(b.brandName, '')) LIKE CONCAT('%', :kw3, '%')
                    OR EXISTS (
                        SELECT 1 FROM ProductSpecification s
                        WHERE s.product.id = p.id AND UPPER(s.specValue) LIKE CONCAT('%', :kw3, '%')
                    )
              ))
            """)
    Page<ProductCardDTO> searchSmartProductCards(
            @Param("brandName") String brandName,
            @Param("categoryName") String categoryName,
            @Param("kw1") String kw1,
            @Param("kw2") String kw2,
            @Param("kw3") String kw3,
            Pageable pageable);
}