package com.checkflist.service;

/**
 * Total item counts across the five sections displayed in {@code CatalogView}.
 */
public record CatalogCounts(
        int artworks,
        int categories,
        int franchises,
        int whereToSee,
        int gamePlatforms) {
}
