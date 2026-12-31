package com.econovafx.modules.core.ui.controller;

import com.econovafx.modules.core.model.User;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Display-ready snapshot of a user profile, so the profile controller only has
 * to move values into labels.
 */
public record ProfileSummary(
        String username,
        String email,
        String role,
        String fullName,
        String company,
        String status,
        String lastLogin) {

    private static final String NOT_AVAILABLE = "—";
    private static final DateTimeFormatter LAST_LOGIN_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    public static ProfileSummary empty() {
        return new ProfileSummary(NOT_AVAILABLE, NOT_AVAILABLE, NOT_AVAILABLE,
                NOT_AVAILABLE, NOT_AVAILABLE, NOT_AVAILABLE, NOT_AVAILABLE);
    }

    public static ProfileSummary from(User user) {
        if (user == null) {
            return empty();
        }
        return new ProfileSummary(
                valueOrDash(user.getUsername()),
                valueOrDash(user.getEmail()),
                roleLabel(user.getRole()),
                valueOrDash(user.getFullName()),
                user.getCompany() != null ? valueOrDash(user.getCompany().getName()) : NOT_AVAILABLE,
                statusLabel(user),
                formatLastLogin(user.getLastLogin()));
    }

    static String roleLabel(User.UserRole role) {
        if (role == null) {
            return NOT_AVAILABLE;
        }
        return switch (role) {
            case ADMIN -> "Administrador";
            case ACCOUNTANT -> "Contador";
            case USER -> "Usuario";
            case VIEWER -> "Visualizador";
        };
    }

    static String statusLabel(User user) {
        String status = user.getStatus();
        if (status != null && !status.isBlank()) {
            return switch (status.trim().toUpperCase(Locale.ROOT)) {
                case "ACTIVE" -> "Activo";
                case "INACTIVE" -> "Inactivo";
                case "SUSPENDED" -> "Suspendido";
                default -> status.trim();
            };
        }
        return Boolean.FALSE.equals(user.getIsActive()) ? "Inactivo" : "Activo";
    }

    static String formatLastLogin(LocalDateTime lastLogin) {
        return lastLogin == null ? NOT_AVAILABLE : LAST_LOGIN_FORMAT.format(lastLogin);
    }

    private static String valueOrDash(String value) {
        return value == null || value.isBlank() ? NOT_AVAILABLE : value;
    }
}
