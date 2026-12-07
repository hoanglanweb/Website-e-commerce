package com.example.electronics_store.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.springframework.stereotype.Service;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Service
public class RecentlyViewedService {

    public static final String COOKIE_NAME = "RECENTLY_VIEWED";

    public static record ViewedEntry(Long id, String type) {
    }

    public void recordView(HttpServletRequest request,
                           HttpServletResponse response,
                           Long id,
                           String type) {
        if (id == null || type == null || type.isBlank()) {
            return;
        }
        String entry = id + ":" + type.trim().toUpperCase();

        List<String> items = new ArrayList<>(readRawEntries(request));
        items.removeIf(item -> item.equalsIgnoreCase(entry));
        items.add(0, entry);
        if (items.size() > 12) {
            items = items.subList(0, 12);
        }

        Cookie cookie = new Cookie(COOKIE_NAME, String.join("|", items));
        cookie.setPath("/");
        cookie.setMaxAge(60 * 60 * 24 * 30);
        cookie.setHttpOnly(true);
        response.addCookie(cookie);
    }

    public void clear(HttpServletResponse response) {
        Cookie cookie = new Cookie(COOKIE_NAME, "");
        cookie.setPath("/");
        cookie.setMaxAge(0);
        cookie.setHttpOnly(true);
        response.addCookie(cookie);
    }

    public List<ViewedEntry> getEntries(HttpServletRequest request) {
        List<ViewedEntry> result = new ArrayList<>();
        for (String raw : readRawEntries(request)) {
            String[] parts = raw.split(":", 2);
            if (parts.length == 2) {
                try {
                    result.add(new ViewedEntry(Long.parseLong(parts[0]), parts[1]));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return result;
    }

    private List<String> readRawEntries(HttpServletRequest request) {
        if (request.getCookies() == null) {
            return List.of();
        }
        return Arrays.stream(request.getCookies())
                .filter(c -> COOKIE_NAME.equals(c.getName()) && c.getValue() != null && !c.getValue().isBlank())
                .findFirst()
                .map(c -> Arrays.asList(c.getValue().split("\\|")))
                .orElse(List.of());
    }
}