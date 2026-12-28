package com.checkflist.service;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.checkflist.db.ArtworkDAO;
import com.checkflist.db.CategoryDAO;
import com.checkflist.db.Database;
import com.checkflist.db.FranchiseDAO;
import com.checkflist.db.GamePlatformDAO;
import com.checkflist.db.ReviewDAO;
import com.checkflist.db.WhereToSeeDAO;
import com.checkflist.model.Artwork;
import com.checkflist.model.ArtworkType;
import com.checkflist.model.BookFormat;
import com.checkflist.model.Category;
import com.checkflist.model.Franchise;
import com.checkflist.model.GamePlatform;
import com.checkflist.model.ReviewRecord;
import com.checkflist.model.ReviewState;
import com.checkflist.model.WhereToSee;

/**
 * SQLite-backed service for querying, filtering, saving, and deleting artworks
 * together with their categories, franchises, and platforms.
 */
public class ArtworkService {

    private static final ThreadLocal<Collator> SPANISH_COLLATOR = ThreadLocal.withInitial(() -> {
        Collator collator = Collator.getInstance(Locale.forLanguageTag("es"));
        collator.setStrength(Collator.PRIMARY);
        return collator;
    });

    /** Immutable in-memory snapshot of artworks and grouped review records loaded over a single SQLite connection. */
    public record CatalogSnapshot(
            List<Artwork> artworks,
            Map<Integer, List<ReviewRecord>> recordsByArtwork) {
    }

    private static final Pattern YEAR_PATTERN = Pattern.compile("^(\\d{4})(?:-(\\d{2}))?(?:-(\\d{2}))?$");
    private static final int MAX_INTERVAL_YEARS = 30;

    private record PartialDate(int year, Integer month) {
    }

    private final ArtworkDAO artworkDAO = new ArtworkDAO();
    private final ReviewDAO reviewDAO = new ReviewDAO();
    private final CategoryDAO categoryDAO = new CategoryDAO();
    private final FranchiseDAO franchiseDAO = new FranchiseDAO();
    private final WhereToSeeDAO whereToSeeDAO = new WhereToSeeDAO();
    private final GamePlatformDAO gamePlatformDAO = new GamePlatformDAO();

    /** Creates the service backed by the configured SQLite database. */
    public ArtworkService() {
    }

    /** Returns all artworks sorted alphabetically using Spanish collation. */
    public List<Artwork> listAll() {
        List<Artwork> artworks = query(artworkDAO::findAll, "Could not load artworks.");
        return sortEntities(artworks, Artwork::getTitle);
    }

    /** Returns total counts across the five catalog sections in a single query. */
    public CatalogCounts getCatalogCounts() {
        int[] counts = query(artworkDAO::countCatalogEntities, "Could not count catalog entries.");
        return new CatalogCounts(counts[0], counts[1], counts[2], counts[3], counts[4]);
    }

    /**
     * Returns record-backed catalog entries using default sorting and no
     * explicit book format or rating filter.
     */
    public List<CatalogEntry> listEntries(
            ArtworkType type,
            String searchText,
            String category,
            String franchise,
            String platform,
            Integer year,
            Integer month,
            boolean pendingOnly,
            boolean newestFirst) {
        return listEntries(
                type, searchText, category, franchise, platform,
                null, RatingFilter.ANY, year, month,
                pendingOnly, newestFirst, ArtworkSortOption.DEFAULT);
    }

    /**
     * Loads all artworks and consumption records in a single SQLite connection
     * so repeated filtering, tab switching, and option refreshes can run purely
     * in memory.
     */
    public CatalogSnapshot loadSnapshot() {
        return query(() -> {
            try (Connection conn = Database.getConnection()) {
                List<Artwork> artworks = artworkDAO.findAll(conn);
                List<ReviewRecord> allRecords = reviewDAO.findAll(conn);
                Map<Integer, List<ReviewRecord>> recordsByArtwork = new HashMap<>();
                for (ReviewRecord record : allRecords) {
                    recordsByArtwork.computeIfAbsent(record.artworkId(), k -> new ArrayList<>()).add(record);
                }
                return new CatalogSnapshot(artworks, recordsByArtwork);
            }
        }, "Could not load catalog snapshot.");
    }

    /**
     * Returns record-backed catalog entries applying type, search, category,
     * franchise, platform/service, book format, rating, interval-overlapping
     * period filters, and quick sorting.
     */
    public List<CatalogEntry> listEntries(
            ArtworkType type,
            String searchText,
            String category,
            String franchise,
            String platform,
            BookFormat bookFormat,
            RatingFilter ratingFilter,
            Integer year,
            Integer month,
            boolean pendingOnly,
            boolean newestFirst,
            ArtworkSortOption sortOption) {
        return listEntries(
                loadSnapshot(),
                type, searchText, category, franchise, platform,
                bookFormat, ratingFilter, year, month,
                pendingOnly, newestFirst, sortOption);
    }

    /** Snapshot-backed overload of {@link #listEntries} avoiding extra SQLite reads. */
    public List<CatalogEntry> listEntries(
            CatalogSnapshot snapshot,
            ArtworkType type,
            String searchText,
            String category,
            String franchise,
            String platform,
            BookFormat bookFormat,
            RatingFilter ratingFilter,
            Integer year,
            Integer month,
            boolean pendingOnly,
            boolean newestFirst,
            ArtworkSortOption sortOption) {
        Objects.requireNonNull(snapshot, "Catalog snapshot is required");
        String normalizedSearch = normalizeKey(searchText);
        String normalizedCategory = isAllFilter(category) ? "" : normalizeKey(category);
        String normalizedFranchise = isAllFilter(franchise) ? "" : normalizeKey(franchise);
        String normalizedPlatform = isAllFilter(platform) ? "" : normalizeKey(platform);
        RatingFilter effectiveRating = ratingFilter == null ? RatingFilter.ANY : ratingFilter;
        ArtworkSortOption effectiveSort = sortOption == null ? ArtworkSortOption.DEFAULT : sortOption;

        List<Artwork> artworks = snapshot.artworks();
        Map<Integer, List<ReviewRecord>> recordsByArtwork = snapshot.recordsByArtwork();

        List<CatalogEntry> entries = new ArrayList<>();
        for (Artwork artwork : artworks) {
            if (type != null && artwork.getType() != type) {
                continue;
            }
            if (!normalizedSearch.isEmpty()
                    && !normalizeKey(artwork.getTitle()).contains(normalizedSearch)) {
                continue;
            }
            if (!normalizedCategory.isEmpty()
                    && !containsNormalized(artwork.getCategories(), Category::getCategory, normalizedCategory)) {
                continue;
            }
            if (!normalizedFranchise.isEmpty()
                    && !containsNormalized(artwork.getFranchises(), Franchise::getFranchise, normalizedFranchise)) {
                continue;
            }
            if (bookFormat != null && artwork.getType() != ArtworkType.BOOK) {
                continue;
            }

            List<ReviewRecord> artworkRecords = recordsByArtwork.getOrDefault(artwork.getArtworkId(), List.of());
            if (pendingOnly) {
                artworkRecords.stream()
                        .filter(r -> r.state() == ReviewState.PENDING || r.state() == ReviewState.WATCHING)
                        .max(Comparator.comparingLong(ReviewRecord::creationOrder))
                        .filter(r -> overlapsPeriod(r, year, month)
                                && (bookFormat == null || r.bookFormat() == bookFormat)
                                && (normalizedPlatform.isEmpty()
                                        || recordMatchesPlatform(artwork, r, normalizedPlatform)))
                        .ifPresent(r -> entries.add(new CatalogEntry(artwork, r)));
            } else {
                for (ReviewRecord record : artworkRecords) {
                    if (record.state() == ReviewState.DONE
                            && effectiveRating.matches(record.rating())
                            && overlapsPeriod(record, year, month)
                            && (bookFormat == null || record.bookFormat() == bookFormat)
                            && (normalizedPlatform.isEmpty()
                                    || recordMatchesPlatform(artwork, record, normalizedPlatform))) {
                        entries.add(new CatalogEntry(artwork, record));
                    }
                }
            }
        }

        sortEntries(entries, pendingOnly, newestFirst, effectiveSort);
        return entries;
    }

    /**
     * Returns contextual filter options that actually exist for the active
     * artwork type and view mode, preserving any currently selected values so
     * active filters never disappear from the drawer.
     */
    public AvailableFilterOptions getAvailableFilterOptions(
            ArtworkType type,
            boolean pendingOnly,
            String selectedCategory,
            String selectedFranchise,
            String selectedPlatform,
            BookFormat selectedBookFormat,
            Integer selectedYear) {
        return getAvailableFilterOptions(
                loadSnapshot(),
                type,
                pendingOnly,
                selectedCategory,
                selectedFranchise,
                selectedPlatform,
                selectedBookFormat,
                selectedYear);
    }

    /** Snapshot-backed overload of {@link #getAvailableFilterOptions} avoiding extra SQLite reads. */
    public AvailableFilterOptions getAvailableFilterOptions(
            CatalogSnapshot snapshot,
            ArtworkType type,
            boolean pendingOnly,
            String selectedCategory,
            String selectedFranchise,
            String selectedPlatform,
            BookFormat selectedBookFormat,
            Integer selectedYear) {
        Objects.requireNonNull(snapshot, "Catalog snapshot is required");
        List<Artwork> artworks = snapshot.artworks();
        Map<Integer, List<ReviewRecord>> recordsByArtwork = snapshot.recordsByArtwork();

        Map<String, String> categories = new LinkedHashMap<>();
        Map<String, String> franchises = new LinkedHashMap<>();
        Map<String, String> whereToSee = new LinkedHashMap<>();
        Map<String, String> gamePlatforms = new LinkedHashMap<>();
        Set<BookFormat> bookFormats = new HashSet<>();
        Set<Integer> years = new TreeSet<>(Comparator.reverseOrder());

        for (Artwork artwork : artworks) {
            if (type != null && artwork.getType() != type) {
                continue;
            }
            List<ReviewRecord> matchingRecords = recordsByArtwork
                    .getOrDefault(artwork.getArtworkId(), List.of())
                    .stream()
                    .filter(r -> pendingOnly
                            ? (r.state() == ReviewState.PENDING || r.state() == ReviewState.WATCHING)
                            : r.state() == ReviewState.DONE)
                    .toList();
            if (matchingRecords.isEmpty()) {
                continue;
            }

            addEntityNames(categories, artwork.getCategories(), Category::getCategory);
            addEntityNames(franchises, artwork.getFranchises(), Franchise::getFranchise);

            for (ReviewRecord record : matchingRecords) {
                if ((artwork.getType() == ArtworkType.FILM || artwork.getType() == ArtworkType.SERIE)
                        && record.whereToSee() != null) {
                    putIfNonBlank(whereToSee, record.whereToSee().getWhereToSee());
                } else if (artwork.getType() == ArtworkType.VIDEOGAME && record.gamePlatform() != null) {
                    putIfNonBlank(gamePlatforms, record.gamePlatform().getGameplatform());
                } else if (artwork.getType() == ArtworkType.BOOK && record.bookFormat() != null) {
                    bookFormats.add(record.bookFormat());
                }
                years.addAll(coveredYears(record));
            }
        }

        if (!isAllFilter(selectedCategory)) {
            putIfNonBlank(categories, selectedCategory);
        }
        if (!isAllFilter(selectedFranchise)) {
            putIfNonBlank(franchises, selectedFranchise);
        }
        if (!isAllFilter(selectedPlatform)) {
            String trimmedPlatform = selectedPlatform.trim();
            String key = normalizeKey(trimmedPlatform);
            if (type == ArtworkType.VIDEOGAME) {
                gamePlatforms.putIfAbsent(key, trimmedPlatform);
            } else if (type == ArtworkType.FILM || type == ArtworkType.SERIE) {
                whereToSee.putIfAbsent(key, trimmedPlatform);
            } else if (!whereToSee.containsKey(key) && !gamePlatforms.containsKey(key)) {
                whereToSee.put(key, trimmedPlatform);
            }
        }
        if (selectedBookFormat != null) {
            bookFormats.add(selectedBookFormat);
        }
        if (selectedYear != null) {
            years.add(selectedYear);
        }

        List<BookFormat> orderedFormats = Arrays.stream(BookFormat.values())
                .filter(bookFormats::contains)
                .toList();

        return new AvailableFilterOptions(
                sortSpanish(categories.values()),
                sortSpanish(franchises.values()),
                sortSpanish(whereToSee.values()),
                sortSpanish(gamePlatforms.values()),
                orderedFormats,
                new ArrayList<>(years));
    }

    /**
     * Lists unique years covered by record date intervals (capped at
     * {@value #MAX_INTERVAL_YEARS} years per record) for artworks of the
     * specified type, ordered newest to oldest.
     */
    public List<Integer> listYears(ArtworkType type) {
        List<Artwork> artworks = query(artworkDAO::findAll, "Could not load artworks.");
        Set<Integer> allowedArtworkIds = null;
        if (type != null) {
            allowedArtworkIds = new HashSet<>();
            for (Artwork artwork : artworks) {
                if (artwork.getType() == type) {
                    allowedArtworkIds.add(artwork.getArtworkId());
                }
            }
        }

        List<ReviewRecord> records = query(reviewDAO::findAll, "Could not load consumption records.");
        Set<Integer> years = new TreeSet<>(Comparator.reverseOrder());
        for (ReviewRecord record : records) {
            if (allowedArtworkIds != null && !allowedArtworkIds.contains(record.artworkId())) {
                continue;
            }
            years.addAll(coveredYears(record));
        }
        return new ArrayList<>(years);
    }

    /** Finds an artwork by its identifier. */
    public Optional<Artwork> findById(int artworkId) {
        return Optional.ofNullable(query(
                () -> artworkDAO.findById(artworkId),
                "Could not load artwork with id " + artworkId + "."));
    }

    /**
     * Saves a new artwork or updates an existing one, reusing categories,
     * franchises, and platforms case-insensitively and removing duplicates.
     */
    public Artwork save(Artwork artwork) {
        Objects.requireNonNull(artwork, "Artwork is required");
        if (artwork.getTitle() == null || artwork.getTitle().isBlank()) {
            throw new IllegalArgumentException("Title is required.");
        }
        artwork.setTitle(artwork.getTitle().trim());
        artwork.setImage(normalizeOptionalText(artwork.getImage()));
        artwork.setCategories(sanitizeEntities(artwork.getCategories(), Category::getCategory));
        artwork.setFranchises(sanitizeEntities(artwork.getFranchises(), Franchise::getFranchise));

        if (artwork.getArtworkId() == null) {
            return query(() -> {
                Artwork inserted = artworkDAO.insert(artwork);
                return artworkDAO.findById(inserted.getArtworkId());
            }, "Could not save artwork.");
        }

        int artworkId = artwork.getArtworkId();
        Artwork previous = query(
                () -> artworkDAO.findById(artworkId),
                "Could not load artwork before updating.");
        String oldImage = previous != null ? previous.getImage() : null;

        boolean updated = query(() -> artworkDAO.update(artwork), "Could not update artwork.");
        if (!updated) {
            throw new IllegalArgumentException("Artwork not found with id " + artworkId);
        }

        Artwork saved = query(() -> artworkDAO.findById(artworkId), "Could not reload updated artwork.");
        if (oldImage != null && (saved == null || !Objects.equals(oldImage, saved.getImage()))) {
            deleteImageIfUnused(oldImage);
        }
        return saved;
    }

    /** Deletes an artwork, all of its records, and its local image if unused elsewhere. */
    public void delete(int artworkId) {
        Artwork existing = query(
                () -> artworkDAO.findById(artworkId),
                "Could not load artwork before deleting.");
        boolean deleted = query(() -> artworkDAO.delete(artworkId), "Could not delete artwork.");
        if (existing != null && deleted) {
            deleteImageIfUnused(existing.getImage());
        }
    }

    /** Lists all catalog categories sorted using Spanish collation. */
    public List<String> listAllCategories() {
        List<Category> categories = query(categoryDAO::findAll, "Could not load categories.");
        return listCatalogNames(categories, Category::getCategory);
    }

    /** Lists all catalog franchises sorted using Spanish collation. */
    public List<String> listAllFranchises() {
        List<Franchise> franchises = query(franchiseDAO::findAll, "Could not load franchises.");
        return listCatalogNames(franchises, Franchise::getFranchise);
    }

    public List<Category> resolveCategories(String csv) {
        return resolveCsv(csv, this::resolveCategories);
    }

    public List<Category> resolveCategories(List<String> names) {
        return resolveNames(names, name -> query(() -> categoryDAO.findOrCreate(name), "Could not save category."));
    }

    public List<Franchise> resolveFranchises(String csv) {
        return resolveCsv(csv, this::resolveFranchises);
    }

    public List<Franchise> resolveFranchises(List<String> names) {
        return resolveNames(names, name -> query(() -> franchiseDAO.findOrCreate(name), "Could not save franchise."));
    }

    /** Adds a new category (or returns the existing one case-insensitively). */
    public Category addCategory(String name) {
        requireNonBlank(name, "Category name is required.");
        String trimmed = name.trim();
        return query(() -> categoryDAO.findOrCreate(trimmed), "Could not save category.");
    }

    /** Adds a new franchise (or returns the existing one case-insensitively). */
    public Franchise addFranchise(String name) {
        requireNonBlank(name, "Franchise name is required.");
        String trimmed = name.trim();
        return query(() -> franchiseDAO.findOrCreate(trimmed), "Could not save franchise.");
    }

    /** Renames an existing category in the catalog. */
    public Category renameCategory(String oldName, String newName) {
        requireNonBlank(oldName, "Category name cannot be blank.");
        requireNonBlank(newName, "Category name cannot be blank.");
        String cleanOld = oldName.trim();
        String cleanNew = newName.trim();
        Category existing = query(() -> categoryDAO.findByName(cleanOld), "Could not find category.");
        if (existing == null) {
            throw new IllegalArgumentException("Category does not exist: " + oldName);
        }
        existing.setCategory(cleanNew);
        query(() -> categoryDAO.update(existing), "Could not rename category.");
        return existing;
    }

    /** Renames an existing franchise in the catalog. */
    public Franchise renameFranchise(String oldName, String newName) {
        requireNonBlank(oldName, "Franchise name cannot be blank.");
        requireNonBlank(newName, "Franchise name cannot be blank.");
        String cleanOld = oldName.trim();
        String cleanNew = newName.trim();
        Franchise existing = query(() -> franchiseDAO.findByName(cleanOld), "Could not find franchise.");
        if (existing == null) {
            throw new IllegalArgumentException("Franchise does not exist: " + oldName);
        }
        existing.setFranchise(cleanNew);
        query(() -> franchiseDAO.update(existing), "Could not rename franchise.");
        return existing;
    }

    /** Deletes a category from the catalog and detaches it from associated artworks. */
    public boolean deleteCategory(String name) {
        if (name == null || name.isBlank()) {
            return false;
        }
        String trimmed = name.trim();
        Category existing = query(() -> categoryDAO.findByName(trimmed), "Could not find category.");
        if (existing == null) {
            return false;
        }
        return query(() -> categoryDAO.delete(existing.getCategoryId()), "Could not delete category.");
    }

    /** Deletes a franchise from the catalog and detaches it from associated artworks. */
    public boolean deleteFranchise(String name) {
        if (name == null || name.isBlank()) {
            return false;
        }
        String trimmed = name.trim();
        Franchise existing = query(() -> franchiseDAO.findByName(trimmed), "Could not find franchise.");
        if (existing == null) {
            return false;
        }
        return query(() -> franchiseDAO.delete(existing.getFranchiseId()), "Could not delete franchise.");
    }

    /**
     * Lists unique platform names (streaming services and game platforms)
     * present in consumption records for artworks of the specified type.
     */
    public List<String> listPlatforms(ArtworkType type) {
        List<Artwork> artworks = query(artworkDAO::findAll, "Could not load artworks.");
        Map<Integer, ArtworkType> typesById = new HashMap<>();
        for (Artwork artwork : artworks) {
            if (type == null || artwork.getType() == type) {
                typesById.put(artwork.getArtworkId(), artwork.getType());
            }
        }

        List<ReviewRecord> records = query(reviewDAO::findAll, "Could not load consumption records.");
        Set<String> names = new LinkedHashSet<>();
        for (ReviewRecord record : records) {
            ArtworkType artworkType = typesById.get(record.artworkId());
            if (artworkType == null) {
                continue;
            }
            if ((artworkType == ArtworkType.FILM || artworkType == ArtworkType.SERIE)
                    && record.whereToSee() != null
                    && record.whereToSee().getWhereToSee() != null
                    && !record.whereToSee().getWhereToSee().isBlank()) {
                names.add(record.whereToSee().getWhereToSee());
            } else if (artworkType == ArtworkType.VIDEOGAME
                    && record.gamePlatform() != null
                    && record.gamePlatform().getGameplatform() != null
                    && !record.gamePlatform().getGameplatform().isBlank()) {
                names.add(record.gamePlatform().getGameplatform());
            }
        }
        return sortSpanish(names);
    }

    /** Lists all streaming/viewing services sorted using Spanish collation. */
    public List<WhereToSee> listWhereToSee() {
        List<WhereToSee> services = query(whereToSeeDAO::findAll, "Could not load viewing services.");
        return sortEntities(services, WhereToSee::getWhereToSee);
    }

    /** Lists all game platforms sorted using Spanish collation. */
    public List<GamePlatform> listGamePlatforms() {
        List<GamePlatform> platforms = query(gamePlatformDAO::findAll, "Could not load game platforms.");
        return sortEntities(platforms, GamePlatform::getGameplatform);
    }

    /** Creates or updates the image associated with a streaming service. */
    public WhereToSee saveWhereToSee(String name, String imagePath) {
        requireNonBlank(name, "Platform name is required.");
        String trimmed = name.trim();
        String cleanImage = normalizeOptionalText(imagePath);
        WhereToSee existing = query(() -> whereToSeeDAO.findByName(trimmed), "Could not find viewing service.");
        if (existing != null) {
            String oldImage = existing.getImage();
            existing.setImage(cleanImage);
            query(() -> whereToSeeDAO.update(existing), "Could not update viewing service.");
            if (oldImage != null && !Objects.equals(oldImage, cleanImage)) {
                deleteImageIfUnused(oldImage);
            }
            return existing;
        }
        return query(() -> whereToSeeDAO.insert(trimmed, cleanImage), "Could not create viewing service.");
    }

    /** Creates or updates the image associated with a game platform. */
    public GamePlatform saveGamePlatform(String name, String imagePath) {
        requireNonBlank(name, "Platform name is required.");
        String trimmed = name.trim();
        String cleanImage = normalizeOptionalText(imagePath);
        GamePlatform existing = query(() -> gamePlatformDAO.findByName(trimmed), "Could not find game platform.");
        if (existing != null) {
            String oldImage = existing.getImage();
            existing.setImage(cleanImage);
            query(() -> gamePlatformDAO.update(existing), "Could not update game platform.");
            if (oldImage != null && !Objects.equals(oldImage, cleanImage)) {
                deleteImageIfUnused(oldImage);
            }
            return existing;
        }
        return query(() -> gamePlatformDAO.insert(trimmed, cleanImage), "Could not create game platform.");
    }

    /** Renames an existing viewing service in the catalog. */
    public WhereToSee renameWhereToSee(String oldName, String newName) {
        requireNonBlank(oldName, "Platform name cannot be blank.");
        requireNonBlank(newName, "Platform name cannot be blank.");
        String cleanOld = oldName.trim();
        String cleanNew = newName.trim();
        WhereToSee existing = query(() -> whereToSeeDAO.findByName(cleanOld), "Could not find viewing service.");
        if (existing == null) {
            throw new IllegalArgumentException("Platform does not exist: " + oldName);
        }
        existing.setWhereToSee(cleanNew);
        query(() -> whereToSeeDAO.update(existing), "Could not rename viewing service.");
        return existing;
    }

    /** Renames an existing game platform in the catalog. */
    public GamePlatform renameGamePlatform(String oldName, String newName) {
        requireNonBlank(oldName, "Platform name cannot be blank.");
        requireNonBlank(newName, "Platform name cannot be blank.");
        String cleanOld = oldName.trim();
        String cleanNew = newName.trim();
        GamePlatform existing = query(() -> gamePlatformDAO.findByName(cleanOld), "Could not find game platform.");
        if (existing == null) {
            throw new IllegalArgumentException("Platform does not exist: " + oldName);
        }
        existing.setGameplatform(cleanNew);
        query(() -> gamePlatformDAO.update(existing), "Could not rename game platform.");
        return existing;
    }

    /** Deletes a viewing service from the catalog and detaches it from associated artworks. */
    public boolean deleteWhereToSee(String name) {
        if (name == null || name.isBlank()) {
            return false;
        }
        String trimmed = name.trim();
        WhereToSee existing = query(() -> whereToSeeDAO.findByName(trimmed), "Could not find viewing service.");
        if (existing == null) {
            return false;
        }
        boolean deleted = query(() -> whereToSeeDAO.delete(existing.getWhereToSeeId()), "Could not delete viewing service.");
        if (deleted) {
            deleteImageIfUnused(existing.getImage());
        }
        return deleted;
    }

    /** Deletes a game platform from the catalog and detaches it from associated artworks. */
    public boolean deleteGamePlatform(String name) {
        if (name == null || name.isBlank()) {
            return false;
        }
        String trimmed = name.trim();
        GamePlatform existing = query(() -> gamePlatformDAO.findByName(trimmed), "Could not find game platform.");
        if (existing == null) {
            return false;
        }
        boolean deleted = query(() -> gamePlatformDAO.delete(existing.getGamePlatformId()), "Could not delete game platform.");
        if (deleted) {
            deleteImageIfUnused(existing.getImage());
        }
        return deleted;
    }

    @FunctionalInterface
    private interface SqlSupplier<T> {
        T get() throws SQLException;
    }

    private <T> T query(SqlSupplier<T> action, String errorMessage) {
        try {
            return action.get();
        } catch (SQLException e) {
            throw new PersistenceException(errorMessage, e);
        }
    }

    /**
     * Deletes a managed image file inside {@code covers/} only if no row in
     * {@code artwork}, {@code gamePlatform}, or {@code whereToSee} still
     * references it (checking raw, absolute, and portable relative forms).
     */
    public void deleteImageIfUnused(String imagePath) {
        Path managed = LocalImageStorage.normalizeManagedPath(imagePath);
        if (managed == null) {
            return;
        }
        String trimmed = imagePath.trim();
        String absolutePath = managed.toString();
        String relativePath = LocalImageStorage.toManagedRelativePath(managed);
        boolean referenced = query(
                () -> artworkDAO.isImageReferenced(trimmed)
                        || (!absolutePath.equals(trimmed) && artworkDAO.isImageReferenced(absolutePath))
                        || (!relativePath.equals(trimmed)
                                && !relativePath.equals(absolutePath)
                                && artworkDAO.isImageReferenced(relativePath)),
                "Could not verify image references.");
        if (!referenced) {
            LocalImageStorage.deleteIfManaged(trimmed);
        }
    }

    private static String normalizeKey(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private static String normalizeOptionalText(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private static void requireNonBlank(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
    }

    private static <T> List<T> sanitizeEntities(List<T> raw, Function<T, String> nameGetter) {
        if (raw == null || raw.isEmpty()) {
            return new ArrayList<>();
        }
        Map<String, T> unique = new LinkedHashMap<>();
        for (T item : raw) {
            if (item == null) {
                continue;
            }
            String name = nameGetter.apply(item);
            if (name == null || name.isBlank()) {
                continue;
            }
            unique.putIfAbsent(normalizeKey(name), item);
        }
        return new ArrayList<>(unique.values());
    }

    private static List<String> sortSpanish(Collection<String> names) {
        List<String> sorted = new ArrayList<>(names);
        sorted.sort(SPANISH_COLLATOR.get());
        return sorted;
    }

    private static <T> List<T> sortEntities(Collection<T> items, Function<T, String> nameGetter) {
        List<T> list = new ArrayList<>(items);
        Collator collator = SPANISH_COLLATOR.get();
        list.sort((a, b) -> collator.compare(
                Objects.toString(nameGetter.apply(a), ""),
                Objects.toString(nameGetter.apply(b), "")));
        return list;
    }

    private static <T> List<String> listCatalogNames(Collection<T> items, Function<T, String> nameGetter) {
        List<String> names = new ArrayList<>();
        for (T item : items) {
            if (item != null) {
                String value = nameGetter.apply(item);
                if (value != null && !value.isBlank()) {
                    names.add(value);
                }
            }
        }
        return sortSpanish(names);
    }

    private static <T> List<T> resolveCsv(String csv, Function<List<String>, List<T>> resolver) {
        return (csv == null || csv.isBlank()) ? new ArrayList<>() : resolver.apply(Arrays.asList(csv.split(",")));
    }

    private static <T> List<T> resolveNames(List<String> names, Function<String, T> finderOrCreator) {
        if (names == null || names.isEmpty()) {
            return new ArrayList<>();
        }
        Map<String, String> uniqueNames = new LinkedHashMap<>();
        for (String name : names) {
            if (name == null) {
                continue;
            }
            String trimmed = name.trim();
            if (!trimmed.isEmpty()) {
                uniqueNames.putIfAbsent(normalizeKey(trimmed), trimmed);
            }
        }
        List<T> resolved = new ArrayList<>(uniqueNames.size());
        for (String trimmed : uniqueNames.values()) {
            resolved.add(finderOrCreator.apply(trimmed));
        }
        return resolved;
    }

    private static <T> boolean containsNormalized(
            List<T> items,
            Function<T, String> nameGetter,
            String normalizedTarget) {
        if (items == null) {
            return false;
        }
        for (T item : items) {
            if (item != null && normalizeKey(nameGetter.apply(item)).equals(normalizedTarget)) {
                return true;
            }
        }
        return false;
    }

    private boolean recordMatchesPlatform(Artwork artwork, ReviewRecord record, String normalizedPlatform) {
        return switch (artwork.getType()) {
            case FILM, SERIE -> record.whereToSee() != null
                    && normalizeKey(record.whereToSee().getWhereToSee()).equals(normalizedPlatform);
            case VIDEOGAME -> record.gamePlatform() != null
                    && normalizeKey(record.gamePlatform().getGameplatform()).equals(normalizedPlatform);
            case BOOK -> matchesBookFormat(record.bookFormat(), normalizedPlatform);
        };
    }

    private boolean matchesBookFormat(BookFormat format, String normalizedTarget) {
        if (format == null) {
            return false;
        }
        if (format.name().toLowerCase(Locale.ROOT).equals(normalizedTarget)) {
            return true;
        }
        return switch (format) {
            case PAPER -> "físico".equals(normalizedTarget)
                    || "fisico".equals(normalizedTarget)
                    || "papel".equals(normalizedTarget);
            case DIGITAL -> "digital".equals(normalizedTarget);
            case AUDIOBOOK -> "audiolibro".equals(normalizedTarget);
        };
    }

    private static <T> void addEntityNames(
            Map<String, String> target,
            List<T> items,
            Function<T, String> nameGetter) {
        if (items == null) {
            return;
        }
        for (T item : items) {
            if (item != null) {
                putIfNonBlank(target, nameGetter.apply(item));
            }
        }
    }

    private static void putIfNonBlank(Map<String, String> target, String name) {
        if (name != null && !name.isBlank()) {
            String trimmed = name.trim();
            target.putIfAbsent(normalizeKey(trimmed), trimmed);
        }
    }

    private void sortEntries(
            List<CatalogEntry> entries,
            boolean pendingOnly,
            boolean newestFirst,
            ArtworkSortOption sortOption) {
        if (pendingOnly) {
            entries.sort((a, b) -> {
                int rankA = a.record().state() == ReviewState.WATCHING ? 0 : 1;
                int rankB = b.record().state() == ReviewState.WATCHING ? 0 : 1;
                int rankCmp = Integer.compare(rankA, rankB);
                if (rankCmp != 0) {
                    return rankCmp;
                }
                return switch (sortOption) {
                    case DATE_DESC -> compareDateThenTitle(a, b, true);
                    case DATE_ASC -> compareDateThenTitle(a, b, false);
                    case TITLE_ASC -> compareTitleThenOrder(a, b);
                    case DEFAULT, RATING_DESC -> a.record().state() == ReviewState.WATCHING
                            ? compareDateThenTitle(a, b, true)
                            : compareTitleThenOrder(a, b);
                };
            });
            return;
        }

        entries.sort((a, b) -> switch (sortOption) {
            case DEFAULT -> compareByCompletionDate(a, b, newestFirst);
            case DATE_DESC -> compareByCompletionDate(a, b, true);
            case DATE_ASC -> compareByCompletionDate(a, b, false);
            case RATING_DESC -> {
                Integer rA = a.record().rating();
                Integer rB = b.record().rating();
                if ((rA != null) != (rB != null)) {
                    yield rA != null ? -1 : 1;
                }
                if (rA != null) {
                    int ratingCmp = Integer.compare(rB, rA);
                    if (ratingCmp != 0) {
                        yield ratingCmp;
                    }
                }
                yield compareByCompletionDate(a, b, true);
            }
            case TITLE_ASC -> {
                int titleCmp = compareTitles(a.artwork(), b.artwork());
                yield titleCmp != 0 ? titleCmp : compareByCompletionDate(a, b, true);
            }
        });
    }

    private int compareDateThenTitle(CatalogEntry a, CatalogEntry b, boolean newestFirst) {
        int dateCmp = compareSortableDates(a.record(), b.record(), newestFirst);
        if (dateCmp != 0) {
            return dateCmp;
        }
        return compareTitleThenOrder(a, b);
    }

    private int compareTitleThenOrder(CatalogEntry a, CatalogEntry b) {
        int titleCmp = compareTitles(a.artwork(), b.artwork());
        return titleCmp != 0 ? titleCmp : Long.compare(b.record().creationOrder(), a.record().creationOrder());
    }

    private int compareTitles(Artwork a, Artwork b) {
        return SPANISH_COLLATOR.get().compare(
                Objects.toString(a.getTitle(), ""),
                Objects.toString(b.getTitle(), ""));
    }

    private int compareByCompletionDate(CatalogEntry a, CatalogEntry b, boolean newestFirst) {
        int dateCmp = compareSortableDates(a.record(), b.record(), newestFirst);
        if (dateCmp != 0) {
            return dateCmp;
        }
        int orderCmp = Long.compare(b.record().creationOrder(), a.record().creationOrder());
        return orderCmp != 0 ? orderCmp : compareTitles(a.artwork(), b.artwork());
    }

    private int compareSortableDates(ReviewRecord a, ReviewRecord b, boolean newestFirst) {
        int[] dateA = parseSortableDate(a);
        int[] dateB = parseSortableDate(b);
        boolean hasA = dateA != null;
        boolean hasB = dateB != null;

        if (hasA != hasB) {
            return hasA ? -1 : 1;
        }
        if (hasA) {
            for (int i = 0; i < 3; i++) {
                int cmp = newestFirst ? Integer.compare(dateB[i], dateA[i]) : Integer.compare(dateA[i], dateB[i]);
                if (cmp != 0) {
                    return cmp;
                }
            }
        }
        return 0;
    }

    private boolean overlapsPeriod(ReviewRecord record, Integer year, Integer month) {
        if (year == null && month == null) {
            return true;
        }
        PartialDate begin = parsePartialDate(record.beginDate());
        PartialDate end = parsePartialDate(record.endDate());
        if (begin == null && end == null) {
            return false;
        }
        PartialDate start = begin != null ? begin : end;
        PartialDate finish = end != null ? end : begin;
        if (comparePartialDateOrder(finish, start) < 0) {
            PartialDate tmp = start;
            start = finish;
            finish = tmp;
        }

        boolean anomalousSpan = (finish.year() - start.year()) > MAX_INTERVAL_YEARS;
        if (month == null) {
            return anomalousSpan
                    ? (year == start.year() || year == finish.year())
                    : (start.year() <= year && year <= finish.year());
        }

        if (start.equals(finish) && start.month() == null) {
            return false;
        }
        if (anomalousSpan) {
            boolean startMatches = start.month() != null && start.month().equals(month)
                    && (year == null || start.year() == year);
            boolean endMatches = finish.month() != null && finish.month().equals(month)
                    && (year == null || finish.year() == year);
            return startMatches || endMatches;
        }

        int startYm = start.month() != null
                ? toYearMonth(start.year(), start.month())
                : toYearMonth(start.year() + 1, 1);
        int endYm = finish.month() != null
                ? toYearMonth(finish.year(), finish.month())
                : toYearMonth(finish.year() - 1, 12);
        if (startYm > endYm) {
            return false;
        }
        if (year != null) {
            int target = toYearMonth(year, month);
            return startYm <= target && target <= endYm;
        }
        if (endYm - startYm >= 11) {
            return true;
        }
        for (int ym = startYm; ym <= endYm; ym++) {
            if ((ym % 12) + 1 == month) {
                return true;
            }
        }
        return false;
    }

    private Set<Integer> coveredYears(ReviewRecord record) {
        PartialDate begin = parsePartialDate(record.beginDate());
        PartialDate end = parsePartialDate(record.endDate());
        if (begin == null && end == null) {
            return Set.of();
        }
        if (begin == null) {
            return Set.of(end.year());
        }
        if (end == null) {
            return Set.of(begin.year());
        }
        int minYear = Math.min(begin.year(), end.year());
        int maxYear = Math.max(begin.year(), end.year());
        if (maxYear - minYear > MAX_INTERVAL_YEARS) {
            Set<Integer> bounds = new TreeSet<>(Comparator.reverseOrder());
            bounds.add(minYear);
            bounds.add(maxYear);
            return bounds;
        }
        Set<Integer> years = new TreeSet<>(Comparator.reverseOrder());
        for (int y = minYear; y <= maxYear; y++) {
            years.add(y);
        }
        return years;
    }

    private static int comparePartialDateOrder(PartialDate a, PartialDate b) {
        int yearCmp = Integer.compare(a.year(), b.year());
        if (yearCmp != 0) {
            return yearCmp;
        }
        int mA = a.month() != null ? a.month() : 0;
        int mB = b.month() != null ? b.month() : 0;
        return Integer.compare(mA, mB);
    }

    private static int toYearMonth(int year, int month) {
        return year * 12 + (month - 1);
    }

    private PartialDate parsePartialDate(String rawDate) {
        if (rawDate == null || rawDate.isBlank()) {
            return null;
        }
        Matcher matcher = YEAR_PATTERN.matcher(rawDate.trim());
        if (!matcher.matches()) {
            return null;
        }
        int year = Integer.parseInt(matcher.group(1));
        Integer month = matcher.group(2) != null ? Integer.parseInt(matcher.group(2)) : null;
        return new PartialDate(year, month);
    }

    private int[] parseSortableDate(ReviewRecord record) {
        String raw = !record.endDate().isEmpty() ? record.endDate() : record.beginDate();
        if (raw == null || raw.isBlank()) {
            return null;
        }
        Matcher matcher = YEAR_PATTERN.matcher(raw.trim());
        if (!matcher.matches()) {
            return null;
        }
        return new int[] {
            Integer.parseInt(matcher.group(1)),
            matcher.group(2) != null ? Integer.parseInt(matcher.group(2)) : 0,
            matcher.group(3) != null ? Integer.parseInt(matcher.group(3)) : 0
        };
    }

    private boolean isAllFilter(String value) {
        if (value == null || value.isBlank()) {
            return true;
        }
        String lower = value.trim().toLowerCase(Locale.ROOT);
        return lower.startsWith("todas ") || lower.startsWith("todos ");
    }
}
