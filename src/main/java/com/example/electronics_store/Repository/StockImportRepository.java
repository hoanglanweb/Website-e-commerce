package com.example.electronics_store.Repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.electronics_store.Model.StockImport;

public interface StockImportRepository extends JpaRepository<StockImport, Long> {
    List<StockImport> findAllByOrderByImportedAtDesc();
    Optional<StockImport> findFirstByProduct_IdOrderByImportedAtDescIdDesc(Long productId);
}