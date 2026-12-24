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

import com.checkflist.model.Film;
import com.checkflist.model.ReviewRecord;
import com.checkflist.model.ReviewState;

/**
 * Integration tests for {@link ReviewDAO} covering multiple records per
 * artwork, partial text dates, CRUD operations, and validation.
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
                new Film(null, "Inception", null, List.of(), List.of(), 148f, List.of())).getArtworkId();
    }

    @AfterEach
    void tearDown() {
        Database.setDatabaseFile(previousDb);
    }

    @Test
    void supportsMultipleRecordsPerArtworkOrderedNewestFirst() throws SQLException {
        ReviewRecord r1 = reviewDAO.insert(new ReviewRecord(0, artworkId, ReviewState.DONE, "", "2018", 8, "", 0));
        ReviewRecord r2 = reviewDAO.insert(new ReviewRecord(0, artworkId, ReviewState.DONE, "", "2022-05", 9, "", 0));
        ReviewRecord r3 = reviewDAO.insert(new ReviewRecord(0, artworkId, ReviewState.PENDING, "", "", null, "", 0));

        assertEquals(r1.id(), r1.creationOrder());
        assertEquals(r2.id(), r2.creationOrder());
        assertEquals(r3.id(), r3.creationOrder());

        List<ReviewRecord> byArtwork = reviewDAO.findAllByArtworkId(artworkId);
        assertEquals(List.of(r3.id(), r2.id(), r1.id()), byArtwork.stream().map(ReviewRecord::id).toList());

        List<ReviewRecord> all = reviewDAO.findAll();
        assertEquals(List.of(r1.id(), r2.id(), r3.id()), all.stream().map(ReviewRecord::id).toList());
    }

    @Test
    void persistsPartialAndEmptyTextDates() throws SQLException {
        ReviewRecord full = reviewDAO.insert(
                new ReviewRecord(0, artworkId, ReviewState.DONE, "2024-03-01", "2024-03-18", 10, "Full", 0));
        ReviewRecord month = reviewDAO.insert(
                new ReviewRecord(0, artworkId, ReviewState.DONE, "2024-02", "2024-03", 8, "Month", 0));
        ReviewRecord year = reviewDAO.insert(
                new ReviewRecord(0, artworkId, ReviewState.DONE, "2019", "2019", 7, "Year", 0));
        ReviewRecord empty = reviewDAO.insert(
                new ReviewRecord(0, artworkId, ReviewState.PENDING, "", null, null, "", 0));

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

        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT beginDate, endDate, review FROM Review WHERE review_id = ?")) {
            ps.setInt(1, empty.id());
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertNull(rs.getString("beginDate"));
                assertNull(rs.getString("endDate"));
                assertNull(rs.getString("review"));
            }
        }
    }

    @Test
    void updatesAndDeletesReviewRecord() throws SQLException {
        ReviewRecord inserted = reviewDAO.insert(
                new ReviewRecord(0, artworkId, ReviewState.WATCHING, "2024-01-10", "", 9, "Great so far", 0));

        ReviewRecord modified = inserted.withDetails(ReviewState.DONE, "2024-01-10", "2024-01-12", null, "");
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
                new ReviewRecord(0, 0, ReviewState.PENDING, "", "", null, "", 0)));
        assertThrows(IllegalArgumentException.class, () -> reviewDAO.insert(
                new ReviewRecord(0, artworkId, ReviewState.DONE, "", "", 0, "", 0)));
        assertThrows(IllegalArgumentException.class, () -> reviewDAO.insert(
                new ReviewRecord(0, artworkId, ReviewState.DONE, "", "", 11, "", 0)));
        assertThrows(IllegalArgumentException.class, () -> reviewDAO.insert(
                new ReviewRecord(0, artworkId, ReviewState.DONE, "2024/03/18", "", null, "", 0)));
        assertThrows(IllegalArgumentException.class, () -> reviewDAO.insert(
                new ReviewRecord(0, artworkId, ReviewState.DONE, "", "24-03", null, "", 0)));
        assertThrows(IllegalArgumentException.class, () -> reviewDAO.insert(
                new ReviewRecord(0, artworkId, ReviewState.DONE, "invalid", "", null, "", 0)));
    }
}
