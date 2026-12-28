package com.checkflist.db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.checkflist.model.BookFormat;
import com.checkflist.model.Film;
import com.checkflist.model.GamePlatform;
import com.checkflist.model.ReviewRecord;
import com.checkflist.model.ReviewState;
import com.checkflist.model.WhereToSee;

/**
 * Integration tests for {@link ReviewDAO} covering multiple records per
 * artwork, review-level origins, {@code part_label}, partial text dates,
 * ordering, CRUD operations, and validation.
 */
class ReviewDAOTest {

    private final ArtworkDAO artworkDAO = new ArtworkDAO();
    private final ReviewDAO reviewDAO = new ReviewDAO();

    private Path previousDb;
    private int artworkId;

    @BeforeEach
    void setUp(@TempDir Path tempDir) throws SQLException {
        previousDb = Database.getDatabaseFile();
        Database.setDatabaseFile(tempDir.resolve("test.db"));
        Database.init();
        artworkId = artworkDAO.insert(
                new Film(null, "Inception", null, List.of(), List.of(), 148f)).getArtworkId();
    }

    @AfterEach
    void tearDown() {
        Database.setDatabaseFile(previousDb);
    }

    @Test
    void ordersByActiveFirstThenEndDateDescThenBeginDateDescThenIdDesc() throws SQLException {
        ReviewRecord oldEnd = reviewDAO.insert(
                new ReviewRecord(0, artworkId, ReviewState.DONE, "2018-01", "2018-02", 8, "", null, null, null, null, 0));
        ReviewRecord newEnd = reviewDAO.insert(
                new ReviewRecord(0, artworkId, ReviewState.DONE, "2020-01", "2022-05", 9, "", null, null, null, null, 0));
        ReviewRecord sameEndOlderBegin = reviewDAO.insert(
                new ReviewRecord(0, artworkId, ReviewState.DONE, "2021-01", "2022-05", 9, "", null, null, null, null, 0));
        ReviewRecord active = reviewDAO.insert(
                new ReviewRecord(0, artworkId, ReviewState.PENDING, "2026-01", "", null, "", null, null, null, null, 0));
        ReviewRecord noDates = reviewDAO.insert(
                new ReviewRecord(0, artworkId, ReviewState.DONE, "", "", 7, "", null, null, null, null, 0));

        List<ReviewRecord> byArtwork = reviewDAO.findAllByArtworkId(artworkId);
        assertEquals(
                List.of(active.id(), sameEndOlderBegin.id(), newEnd.id(), oldEnd.id(), noDates.id()),
                byArtwork.stream().map(ReviewRecord::id).toList());

        List<ReviewRecord> all = reviewDAO.findAll();
        assertEquals(
                List.of(oldEnd.id(), newEnd.id(), sameEndOlderBegin.id(), active.id(), noDates.id()),
                all.stream().map(ReviewRecord::id).toList());
    }

    @Test
    void persistsReviewOriginsAndPartLabel() throws SQLException {
        ReviewRecord withWhere = reviewDAO.insert(new ReviewRecord(
                0, artworkId, ReviewState.DONE, "2024-01", "2024-01", 9, "Great", "T1",
                new WhereToSee(0, "Max", "covers/platforms/max.png"), null, null, 0));
        assertEquals("T1", withWhere.partLabel());
        assertNotNull(withWhere.whereToSee());
        assertEquals("Max", withWhere.whereToSee().getWhereToSee());
        assertEquals("covers/platforms/max.png", withWhere.whereToSee().getImage());

        ReviewRecord updated = withWhere.withDetails(
                ReviewState.DONE, "2024-01", "2024-02", 10, "Rewatched", "T1-T2",
                null, new GamePlatform(0, "PC", null), BookFormat.DIGITAL);
        assertTrue(reviewDAO.update(updated));

        ReviewRecord reloaded = reviewDAO.findById(withWhere.id());
        assertEquals("T1-T2", reloaded.partLabel());
        assertNull(reloaded.whereToSee());
        assertEquals("PC", reloaded.gamePlatform().getGameplatform());
        assertEquals(BookFormat.DIGITAL, reloaded.bookFormat());
    }

    @Test
    void persistsPartialAndEmptyTextDates() throws SQLException {
        ReviewRecord full = reviewDAO.insert(
                new ReviewRecord(0, artworkId, ReviewState.DONE, "2024-03-01", "2024-03-18", 10, "Full", null, null, null, null, 0));
        ReviewRecord month = reviewDAO.insert(
                new ReviewRecord(0, artworkId, ReviewState.DONE, "2024-02", "2024-03", 8, "Month", null, null, null, null, 0));
        ReviewRecord year = reviewDAO.insert(
                new ReviewRecord(0, artworkId, ReviewState.DONE, "2019", "2019", 7, "Year", null, null, null, null, 0));
        ReviewRecord empty = reviewDAO.insert(
                new ReviewRecord(0, artworkId, ReviewState.PENDING, "", null, null, "", "   ", null, null, null, 0));

        assertEquals("2024-03-01", reviewDAO.findById(full.id()).beginDate());
        assertEquals("2024-03-18", reviewDAO.findById(full.id()).endDate());
        assertEquals("2024-02", reviewDAO.findById(month.id()).beginDate());
        assertEquals("2024-03", reviewDAO.findById(month.id()).endDate());
        assertEquals("2019", reviewDAO.findById(year.id()).beginDate());
        assertEquals("2019", reviewDAO.findById(year.id()).endDate());

        ReviewRecord loadedEmpty = reviewDAO.findById(empty.id());
        assertEquals("", loadedEmpty.beginDate());
        assertEquals("", loadedEmpty.endDate());
        assertEquals("", loadedEmpty.review());
        assertNull(loadedEmpty.partLabel());

        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT beginDate, endDate, review, part_label FROM Review WHERE review_id = ?")) {
            ps.setInt(1, empty.id());
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertNull(rs.getString("beginDate"));
                assertNull(rs.getString("endDate"));
                assertNull(rs.getString("review"));
                assertNull(rs.getString("part_label"));
            }
        }
    }

    @Test
    void updatesAndDeletesReviewRecord() throws SQLException {
        ReviewRecord inserted = reviewDAO.insert(
                new ReviewRecord(0, artworkId, ReviewState.WATCHING, "2024-01-10", "", 9, "Great so far", null, null, null, null, 0));

        ReviewRecord modified = inserted.withDetails(
                ReviewState.DONE, "2024-01-10", "2024-01-12", null, "", null, null, null, null);
        assertTrue(reviewDAO.update(modified));

        ReviewRecord loaded = reviewDAO.findById(inserted.id());
        assertNotNull(loaded);
        assertEquals(ReviewState.DONE, loaded.state());
        assertEquals("2024-01-10", loaded.beginDate());
        assertEquals("2024-01-12", loaded.endDate());
        assertNull(loaded.rating());
        assertEquals("", loaded.review());

        assertTrue(reviewDAO.delete(inserted.id()));
        assertNull(reviewDAO.findById(inserted.id()));
        assertFalse(reviewDAO.delete(inserted.id()));
    }

    @Test
    void validatesArtworkIdRatingAndPartialDates() {
        assertThrows(IllegalArgumentException.class, () -> reviewDAO.insert(null));
        assertThrows(IllegalArgumentException.class, () -> reviewDAO.insert(
                new ReviewRecord(0, 0, ReviewState.PENDING, "", "", null, "", null, null, null, null, 0)));
        assertThrows(IllegalArgumentException.class, () -> reviewDAO.insert(
                new ReviewRecord(0, artworkId, ReviewState.DONE, "", "", 0, "", null, null, null, null, 0)));
        assertThrows(IllegalArgumentException.class, () -> reviewDAO.insert(
                new ReviewRecord(0, artworkId, ReviewState.DONE, "", "", 11, "", null, null, null, null, 0)));
        assertThrows(IllegalArgumentException.class, () -> reviewDAO.insert(
                new ReviewRecord(0, artworkId, ReviewState.DONE, "2024/03/18", "", null, "", null, null, null, null, 0)));
        assertThrows(IllegalArgumentException.class, () -> reviewDAO.insert(
                new ReviewRecord(0, artworkId, ReviewState.DONE, "", "24-03", null, "", null, null, null, null, 0)));
        assertThrows(IllegalArgumentException.class, () -> reviewDAO.insert(
                new ReviewRecord(0, artworkId, ReviewState.DONE, "invalid", "", null, "", null, null, null, null, 0)));
    }
}
