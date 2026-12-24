package com.checkflist.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.checkflist.db.Database;
import com.checkflist.model.Artwork;
import com.checkflist.model.Book;
import com.checkflist.model.BookFormat;
import com.checkflist.model.Film;
import com.checkflist.model.ReviewState;

/**
 * Integration tests for {@link BackupService} using isolated temporary
 * directories.
 */
class BackupServiceTest {

    private Path previousDb;
    private Path coversDir;
    private BackupService backupService;
    private ArtworkService artworkService;
    private ReviewService reviewService;

    @BeforeEach
    void setUp(@TempDir Path tempDir) throws IOException {
        previousDb = Database.getDatabaseFile();
        Path dataDir = tempDir.resolve("data");
        coversDir = dataDir.resolve("covers");
        Files.createDirectories(coversDir);

        Database.setDatabaseFile(dataDir.resolve("checkflist.db"));
        Database.init();

        backupService = new BackupService(dataDir, coversDir);
        artworkService = new ArtworkService();
        reviewService = new ReviewService();
    }

    @AfterEach
    void tearDown() {
        Database.setDatabaseFile(previousDb);
    }

    @Test
    void exportAndRestoreRecoversArtworksReviewsAndCovers(@TempDir Path tempDir) throws IOException {
        Path cover = coversDir.resolve("cover1.jpg");
        Path platformIcon = coversDir.resolve("platforms/max.png");
        Files.createDirectories(platformIcon.getParent());
        Files.writeString(cover, "cover-data");
        Files.writeString(platformIcon, "icon-data");

        Artwork film = artworkService.save(new Film(
                null, "Dune", cover.toString(),
                artworkService.resolveCategories("Sci-Fi"),
                artworkService.resolveFranchises("Dune"),
                155f, List.of(artworkService.saveWhereToSee("Max", platformIcon.toString()))));
        reviewService.create(film.getArtworkId(), ReviewState.DONE, "", "2024-03-18", 9, "Great");
        reviewService.create(film.getArtworkId(), ReviewState.PENDING, "", "", null, "");

        Path backupZip = tempDir.resolve("backup.zip");
        backupService.exportBackup(backupZip);
        assertTrue(Files.isRegularFile(backupZip));

        Set<String> entryNames = listZipEntries(backupZip);
        assertTrue(entryNames.contains("checkflist.db"));
        assertTrue(entryNames.contains("covers/cover1.jpg"));
        assertTrue(entryNames.contains("covers/platforms/max.png"));

        // Mutate state completely after export.
        artworkService.delete(film.getArtworkId());
        Files.deleteIfExists(cover);
        Files.deleteIfExists(platformIcon);
        artworkService.save(new Book(null, "Temporary Book", null, List.of(), List.of(), 300, 10, List.of(BookFormat.PAPER)));
        Path extraCover = coversDir.resolve("extra.jpg");
        Files.writeString(extraCover, "extra");

        backupService.restoreBackup(backupZip);

        List<Artwork> artworks = artworkService.listAll();
        assertEquals(1, artworks.size());
        assertEquals("Dune", artworks.getFirst().getTitle());
        assertEquals(2, reviewService.listByArtwork(artworks.getFirst().getArtworkId()).size());
        assertEquals("cover-data", Files.readString(cover));
        assertEquals("icon-data", Files.readString(platformIcon));
        assertFalse(Files.exists(extraCover));
    }

    @Test
    void restoreRejectsInvalidArchivesWithoutCorruptingCurrentData(@TempDir Path tempDir) throws IOException {
        artworkService.save(new Film(null, "Existing Film", null, List.of(), List.of(), 120f, List.of()));

        // A: Missing checkflist.db
        Path missingDbZip = tempDir.resolve("missing-db.zip");
        createZip(missingDbZip, "covers/only.jpg", "abc");
        assertThrows(IllegalArgumentException.class, () -> backupService.restoreBackup(missingDbZip));

        // B: Zip-Slip attempt
        Path zipSlip = tempDir.resolve("zip-slip.zip");
        createZip(zipSlip, "../escape.txt", "boom");
        assertThrows(IllegalArgumentException.class, () -> backupService.restoreBackup(zipSlip));

        // C: Corrupt non-SQLite checkflist.db
        Path corruptDbZip = tempDir.resolve("corrupt.zip");
        createZip(corruptDbZip, "checkflist.db", "not a sqlite file");
        assertThrows(IllegalArgumentException.class, () -> backupService.restoreBackup(corruptDbZip));

        List<Artwork> remaining = artworkService.listAll();
        assertEquals(1, remaining.size());
        assertEquals("Existing Film", remaining.getFirst().getTitle());
    }

    @Test
    void resetDatabaseClearsAllDataAndCovers() throws IOException {
        Path cover = coversDir.resolve("cover.jpg");
        Files.writeString(cover, "img");
        Artwork film = artworkService.save(new Film(
                null, "To Delete", cover.toString(),
                artworkService.resolveCategories("Drama"),
                artworkService.resolveFranchises("Saga"),
                110f,
                artworkService.resolveWhereToSee("Netflix")));
        artworkService.saveGamePlatform("PC", null);
        reviewService.create(film.getArtworkId(), ReviewState.DONE, "", "2024", 8, "Note");

        backupService.resetDatabase();

        assertTrue(artworkService.listAll().isEmpty());
        assertTrue(artworkService.listAllCategories().isEmpty());
        assertTrue(artworkService.listAllFranchises().isEmpty());
        assertTrue(artworkService.listWhereToSee().isEmpty());
        assertTrue(artworkService.listGamePlatforms().isEmpty());
        assertFalse(Files.exists(cover));
        assertTrue(Files.isDirectory(coversDir));

        // Database remains usable after reset.
        Artwork fresh = artworkService.save(new Film(null, "Fresh Film", null, List.of(), List.of(), null, List.of()));
        assertEquals("Fresh Film", artworkService.findById(fresh.getArtworkId()).orElseThrow().getTitle());
    }

    private Set<String> listZipEntries(Path zipFile) throws IOException {
        Set<String> names = new HashSet<>();
        try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(zipFile))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                names.add(entry.getName());
                zis.closeEntry();
            }
        }
        return names;
    }

    private void createZip(Path zipFile, String entryName, String content) throws IOException {
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zipFile))) {
            zos.putNextEntry(new ZipEntry(entryName));
            zos.write(content.getBytes());
            zos.closeEntry();
        }
    }
}
