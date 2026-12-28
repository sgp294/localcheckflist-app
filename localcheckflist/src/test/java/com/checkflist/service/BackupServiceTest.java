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
import com.checkflist.model.Film;
import com.checkflist.model.ReviewState;

/**
 * Integration tests for {@link BackupService} using isolated temporary
 * directories.
 */
class BackupServiceTest {

    private Path previousDataDir;
    private Path previousDb;
    private Path dataDir;
    private Path coversDir;
    private BackupService backupService;
    private ArtworkService artworkService;
    private ReviewService reviewService;

    @BeforeEach
    void setUp(@TempDir Path tempDir) throws IOException {
        previousDataDir = Database.getDataDir();
        previousDb = Database.getDatabaseFile();
        dataDir = tempDir.resolve("data");
        coversDir = dataDir.resolve("covers");
        Files.createDirectories(coversDir);

        Database.setDataDir(dataDir);
        Database.init();

        backupService = new BackupService(dataDir, coversDir);
        artworkService = new ArtworkService();
        reviewService = new ReviewService();
    }

    @AfterEach
    void tearDown() {
        Database.setDataDir(previousDataDir);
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
                155f));
        var max = artworkService.saveWhereToSee("Max", platformIcon.toString());
        reviewService.create(film.getArtworkId(), ReviewState.DONE, "", "2024-03-18", 9, "Great",
                null, max, null, null);
        reviewService.create(film.getArtworkId(), ReviewState.PENDING, "2025-01", "", null, "",
                null, null, null, null);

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
        artworkService.save(new Book(null, "Temporary Book", null, List.of(), List.of(), 300, 10));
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
        artworkService.save(new Film(null, "Existing Film", null, List.of(), List.of(), 120f));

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
                110f));
        artworkService.saveWhereToSee("Netflix", null);
        artworkService.saveGamePlatform("PC", null);
        reviewService.create(film.getArtworkId(), ReviewState.DONE, "", "2024", 8, "Note",
                null, null, null, null);

        backupService.resetDatabase();

        assertTrue(artworkService.listAll().isEmpty());
        assertTrue(artworkService.listAllCategories().isEmpty());
        assertTrue(artworkService.listAllFranchises().isEmpty());
        assertTrue(artworkService.listWhereToSee().isEmpty());
        assertTrue(artworkService.listGamePlatforms().isEmpty());
        assertFalse(Files.exists(cover));
        assertTrue(Files.isDirectory(coversDir));

        // Database remains usable after reset.
        Artwork fresh = artworkService.save(new Film(null, "Fresh Film", null, List.of(), List.of(), null));
        assertEquals("Fresh Film", artworkService.findById(fresh.getArtworkId()).orElseThrow().getTitle());
    }

    @Test
    void changeDataDirectoryMigratesDataRewritesCoverPathsAndDeletesEmptyOldDirectory(@TempDir Path tempDir)
            throws IOException {
        Path cover = coversDir.resolve("poster.jpg");
        Path icon = coversDir.resolve("platforms/steam.png");
        Files.createDirectories(icon.getParent());
        Files.writeString(cover, "poster-bytes");
        Files.writeString(icon, "icon-bytes");

        Path externalCover = tempDir.resolve("external.jpg");
        Files.writeString(externalCover, "external-bytes");

        var platform = artworkService.saveGamePlatform("Steam", icon.toString());
        var service = artworkService.saveWhereToSee("Max", "https://example.com/max.png");
        Artwork migratedFilm = artworkService.save(new Film(
                null, "Blade Runner", cover.toString(),
                artworkService.resolveCategories("Sci-Fi"),
                artworkService.resolveFranchises("Blade Runner"),
                117f));
        Artwork externalFilm = artworkService.save(new Film(
                null, "External Cover Film", externalCover.toString(),
                List.of(), List.of(), 90f));
        reviewService.create(migratedFilm.getArtworkId(), ReviewState.DONE, "", "2024", 10, "Classic",
                null, service, null, null);

        Path newDir = tempDir.resolve("custom-data");
        BackupService dynamicService = new BackupService();
        BackupService.DataDirectoryChangeResult result =
                dynamicService.changeDataDirectory(newDir, true, true);

        assertEquals(newDir.toAbsolutePath().normalize(), result.newDirectory());
        assertTrue(result.migrated());
        assertTrue(result.oldDataDeleted());
        assertTrue(result.oldDirectoryRemoved());
        assertFalse(Files.exists(dataDir));
        assertEquals(newDir.toAbsolutePath().normalize(), Database.getDataDir());

        Path expectedNewCover = newDir.resolve("covers/poster.jpg").toAbsolutePath().normalize();
        Path expectedNewIcon = newDir.resolve("covers/platforms/steam.png").toAbsolutePath().normalize();
        assertTrue(Files.isRegularFile(expectedNewCover));
        assertTrue(Files.isRegularFile(expectedNewIcon));
        assertEquals("poster-bytes", Files.readString(expectedNewCover));
        assertEquals("icon-bytes", Files.readString(expectedNewIcon));

        Artwork reloaded = artworkService.findById(migratedFilm.getArtworkId()).orElseThrow();
        assertEquals("covers/poster.jpg", reloaded.getImage());
        assertEquals("covers/platforms/steam.png",
                artworkService.listGamePlatforms().stream()
                        .filter(p -> p.getGameplatform().equals(platform.getGameplatform()))
                        .findFirst().orElseThrow().getImage());
        assertEquals("https://example.com/max.png",
                artworkService.listWhereToSee().stream()
                        .filter(w -> w.getWhereToSee().equals(service.getWhereToSee()))
                        .findFirst().orElseThrow().getImage());
        assertEquals(externalCover.toString(),
                artworkService.findById(externalFilm.getArtworkId()).orElseThrow().getImage());
        assertEquals(1, reviewService.listByArtwork(migratedFilm.getArtworkId()).size());
    }

    @Test
    void changeDataDirectoryPreservesUnrelatedFilesWhenDeletingOldData(@TempDir Path tempDir) throws IOException {
        Path unrelated = dataDir.resolve("notes.txt");
        Files.writeString(unrelated, "keep me");
        Path cover = coversDir.resolve("c.jpg");
        Files.writeString(cover, "img");
        artworkService.save(new Film(null, "Keep Notes", cover.toString(), List.of(), List.of(), 100f));

        Path newDir = tempDir.resolve("new-location");
        BackupService dynamicService = new BackupService();
        BackupService.DataDirectoryChangeResult result =
                dynamicService.changeDataDirectory(newDir, true, true);

        assertTrue(result.oldDataDeleted());
        assertFalse(result.oldDirectoryRemoved());
        assertTrue(Files.isDirectory(dataDir));
        assertTrue(Files.isRegularFile(unrelated));
        assertFalse(Files.exists(dataDir.resolve("checkflist.db")));
        assertFalse(Files.exists(coversDir));
        assertEquals(1, artworkService.listAll().size());
    }

    @Test
    void changeDataDirectoryWithoutMigrationKeepsOldDataAndOpensTarget(@TempDir Path tempDir) throws IOException {
        artworkService.save(new Film(null, "Old Film", null, List.of(), List.of(), 100f));

        Path newDir = tempDir.resolve("fresh-location");
        BackupService dynamicService = new BackupService();
        BackupService.DataDirectoryChangeResult result =
                dynamicService.changeDataDirectory(newDir, false, false);

        assertFalse(result.migrated());
        assertFalse(result.oldDataDeleted());
        assertFalse(result.oldDirectoryRemoved());
        assertTrue(Files.isRegularFile(dataDir.resolve("checkflist.db")));
        assertTrue(Files.isRegularFile(newDir.resolve("checkflist.db")));
        assertTrue(Files.isDirectory(newDir.resolve("covers")));
        assertTrue(artworkService.listAll().isEmpty());

        // Switching back without migration opens the original database intact.
        dynamicService.changeDataDirectory(dataDir, false, false);
        assertEquals(1, artworkService.listAll().size());
        assertEquals("Old Film", artworkService.listAll().getFirst().getTitle());
    }

    @Test
    void exportAndRestoreNormalizeManagedCoverPathsToPortableRelative(@TempDir Path tempDir)
            throws IOException {
        Path cover = coversDir.resolve("legacy-poster.jpg");
        Path icon = coversDir.resolve("platforms/legacy-icon.png");
        Files.createDirectories(icon.getParent());
        Files.writeString(cover, "poster");
        Files.writeString(icon, "icon");

        // Store legacy absolute paths in SQLite.
        Artwork film = artworkService.save(new Film(
                null, "Legacy Film", cover.toAbsolutePath().toString(), List.of(), List.of(), 100f));
        var platform = artworkService.saveGamePlatform("Steam", icon.toAbsolutePath().toString());
        var service = artworkService.saveWhereToSee("Filmin", "covers\\platforms\\legacy-icon.png");

        Path zip = tempDir.resolve("normalized.zip");
        backupService.exportBackup(zip);
        backupService.restoreBackup(zip);

        assertEquals("covers/legacy-poster.jpg",
                artworkService.findById(film.getArtworkId()).orElseThrow().getImage());
        assertEquals("covers/platforms/legacy-icon.png",
                artworkService.listGamePlatforms().stream()
                        .filter(p -> p.getGameplatform().equals(platform.getGameplatform()))
                        .findFirst().orElseThrow().getImage());
        assertEquals("covers/platforms/legacy-icon.png",
                artworkService.listWhereToSee().stream()
                        .filter(w -> w.getWhereToSee().equals(service.getWhereToSee()))
                        .findFirst().orElseThrow().getImage());
    }

    @Test
    void restoreRejectsArchivesExceedingSizeLimit(@TempDir Path tempDir) throws IOException {
        BackupService limited = new BackupService(dataDir, coversDir, 1024L);
        Path oversizedZip = tempDir.resolve("oversized.zip");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(oversizedZip))) {
            zos.putNextEntry(new ZipEntry("covers/huge.jpg"));
            zos.write(new byte[2048]);
            zos.closeEntry();
        }
        IllegalArgumentException ex =
                assertThrows(IllegalArgumentException.class, () -> limited.restoreBackup(oversizedZip));
        assertTrue(ex.getMessage().contains("512 MB"));
    }

    @Test
    void storageSummaryAndBatchImageOptimizationUpdateDbAtomically() throws IOException {
        Path coverPng = coversDir.resolve("big-cover.png");
        java.awt.image.BufferedImage image =
                new java.awt.image.BufferedImage(1200, 1600, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = image.createGraphics();
        g.setColor(new java.awt.Color(40, 120, 180));
        g.fillRect(0, 0, 1200, 1600);
        g.dispose();
        assertTrue(javax.imageio.ImageIO.write(image, "png", coverPng.toFile()));

        Artwork film = artworkService.save(new Film(
                null, "Big Cover", "covers/big-cover.png", List.of(), List.of(), 120f));

        BackupService.StorageSummary before = backupService.getStorageSummary();
        assertTrue(before.databaseBytes() > 0);
        assertEquals(1, before.coversFileCount());
        assertEquals(Files.size(coverPng), before.coversBytes());
        assertEquals(before.databaseBytes() + before.coversBytes(), before.totalBytes());

        BackupService.ImageOptimizationSummary opt = backupService.optimizeStoredImages();
        assertEquals(1, opt.totalScanned());
        assertEquals(1, opt.optimizedCount());
        assertFalse(Files.exists(coverPng));
        assertTrue(Files.isRegularFile(coversDir.resolve("big-cover.jpg")));

        assertEquals("covers/big-cover.jpg",
                artworkService.findById(film.getArtworkId()).orElseThrow().getImage());
    }

    @Test
    void cleanOrphanedImagesAndCompactRemovesUnreferencedFilesAndPreservesReferenced() throws IOException {
        Path platformsDir = coversDir.resolve("platforms");
        Path extraSubdir = coversDir.resolve("temp-subdir");
        Files.createDirectories(platformsDir);
        Files.createDirectories(extraSubdir);

        Path keptCover = coversDir.resolve("kept-cover.jpg");
        Path keptIcon = platformsDir.resolve("kept-icon.png");
        Path orphanCover = coversDir.resolve("orphan-cover.jpg");
        Path orphanIcon = platformsDir.resolve("orphan-icon.png");
        Path orphanNested = extraSubdir.resolve("stale.jpg");

        Files.writeString(keptCover, "keep-me");
        Files.writeString(keptIcon, "keep-icon");
        Files.writeString(orphanCover, "orphan-cover-bytes");
        Files.writeString(orphanIcon, "orphan-icon-bytes");
        Files.writeString(orphanNested, "stale-bytes");

        Artwork film = artworkService.save(new Film(
                null, "Kept Film", "covers/kept-cover.jpg", List.of(), List.of(), 100f));
        artworkService.saveWhereToSee("Max", keptIcon.toAbsolutePath().normalize().toString());

        BackupService.MaintenanceSummary summary = backupService.cleanOrphanedImagesAndCompact();
        assertEquals(3, summary.orphanFilesDeleted());
        assertTrue(summary.orphanBytesFreed() > 0L);
        assertTrue(summary.databaseBytesAfter() > 0L);

        assertTrue(Files.isRegularFile(keptCover));
        assertTrue(Files.isRegularFile(keptIcon));
        assertFalse(Files.exists(orphanCover));
        assertFalse(Files.exists(orphanIcon));
        assertFalse(Files.exists(orphanNested));
        assertFalse(Files.exists(extraSubdir));
        assertTrue(Files.isDirectory(coversDir));
        assertTrue(Files.isDirectory(platformsDir));

        assertEquals("Kept Film", artworkService.findById(film.getArtworkId()).orElseThrow().getTitle());
    }

    @Test
    void changeDataDirectoryRejectsSameOrNestedDirectories() {
        BackupService dynamicService = new BackupService();
        assertThrows(IllegalArgumentException.class,
                () -> dynamicService.changeDataDirectory(dataDir, true, false));
        assertThrows(IllegalArgumentException.class,
                () -> dynamicService.changeDataDirectory(dataDir.resolve("nested"), true, false));
        assertThrows(IllegalArgumentException.class,
                () -> dynamicService.changeDataDirectory(dataDir.getParent(), true, false));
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
