package com.example.electronics_store.Repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.electronics_store.Model.User;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByEmailIgnoreCase(String email);

    @Query("""
        SELECT u FROM User u
        WHERE u.studentStatus IS NOT NULL
          AND UPPER(u.studentStatus) <> 'NONE'
          AND (:status IS NULL OR :status = '' OR :status = 'ALL' OR UPPER(u.studentStatus) = UPPER(:status))
        ORDER BY u.id DESC
        """)
    List<User> findStudentRegistrations(@Param("status") String status);
}