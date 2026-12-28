package com.checkflist.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.checkflist.db.Database;
import com.checkflist.model.Film;

/**
 * Tests for portable relative paths ({@code covers/...}) and safe orphan
 * cleanup across relative and legacy absolute references.
 */
class LocalImageStorageTest {

    private Path previousDataDir;
    private Path previousDb;
    private Path dataDir;
    private ArtworkService artworkService;

    @BeforeEach
    void setUp(@TempDir Path tempDir) {
        previousDataDir = Database.getDataDir();
        previousDb = Database.getDatabaseFile();
        dataDir = tempDir.resolve("data");
        Database.setDataDir(dataDir);
        Database.init();
        artworkService = new ArtworkService();
    }

    @AfterEach
    void tearDown() {
        Database.setDataDir(previousDataDir);
        Database.setDatabaseFile(previousDb);
    }

    @Test
    void copyToManagedFolderReturnsRelativeSlashSeparatedPaths(@TempDir Path tempDir) throws IOException {
        Path source = tempDir.resolve("My Cover.PNG");
        Files.writeString(source, "png-bytes");

        String storedCover = LocalImageStorage.copyToManagedFolder(source.toFile(), LocalImageStorage.getCoversDir());
        assertTrue(storedCover.startsWith("covers/"));
        assertFalse(storedCover.contains("\\"));
        assertTrue(storedCover.endsWith(".png"));

        Path resolvedCover = LocalImageStorage.resolveLocalPath(storedCover);
        assertTrue(Files.isRegularFile(resolvedCover));
        assertEquals("png-bytes", Files.readString(resolvedCover));

        String storedIcon = LocalImageStorage.copyToManagedFolder(
                source.toFile(), LocalImageStorage.getPlatformIconsDir());
        assertTrue(storedIcon.startsWith("covers/platforms/"));
        assertFalse(storedIcon.contains("\\"));
        assertTrue(Files.isRegularFile(LocalImageStorage.resolveLocalPath(storedIcon)));

        // Legacy absolute paths continue to resolve properly.
        assertEquals(resolvedCover, LocalImageStorage.resolveLocalPath(resolvedCover.toString()));
    }

    @Test
    void deleteImageIfUnusedRespectsBothRelativeAndLegacyAbsoluteReferences(@TempDir Path tempDir)
            throws IOException {
        Path source = tempDir.resolve("poster.jpg");
        Files.writeString(source, "jpg-bytes");

        String relative = LocalImageStorage.copyToManagedFolder(source.toFile(), LocalImageStorage.getCoversDir());
        Path absoluteFile = LocalImageStorage.resolveLocalPath(relative);
        assertTrue(Files.isRegularFile(absoluteFile));

        // Referenced by relative path: calling delete with absolute form must keep it.
        var film = artworkService.save(new Film(null, "Film", relative, List.of(), List.of(), null));
        artworkService.deleteImageIfUnused(absoluteFile.toString());
        assertTrue(Files.isRegularFile(absoluteFile));

        // Unreferenced after deleting the artwork: deleting temp path removes file.
        artworkService.delete(film.getArtworkId());
        assertFalse(Files.exists(absoluteFile));

        // Temporary unreferenced file created directly in covers/ is cleaned up.
        String tempStored = LocalImageStorage.copyToManagedFolder(source.toFile(), LocalImageStorage.getCoversDir());
        Path tempFile = LocalImageStorage.resolveLocalPath(tempStored);
        assertTrue(Files.isRegularFile(tempFile));
        artworkService.deleteImageIfUnused(tempStored);
        assertFalse(Files.exists(tempFile));
    }
}
