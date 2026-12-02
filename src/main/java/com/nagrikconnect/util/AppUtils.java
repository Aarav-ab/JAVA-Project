package com.nagrikconnect.util;

import org.mindrot.jbcrypt.BCrypt;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Consolidated utility helpers for validation, BCrypt password hashing, and ISO/display date formatting.
 */
public final class AppUtils {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}$");
    private static final Pattern PINCODE_PATTERN = Pattern.compile("^\\d{6}$");
    private static final Pattern UPPER_PATTERN = Pattern.compile(".*[A-Z].*");
    private static final Pattern DIGIT_PATTERN = Pattern.compile(".*[0-9].*");
    private static final Pattern SPECIAL_PATTERN = Pattern.compile(".*[^A-Za-z0-9].*");

    private static final DateTimeFormatter DISPLAY_DATE =
            DateTimeFormatter.ofPattern("d MMM, yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter DISPLAY_DATE_TIME =
            DateTimeFormatter.ofPattern("d MMM yyyy, hh:mm a", Locale.ENGLISH);

    private AppUtils() {
    }

    // --- Validation ---

    public static boolean isValidEmail(String email) {
        return email != null && EMAIL_PATTERN.matcher(email.trim()).matches();
    }

    public static String normalizePhone(String raw) {
        return raw == null ? "" : raw.trim();
    }

    public static boolean isValidPhone(String phone) {
        if (phone == null || phone.isBlank()) return false;
        String digits = phone.replaceAll("\\D", "");
        return digits.length() >= 10 && digits.length() <= 15;
    }

    public static boolean isValidPincode(String pincode) {
        return pincode != null && PINCODE_PATTERN.matcher(pincode.trim()).matches();
    }

    public static PasswordCheck checkPasswordStrength(String password) {
        if (password == null) return new PasswordCheck(false, false, false, false);
        return new PasswordCheck(
                password.length() >= 8,
                UPPER_PATTERN.matcher(password).matches(),
                DIGIT_PATTERN.matcher(password).matches(),
                SPECIAL_PATTERN.matcher(password).matches()
        );
    }

    public static boolean isStrongPassword(String password) {
        return checkPasswordStrength(password).isValid();
    }

    public static String computeInitials(String fullName) {
        if (fullName == null || fullName.isBlank()) return "NC";
        String[] parts = fullName.trim().split("\\s+");
        if (parts.length >= 2) {
            return ("" + parts[0].charAt(0) + parts[parts.length - 1].charAt(0)).toUpperCase();
        }
        String trimmed = fullName.trim();
        return trimmed.substring(0, Math.min(2, trimmed.length())).toUpperCase();
    }

    public static final class PasswordCheck {
        private final boolean minLength;
        private final boolean hasUpperCase;
        private final boolean hasNumber;
        private final boolean hasSpecialChar;

        public PasswordCheck(boolean minLength, boolean hasUpperCase, boolean hasNumber, boolean hasSpecialChar) {
            this.minLength = minLength;
            this.hasUpperCase = hasUpperCase;
            this.hasNumber = hasNumber;
            this.hasSpecialChar = hasSpecialChar;
        }

        public boolean hasMinLength() { return minLength; }
        public boolean hasUpperCase() { return hasUpperCase; }
        public boolean hasNumber() { return hasNumber; }
        public boolean hasSpecialChar() { return hasSpecialChar; }
        public boolean isValid() { return minLength && hasUpperCase && hasNumber && hasSpecialChar; }
    }

    // --- BCrypt Password Hashing ---

    public static String hashPassword(String plainPassword) {
        return BCrypt.hashpw(plainPassword, BCrypt.gensalt(10));
    }

    public static boolean verifyPassword(String plainPassword, String storedHash) {
        if (plainPassword == null || storedHash == null || storedHash.isBlank()) return false;
        try {
            String normalized = storedHash;
            if (normalized.startsWith("$2b$") || normalized.startsWith("$2y$")) {
                normalized = "$2a$" + normalized.substring(4);
            }
            return BCrypt.checkpw(plainPassword, normalized);
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    // --- Date & Time Formatting ---

    public static String toIsoString(LocalDateTime ldt) {
        return ldt == null ? null : ldt.atZone(ZoneId.systemDefault()).toInstant().toString();
    }

    public static LocalDateTime parseIso(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return LocalDateTime.ofInstant(Instant.parse(raw.trim()), ZoneId.systemDefault());
        } catch (Exception ignored) {
            try {
                return LocalDateTime.parse(raw.trim());
            } catch (Exception ex) {
                return null;
            }
        }
    }

    public static String formatDisplayDate(LocalDateTime ldt) {
        return ldt == null ? "Recently" : DISPLAY_DATE.format(ldt);
    }

    public static String formatDisplayDateTime(LocalDateTime ldt) {
        return ldt == null ? "Recently" : DISPLAY_DATE_TIME.format(ldt);
    }
}
