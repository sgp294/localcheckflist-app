package com.checkflist.service;

/**
 * Resultado de búsqueda de una portada en internet.
 *
 * @param title título descriptivo devuelto por la fuente
 * @param source nombre de la fuente pública (p. ej. {@code iTunes}, {@code TVMaze})
 * @param thumbnailUrl URL rápida para la previsualización
 * @param fullUrl URL de mayor resolución para descargar a {@code covers/}
 * @param fallbackUrl URL alternativa si la principal no responde
 */
public record WebCoverResult(
        String title,
        String source,
        String thumbnailUrl,
        String fullUrl,
        String fallbackUrl) {
}
