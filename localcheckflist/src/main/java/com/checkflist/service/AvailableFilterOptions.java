package com.checkflist.service;

import java.util.List;

import com.checkflist.model.BookFormat;

/**
 * Filter options that actually exist for the active artwork type and view mode
 * (Pending or History), preserving any currently selected values.
 */
public record AvailableFilterOptions(
        List<String> categories,
        List<String> franchises,
        List<String> whereToSee,
        List<String> gamePlatforms,
        List<BookFormat> bookFormats,
        List<Integer> years) {

    public AvailableFilterOptions {
        categories = categories == null ? List.of() : List.copyOf(categories);
        franchises = franchises == null ? List.of() : List.copyOf(franchises);
        whereToSee = whereToSee == null ? List.of() : List.copyOf(whereToSee);
        gamePlatforms = gamePlatforms == null ? List.of() : List.copyOf(gamePlatforms);
        bookFormats = bookFormats == null ? List.of() : List.copyOf(bookFormats);
        years = years == null ? List.of() : List.copyOf(years);
    }
}
