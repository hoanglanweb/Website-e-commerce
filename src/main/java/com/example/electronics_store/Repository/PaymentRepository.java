package com.example.electronics_store.Repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.electronics_store.Model.Payment;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    List<Payment> findByUser_IdOrderByPaidAtDesc(Long userId);
}