package com.example.electronics_store.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.electronics_store.Model.Voucher;

public interface VoucherRepository extends JpaRepository<Voucher, Long> {

    Optional<Voucher> findByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCase(String code);

    @Query("""
        SELECT v FROM Voucher v
        WHERE v.status = true
          AND v.startDate <= :now
          AND v.endDate >= :now
          AND (v.usageLimit IS NULL OR v.usedCount < v.usageLimit)
        ORDER BY v.endDate ASC
        """)
    List<Voucher> findAllAvailable(@Param("now") LocalDateTime now);
}