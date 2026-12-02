package com.nagrikconnect.config;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Central application configuration and thread-safe TTL operational cache.
 */
public final class AppConfig {

    public static final String APP_NAME = "NagrikConnect";
    public static final String DEFAULT_WARD_ID = "ward-14";
    public static final String DEFAULT_PINCODE = "560038";
    public static final long MAX_UPLOAD_SIZE_BYTES = 25L * 1024L * 1024L;
    public static final int MAX_UPLOAD_FILES = 5;
    public static final long CACHE_TTL_MS = 15_000L;

    private static String jdbcUrl = "jdbc:sqlite:data/nagrikconnect.db";
    private static Path uploadDirectory = Paths.get("data", "uploads");

    private AppConfig() {
    }

    public static String getJdbcUrl() {
        String envDb = System.getenv("NAGRIK_DB_PATH");
        if (envDb != null && !envDb.isBlank()) {
            return envDb.startsWith("jdbc:") ? envDb : "jdbc:sqlite:" + envDb;
        }
        return jdbcUrl;
    }

    public static void setJdbcUrl(String customJdbcUrl) {
        jdbcUrl = customJdbcUrl;
    }

    public static Path getUploadDirectory() {
        String envUpload = System.getenv("NAGRIK_UPLOAD_DIR");
        if (envUpload != null && !envUpload.isBlank()) {
            return Paths.get(envUpload).toAbsolutePath();
        }
        return uploadDirectory.toAbsolutePath();
    }

    public static void setUploadDirectory(Path customDir) {
        uploadDirectory = customDir;
    }

    /**
     * Thread-safe in-memory TTL cache for complaints, workers, and analytics.
     */
    public static final class CacheManager {

        private static final CacheManager INSTANCE = new CacheManager();

        private static final class CacheEntry {
            final Object value;
            final long expiresAtMillis;

            CacheEntry(Object value, long expiresAtMillis) {
                this.value = value;
                this.expiresAtMillis = expiresAtMillis;
            }
        }

        private final Map<String, CacheEntry> store = new ConcurrentHashMap<>();

        private CacheManager() {
        }

        public static CacheManager getInstance() {
            return INSTANCE;
        }

        @SuppressWarnings("unchecked")
        public <T> Optional<T> get(String key, Class<T> type) {
            CacheEntry entry = store.get(key);
            if (entry == null) return Optional.empty();
            if (System.currentTimeMillis() >= entry.expiresAtMillis) {
                store.remove(key);
                return Optional.empty();
            }
            return type.isInstance(entry.value) ? Optional.of((T) entry.value) : Optional.empty();
        }

        public void put(String key, Object value) {
            store.put(key, new CacheEntry(value, System.currentTimeMillis() + CACHE_TTL_MS));
        }

        public void invalidateByPrefix(String prefix) {
            store.keySet().removeIf(k -> k.startsWith(prefix));
        }

        public void invalidateAllOperationalCaches() {
            invalidateByPrefix("complaints:");
            invalidateByPrefix("workers:");
            invalidateByPrefix("analytics:");
        }

        public void clearAll() {
            store.clear();
        }
    }
}
