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
    private static final int COPY_BUFFER_SIZE = 8192;

    /** Maximum total uncompressed bytes permitted when restoring a ZIP backup (512 MB). */
    public static final long MAX_RESTORE_BYTES = 512L * 1024L * 1024L;

    private final Path fixedDataDir;
    private final Path fixedCoversDir;
    private final long maxRestoreBytes;

    /** Result of changing the active local data directory. */
    public record DataDirectoryChangeResult(
            Path newDirectory,
            boolean migrated,
            boolean oldDataDeleted,
            boolean oldDirectoryRemoved) {
    }

    /** Storage breakdown for the active SQLite database and managed covers folder. */
    public record StorageSummary(
            long databaseBytes,
            int coversFileCount,
            long coversBytes,
            long totalBytes) {
    }

    /** Result of running on-demand batch image optimization over {@code covers/}. */
    public record ImageOptimizationSummary(
            int totalScanned,
            int optimizedCount,
            long bytesSaved) {
    }

    /** Result of deleting unreferenced files inside {@code covers/} and compacting SQLite. */
    public record MaintenanceSummary(
            int orphanFilesDeleted,
            long orphanBytesFreed,
            long databaseBytesBefore,
            long databaseBytesAfter) {

        /** Returns the non-negative number of database bytes reclaimed by {@code VACUUM}. */
        public long databaseBytesSaved() {
            return Math.max(0L, databaseBytesBefore - databaseBytesAfter);
        }
    }

    /** Creates the backup service dynamically targeting the active application data directory. */
    public BackupService() {
        this.fixedDataDir = null;
        this.fixedCoversDir = null;
        this.maxRestoreBytes = MAX_RESTORE_BYTES;
    }

    /** Creates a backup service bound to specific directories (used by tests). */
    BackupService(Path dataDir, Path coversDir) {
        this(dataDir, coversDir, MAX_RESTORE_BYTES);
    }

    /** Creates a backup service bound to specific directories and extraction limit (used by tests). */
    BackupService(Path dataDir, Path coversDir, long maxRestoreBytes) {
        this.fixedDataDir = Objects.requireNonNull(dataDir, "Data directory is required").toAbsolutePath().normalize();
        this.fixedCoversDir = Objects.requireNonNull(coversDir, "Covers directory is required").toAbsolutePath().normalize();
        this.maxRestoreBytes = Math.max(1L, maxRestoreBytes);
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
        Path activeDataDir = getDataDirectory().toAbsolutePath().normalize();
        Path activeCoversDir = getCoversDirectory().toAbsolutePath().normalize();
        try {
            createSqliteSnapshot(snapshotFile);
            normalizeManagedImagePaths(snapshotFile, activeDataDir, activeCoversDir, activeCoversDir);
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
            Path activeDataDir = getDataDirectory().toAbsolutePath().normalize();
            Path activeCoversDir = getCoversDirectory().toAbsolutePath().normalize();
            normalizeManagedImagePaths(targetDb, activeDataDir, activeCoversDir, activeCoversDir);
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
                normalizeManagedImagePaths(snapshotFile, oldDataDir, oldCoversDir, oldCoversDir);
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

    /**
     * Computes disk usage for {@code checkflist.db} (including WAL/SHM/journal
     * sidecars) and all regular files under {@code covers/}.
     */
    public StorageSummary getStorageSummary() throws IOException {
        Path activeDataDir = getDataDirectory().toAbsolutePath().normalize();
        Path dbFile = activeDataDir.resolve(DB_ENTRY_NAME);
        long dbBytes = fileSizeIfExists(dbFile);
        for (String suffix : SQLITE_SIDECAR_SUFFIXES) {
            dbBytes += fileSizeIfExists(activeDataDir.resolve(DB_ENTRY_NAME + suffix));
        }

        Path activeCoversDir = getCoversDirectory().toAbsolutePath().normalize();
        int coversCount = 0;
        long coversBytes = 0L;
        if (Files.isDirectory(activeCoversDir)) {
            try (Stream<Path> paths = Files.walk(activeCoversDir)) {
                for (Path file : paths.filter(Files::isRegularFile).toList()) {
                    coversCount++;
                    coversBytes += fileSizeIfExists(file);
                }
            }
        }
        return new StorageSummary(dbBytes, coversCount, coversBytes, dbBytes + coversBytes);
    }

    /**
     * Optimizes all existing images inside {@code covers/} and
     * {@code covers/platforms/}. When an image's extension changes, updates
     * references atomically in SQLite before deleting the old file.
     */
    public ImageOptimizationSummary optimizeStoredImages() throws IOException {
        Path activeDataDir = getDataDirectory().toAbsolutePath().normalize();
        Path activeCoversDir = getCoversDirectory().toAbsolutePath().normalize();
        if (!Files.isDirectory(activeCoversDir)) {
            return new ImageOptimizationSummary(0, 0, 0L);
        }

        List<Path> files;
        try (Stream<Path> paths = Files.walk(activeCoversDir)) {
            files = paths.filter(Files::isRegularFile).sorted().toList();
        }

        Path dbFile = activeDataDir.resolve(DB_ENTRY_NAME);
        int totalScanned = 0;
        int optimizedCount = 0;
        long bytesSaved = 0L;

        for (Path file : files) {
            totalScanned++;
            String fileName = file.getFileName().toString();
            int dot = fileName.lastIndexOf('.');
            String baseName = dot > 0 ? fileName.substring(0, dot) : fileName;
            String originalExt = dot >= 0 ? fileName.substring(dot).toLowerCase(Locale.ROOT) : "";

            byte[] originalBytes = Files.readAllBytes(file);
            ImageOptimizer.TargetKind kind = ImageOptimizer.kindForDirectory(file.getParent());
            ImageOptimizer.OptimizationResult result =
                    ImageOptimizer.optimize(originalBytes, originalExt, kind);
            if (!result.optimized()) {
                continue;
            }

            String targetExt = result.extension();
            if (targetExt.equalsIgnoreCase(originalExt)) {
                Path tempFile = file.getParent().resolve("." + fileName + ".opt-tmp");
                try {
                    Files.write(tempFile, result.bytes());
                    Files.move(tempFile, file, StandardCopyOption.REPLACE_EXISTING);
                } finally {
                    Files.deleteIfExists(tempFile);
                }
            } else {
                Path newFile = resolveUniqueSibling(file.getParent(), baseName, targetExt);
                Files.write(newFile, result.bytes());
                String oldRelative = "covers/" + activeCoversDir.relativize(file).toString().replace('\\', '/');
                String newRelative = "covers/" + activeCoversDir.relativize(newFile).toString().replace('\\', '/');
                String oldBackslash = oldRelative.replace('/', '\\');
                String oldAbsolute = file.toAbsolutePath().normalize().toString();
                try {
                    if (Files.isRegularFile(dbFile)) {
                        replaceImageReferenceAtomically(dbFile, oldRelative, oldBackslash, oldAbsolute, newRelative);
                    }
                } catch (SQLException | RuntimeException ex) {
                    Files.deleteIfExists(newFile);
                    throw new PersistenceException("Could not update image reference after optimization.", ex);
                }
                Files.deleteIfExists(file);
            }

            optimizedCount++;
            bytesSaved += result.bytesSaved();
        }
        return new ImageOptimizationSummary(totalScanned, optimizedCount, bytesSaved);
    }

    /**
     * Deletes unreferenced files under {@code covers/} (and removes any empty
     * subdirectories except {@code covers/} and {@code covers/platforms/}), then
     * compacts {@code checkflist.db} via {@code VACUUM}.
     */
    public MaintenanceSummary cleanOrphanedImagesAndCompact() throws IOException {
        Path activeDataDir = getDataDirectory().toAbsolutePath().normalize();
        Path activeCoversDir = getCoversDirectory().toAbsolutePath().normalize();
        Path dbFile = activeDataDir.resolve(DB_ENTRY_NAME);

        int deletedCount = 0;
        long freedBytes = 0L;

        if (Files.isDirectory(activeCoversDir)) {
            Set<Path> referenced = collectReferencedManagedFiles(dbFile, activeDataDir, activeCoversDir);
            List<Path> files;
            try (Stream<Path> paths = Files.walk(activeCoversDir)) {
                files = paths.filter(Files::isRegularFile).sorted().toList();
            }
            for (Path file : files) {
                Path normalized = file.toAbsolutePath().normalize();
                if (!referenced.contains(normalized)) {
                    long size = fileSizeIfExists(normalized);
                    try {
                        if (Files.deleteIfExists(normalized)) {
                            deletedCount++;
                            freedBytes += size;
                        }
                    } catch (IOException ignored) {
                        // Skip locked files without aborting maintenance.
                    }
                }
            }
            removeEmptySubdirectories(activeCoversDir);
        }

        long dbBytesBefore = getDatabaseDiskBytes(activeDataDir);
        if (Files.isRegularFile(dbFile)) {
            vacuumDatabase(dbFile);
        }
        long dbBytesAfter = getDatabaseDiskBytes(activeDataDir);
        return new MaintenanceSummary(deletedCount, freedBytes, dbBytesBefore, dbBytesAfter);
    }

    private long getDatabaseDiskBytes(Path activeDataDir) throws IOException {
        long dbBytes = fileSizeIfExists(activeDataDir.resolve(DB_ENTRY_NAME));
        for (String suffix : SQLITE_SIDECAR_SUFFIXES) {
            dbBytes += fileSizeIfExists(activeDataDir.resolve(DB_ENTRY_NAME + suffix));
        }
        return dbBytes;
    }

    private Set<Path> collectReferencedManagedFiles(
            Path dbFile,
            Path activeDataDir,
            Path activeCoversDir) {
        Set<Path> referenced = new HashSet<>();
        if (!Files.isRegularFile(dbFile)) {
            return referenced;
        }
        try (Connection conn = openDirectConnection(dbFile)) {
            collectTableImagePaths(conn, "artwork", activeDataDir, activeCoversDir, referenced);
            collectTableImagePaths(conn, "gamePlatform", activeDataDir, activeCoversDir, referenced);
            collectTableImagePaths(conn, "whereToSee", activeDataDir, activeCoversDir, referenced);
        } catch (SQLException e) {
            throw new PersistenceException("Could not scan database image references.", e);
        }
        return referenced;
    }

    private void collectTableImagePaths(
            Connection conn,
            String table,
            Path activeDataDir,
            Path activeCoversDir,
            Set<Path> target) throws SQLException {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(
                     "SELECT image FROM " + table + " WHERE image IS NOT NULL AND TRIM(image) <> ''")) {
            while (rs.next()) {
                String raw = rs.getString("image").trim();
                Path resolved = resolveManagedFilePath(raw, activeDataDir, activeCoversDir);
                if (resolved != null) {
                    target.add(resolved);
                }
            }
        }
    }

    private Path resolveManagedFilePath(String raw, Path activeDataDir, Path activeCoversDir) {
        String lower = raw.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("file:")) {
            return null;
        }
        try {
            Path parsed = Path.of(raw);
            Path resolved = parsed.isAbsolute()
                    ? parsed.normalize()
                    : activeDataDir.resolve(parsed).toAbsolutePath().normalize();
            if (resolved.startsWith(activeCoversDir) && !resolved.equals(activeCoversDir)) {
                return resolved;
            }
        } catch (RuntimeException ignored) {
            // Fall through to portable prefix resolution.
        }
        String portable = toPortableCoverPath(raw, activeDataDir, activeCoversDir, activeCoversDir);
        if (portable != null && portable.startsWith(COVERS_PREFIX)) {
            Path candidate = activeDataDir.resolve(portable).toAbsolutePath().normalize();
            if (candidate.startsWith(activeCoversDir) && !candidate.equals(activeCoversDir)) {
                return candidate;
            }
        }
        return null;
    }

    private void removeEmptySubdirectories(Path coversDir) throws IOException {
        Path platformsDir = coversDir.resolve("platforms").toAbsolutePath().normalize();
        List<Path> dirs;
        try (Stream<Path> paths = Files.walk(coversDir)) {
            dirs = paths.filter(Files::isDirectory)
                    .sorted(Comparator.reverseOrder())
                    .toList();
        }
        for (Path dir : dirs) {
            Path normalized = dir.toAbsolutePath().normalize();
            if (normalized.equals(coversDir) || normalized.equals(platformsDir)) {
                continue;
            }
            try (Stream<Path> entries = Files.list(normalized)) {
                if (entries.findAny().isEmpty()) {
                    Files.deleteIfExists(normalized);
                }
            } catch (IOException ignored) {
                // Skip directory if busy.
            }
        }
    }

    private void vacuumDatabase(Path dbFile) {
        try (Connection conn = openDirectConnection(dbFile);
             Statement st = conn.createStatement()) {
            st.execute("VACUUM");
        } catch (SQLException e) {
            throw new PersistenceException("Could not compact SQLite database.", e);
        }
    }

    private Connection openDirectConnection(Path dbFile) throws SQLException {
        Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbFile.toAbsolutePath());
        try (Statement st = conn.createStatement()) {
            st.execute("PRAGMA busy_timeout = 5000");
        }
        return conn;
    }

    private long fileSizeIfExists(Path path) throws IOException {
        return Files.isRegularFile(path) ? Files.size(path) : 0L;
    }

    private Path resolveUniqueSibling(Path folder, String baseName, String extension) {
        Path candidate = folder.resolve(baseName + extension);
        int counter = 1;
        while (Files.exists(candidate)) {
            candidate = folder.resolve(baseName + "-" + counter + extension);
            counter++;
        }
        return candidate;
    }

    private void replaceImageReferenceAtomically(
            Path dbFile,
            String oldRelative,
            String oldBackslash,
            String oldAbsolute,
            String newRelative) throws SQLException {
        try (Connection conn = openDirectConnection(dbFile)) {
            conn.setAutoCommit(false);
            try {
                updateImageColumn(conn, "artwork", oldRelative, oldBackslash, oldAbsolute, newRelative);
                updateImageColumn(conn, "gamePlatform", oldRelative, oldBackslash, oldAbsolute, newRelative);
                updateImageColumn(conn, "whereToSee", oldRelative, oldBackslash, oldAbsolute, newRelative);
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    private void updateImageColumn(
            Connection conn,
            String table,
            String oldRelative,
            String oldBackslash,
            String oldAbsolute,
            String newRelative) throws SQLException {
        String sql = "UPDATE " + table + " SET image = ? WHERE image IN (?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newRelative);
            ps.setString(2, oldRelative);
            ps.setString(3, oldBackslash);
            ps.setString(4, oldAbsolute);
            ps.executeUpdate();
        }
    }

    private void normalizeManagedImagePaths(
            Path dbFile,
            Path sourceDataDir,
            Path sourceCoversDir,
            Path existingCoversDir) {
        if (!Files.isRegularFile(dbFile)) {
            return;
        }
        try (Connection conn = openDirectConnection(dbFile)) {
            conn.setAutoCommit(false);
            try {
                normalizeTableImagePaths(conn, "artwork", "artwork_id",
                        sourceDataDir, sourceCoversDir, existingCoversDir);
                normalizeTableImagePaths(conn, "gamePlatform", "gamePlatform_id",
                        sourceDataDir, sourceCoversDir, existingCoversDir);
                normalizeTableImagePaths(conn, "whereToSee", "whereToSee_id",
                        sourceDataDir, sourceCoversDir, existingCoversDir);
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new PersistenceException("Could not normalize managed image paths.", e);
        }
    }

    private void normalizeTableImagePaths(
            Connection conn,
            String table,
            String idColumn,
            Path sourceDataDir,
            Path sourceCoversDir,
            Path existingCoversDir) throws SQLException {
        record PendingUpdate(int id, String newImagePath) {
        }
        List<PendingUpdate> updates = new ArrayList<>();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(
                     "SELECT " + idColumn + ", image FROM " + table
                             + " WHERE image IS NOT NULL AND TRIM(image) <> ''")) {
            while (rs.next()) {
                String raw = rs.getString("image").trim();
                String normalized = toPortableCoverPath(raw, sourceDataDir, sourceCoversDir, existingCoversDir);
                if (normalized != null && !normalized.equals(raw)) {
                    updates.add(new PendingUpdate(rs.getInt(idColumn), normalized));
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

    private String toPortableCoverPath(
            String raw,
            Path sourceDataDir,
            Path sourceCoversDir,
            Path existingCoversDir) {
        String lower = raw.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("file:")) {
            return null;
        }
        String slashes = raw.replace('\\', '/');
        if (slashes.startsWith("./")) {
            slashes = slashes.substring(2);
        }
        if (slashes.startsWith(COVERS_PREFIX) && slashes.length() > COVERS_PREFIX.length()) {
            return slashes;
        }
        try {
            Path parsed = Path.of(raw);
            Path resolved = parsed.isAbsolute()
                    ? parsed.normalize()
                    : sourceDataDir.resolve(parsed).toAbsolutePath().normalize();
            if (resolved.startsWith(sourceCoversDir) && !resolved.equals(sourceCoversDir)) {
                return COVERS_PREFIX + sourceCoversDir.relativize(resolved).toString().replace('\\', '/');
            }
        } catch (RuntimeException ignored) {
            // Fall back to legacy "/covers/" suffix check below.
        }
        int marker = slashes.toLowerCase(Locale.ROOT).lastIndexOf("/covers/");
        if (marker >= 0 && existingCoversDir != null && Files.isDirectory(existingCoversDir)) {
            String suffix = slashes.substring(marker + "/covers/".length());
            if (!suffix.isBlank() && !suffix.contains("..")) {
                Path candidate = existingCoversDir.resolve(suffix).normalize();
                if (candidate.startsWith(existingCoversDir) && Files.isRegularFile(candidate)) {
                    return COVERS_PREFIX + suffix;
                }
            }
        }
        return null;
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
        long totalExtracted = 0L;
        byte[] buffer = new byte[COPY_BUFFER_SIZE];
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
                    try (var out = Files.newOutputStream(target)) {
                        int read;
                        while ((read = zis.read(buffer)) != -1) {
                            totalExtracted += read;
                            if (totalExtracted > maxRestoreBytes) {
                                throw new IllegalArgumentException(
                                        "Backup archive exceeds the maximum allowed size (512 MB).");
                            }
                            out.write(buffer, 0, read);
                        }
                    }
                }
                zis.closeEntry();
            }
        }
    }

    private void validateSqliteDatabase(Path dbFile) {
        try (Connection conn = openDirectConnection(dbFile);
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
