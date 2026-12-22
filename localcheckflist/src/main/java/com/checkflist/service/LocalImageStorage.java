package com.checkflist.service;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.UUID;

/**
 * Utilidad para gestionar el almacenamiento y la limpieza segura de imágenes
 * locales dentro de {@code covers/} (incluyendo {@code covers/platforms/}),
 * evitando tocar rutas externas o URLs web.
 */
public final class LocalImageStorage {

    /** Carpeta gestionada para portadas de obras. */
    public static final Path COVERS_DIR = Path.of("covers");

    /** Carpeta gestionada para iconos de plataformas y servicios. */
    public static final Path PLATFORM_ICONS_DIR = Path.of("covers", "platforms");

    private static final Path MANAGED_ROOT = COVERS_DIR.toAbsolutePath().normalize();

    private LocalImageStorage() {
    }

    /**
     * Normaliza un texto a un identificador apto para nombres de archivo,
     * usando {@code fallback} si no quedan caracteres alfanuméricos.
     */
    public static String buildSlug(String text, String fallback) {
        String safeFallback = (fallback == null || fallback.isBlank()) ? "portada" : fallback;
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

    /** Construye un nombre de archivo único combinando un prefijo UUID y un slug. */
    public static String uniqueFileName(String baseName, String extension) {
        String ext = extension == null ? "" : extension;
        return UUID.randomUUID().toString().substring(0, 8) + "-" + buildSlug(baseName, "portada") + ext;
    }

    /**
     * Copia un archivo local a {@code targetFolder} asignándole un nombre único
     * y devuelve la ruta de destino resultante.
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
     * Devuelve la ruta absoluta normalizada si {@code imagePath} apunta a un
     * archivo dentro de {@code covers/}; en caso contrario devuelve {@code null}.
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

    /** Elimina el archivo físico si está dentro de {@code covers/} y existe. */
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
            // Si el archivo está bloqueado o no puede borrarse, no interrumpir la operación principal.
        }
    }
}
