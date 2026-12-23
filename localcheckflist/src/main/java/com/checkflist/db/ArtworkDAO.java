package com.checkflist.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

import com.checkflist.model.Artwork;
import com.checkflist.model.ArtworkType;
import com.checkflist.model.AudioVisual;
import com.checkflist.model.Book;
import com.checkflist.model.BookFormat;
import com.checkflist.model.Category;
import com.checkflist.model.Film;
import com.checkflist.model.Franchise;
import com.checkflist.model.GamePlatform;
import com.checkflist.model.Serie;
import com.checkflist.model.Videogame;
import com.checkflist.model.WhereToSee;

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
    private final GamePlatformDAO gamePlatformDAO = new GamePlatformDAO();
    private final WhereToSeeDAO whereToSeeDAO = new WhereToSeeDAO();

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
     * Retrieves all artworks using the provided connection.
     *
     * @param conn the connection to use
     * @return all artworks
     * @throws SQLException if a database error occurs
     */
    public List<Artwork> findAll(Connection conn) throws SQLException {
        List<Integer> ids = new ArrayList<>();
        String sql = "SELECT artwork_id FROM artwork ORDER BY title";
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                ids.add(rs.getInt("artwork_id"));
            }
        }

        List<Artwork> artworks = new ArrayList<>(ids.size());
        for (int id : ids) {
            artworks.add(findById(conn, id));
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

                ArtworkType type;
                try {
                    type = ArtworkType.valueOf(rs.getString("type"));
                } catch (IllegalArgumentException e) {
                    throw new SQLException("Unsupported artwork type in the database", e);
                }

                List<Category> categories = findCategories(conn, id);
                List<Franchise> franchises = findFranchises(conn, id);
                String title = rs.getString("title");
                String image = rs.getString("image");
                Float duration = nullableFloat(rs, "duration");

                switch (type) {
                    case FILM:
                        return new Film(id, title, image, categories, franchises, duration,
                                findWhereToSee(conn, id));
                    case SERIE:
                        return new Serie(id, title, image, categories, franchises, duration,
                                findWhereToSee(conn, id), nullableInteger(rs, "num_season"),
                                nullableInteger(rs, "num_episode"));
                    case VIDEOGAME:
                        return new Videogame(id, title, image, categories, franchises, duration,
                                findGamePlatforms(conn, id));
                    case BOOK:
                        return new Book(id, title, image, categories, franchises,
                                nullableInteger(rs, "pages"), nullableInteger(rs, "chapters"),
                                findBookFormats(conn, id));
                    default:
                        throw new SQLException("Unsupported artwork type: " + type);
                }
            }
        }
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
        return inTransaction(new SqlWork<Artwork>() {
            @Override
            public Artwork execute(Connection conn) throws SQLException {
                return insert(conn, artwork);
            }
        });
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

    /** Loads the game platforms associated with an artwork. */
    private List<GamePlatform> findGamePlatforms(Connection conn, int artworkId) throws SQLException {
        String sql = "SELECT p.gamePlatform_id, p.name, p.image FROM gamePlatform p "
                + "JOIN artwork_gamePlatform ap ON ap.gamePlatform_id = p.gamePlatform_id "
                + "WHERE ap.artwork_id = ? ORDER BY p.name";
        List<GamePlatform> platforms = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, artworkId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    platforms.add(new GamePlatform(
                            rs.getInt("gamePlatform_id"),
                            rs.getString("name"),
                            rs.getString("image")));
                }
            }
        }
        return platforms;
    }

    /** Loads the viewing services associated with an artwork. */
    private List<WhereToSee> findWhereToSee(Connection conn, int artworkId) throws SQLException {
        String sql = "SELECT w.whereToSee_id, w.name, w.image FROM whereToSee w "
                + "JOIN artwork_whereToSee aw ON aw.whereToSee_id = w.whereToSee_id "
                + "WHERE aw.artwork_id = ? ORDER BY w.name";
        List<WhereToSee> locations = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, artworkId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    locations.add(new WhereToSee(
                            rs.getInt("whereToSee_id"),
                            rs.getString("name"),
                            rs.getString("image")));
                }
            }
        }
        return locations;
    }

    /** Loads the publication formats associated with a book. */
    private List<BookFormat> findBookFormats(Connection conn, int artworkId) throws SQLException {
        String sql = "SELECT format FROM book_format WHERE artwork_id = ? ORDER BY format";
        List<BookFormat> formats = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, artworkId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    try {
                        formats.add(BookFormat.valueOf(rs.getString("format")));
                    } catch (IllegalArgumentException e) {
                        throw new SQLException("Unsupported book format in the database", e);
                    }
                }
            }
        }
        return formats;
    }

    /** Replaces every category, franchise, and type-specific relationship for an artwork. */
    private void replaceRelationships(Connection conn, int artworkId, Artwork artwork)
            throws SQLException {
        replaceEntityLinks(conn, "artwork_category", "category_id", artworkId,
                artwork.getCategories(),
                category -> categoryDAO.findOrCreate(conn, category.getCategory()).getCategoryId());
        replaceEntityLinks(conn, "artwork_franchise", "franchise_id", artworkId,
                artwork.getFranchises(),
                franchise -> franchiseDAO.findOrCreate(conn, franchise.getFranchise()).getFranchiseId());

        if (artwork instanceof Videogame videogame) {
            replaceEntityLinks(conn, "artwork_gamePlatform", "gamePlatform_id", artworkId,
                    videogame.getPlatform(), platform -> gamePlatformDAO
                            .findOrCreate(conn, platform.getGameplatform(), platform.getImage()).getGamePlatformId());
        } else {
            deleteArtworkLinks(conn, "artwork_gamePlatform", artworkId);
        }
        if (artwork instanceof AudioVisual audioVisual) {
            replaceEntityLinks(conn, "artwork_whereToSee", "whereToSee_id", artworkId,
                    audioVisual.getWhereToSee(), location -> whereToSeeDAO
                            .findOrCreate(conn, location.getWhereToSee(), location.getImage()).getWhereToSeeId());
        } else {
            deleteArtworkLinks(conn, "artwork_whereToSee", artworkId);
        }
        if (artwork instanceof Book book) {
            replaceBookFormats(conn, artworkId, book.getFormats());
        } else {
            deleteArtworkLinks(conn, "book_format", artworkId);
        }
    }

    /** Deletes all rows for one artwork from a known relationship table. */
    private void deleteArtworkLinks(Connection conn, String table, int artworkId) throws SQLException {
        try (PreparedStatement delete = conn.prepareStatement(
                "DELETE FROM " + table + " WHERE artwork_id = ?")) {
            delete.setInt(1, artworkId);
            delete.executeUpdate();
        }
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

    /** Replaces the stored formats for a book. */
    private void replaceBookFormats(Connection conn, int artworkId, List<BookFormat> formats)
            throws SQLException {
        try (PreparedStatement delete = conn.prepareStatement(
                "DELETE FROM book_format WHERE artwork_id = ?")) {
            delete.setInt(1, artworkId);
            delete.executeUpdate();
        }
        if (formats == null) {
            return;
        }

        String sql = "INSERT OR IGNORE INTO book_format (artwork_id, format) VALUES (?, ?)";
        try (PreparedStatement insert = conn.prepareStatement(sql)) {
            for (BookFormat format : formats) {
                if (format == null) {
                    throw new IllegalArgumentException("Book format lists cannot contain null");
                }
                insert.setInt(1, artworkId);
                insert.setString(2, format.name());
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
