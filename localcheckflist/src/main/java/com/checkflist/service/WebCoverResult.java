package com.checkflist.service;

/**
 * Search result for a cover image found on the web.
 *
 * @param title descriptive title returned by the source
 * @param source name of the public source (e.g. {@code iTunes}, {@code TVMaze})
 * @param thumbnailUrl fast preview image URL
 * @param fullUrl higher-resolution image URL for downloading to the managed covers directory
 * @param fallbackUrl alternative URL if the primary one fails
 */
public record WebCoverResult(
        String title,
        String source,
        String thumbnailUrl,
        String fullUrl,
        String fallbackUrl) {
}
