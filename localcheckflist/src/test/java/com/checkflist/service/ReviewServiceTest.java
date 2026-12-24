package com.checkflist.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.checkflist.db.Database;
import com.checkflist.model.Film;
import com.checkflist.model.ReviewRecord;
import com.checkflist.model.ReviewState;

/**
 * Integration tests for {@link ReviewService} backed by a temporary SQLite
 * database.
 */
class ReviewServiceTest {

    private ArtworkService artworkService;
    private ReviewService reviewService;
    private Path previousDb;
    private int artworkId;

    @BeforeEach
    void setUp(@TempDir Path tempDir) {
        previousDb = Database.getDatabaseFile();
        Database.setDatabaseFile(tempDir.resolve("test.db"));
        Database.init();
        artworkService = new ArtworkService();
        reviewService = new ReviewService();
        artworkId = artworkService.save(
                new Film(null, "Interstellar", null, List.of(), List.of(), 169f, List.of())).getArtworkId();
    }

    @AfterEach
    void tearDown() {
        Database.setDatabaseFile(previousDb);
    }

    @Test
    void createListUpdateAndDeleteRecords() {
        ReviewRecord first = reviewService.create(artworkId, ReviewState.DONE, "", "2020", 9, "First watch");
        ReviewRecord second = reviewService.create(artworkId, ReviewState.DONE, "", "2024-06", 10, "Rewatch");

        List<ReviewRecord> listed = reviewService.listByArtwork(artworkId);
        assertEquals(List.of(second.id(), first.id()), listed.stream().map(ReviewRecord::id).toList());

        ReviewRecord updated = reviewService.update(
                first.id(), ReviewState.DONE, "2020-01-01", "2020-01-02", 8, "Updated note");
        assertEquals(first.creationOrder(), updated.creationOrder());
        assertEquals("2020-01-01", updated.beginDate());
        assertEquals("2020-01-02", updated.endDate());
        assertEquals(8, updated.rating());
        assertEquals("Updated note", updated.review());

        assertThrows(IllegalArgumentException.class,
                () -> reviewService.update(99999, ReviewState.DONE, "", "", null, ""));

        reviewService.delete(second.id());
        List<ReviewRecord> remaining = reviewService.listByArtwork(artworkId);
        assertEquals(1, remaining.size());
        assertEquals(first.id(), remaining.getFirst().id());
    }

    @Test
    void countsDoneRecordsAndTracksActivePendingOrWatchingRecord() {
        assertEquals(0, reviewService.countTimes(artworkId));
        assertTrue(reviewService.getLatestRecord(artworkId).isEmpty());
        assertTrue(reviewService.getActivePendingRecord(artworkId).isEmpty());
        assertFalse(reviewService.isCurrentlyPending(artworkId));

        reviewService.create(artworkId, ReviewState.DONE, "", "2019", 9, "");
        reviewService.create(artworkId, ReviewState.DONE, "", "2022", 10, "");
        assertEquals(2, reviewService.countTimes(artworkId));
        assertFalse(reviewService.isCurrentlyPending(artworkId));

        ReviewRecord pending = reviewService.create(artworkId, ReviewState.PENDING, "", "", null, "");
        assertTrue(reviewService.isCurrentlyPending(artworkId));
        assertEquals(pending.id(), reviewService.getActivePendingRecord(artworkId).orElseThrow().id());
        assertEquals(2, reviewService.countTimes(artworkId));

        reviewService.update(pending.id(), ReviewState.WATCHING, "2026-11", "", null, "");
        assertTrue(reviewService.isCurrentlyPending(artworkId));
        assertEquals(ReviewState.WATCHING, reviewService.getActivePendingRecord(artworkId).orElseThrow().state());

        reviewService.update(pending.id(), ReviewState.DONE, "2026-11", "2026-12", 10, "");
        assertEquals(3, reviewService.countTimes(artworkId));
        assertFalse(reviewService.isCurrentlyPending(artworkId));
        assertTrue(reviewService.getActivePendingRecord(artworkId).isEmpty());
    }

    @Test
    void blocksSecondActivePendingOrWatchingRecordAndUnknownArtwork() {
        ReviewRecord pending = reviewService.create(artworkId, ReviewState.PENDING, "", "", null, "");
        assertThrows(IllegalStateException.class,
                () -> reviewService.create(artworkId, ReviewState.PENDING, "", "", null, ""));
        assertThrows(IllegalStateException.class,
                () -> reviewService.create(artworkId, ReviewState.DONE, "", "2026", 8, ""));

        reviewService.update(pending.id(), ReviewState.WATCHING, "2026-12", "", null, "");
        assertThrows(IllegalStateException.class,
                () -> reviewService.create(artworkId, ReviewState.WATCHING, "", "", null, ""));

        assertThrows(IllegalArgumentException.class,
                () -> reviewService.create(99999, ReviewState.PENDING, "", "", null, ""));
    }
}
