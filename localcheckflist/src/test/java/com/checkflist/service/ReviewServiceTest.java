package com.checkflist.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.checkflist.db.Database;
import com.checkflist.model.Book;
import com.checkflist.model.BookFormat;
import com.checkflist.model.Film;
import com.checkflist.model.GamePlatform;
import com.checkflist.model.ReviewRecord;
import com.checkflist.model.ReviewState;
import com.checkflist.model.Serie;
import com.checkflist.model.Videogame;
import com.checkflist.model.WhereToSee;

/**
 * Integration tests for {@link ReviewService} backed by a temporary SQLite
 * database.
 */
class ReviewServiceTest {

    private ArtworkService artworkService;
    private ReviewService reviewService;
    private Path previousDb;
    private int filmId;
    private int serieId;
    private int gameId;
    private int bookId;

    @BeforeEach
    void setUp(@TempDir Path tempDir) {
        previousDb = Database.getDatabaseFile();
        Database.setDatabaseFile(tempDir.resolve("test.db"));
        Database.init();
        artworkService = new ArtworkService();
        reviewService = new ReviewService();
        filmId = artworkService.save(
                new Film(null, "Interstellar", null, List.of(), List.of(), 169f)).getArtworkId();
        serieId = artworkService.save(
                new Serie(null, "Andor", null, List.of(), List.of(), 45f, 2, 24)).getArtworkId();
        gameId = artworkService.save(
                new Videogame(null, "Elden Ring", null, List.of(), List.of(), 80f)).getArtworkId();
        bookId = artworkService.save(
                new Book(null, "Dune", null, List.of(), List.of(), 704, 48)).getArtworkId();
    }

    @AfterEach
    void tearDown() {
        Database.setDatabaseFile(previousDb);
    }

    @Test
    void createListUpdateAndDeleteRecords() {
        ReviewRecord first = reviewService.create(
                filmId, ReviewState.DONE, "", "2020", 9, "First watch", null,
                new WhereToSee(0, "Max"), null, null);
        ReviewRecord second = reviewService.create(
                filmId, ReviewState.DONE, "", "2024-06", 10, "Rewatch", null,
                new WhereToSee(0, "Netflix"), null, null);

        List<ReviewRecord> listed = reviewService.listByArtwork(filmId);
        assertEquals(List.of(second.id(), first.id()), listed.stream().map(ReviewRecord::id).toList());

        ReviewRecord updated = reviewService.update(
                first.id(), ReviewState.DONE, "2020-01-01", "2020-01-02", 8, "Updated note", null,
                new WhereToSee(0, "Filmin"), null, null);
        assertEquals(first.creationOrder(), updated.creationOrder());
        assertEquals("2020-01-01", updated.beginDate());
        assertEquals("2020-01-02", updated.endDate());
        assertEquals(8, updated.rating());
        assertEquals("Updated note", updated.review());
        assertEquals("Filmin", updated.whereToSee().getWhereToSee());

        assertThrows(IllegalArgumentException.class,
                () -> reviewService.update(99999, ReviewState.DONE, "", "", null, "", null, null, null, null));

        reviewService.delete(second.id());
        List<ReviewRecord> remaining = reviewService.listByArtwork(filmId);
        assertEquals(1, remaining.size());
        assertEquals(first.id(), remaining.getFirst().id());
    }

    @Test
    void sanitizesFieldsByStateAndArtworkType() {
        // PENDING clears endDate, rating, and review while keeping beginDate (release date).
        ReviewRecord pending = reviewService.create(
                serieId, ReviewState.PENDING, "2026-11-10", "2026-11-12", 9, "Should clear", "T1",
                new WhereToSee(0, "Disney+"), new GamePlatform(0, "PC"), BookFormat.PAPER);
        assertEquals("2026-11-10", pending.beginDate());
        assertEquals("", pending.endDate());
        assertNull(pending.rating());
        assertEquals("", pending.review());
        assertEquals("T1", pending.partLabel());
        assertEquals("Disney+", pending.whereToSee().getWhereToSee());
        assertNull(pending.gamePlatform());
        assertNull(pending.bookFormat());

        // WATCHING clears endDate and rating while keeping review notes.
        ReviewRecord watching = reviewService.update(
                pending.id(), ReviewState.WATCHING, "2026-12-01", "2026-12-05", 8, "In progress note", "T1-T2",
                new WhereToSee(0, "Disney+"), null, null);
        assertEquals("2026-12-01", watching.beginDate());
        assertEquals("", watching.endDate());
        assertNull(watching.rating());
        assertEquals("In progress note", watching.review());
        assertEquals("T1-T2", watching.partLabel());

        // FILM and BOOK clear partLabel; only matching origin type is retained.
        ReviewRecord filmRecord = reviewService.create(
                filmId, ReviewState.DONE, "", "2024", 8, "", "T1",
                new WhereToSee(0, "Max"), new GamePlatform(0, "PS5"), BookFormat.AUDIOBOOK);
        assertNull(filmRecord.partLabel());
        assertEquals("Max", filmRecord.whereToSee().getWhereToSee());
        assertNull(filmRecord.gamePlatform());
        assertNull(filmRecord.bookFormat());

        ReviewRecord gameRecord = reviewService.create(
                gameId, ReviewState.DONE, "", "2024", 10, "", "Shadow of the Erdtree",
                new WhereToSee(0, "Max"), new GamePlatform(0, "Steam"), BookFormat.DIGITAL);
        assertEquals("Shadow of the Erdtree", gameRecord.partLabel());
        assertNull(gameRecord.whereToSee());
        assertEquals("Steam", gameRecord.gamePlatform().getGameplatform());
        assertNull(gameRecord.bookFormat());

        ReviewRecord bookRecord = reviewService.create(
                bookId, ReviewState.DONE, "", "2024", 9, "", "DLC",
                new WhereToSee(0, "Max"), new GamePlatform(0, "PC"), BookFormat.PAPER);
        assertNull(bookRecord.partLabel());
        assertNull(bookRecord.whereToSee());
        assertNull(bookRecord.gamePlatform());
        assertEquals(BookFormat.PAPER, bookRecord.bookFormat());
    }

    @Test
    void countsDoneRecordsAndTracksActivePendingOrWatchingRecord() {
        assertEquals(0, reviewService.countTimes(filmId));
        assertTrue(reviewService.getLatestRecord(filmId).isEmpty());
        assertTrue(reviewService.getActivePendingRecord(filmId).isEmpty());
        assertFalse(reviewService.isCurrentlyPending(filmId));

        reviewService.create(filmId, ReviewState.DONE, "", "2019", 9, "", null, null, null, null);
        reviewService.create(filmId, ReviewState.DONE, "", "2022", 10, "", null, null, null, null);
        assertEquals(2, reviewService.countTimes(filmId));
        assertFalse(reviewService.isCurrentlyPending(filmId));

        ReviewRecord pending = reviewService.create(filmId, ReviewState.PENDING, "", "", null, "", null, null, null, null);
        assertTrue(reviewService.isCurrentlyPending(filmId));
        assertEquals(pending.id(), reviewService.getActivePendingRecord(filmId).orElseThrow().id());
        assertEquals(2, reviewService.countTimes(filmId));

        reviewService.update(pending.id(), ReviewState.WATCHING, "2026-11", "", null, "", null, null, null, null);
        assertTrue(reviewService.isCurrentlyPending(filmId));
        assertEquals(ReviewState.WATCHING, reviewService.getActivePendingRecord(filmId).orElseThrow().state());

        reviewService.update(pending.id(), ReviewState.DONE, "2026-11", "2026-12", 10, "", null, null, null, null);
        assertEquals(3, reviewService.countTimes(filmId));
        assertFalse(reviewService.isCurrentlyPending(filmId));
        assertTrue(reviewService.getActivePendingRecord(filmId).isEmpty());
    }

    @Test
    void listsActivePendingArtworkIdsInBulk() {
        assertTrue(reviewService.listActivePendingArtworkIds().isEmpty());

        // DONE-only artwork must not appear.
        reviewService.create(filmId, ReviewState.DONE, "", "2024", 8, "", null, null, null, null);
        assertTrue(reviewService.listActivePendingArtworkIds().isEmpty());

        reviewService.create(gameId, ReviewState.PENDING, "", "", null, "", null, null, null, null);
        reviewService.create(bookId, ReviewState.WATCHING, "2026-12", "", null, "", null, null, null, null);

        var activeIds = reviewService.listActivePendingArtworkIds();
        assertEquals(2, activeIds.size());
        assertFalse(activeIds.contains(filmId));
        assertTrue(activeIds.contains(gameId));
        assertTrue(activeIds.contains(bookId));
    }

    @Test
    void blocksSecondActiveRecordOnCreateAndOnUpdate() {
        ReviewRecord done = reviewService.create(filmId, ReviewState.DONE, "", "2022", 9, "", null, null, null, null);
        ReviewRecord pending = reviewService.create(filmId, ReviewState.PENDING, "", "", null, "", null, null, null, null);

        assertThrows(IllegalStateException.class,
                () -> reviewService.create(filmId, ReviewState.PENDING, "", "", null, "", null, null, null, null));
        assertThrows(IllegalStateException.class,
                () -> reviewService.create(filmId, ReviewState.DONE, "", "2026", 8, "", null, null, null, null));
        assertThrows(IllegalStateException.class,
                () -> reviewService.update(done.id(), ReviewState.PENDING, "", "", null, "", null, null, null, null));
        assertThrows(IllegalStateException.class,
                () -> reviewService.update(done.id(), ReviewState.WATCHING, "2026-01", "", null, "", null, null, null, null));

        reviewService.update(pending.id(), ReviewState.WATCHING, "2026-12", "", null, "", null, null, null, null);
        assertThrows(IllegalStateException.class,
                () -> reviewService.create(filmId, ReviewState.WATCHING, "", "", null, "", null, null, null, null));

        assertThrows(IllegalArgumentException.class,
                () -> reviewService.create(99999, ReviewState.PENDING, "", "", null, "", null, null, null, null));
    }
}
