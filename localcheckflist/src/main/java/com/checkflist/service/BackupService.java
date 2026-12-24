package com.checkflist.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import com.checkflist.db.Database;

/**
 * Exports and restores ZIP backups containing a consistent SQLite snapshot
 * ({@code checkflist.db}) and the managed {@code covers/} directory using only
 * standard JDK {@code java.util.zip}.
 */
public class BackupService {

    private static final String DB_ENTRY_NAME = "checkflist.db";
    private static final String COVERS_PREFIX = "covers/";
    private static final String[] SQLITE_SIDECAR_SUFFIXES = {"-wal", "-shm", "-journal"};

    private final Path dataDir;
    private final Path coversDir;

    /** Creates the backup service targeting the application's default data directory. */
    public BackupService() {
        this(Database.getDataDir(), LocalImageStorage.COVERS_DIR);
    }

    /** Creates a backup service bound to specific directories (used by tests). */
    BackupService(Path dataDir, Path coversDir) {
        this.dataDir = Objects.requireNonNull(dataDir, "Data directory is required").toAbsolutePath().normalize();
        this.coversDir = Objects.requireNonNull(coversDir, "Covers directory is required").toAbsolutePath().normalize();
    }

    /** Returns the application data directory displayed in settings. */
    public Path getDataDirectory() {
        return dataDir;
    }

    /**
     * Creates a ZIP archive containing a consistent snapshot of the SQLite
     * database (via {@code VACUUM INTO}) and all files inside the managed
     * covers directory.
     */
    public void exportBackup(Path destinationZip) throws IOException {
        Objects.requireNonNull(destinationZip, "Destination ZIP path is required");
        Path normalizedDest = destinationZip.toAbsolutePath().normalize();
        if (normalizedDest.getParent() != null) {
            Files.createDirectories(normalizedDest.getParent());
        }

        Path tempDir = Files.createTempDirectory("checkflist-backup-");
        Path snapshotFile = tempDir.resolve(DB_ENTRY_NAME);
        try {
            createSqliteSnapshot(snapshotFile);
            try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(normalizedDest))) {
                addFileToZip(zos, snapshotFile, DB_ENTRY_NAME);
                if (Files.isDirectory(coversDir)) {
                    try (Stream<Path> paths = Files.walk(coversDir)) {
                        for (Path path : paths.filter(Files::isRegularFile).sorted().toList()) {
                            String relative = coversDir.relativize(path).toString().replace('\\', '/');
                            addFileToZip(zos, path, COVERS_PREFIX + relative);
                        }
                    }
                }
            }
        } finally {
            deleteRecursively(tempDir);
        }
    }

    /**
     * Validates and restores a ZIP backup archive, replacing the active SQLite
     * database and the contents of the managed covers directory.
     *
     * @throws IllegalArgumentException if the archive is missing, contains invalid
     *         entries, or holds a corrupted/incompatible SQLite database
     */
    public void restoreBackup(Path sourceZip) throws IOException {
        if (sourceZip == null || !Files.isRegularFile(sourceZip)) {
            throw new IllegalArgumentException("Backup archive does not exist.");
        }

        Path stagingDir = Files.createTempDirectory("checkflist-restore-");
        try {
            extractAndValidateEntries(sourceZip, stagingDir);

            Path stagingDb = stagingDir.resolve(DB_ENTRY_NAME);
            if (!Files.isRegularFile(stagingDb)) {
                throw new IllegalArgumentException("Backup archive does not contain checkflist.db.");
            }
            validateSqliteDatabase(stagingDb);

            Path targetDb = Database.getDatabaseFile();
            if (targetDb.getParent() != null) {
                Files.createDirectories(targetDb.getParent());
            }
            Files.copy(stagingDb, targetDb, StandardCopyOption.REPLACE_EXISTING);
            deleteSqliteSidecars(targetDb);
            Database.init();

            replaceCoversDirectory(stagingDir.resolve("covers"));
        } finally {
            deleteRecursively(stagingDir);
        }
    }

    /**
     * Deletes the active SQLite database (and sidecar files), removes all
     * managed cover/icon files, and reinitializes a fresh empty schema.
     */
    public void resetDatabase() throws IOException {
        Path targetDb = Database.getDatabaseFile();
        Files.deleteIfExists(targetDb);
        deleteSqliteSidecars(targetDb);

        if (Files.exists(coversDir)) {
            deleteRecursively(coversDir);
        }
        Files.createDirectories(coversDir);

        Database.init();
    }

    private void createSqliteSnapshot(Path snapshotFile) {
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement("VACUUM INTO ?")) {
            ps.setString(1, snapshotFile.toAbsolutePath().toString());
            ps.execute();
        } catch (SQLException e) {
            throw new PersistenceException("Could not create SQLite snapshot for backup.", e);
        }
    }

    private void addFileToZip(ZipOutputStream zos, Path file, String entryName) throws IOException {
        ZipEntry entry = new ZipEntry(entryName);
        zos.putNextEntry(entry);
        Files.copy(file, zos);
        zos.closeEntry();
    }

    private void extractAndValidateEntries(Path sourceZip, Path stagingDir) throws IOException {
        Path normalizedRoot = stagingDir.toAbsolutePath().normalize();
        try (InputStream in = Files.newInputStream(sourceZip);
             ZipInputStream zis = new ZipInputStream(in)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String rawName = entry.getName().replace('\\', '/');
                if (rawName.isEmpty() || rawName.startsWith("/") || rawName.contains("..")) {
                    throw new IllegalArgumentException("Backup archive contains an unsafe entry path: " + rawName);
                }
                boolean isDb = DB_ENTRY_NAME.equals(rawName);
                boolean isCover = rawName.startsWith(COVERS_PREFIX);
                if (!isDb && !isCover) {
                    throw new IllegalArgumentException("Backup archive contains an unexpected entry: " + rawName);
                }

                Path target = normalizedRoot.resolve(rawName).normalize();
                if (!target.startsWith(normalizedRoot) || target.equals(normalizedRoot)) {
                    throw new IllegalArgumentException("Backup archive entry escapes staging directory: " + rawName);
                }

                if (entry.isDirectory()) {
                    Files.createDirectories(target);
                } else {
                    if (target.getParent() != null) {
                        Files.createDirectories(target.getParent());
                    }
                    Files.copy(zis, target, StandardCopyOption.REPLACE_EXISTING);
                }
                zis.closeEntry();
            }
        }
    }

    private void validateSqliteDatabase(Path dbFile) {
        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbFile.toAbsolutePath());
             Statement st = conn.createStatement()) {
            try (ResultSet integrity = st.executeQuery("PRAGMA integrity_check")) {
                if (!integrity.next() || !"ok".equalsIgnoreCase(integrity.getString(1))) {
                    throw new IllegalArgumentException("Backup database is corrupted or invalid.");
                }
            }
            Set<String> tables = new HashSet<>();
            try (ResultSet rs = st.executeQuery("SELECT name FROM sqlite_master WHERE type = 'table'")) {
                while (rs.next()) {
                    tables.add(rs.getString("name"));
                }
            }
            if (!tables.contains("artwork") || !tables.contains("Review")) {
                throw new IllegalArgumentException("Backup database is missing required tables.");
            }
        } catch (SQLException e) {
            throw new IllegalArgumentException("Backup database is corrupted or invalid.", e);
        }
    }

    private void deleteSqliteSidecars(Path targetDb) throws IOException {
        Path parent = targetDb.getParent();
        String baseName = targetDb.getFileName().toString();
        for (String suffix : SQLITE_SIDECAR_SUFFIXES) {
            Path sidecar = parent != null ? parent.resolve(baseName + suffix) : Path.of(baseName + suffix);
            Files.deleteIfExists(sidecar);
        }
    }

    private void replaceCoversDirectory(Path stagingCovers) throws IOException {
        if (Files.exists(coversDir)) {
            deleteRecursively(coversDir);
        }
        Files.createDirectories(coversDir);
        if (!Files.isDirectory(stagingCovers)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(stagingCovers)) {
            for (Path source : paths.sorted().toList()) {
                Path relative = stagingCovers.relativize(source);
                if (relative.toString().isEmpty()) {
                    continue;
                }
                Path destination = coversDir.resolve(relative);
                if (Files.isDirectory(source)) {
                    Files.createDirectories(destination);
                } else {
                    if (destination.getParent() != null) {
                        Files.createDirectories(destination.getParent());
                    }
                    Files.copy(source, destination, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    private void deleteRecursively(Path directory) throws IOException {
        if (directory == null || !Files.exists(directory)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(directory)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }
}
