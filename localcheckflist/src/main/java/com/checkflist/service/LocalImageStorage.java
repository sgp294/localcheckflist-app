package com.checkflist.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Utilidad para gestionar la limpieza segura de imágenes locales almacenadas
 * dentro de {@code covers/} (incluyendo {@code covers/platforms/}), evitando
 * tocar rutas externas o URLs web.
 */
final class LocalImageStorage {

    private static final Path MANAGED_ROOT = Path.of("covers").toAbsolutePath().normalize();

    private LocalImageStorage() {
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
