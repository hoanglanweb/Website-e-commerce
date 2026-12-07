package com.example.electronics_store.Repository; // đổi đúng chữ hoa/thường theo thư mục Repository

import com.example.electronics_store.Model.Accessory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface AccessoryRepository extends JpaRepository<Accessory, Long> {

    @Query("""
        SELECT a FROM Accessory a
        WHERE (a.status IS NULL OR a.status = true)
          AND (:keyword IS NULL OR :keyword = ''
               OR LOWER(a.productName) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(a.configurationSummary) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(a.productCode) LIKE LOWER(CONCAT('%', :keyword, '%')))
        ORDER BY a.id DESC
        """)
    List<Accessory> searchAccessories(@Param("keyword") String keyword);
}