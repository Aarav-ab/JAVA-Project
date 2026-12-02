package com.nagrikconnect.service;

import com.nagrikconnect.config.AppConfig.CacheManager;
import com.nagrikconnect.exception.NagrikException;
import com.nagrikconnect.exception.NagrikException.AuthenticationException;
import com.nagrikconnect.exception.NagrikException.AuthorizationException;
import com.nagrikconnect.exception.NagrikException.ResourceNotFoundException;
import com.nagrikconnect.exception.NagrikException.ValidationException;
import com.nagrikconnect.model.User;
import com.nagrikconnect.model.User.CitizenUser;
import com.nagrikconnect.model.User.Role;
import com.nagrikconnect.repository.JdbcUserRepository;
import com.nagrikconnect.util.AppUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Handles citizen registration, role-verified login, profile updates, and BCrypt password management.
 */
public class AuthService {

    private final JdbcUserRepository userRepository;

    public AuthService() {
        this(new JdbcUserRepository());
    }

    public AuthService(JdbcUserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public User register(String name, String email, String phone,
                         String addressLine1, String addressLine2,
                         String city, String state, String pincode,
                         String password, String confirmPassword) throws NagrikException {
        if (name == null || name.isBlank()) throw new ValidationException("Please enter your full name.");
        String cleanEmail = email == null ? "" : email.trim().toLowerCase();
        if (!AppUtils.isValidEmail(cleanEmail)) {
            throw new ValidationException("Please enter a valid email address (e.g. name@example.com).");
        }
        String cleanPhone = AppUtils.normalizePhone(phone);
        if (!cleanPhone.isEmpty() && !AppUtils.isValidPhone(cleanPhone)) {
            throw new ValidationException("Please enter a valid 10-digit contact number.");
        }
        if (addressLine1 == null || addressLine1.isBlank()) throw new ValidationException("Please enter Address Line 1.");
        if (city == null || city.isBlank()) throw new ValidationException("Please enter your city.");
        if (state == null || state.isBlank()) throw new ValidationException("Please enter your state.");
        String cleanPin = pincode == null ? "" : pincode.trim();
        if (!AppUtils.isValidPincode(cleanPin)) {
            throw new ValidationException("PIN code must be a valid 6-digit number.");
        }
        if (!AppUtils.isStrongPassword(password)) {
            throw new ValidationException("Password must be at least 8 characters long, contain at least 1 uppercase letter, 1 number, and 1 special character.");
        }
        if (confirmPassword != null && !password.equals(confirmPassword)) {
            throw new ValidationException("Passwords do not match. Please verify both password fields.");
        }
        if (userRepository.findByEmail(cleanEmail).isPresent()) {
            throw new ValidationException("An account with this email already exists.");
        }

        CitizenUser user = new CitizenUser();
        user.setEmail(cleanEmail);
        user.setPasswordHash(AppUtils.hashPassword(password));
        user.setName(name.trim());
        user.setPhone(cleanPhone.isEmpty() ? null : cleanPhone);
        user.setAddressLine1(addressLine1.trim());
        user.setAddressLine2(addressLine2 != null && !addressLine2.isBlank() ? addressLine2.trim() : null);
        user.setCity(city.trim());
        user.setState(state.trim());
        user.setPincode(cleanPin);
        user.setAddress(buildCombinedAddress(user.getAddressLine1(), user.getAddressLine2(),
                user.getCity(), user.getState(), user.getPincode()));
        user.setWardId("ward-14");
        return userRepository.save(user);
    }

    public User login(String identifier, String password, Role requestedRole) throws NagrikException {
        if (identifier == null || identifier.isBlank() || password == null || password.isEmpty()) {
            throw new ValidationException("Please enter your email and password.");
        }
        String cleanIdentifier = identifier.trim();
        Optional<User> optUser = cleanIdentifier.contains("@")
                ? userRepository.findByEmail(cleanIdentifier.toLowerCase())
                : userRepository.findByEmailOrPhone(cleanIdentifier);

        User user = optUser.orElseThrow(() -> new AuthenticationException("Invalid email or password."));
        if (user.getPasswordHash() == null || user.getPasswordHash().isBlank()) {
            throw new AuthenticationException("This account uses federated sign-in and does not have a local password.");
        }
        if (!AppUtils.verifyPassword(password, user.getPasswordHash())) {
            throw new AuthenticationException("Invalid email or password.");
        }
        if (requestedRole != null) {
            boolean matches = requestedRole.isAdminEquivalent()
                    ? user.getRole().isAdminEquivalent()
                    : user.getRole() == Role.CITIZEN;
            if (!matches) {
                throw new AuthorizationException("Access denied. This account has role '" + user.getRole().getCode()
                        + "', but you are attempting to log in as '" + requestedRole.getCode() + "'.");
            }
        }
        SessionManager.getInstance().setCurrentUser(user);
        return user;
    }

    public User updateProfile(String userId, String name, String phone,
                              String addressLine1, String addressLine2,
                              String city, String state, String pincode) throws NagrikException {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found."));
        if (name == null || name.isBlank()) throw new ValidationException("Full name is required.");

        String cleanPhone = AppUtils.normalizePhone(phone);
        if (!cleanPhone.isEmpty() && !AppUtils.isValidPhone(cleanPhone)) {
            throw new ValidationException("Please enter a valid 10-digit contact number.");
        }
        String cleanPin = pincode == null ? "" : pincode.trim();
        if (!cleanPin.isEmpty() && !AppUtils.isValidPincode(cleanPin)) {
            throw new ValidationException("PIN code must be a valid 6-digit number.");
        }

        user.setName(name.trim());
        user.setPhone(cleanPhone.isEmpty() ? null : cleanPhone);
        user.setAddressLine1(trimOrNull(addressLine1));
        user.setAddressLine2(trimOrNull(addressLine2));
        user.setCity(trimOrNull(city));
        user.setState(trimOrNull(state));
        user.setPincode(cleanPin.isEmpty() ? null : cleanPin);
        user.setAddress(buildCombinedAddress(user.getAddressLine1(), user.getAddressLine2(),
                user.getCity(), user.getState(), user.getPincode()));

        User updated = userRepository.updateProfile(user);
        CacheManager.getInstance().invalidateAllOperationalCaches();
        User active = SessionManager.getInstance().getCurrentUser();
        if (active != null && active.getId().equals(updated.getId())) {
            SessionManager.getInstance().setCurrentUser(updated);
        }
        return updated;
    }

    public void changePassword(String userId, String oldPassword, String newPassword) throws NagrikException {
        if (oldPassword == null || oldPassword.isEmpty() || newPassword == null || newPassword.isEmpty()) {
            throw new ValidationException("Current password and new password are required.");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found."));
        if (user.getPasswordHash() == null || user.getPasswordHash().isBlank()) {
            throw new ValidationException("This account does not have a local password.");
        }
        if (!AppUtils.verifyPassword(oldPassword, user.getPasswordHash())) {
            throw new AuthenticationException("Current password does not match. Please verify your old password.");
        }
        if (!AppUtils.isStrongPassword(newPassword)) {
            throw new ValidationException("New password must be at least 8 characters long, contain at least 1 uppercase letter, 1 number, and 1 special character.");
        }
        if (oldPassword.equals(newPassword)) {
            throw new ValidationException("New password cannot be identical to the current password.");
        }
        String newHash = AppUtils.hashPassword(newPassword);
        userRepository.updatePasswordHash(user.getId(), newHash);
        user.setPasswordHash(newHash);
    }

    public boolean verifyPassword(String userId, String password) {
        if (userId == null || password == null) return false;
        return userRepository.findById(userId)
                .map(u -> AppUtils.verifyPassword(password, u.getPasswordHash()))
                .orElse(false);
    }

    private static String trimOrNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private static String buildCombinedAddress(String... parts) {
        List<String> nonEmpty = new ArrayList<>();
        for (String p : parts) {
            if (p != null && !p.isBlank()) nonEmpty.add(p.trim());
        }
        return nonEmpty.isEmpty() ? null : String.join(", ", nonEmpty);
    }
}
