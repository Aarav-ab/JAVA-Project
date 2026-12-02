package com.nagrikconnect.exception;

/**
 * Unified custom exception hierarchy for domain, authentication, validation, storage, and JDBC errors.
 */
public class NagrikException extends Exception {

    private final String errorCode;

    public NagrikException(String message) {
        this("NAGRIK_ERROR", message);
    }

    public NagrikException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public NagrikException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public static class AuthenticationException extends NagrikException {
        public AuthenticationException(String message) {
            super("AUTH_ERROR", message);
        }
    }

    public static class AuthorizationException extends NagrikException {
        public AuthorizationException(String message) {
            super("FORBIDDEN", message);
        }
    }

    public static class ValidationException extends NagrikException {
        public ValidationException(String message) {
            super("VALIDATION_ERROR", message);
        }
    }

    public static class ResourceNotFoundException extends NagrikException {
        public ResourceNotFoundException(String message) {
            super("NOT_FOUND", message);
        }
    }

    public static class FileStorageException extends NagrikException {
        public FileStorageException(String message) {
            super("STORAGE_ERROR", message);
        }

        public FileStorageException(String message, Throwable cause) {
            super("STORAGE_ERROR", message, cause);
        }
    }

    public static class DatabaseException extends RuntimeException {
        public DatabaseException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
