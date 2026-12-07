package com.example.electronics_store.Controller;

import java.security.Principal;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import com.example.electronics_store.Model.User;
import com.example.electronics_store.Repository.UserRepository;

@ControllerAdvice
public class GlobalViewAdvice {

    private final UserRepository userRepository;

    public GlobalViewAdvice(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @ModelAttribute("isAdmin")
    public boolean populateIsAdmin(Authentication authentication, Principal principal) {
        if (authentication != null && authentication.isAuthenticated()) {
            boolean hasAdmin = authentication.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority)
                    .anyMatch(auth -> auth != null &&
                            (auth.equalsIgnoreCase("ROLE_ADMIN") || auth.equalsIgnoreCase("ADMIN")));
            if (hasAdmin) {
                return true;
            }
        }

        if (principal != null && principal.getName() != null) {
            return userRepository.findByEmail(principal.getName())
                    .map(User::getRole)
                    .map(String::trim)
                    .map(role -> role.equalsIgnoreCase("ADMIN") || role.equalsIgnoreCase("ROLE_ADMIN"))
                    .orElse(false);
        }

        return false;
    }

    @ModelAttribute("currentUserFullName")
    public String populateCurrentUserFullName(Principal principal) {
        if (principal == null || principal.getName() == null) {
            return null;
        }
        return userRepository.findByEmail(principal.getName())
                .map(User::getEmail) // đổi thành getter họ tên nếu class User có getFullName()
                .orElse(principal.getName());
    }
}