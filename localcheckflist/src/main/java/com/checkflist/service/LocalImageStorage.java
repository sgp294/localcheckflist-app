package com.checkflist.service;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.UUID;

import com.checkflist.db.Database;

/**
 * Utility for managing safe storage and cleanup of local images inside the
 * managed covers directory in the application data directory
 * ({@code ~/.localcheckflist/covers}, including {@code platforms/}), without
 * touching external paths or web URLs.
 */
public final class LocalImageStorage {

    private static final long MAX_LOCAL_IMAGE_BYTES = 25L * 1024L * 1024L;

    /** Returns the active managed folder for artwork covers. */
    public static Path getCoversDir() {
        return Database.getDataDir().resolve("covers").toAbsolutePath().normalize();
    }

    /** Returns the active managed folder for platform and streaming service icons. */
    public static Path getPlatformIconsDir() {
        return getCoversDir().resolve("platforms");
    }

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
     * Converts a path inside the managed covers directory into a portable
     * relative path using forward slashes ({@code covers/...}). Paths outside
     * the managed directory are returned normalized as-is.
     */
    public static String toManagedRelativePath(Path path) {
        Path normalized = path.toAbsolutePath().normalize();
        Path coversDir = getCoversDir();
        if (normalized.startsWith(coversDir) && !normalized.equals(coversDir)) {
            return "covers/" + coversDir.relativize(normalized).toString().replace('\\', '/');
        }
        return normalized.toString();
    }

    /**
     * Optimizes {@code bytes} according to {@code targetFolder} (cover or
     * platform icon profile), writes the result under a unique filename, and
     * returns the portable relative path ({@code covers/...}).
     */
    public static String saveOptimizedBytes(
            byte[] bytes,
            String baseName,
            String originalExtension,
            Path targetFolder) throws IOException {
        ImageOptimizer.TargetKind kind = ImageOptimizer.kindForDirectory(targetFolder);
        ImageOptimizer.OptimizationResult result =
                ImageOptimizer.optimize(bytes, originalExtension, kind);
        String finalExtension = result.extension();
        Files.createDirectories(targetFolder);
        Path destination = targetFolder.resolve(uniqueFileName(baseName, finalExtension));
        Files.write(destination, result.bytes());
        return toManagedRelativePath(destination);
    }

    /**
     * Copies a local file into {@code targetFolder}, automatically optimizing
     * it under a unique filename, and returns the portable relative path
     * ({@code covers/...}).
     */
    public static String copyToManagedFolder(File source, Path targetFolder) throws IOException {
        Path sourcePath = source.toPath();
        long size = Files.size(sourcePath);
        if (size > MAX_LOCAL_IMAGE_BYTES) {
            throw new IOException("La imagen seleccionada supera el tamaño máximo permitido (25 MB).");
        }
        String originalName = source.getName();
        int dot = originalName.lastIndexOf('.');
        String base = dot > 0 ? originalName.substring(0, dot) : originalName;
        String extension = dot >= 0 ? originalName.substring(dot).toLowerCase(Locale.ROOT) : "";
        byte[] bytes = Files.readAllBytes(sourcePath);
        return saveOptimizedBytes(bytes, base, extension, targetFolder);
    }

    /**
     * Resolves a stored image path string to a normalized local {@link Path}.
     * Relative (legacy) paths are resolved against
     * {@link Database#getDataDir()}. Returns {@code null} for blank values,
     * URLs ({@code http://}, {@code https://}, {@code file:}), or invalid paths.
     */
    public static Path resolveLocalPath(String imagePath) {
        if (imagePath == null || imagePath.isBlank()) {
            return null;
        }
        String trimmed = imagePath.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("file:")) {
            return null;
        }
        try {
            Path path = Path.of(trimmed);
            if (path.isAbsolute()) {
                return path.normalize();
            }
            return Database.getDataDir().resolve(path).toAbsolutePath().normalize();
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /**
     * Returns the normalized absolute path if {@code imagePath} points to a
     * file inside the managed covers directory (including legacy relative paths
     * resolved against the data directory); otherwise returns {@code null}.
     */
    static Path normalizeManagedPath(String imagePath) {
        Path coversDir = getCoversDir();
        Path target = resolveLocalPath(imagePath);
        if (target != null && target.startsWith(coversDir) && !target.equals(coversDir)) {
            return target;
        }
        return null;
    }

    /** Deletes the physical file if it exists inside the managed covers directory. */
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
