package com.checkflist.service;

import com.checkflist.model.Artwork;
import com.checkflist.model.ReviewRecord;

/**
 * Item displayed in the main lists: pairs an artwork with a specific record
 * ({@code PENDING}/{@code WATCHING} in pending view, or each {@code DONE}
 * record in history).
 */
public record CatalogEntry(Artwork artwork, ReviewRecord record) {
}
