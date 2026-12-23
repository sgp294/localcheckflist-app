package com.checkflist.service;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.UUID;

/**
 * Utility for managing safe storage and cleanup of local images inside
 * {@code covers/} (including {@code covers/platforms/}), without touching
 * external paths or web URLs.
 */
public final class LocalImageStorage {

    /** Managed folder for artwork covers. */
    public static final Path COVERS_DIR = Path.of("covers");

    /** Managed folder for platform and streaming service icons. */
    public static final Path PLATFORM_ICONS_DIR = Path.of("covers", "platforms");

    private static final Path MANAGED_ROOT = COVERS_DIR.toAbsolutePath().normalize();

    private LocalImageStorage() {
    }

    /**
     * Normalizes text into a filename-safe slug, using {@code fallback} when no
     * alphanumeric characters remain.
     */
    public static String buildSlug(String text, String fallback) {
        String safeFallback = (fallback == null || fallback.isBlank()) ? "cover" : fallback;
        if (text == null || text.isBlank()) {
            return safeFallback;
        }
        String sanitized = text.trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (sanitized.isEmpty()) {
            return safeFallback;
        }
        return sanitized.length() > 40 ? sanitized.substring(0, 40) : sanitized;
    }

    /** Builds a unique filename combining a short UUID prefix and a slug. */
    public static String uniqueFileName(String baseName, String extension) {
        String ext = extension == null ? "" : extension;
        return UUID.randomUUID().toString().substring(0, 8) + "-" + buildSlug(baseName, "cover") + ext;
    }

    /**
     * Copies a local file into {@code targetFolder} under a unique filename and
     * returns the resulting destination path.
     */
    public static String copyToManagedFolder(File source, Path targetFolder) throws IOException {
        String originalName = source.getName();
        int dot = originalName.lastIndexOf('.');
        String base = dot > 0 ? originalName.substring(0, dot) : originalName;
        String extension = dot >= 0 ? originalName.substring(dot).toLowerCase(Locale.ROOT) : "";
        Files.createDirectories(targetFolder);
        Path destination = targetFolder.resolve(uniqueFileName(base, extension));
        Files.copy(source.toPath(), destination, StandardCopyOption.REPLACE_EXISTING);
        return destination.toString();
    }

    /**
     * Returns the normalized absolute path if {@code imagePath} points to a
     * file inside {@code covers/}; otherwise returns {@code null}.
     */
    static Path normalizeManagedPath(String imagePath) {
        if (imagePath == null || imagePath.isBlank()) {
            return null;
        }
        String trimmed = imagePath.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("file:")) {
            return null;
        }
        try {
            Path target = Path.of(trimmed).toAbsolutePath().normalize();
            if (target.startsWith(MANAGED_ROOT) && !target.equals(MANAGED_ROOT)) {
                return target;
            }
            return null;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /** Deletes the physical file if it exists inside {@code covers/}. */
    static void deleteIfManaged(String imagePath) {
        Path target = normalizeManagedPath(imagePath);
        if (target == null) {
            return;
        }
        try {
            if (Files.isRegularFile(target)) {
                Files.deleteIfExists(target);
            }
        } catch (IOException ignored) {
            // If the file is locked or cannot be deleted, do not abort the main operation.
        }
    }
}
