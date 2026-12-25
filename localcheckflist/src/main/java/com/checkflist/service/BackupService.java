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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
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

    private final Path fixedDataDir;
    private final Path fixedCoversDir;

    /** Result of changing the active local data directory. */
    public record DataDirectoryChangeResult(
            Path newDirectory,
            boolean migrated,
            boolean oldDataDeleted,
            boolean oldDirectoryRemoved) {
    }

    /** Creates the backup service dynamically targeting the active application data directory. */
    public BackupService() {
        this.fixedDataDir = null;
        this.fixedCoversDir = null;
    }

    /** Creates a backup service bound to specific directories (used by tests). */
    BackupService(Path dataDir, Path coversDir) {
        this.fixedDataDir = Objects.requireNonNull(dataDir, "Data directory is required").toAbsolutePath().normalize();
        this.fixedCoversDir = Objects.requireNonNull(coversDir, "Covers directory is required").toAbsolutePath().normalize();
    }

    /** Returns the active application data directory displayed in settings. */
    public Path getDataDirectory() {
        return fixedDataDir != null ? fixedDataDir : Database.getDataDir();
    }

    /** Returns the default application data directory ({@code ~/.localcheckflist}). */
    public Path getDefaultDataDirectory() {
        return Database.getDefaultDataDir();
    }

    /** Returns {@code true} if {@code directory} already contains {@code checkflist.db}. */
    public boolean hasDatabaseAt(Path directory) {
        if (directory == null) {
            return false;
        }
        return Files.isRegularFile(directory.toAbsolutePath().normalize().resolve(DB_ENTRY_NAME));
    }

    private Path getCoversDirectory() {
        return fixedCoversDir != null ? fixedCoversDir : LocalImageStorage.getCoversDir();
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
        Path activeCoversDir = getCoversDirectory();
        try {
            createSqliteSnapshot(snapshotFile);
            try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(normalizedDest))) {
                addFileToZip(zos, snapshotFile, DB_ENTRY_NAME);
                if (Files.isDirectory(activeCoversDir)) {
                    try (Stream<Path> paths = Files.walk(activeCoversDir)) {
                        for (Path path : paths.filter(Files::isRegularFile).sorted().toList()) {
                            String relative = activeCoversDir.relativize(path).toString().replace('\\', '/');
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
        Path activeCoversDir = getCoversDirectory();
        Files.deleteIfExists(targetDb);
        deleteSqliteSidecars(targetDb);

        if (Files.exists(activeCoversDir)) {
            deleteRecursively(activeCoversDir);
        }
        Files.createDirectories(activeCoversDir);

        Database.init();
    }

    /**
     * Switches the active data directory (database + {@code covers/}),
     * optionally migrating existing data (and rewriting managed image paths)
     * and optionally removing LocalCheckflist's managed files from the previous
     * directory once the switch succeeds.
     *
     * @throws IllegalArgumentException if {@code targetDirectory} is the same
     *         as the active directory, is not a directory, is nested inside the
     *         active directory (or vice versa), or contains an invalid SQLite
     *         database when switching without migration
     */
    public DataDirectoryChangeResult changeDataDirectory(
            Path targetDirectory,
            boolean migrateExistingData,
            boolean deleteOldData) throws IOException {
        Path oldDataDir = getDataDirectory().toAbsolutePath().normalize();
        Path oldCoversDir = getCoversDirectory().toAbsolutePath().normalize();
        Path newDataDir = Objects.requireNonNull(targetDirectory, "Target directory is required")
                .toAbsolutePath()
                .normalize();
        Path newCoversDir = newDataDir.resolve("covers").toAbsolutePath().normalize();

        if (newDataDir.equals(oldDataDir)) {
            throw new IllegalArgumentException("La carpeta seleccionada ya es la ubicación actual.");
        }
        if (Files.exists(newDataDir) && !Files.isDirectory(newDataDir)) {
            throw new IllegalArgumentException("La ruta seleccionada no es una carpeta válida.");
        }
        if (newDataDir.startsWith(oldDataDir) || oldDataDir.startsWith(newDataDir)) {
            throw new IllegalArgumentException(
                    "La nueva carpeta no puede estar dentro de la carpeta actual ni contenerla.");
        }

        Files.createDirectories(newDataDir);

        if (migrateExistingData) {
            Path tempDir = Files.createTempDirectory("checkflist-migrate-");
            Path snapshotFile = tempDir.resolve(DB_ENTRY_NAME);
            try {
                createSqliteSnapshot(snapshotFile);
                rewriteManagedImagePaths(snapshotFile, oldDataDir, oldCoversDir, newCoversDir);
                copyDirectoryContents(oldCoversDir, newCoversDir);

                Path targetDb = newDataDir.resolve(DB_ENTRY_NAME);
                Files.copy(snapshotFile, targetDb, StandardCopyOption.REPLACE_EXISTING);
                deleteSqliteSidecars(targetDb);

                switchActiveDataDirAndInit(oldDataDir, newDataDir);
            } finally {
                deleteRecursively(tempDir);
            }
        } else {
            Path targetDb = newDataDir.resolve(DB_ENTRY_NAME);
            if (Files.isRegularFile(targetDb)) {
                validateSqliteDatabase(targetDb);
            }
            switchActiveDataDirAndInit(oldDataDir, newDataDir);
            Files.createDirectories(newCoversDir);
        }

        boolean oldDirectoryRemoved = false;
        if (deleteOldData) {
            Path oldDb = oldDataDir.resolve(DB_ENTRY_NAME);
            Files.deleteIfExists(oldDb);
            deleteSqliteSidecars(oldDb);
            if (Files.exists(oldCoversDir)) {
                deleteRecursively(oldCoversDir);
            }
            if (Files.isDirectory(oldDataDir)) {
                try (Stream<Path> entries = Files.list(oldDataDir)) {
                    if (entries.findAny().isEmpty()) {
                        oldDirectoryRemoved = Files.deleteIfExists(oldDataDir);
                    }
                }
            }
        }

        return new DataDirectoryChangeResult(newDataDir, migrateExistingData, deleteOldData, oldDirectoryRemoved);
    }

    private void switchActiveDataDirAndInit(Path oldDataDir, Path newDataDir) {
        Database.setDataDir(newDataDir);
        try {
            Database.init();
        } catch (RuntimeException ex) {
            Database.setDataDir(oldDataDir);
            throw ex;
        }
    }

    private void rewriteManagedImagePaths(
            Path snapshotDb,
            Path oldDataDir,
            Path oldCoversDir,
            Path newCoversDir) {
        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + snapshotDb.toAbsolutePath())) {
            conn.setAutoCommit(false);
            try {
                rewriteTableImagePaths(conn, "artwork", "artwork_id", oldDataDir, oldCoversDir, newCoversDir);
                rewriteTableImagePaths(conn, "gamePlatform", "gamePlatform_id", oldDataDir, oldCoversDir, newCoversDir);
                rewriteTableImagePaths(conn, "whereToSee", "whereToSee_id", oldDataDir, oldCoversDir, newCoversDir);
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new PersistenceException("Could not update image paths during data directory migration.", e);
        }
    }

    private void rewriteTableImagePaths(
            Connection conn,
            String table,
            String idColumn,
            Path oldDataDir,
            Path oldCoversDir,
            Path newCoversDir) throws SQLException {
        record PendingUpdate(int id, String newImagePath) {
        }
        List<PendingUpdate> updates = new ArrayList<>();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(
                     "SELECT " + idColumn + ", image FROM " + table
                             + " WHERE image IS NOT NULL AND TRIM(image) <> ''")) {
            while (rs.next()) {
                String raw = rs.getString("image").trim();
                String lower = raw.toLowerCase(Locale.ROOT);
                if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("file:")) {
                    continue;
                }
                Path resolved;
                try {
                    Path parsed = Path.of(raw);
                    resolved = parsed.isAbsolute()
                            ? parsed.normalize()
                            : oldDataDir.resolve(parsed).toAbsolutePath().normalize();
                } catch (RuntimeException ex) {
                    continue;
                }
                if (resolved.startsWith(oldCoversDir) && !resolved.equals(oldCoversDir)) {
                    Path relative = oldCoversDir.relativize(resolved);
                    String updated = newCoversDir.resolve(relative).toAbsolutePath().normalize().toString();
                    updates.add(new PendingUpdate(rs.getInt(idColumn), updated));
                }
            }
        }

        if (updates.isEmpty()) {
            return;
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE " + table + " SET image = ? WHERE " + idColumn + " = ?")) {
            for (PendingUpdate update : updates) {
                ps.setString(1, update.newImagePath());
                ps.setInt(2, update.id());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private void copyDirectoryContents(Path sourceDir, Path destinationDir) throws IOException {
        Files.createDirectories(destinationDir);
        if (!Files.isDirectory(sourceDir)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(sourceDir)) {
            for (Path source : paths.sorted().toList()) {
                Path relative = sourceDir.relativize(source);
                if (relative.toString().isEmpty()) {
                    continue;
                }
                Path destination = destinationDir.resolve(relative);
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
        Path activeCoversDir = getCoversDirectory();
        if (Files.exists(activeCoversDir)) {
            deleteRecursively(activeCoversDir);
        }
        copyDirectoryContents(stagingCovers, activeCoversDir);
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
