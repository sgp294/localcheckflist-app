package com.checkflist.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.checkflist.model.Artwork;
import com.checkflist.model.ArtworkType;
import com.checkflist.model.AudioVisual;
import com.checkflist.model.Book;
import com.checkflist.model.Category;
import com.checkflist.model.Film;
import com.checkflist.model.Franchise;
import com.checkflist.model.Serie;
import com.checkflist.model.Videogame;

/**
 * Provides data access operations for artworks and their relationships.
 *
 * <p>Methods without a {@link Connection} open and close their own connection.
 * The corresponding overloads that accept a connection use the caller-provided
 * connection and do not commit or roll back its transaction.</p>
 */
public class ArtworkDAO {

    private static final String COLUMNS =
            "artwork_id, type, title, image, duration, num_season, num_episode, pages, chapters";
    private final CategoryDAO categoryDAO = new CategoryDAO();
    private final FranchiseDAO franchiseDAO = new FranchiseDAO();

    /**
     * Retrieves all artworks, including their associated data.
     *
     * @return all artworks
     * @throws SQLException if a database error occurs
     */
    public List<Artwork> findAll() throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return findAll(conn);
        }
    }

    /**
     * Retrieves all artworks using the provided connection in 3 bulk queries
     * (categories, franchises, and artworks) to avoid N+1 round trips.
     *
     * @param conn the connection to use
     * @return all artworks
     * @throws SQLException if a database error occurs
     */
    public List<Artwork> findAll(Connection conn) throws SQLException {
        Map<Integer, List<Category>> categoriesByArtwork = findAllCategoriesByArtwork(conn);
        Map<Integer, List<Franchise>> franchisesByArtwork = findAllFranchisesByArtwork(conn);

        List<Artwork> artworks = new ArrayList<>();
        String sql = "SELECT " + COLUMNS + " FROM artwork ORDER BY title";
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                int id = rs.getInt("artwork_id");
                List<Category> categories = categoriesByArtwork.getOrDefault(id, new ArrayList<>());
                List<Franchise> franchises = franchisesByArtwork.getOrDefault(id, new ArrayList<>());
                artworks.add(mapArtworkRow(rs, id, categories, franchises));
            }
        }
        return artworks;
    }

    /**
     * Finds an artwork by its ID.
     *
     * @param id the artwork ID
     * @return the artwork, or {@code null} if it does not exist
     * @throws SQLException if a database error occurs
     */
    public Artwork findById(int id) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return findById(conn, id);
        }
    }

    /**
     * Finds an artwork and loads its associated data using the provided connection.
     *
     * @param conn the connection to use
     * @param id the artwork ID
     * @return the artwork, or {@code null} if it does not exist
     * @throws SQLException if a database error occurs
     */
    public Artwork findById(Connection conn, int id) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM artwork WHERE artwork_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                List<Category> categories = findCategories(conn, id);
                List<Franchise> franchises = findFranchises(conn, id);
                return mapArtworkRow(rs, id, categories, franchises);
            }
        }
    }

    /** Maps the current artwork row and its preloaded relationships into a typed model. */
    private Artwork mapArtworkRow(
            ResultSet rs,
            int id,
            List<Category> categories,
            List<Franchise> franchises) throws SQLException {
        ArtworkType type;
        try {
            type = ArtworkType.valueOf(rs.getString("type"));
        } catch (IllegalArgumentException e) {
            throw new SQLException("Unsupported artwork type in the database", e);
        }

        String title = rs.getString("title");
        String image = rs.getString("image");
        Float duration = nullableFloat(rs, "duration");

        return switch (type) {
            case FILM -> new Film(id, title, image, categories, franchises, duration);
            case SERIE -> new Serie(id, title, image, categories, franchises, duration,
                    nullableInteger(rs, "num_season"),
                    nullableInteger(rs, "num_episode"));
            case VIDEOGAME -> new Videogame(id, title, image, categories, franchises, duration);
            case BOOK -> new Book(id, title, image, categories, franchises,
                    nullableInteger(rs, "pages"), nullableInteger(rs, "chapters"));
        };
    }

    /** Loads all category relationships grouped by artwork ID. */
    private Map<Integer, List<Category>> findAllCategoriesByArtwork(Connection conn) throws SQLException {
        String sql = "SELECT ac.artwork_id, c.category_id, c.name "
                + "FROM artwork_category ac "
                + "JOIN category c ON c.category_id = ac.category_id "
                + "ORDER BY ac.artwork_id, c.name";
        Map<Integer, List<Category>> grouped = new HashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                int artworkId = rs.getInt("artwork_id");
                grouped.computeIfAbsent(artworkId, k -> new ArrayList<>())
                        .add(new Category(rs.getInt("category_id"), rs.getString("name")));
            }
        }
        return grouped;
    }

    /** Loads all franchise relationships grouped by artwork ID. */
    private Map<Integer, List<Franchise>> findAllFranchisesByArtwork(Connection conn) throws SQLException {
        String sql = "SELECT af.artwork_id, f.franchise_id, f.name "
                + "FROM artwork_franchise af "
                + "JOIN franchise f ON f.franchise_id = af.franchise_id "
                + "ORDER BY af.artwork_id, f.name";
        Map<Integer, List<Franchise>> grouped = new HashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                int artworkId = rs.getInt("artwork_id");
                grouped.computeIfAbsent(artworkId, k -> new ArrayList<>())
                        .add(new Franchise(rs.getInt("franchise_id"), rs.getString("name")));
            }
        }
        return grouped;
    }

    /**
     * Inserts an artwork and all of its relationships in a transaction.
     *
     * @param artwork the artwork to insert
     * @return the inserted artwork with its generated ID
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the artwork or its required data is invalid
     */
    public Artwork insert(Artwork artwork) throws SQLException {
        return inTransaction(conn -> insert(conn, artwork));
    }

    /**
     * Inserts an artwork and its relationships using the provided connection.
     * A {@code null} relationship list is treated as empty.
     *
     * @param conn the connection to use
     * @param artwork the artwork to insert
     * @return the inserted artwork with its generated ID
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the artwork or its required data is invalid
     */
    public Artwork insert(Connection conn, Artwork artwork) throws SQLException {
        validateArtwork(artwork);

        String sql = "INSERT INTO artwork "
                + "(type, title, image, duration, num_season, num_episode, pages, chapters) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bindArtwork(ps, artwork);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Could not retrieve the generated artwork ID");
                }
                int id = keys.getInt(1);
                artwork.setArtworkId(id);
                replaceRelationships(conn, id, artwork);
                return artwork;
            }
        }
    }

    /**
     * Updates an artwork and replaces all its relationships in a transaction.
     *
     * @param artwork the artwork with updated data
     * @return {@code true} if an artwork with that ID was updated
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the artwork, its ID, or its required data is invalid
     */
    public boolean update(Artwork artwork) throws SQLException {
        return inTransaction(conn -> update(conn, artwork));
    }

    /**
     * Updates an artwork and replaces its relationships using the provided connection.
     * A {@code null} relationship list is treated as empty.
     *
     * @param conn the connection to use
     * @param artwork the artwork with updated data
     * @return {@code true} if an artwork with that ID was updated
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the artwork, its ID, or its required data is invalid
     */
    public boolean update(Connection conn, Artwork artwork) throws SQLException {
        validateArtwork(artwork);
        if (artwork.getArtworkId() == null) {
            throw new IllegalArgumentException("The artwork must have an ID to be updated");
        }

        String sql = "UPDATE artwork SET type = ?, title = ?, image = ?, duration = ?, "
                + "num_season = ?, num_episode = ?, pages = ?, chapters = ? WHERE artwork_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            bindArtwork(ps, artwork);
            ps.setInt(9, artwork.getArtworkId());
            if (ps.executeUpdate() == 0) {
                return false;
            }
        }
        replaceRelationships(conn, artwork.getArtworkId(), artwork);
        return true;
    }

    /**
     * Deletes an artwork. Its dependent reviews and relationship rows are removed
     * by the schema's {@code ON DELETE CASCADE} constraints.
     *
     * @param id the artwork ID
     * @return {@code true} if an artwork with that ID was deleted
     * @throws SQLException if a database error occurs
     */
    public boolean delete(int id) throws SQLException {
        return inTransaction(conn -> delete(conn, id));
    }

    /**
     * Deletes an artwork using the provided connection.
     *
     * @param conn the connection to use
     * @param id the artwork ID
     * @return {@code true} if an artwork with that ID was deleted
     * @throws SQLException if a database error occurs
     */
    public boolean delete(Connection conn, int id) throws SQLException {
        String sql = "DELETE FROM artwork WHERE artwork_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Counts all rows across the five catalog tables in a single SQL query.
     *
     * @return counts ordered as {@code [artworks, categories, franchises, whereToSee, gamePlatforms]}
     * @throws SQLException if a database error occurs
     */
    public int[] countCatalogEntities() throws SQLException {
        String sql = "SELECT "
                + "(SELECT COUNT(*) FROM artwork), "
                + "(SELECT COUNT(*) FROM category), "
                + "(SELECT COUNT(*) FROM franchise), "
                + "(SELECT COUNT(*) FROM whereToSee), "
                + "(SELECT COUNT(*) FROM gamePlatform)";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (!rs.next()) {
                return new int[5];
            }
            return new int[] {
                rs.getInt(1),
                rs.getInt(2),
                rs.getInt(3),
                rs.getInt(4),
                rs.getInt(5)
            };
        }
    }

    /**
     * Checks whether the given exact image path is still referenced by any
     * artwork, game platform, or viewing service without loading full entities.
     *
     * @param imagePath the image path to check
     * @return {@code true} if at least one row references the path
     * @throws SQLException if a database error occurs
     */
    public boolean isImageReferenced(String imagePath) throws SQLException {
        if (imagePath == null || imagePath.isBlank()) {
            return false;
        }
        String cleanPath = imagePath.trim();
        String sql = "SELECT EXISTS ("
                + "SELECT 1 FROM artwork WHERE image = ? "
                + "UNION ALL SELECT 1 FROM gamePlatform WHERE image = ? "
                + "UNION ALL SELECT 1 FROM whereToSee WHERE image = ?)";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, cleanPath);
            ps.setString(2, cleanPath);
            ps.setString(3, cleanPath);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getInt(1) == 1;
            }
        }
    }

    /** Loads the categories associated with an artwork. */
    private List<Category> findCategories(Connection conn, int artworkId) throws SQLException {
        String sql = "SELECT c.category_id, c.name FROM category c "
                + "JOIN artwork_category ac ON ac.category_id = c.category_id "
                + "WHERE ac.artwork_id = ? ORDER BY c.name";
        List<Category> categories = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, artworkId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    categories.add(new Category(rs.getInt("category_id"), rs.getString("name")));
                }
            }
        }
        return categories;
    }

    /** Loads the franchises associated with an artwork. */
    private List<Franchise> findFranchises(Connection conn, int artworkId) throws SQLException {
        String sql = "SELECT f.franchise_id, f.name FROM franchise f "
                + "JOIN artwork_franchise af ON af.franchise_id = f.franchise_id "
                + "WHERE af.artwork_id = ? ORDER BY f.name";
        List<Franchise> franchises = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, artworkId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    franchises.add(new Franchise(rs.getInt("franchise_id"), rs.getString("name")));
                }
            }
        }
        return franchises;
    }

    /** Replaces every category and franchise relationship for an artwork. */
    private void replaceRelationships(Connection conn, int artworkId, Artwork artwork)
            throws SQLException {
        replaceEntityLinks(conn, "artwork_category", "category_id", artworkId,
                artwork.getCategories(),
                category -> categoryDAO.findOrCreate(conn, category.getCategory()).getCategoryId());
        replaceEntityLinks(conn, "artwork_franchise", "franchise_id", artworkId,
                artwork.getFranchises(),
                franchise -> franchiseDAO.findOrCreate(conn, franchise.getFranchise()).getFranchiseId());
    }

    /** Replaces relationship rows, resolving each entity to its database ID. */
    private <T> void replaceEntityLinks(Connection conn, String table, String entityColumn,
            int artworkId, List<T> entities, IdExtractor<T> idExtractor) throws SQLException {
        try (PreparedStatement delete = conn.prepareStatement(
                "DELETE FROM " + table + " WHERE artwork_id = ?")) {
            delete.setInt(1, artworkId);
            delete.executeUpdate();
        }

        if (entities == null) {
            return;
        }
        String sql = "INSERT OR IGNORE INTO " + table + " (artwork_id, " + entityColumn + ") "
                + "VALUES (?, ?)";
        try (PreparedStatement insert = conn.prepareStatement(sql)) {
            for (T entity : entities) {
                if (entity == null) {
                    throw new IllegalArgumentException("Artwork relationship lists cannot contain null");
                }
                insert.setInt(1, artworkId);
                insert.setInt(2, idExtractor.getId(entity));
                insert.addBatch();
            }
            insert.executeBatch();
        }
    }

    /** Binds an artwork's common and type-specific fields to an insert or update statement. */
    private void bindArtwork(PreparedStatement ps, Artwork artwork) throws SQLException {
        ps.setString(1, artwork.getType().name());
        ps.setString(2, artwork.getTitle().trim());
        ps.setString(3, artwork.getImage());

        Float duration = null;
        Integer seasons = null;
        Integer episodes = null;
        Integer pages = null;
        Integer chapters = null;
        if (artwork instanceof AudioVisual audioVisual) {
            duration = audioVisual.getDuration();
        } else if (artwork instanceof Videogame videogame) {
            duration = videogame.getDuration();
        }
        if (artwork instanceof Serie serie) {
            seasons = serie.getNumSeason();
            episodes = serie.getNumEpisodes();
        } else if (artwork instanceof Book book) {
            pages = book.getNumPages();
            chapters = book.getNumChapters();
        }

        setNullableFloat(ps, 4, duration);
        setNullableInteger(ps, 5, seasons);
        setNullableInteger(ps, 6, episodes);
        setNullableInteger(ps, 7, pages);
        setNullableInteger(ps, 8, chapters);
    }

    /** Validates the artwork fields required by the database schema. */
    private void validateArtwork(Artwork artwork) {
        if (artwork == null) {
            throw new IllegalArgumentException("Artwork cannot be null");
        }
        if (artwork.getTitle() == null || artwork.getTitle().isBlank()) {
            throw new IllegalArgumentException("Artwork title cannot be null or blank");
        }
        if (!(artwork instanceof Film) && !(artwork instanceof Serie)
                && !(artwork instanceof Videogame) && !(artwork instanceof Book)) {
            throw new IllegalArgumentException("Unsupported artwork class: " + artwork.getClass().getName());
        }
    }

    /** Reads a nullable SQL REAL value. */
    private Float nullableFloat(ResultSet rs, String column) throws SQLException {
        float value = rs.getFloat(column);
        return rs.wasNull() ? null : value;
    }

    /** Reads a nullable SQL INTEGER value. */
    private Integer nullableInteger(ResultSet rs, String column) throws SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : value;
    }

    /** Binds a nullable floating-point value to a prepared statement. */
    private void setNullableFloat(PreparedStatement ps, int index, Float value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.REAL);
        } else {
            ps.setFloat(index, value);
        }
    }

    /** Binds a nullable integer value to a prepared statement. */
    private void setNullableInteger(PreparedStatement ps, int index, Integer value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.INTEGER);
        } else {
            ps.setInt(index, value);
        }
    }

    /** Runs a database operation in a transaction and rolls it back if it fails. */
    private <T> T inTransaction(SqlWork<T> work) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            conn.setAutoCommit(false);
            try {
                T result = work.execute(conn);
                conn.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackError) {
                    e.addSuppressed(rollbackError);
                }
                throw e;
            }
        }
    }

    /** Resolves a relationship entity to its database ID. */
    @FunctionalInterface
    private interface IdExtractor<T> {
        /** Returns the database ID of the given entity. */
        int getId(T entity) throws SQLException;
    }

    /** Represents a database operation executed by the transaction helper. */
    @FunctionalInterface
    private interface SqlWork<T> {
        /** Executes the operation using the supplied connection. */
        T execute(Connection conn) throws SQLException;
    }
}
