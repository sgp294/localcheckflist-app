package com.checkflist.service;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import com.checkflist.model.Artwork;
import com.checkflist.model.AudioVisual;
import com.checkflist.model.Book;
import com.checkflist.model.BookFormat;
import com.checkflist.model.Category;
import com.checkflist.model.Film;
import com.checkflist.model.Franchise;
import com.checkflist.model.GamePlatform;
import com.checkflist.model.ReviewState;
import com.checkflist.model.Serie;
import com.checkflist.model.Videogame;
import com.checkflist.model.WhereToSee;

/**
 * Almacén provisional en memoria compartido entre {@link ArtworkService} y
 * {@link ReviewService} mientras no se conecten los servicios definitivos a
 * SQLite.
 */
public final class InMemoryStore {

    private final Map<Integer, Artwork> artworks = new LinkedHashMap<>();
    private final Map<Integer, ReviewRecord> records = new LinkedHashMap<>();
    private final Map<String, Category> categoriesByKey = new LinkedHashMap<>();
    private final Map<String, Franchise> franchisesByKey = new LinkedHashMap<>();
    private final Map<String, WhereToSee> whereToSeeByKey = new LinkedHashMap<>();
    private final Map<String, GamePlatform> gamePlatformsByKey = new LinkedHashMap<>();

    private int nextArtworkId = 1;
    private int nextRecordId = 1;
    private int nextCategoryId = 1;
    private int nextFranchiseId = 1;
    private int nextWhereToSeeId = 1;
    private int nextGamePlatformId = 1;
    private long nextCreationOrder = 1;

    /** Crea un almacén vacío. */
    public InMemoryStore() {
    }

    /** Crea un almacén precargado con datos de prueba representativos. */
    public static InMemoryStore withSampleData() {
        InMemoryStore store = new InMemoryStore();
        ArtworkService artworks = new ArtworkService(store);
        ReviewService reviews = new ReviewService(store);

        // Catálogo base de plataformas de streaming y videojuegos
        for (String streaming : List.of(
                "Netflix", "Prime Video", "Disney+", "Max",
                "Apple TV+", "Movistar+", "Filmin", "Crunchyroll")) {
            store.getOrCreateWhereToSee(streaming);
        }
        for (String platform : List.of(
                "PC", "Steam", "PlayStation 5", "PlayStation 4",
                "Nintendo Switch", "Xbox Series X|S", "Steam Deck")) {
            store.getOrCreateGamePlatform(platform);
        }

        // Películas
        Artwork chihiro = artworks.save(new Film(
                null,
                "El viaje de Chihiro",
                null,
                artworks.resolveCategories("Animación, Fantasía"),
                artworks.resolveFranchises("Studio Ghibli"),
                125f,
                artworks.resolveWhereToSee("Netflix")));
        reviews.create(chihiro.getArtworkId(), ReviewState.DONE, "", "2019", 9, "", RepeatAction.ADD);
        reviews.create(chihiro.getArtworkId(), ReviewState.DONE, "", "2024-03-18", 10,
                "Cada visionado descubre un detalle nuevo en los baños termales y en la música.",
                RepeatAction.ADD);

        Artwork duneFilm = artworks.save(new Film(
                null,
                "Dune: Parte dos",
                null,
                artworks.resolveCategories("Ciencia ficción, Aventura"),
                artworks.resolveFranchises("Dune"),
                166f,
                artworks.resolveWhereToSee("Max, Movistar+")));
        reviews.create(duneFilm.getArtworkId(), ReviewState.DONE, "", "2024-03", 9, "", RepeatAction.ADD);

        Artwork bladeRunner = artworks.save(new Film(
                null,
                "Blade Runner 2049",
                null,
                artworks.resolveCategories("Ciencia ficción, Neo-noir"),
                artworks.resolveFranchises("Blade Runner"),
                164f,
                List.of()));
        reviews.create(bladeRunner.getArtworkId(), ReviewState.DONE, "", "", null, "", RepeatAction.ADD);

        Artwork anatomia = artworks.save(new Film(
                null,
                "Anatomía de una caída",
                null,
                artworks.resolveCategories("Drama, Suspense"),
                List.of(),
                151f,
                artworks.resolveWhereToSee("Filmin")));
        reviews.create(anatomia.getArtworkId(), ReviewState.PENDING, "", "", null, "", RepeatAction.ADD);

        // Series
        Artwork andor = artworks.save(new Serie(
                null,
                "Andor",
                null,
                artworks.resolveCategories("Ciencia ficción, Suspense"),
                artworks.resolveFranchises("Star Wars"),
                48f,
                artworks.resolveWhereToSee("Disney+"),
                2,
                24));
        reviews.create(andor.getArtworkId(), ReviewState.WATCHING, "2026-11-10", "", null, "", RepeatAction.ADD);

        Artwork severance = artworks.save(new Serie(
                null,
                "Severance",
                null,
                artworks.resolveCategories("Ciencia ficción, Drama"),
                List.of(),
                50f,
                artworks.resolveWhereToSee("Apple TV+"),
                2,
                19));
        reviews.create(severance.getArtworkId(), ReviewState.DONE, "", "2025-02-22", 10,
                "Tensión sostenida de principio a fin y una dirección de arte impecable.",
                RepeatAction.ADD);

        Artwork chernobyl = artworks.save(new Serie(
                null,
                "Chernobyl",
                null,
                artworks.resolveCategories("Drama, Historia"),
                List.of(),
                60f,
                artworks.resolveWhereToSee("Max"),
                1,
                5));
        reviews.create(chernobyl.getArtworkId(), ReviewState.PENDING, "", "", null, "", RepeatAction.ADD);

        // Videojuegos
        Artwork hollowKnight = artworks.save(new Videogame(
                null,
                "Hollow Knight",
                null,
                artworks.resolveCategories("Metroidvania, Acción"),
                artworks.resolveFranchises("Hollow Knight"),
                2400f,
                artworks.resolveGamePlatforms("Nintendo Switch, PC")));
        reviews.create(hollowKnight.getArtworkId(), ReviewState.DONE, "", "2021-05-14", 9, "", RepeatAction.ADD);
        reviews.create(hollowKnight.getArtworkId(), ReviewState.DONE, "", "2023-08", 10,
                "Exploración y ambientación difíciles de superar.",
                RepeatAction.ADD);

        Artwork zelda = artworks.save(new Videogame(
                null,
                "The Legend of Zelda: Tears of the Kingdom",
                null,
                artworks.resolveCategories("Aventura, Mundo abierto, Fantasía"),
                artworks.resolveFranchises("The Legend of Zelda"),
                3600f,
                artworks.resolveGamePlatforms("Nintendo Switch")));
        reviews.create(zelda.getArtworkId(), ReviewState.WATCHING, "2026-10", "", 9, "", RepeatAction.ADD);

        Artwork discoElysium = artworks.save(new Videogame(
                null,
                "Disco Elysium",
                null,
                artworks.resolveCategories("Rol, Narrativo"),
                List.of(),
                1800f,
                artworks.resolveGamePlatforms("Steam, Steam Deck")));
        reviews.create(discoElysium.getArtworkId(), ReviewState.PENDING, "", "", null, "", RepeatAction.ADD);

        // Libros
        Artwork duneBook = artworks.save(new Book(
                null,
                "Dune",
                null,
                artworks.resolveCategories("Ciencia ficción, Clásico"),
                artworks.resolveFranchises("Dune"),
                704,
                48,
                List.of(BookFormat.PAPER, BookFormat.DIGITAL)));
        reviews.create(duneBook.getArtworkId(), ReviewState.DONE, "", "2021", 9,
                "Construcción de mundo extraordinaria, con intriga política muy cuidada.",
                RepeatAction.ADD);

        Artwork nombreViento = artworks.save(new Book(
                null,
                "El nombre del viento",
                null,
                artworks.resolveCategories("Fantasía, Aventura"),
                artworks.resolveFranchises("Crónica del asesino de reyes"),
                872,
                92,
                List.of(BookFormat.PAPER, BookFormat.AUDIOBOOK)));
        reviews.create(nombreViento.getArtworkId(), ReviewState.DONE, "", "2022-11-03", 8, "", RepeatAction.ADD);

        Artwork hailMary = artworks.save(new Book(
                null,
                "Proyecto Hail Mary",
                null,
                artworks.resolveCategories("Ciencia ficción, Aventura"),
                List.of(),
                528,
                30,
                List.of(BookFormat.DIGITAL)));
        reviews.create(hailMary.getArtworkId(), ReviewState.PENDING, "", "", null, "", RepeatAction.ADD);

        return store;
    }

    Map<Integer, Artwork> artworks() {
        return artworks;
    }

    Map<Integer, ReviewRecord> records() {
        return records;
    }

    int nextArtworkId() {
        return nextArtworkId++;
    }

    int nextRecordId() {
        return nextRecordId++;
    }

    long nextCreationOrder() {
        return nextCreationOrder++;
    }

    Map<String, Category> categoriesMap() {
        return categoriesByKey;
    }

    Map<String, Franchise> franchisesMap() {
        return franchisesByKey;
    }

    Category getOrCreateCategory(String rawName) {
        String trimmed = rawName.trim();
        String key = normalizeKey(trimmed);
        return categoriesByKey.computeIfAbsent(key, k -> new Category(nextCategoryId++, trimmed));
    }

    Franchise getOrCreateFranchise(String rawName) {
        String trimmed = rawName.trim();
        String key = normalizeKey(trimmed);
        return franchisesByKey.computeIfAbsent(key, k -> new Franchise(nextFranchiseId++, trimmed));
    }

    List<Category> normalizeCategories(List<Category> raw) {
        if (raw == null || raw.isEmpty()) {
            return new ArrayList<>();
        }
        Map<String, Category> unique = new LinkedHashMap<>();
        for (Category item : raw) {
            if (item == null || item.getCategory() == null) {
                continue;
            }
            String trimmed = item.getCategory().trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            String key = normalizeKey(trimmed);
            unique.computeIfAbsent(key, k -> getOrCreateCategory(trimmed));
        }
        return new ArrayList<>(unique.values());
    }

    List<Franchise> normalizeFranchises(List<Franchise> raw) {
        if (raw == null || raw.isEmpty()) {
            return new ArrayList<>();
        }
        Map<String, Franchise> unique = new LinkedHashMap<>();
        for (Franchise item : raw) {
            if (item == null || item.getFranchise() == null) {
                continue;
            }
            String trimmed = item.getFranchise().trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            String key = normalizeKey(trimmed);
            unique.computeIfAbsent(key, k -> getOrCreateFranchise(trimmed));
        }
        return new ArrayList<>(unique.values());
    }

    Map<String, WhereToSee> whereToSeeMap() {
        return whereToSeeByKey;
    }

    Map<String, GamePlatform> gamePlatformsMap() {
        return gamePlatformsByKey;
    }

    WhereToSee getOrCreateWhereToSee(String rawName) {
        String trimmed = rawName.trim();
        String key = normalizeKey(trimmed);
        return whereToSeeByKey.computeIfAbsent(key, k -> new WhereToSee(nextWhereToSeeId++, trimmed));
    }

    GamePlatform getOrCreateGamePlatform(String rawName) {
        String trimmed = rawName.trim();
        String key = normalizeKey(trimmed);
        return gamePlatformsByKey.computeIfAbsent(key, k -> new GamePlatform(nextGamePlatformId++, trimmed));
    }

    WhereToSee saveWhereToSee(String name, String image) {
        String trimmed = name.trim();
        String cleanImage = (image == null || image.isBlank()) ? null : image.trim();
        String key = normalizeKey(trimmed);
        WhereToSee existing = whereToSeeByKey.get(key);
        if (existing != null) {
            String oldImage = existing.getImage();
            existing.setImage(cleanImage);
            if (oldImage != null && !Objects.equals(oldImage, cleanImage)) {
                deleteImageIfUnused(oldImage);
            }
            return existing;
        }
        WhereToSee created = new WhereToSee(nextWhereToSeeId++, trimmed, cleanImage);
        whereToSeeByKey.put(key, created);
        return created;
    }

    GamePlatform saveGamePlatform(String name, String image) {
        String trimmed = name.trim();
        String cleanImage = (image == null || image.isBlank()) ? null : image.trim();
        String key = normalizeKey(trimmed);
        GamePlatform existing = gamePlatformsByKey.get(key);
        if (existing != null) {
            String oldImage = existing.getImage();
            existing.setImage(cleanImage);
            if (oldImage != null && !Objects.equals(oldImage, cleanImage)) {
                deleteImageIfUnused(oldImage);
            }
            return existing;
        }
        GamePlatform created = new GamePlatform(nextGamePlatformId++, trimmed, cleanImage);
        gamePlatformsByKey.put(key, created);
        return created;
    }

    WhereToSee renameWhereToSee(String oldName, String newName) {
        String oldKey = normalizeKey(oldName);
        String cleanNew = newName == null ? "" : newName.trim();
        String newKey = normalizeKey(cleanNew);
        if (oldKey.isEmpty() || newKey.isEmpty()) {
            throw new IllegalArgumentException("El nombre de la plataforma no puede estar vacío.");
        }
        WhereToSee existing = whereToSeeByKey.get(oldKey);
        if (existing == null) {
            throw new IllegalArgumentException("No existe la plataforma «" + oldName + "».");
        }
        if (!oldKey.equals(newKey) && whereToSeeByKey.containsKey(newKey)) {
            throw new IllegalArgumentException("Ya existe una plataforma llamada «" + cleanNew + "».");
        }
        whereToSeeByKey.remove(oldKey);
        existing.setWhereToSee(cleanNew);
        whereToSeeByKey.put(newKey, existing);
        return existing;
    }

    GamePlatform renameGamePlatform(String oldName, String newName) {
        String oldKey = normalizeKey(oldName);
        String cleanNew = newName == null ? "" : newName.trim();
        String newKey = normalizeKey(cleanNew);
        if (oldKey.isEmpty() || newKey.isEmpty()) {
            throw new IllegalArgumentException("El nombre de la plataforma no puede estar vacío.");
        }
        GamePlatform existing = gamePlatformsByKey.get(oldKey);
        if (existing == null) {
            throw new IllegalArgumentException("No existe la plataforma «" + oldName + "».");
        }
        if (!oldKey.equals(newKey) && gamePlatformsByKey.containsKey(newKey)) {
            throw new IllegalArgumentException("Ya existe una plataforma llamada «" + cleanNew + "».");
        }
        gamePlatformsByKey.remove(oldKey);
        existing.setGameplatform(cleanNew);
        gamePlatformsByKey.put(newKey, existing);
        return existing;
    }

    List<WhereToSee> normalizeWhereToSee(List<WhereToSee> raw) {
        if (raw == null || raw.isEmpty()) {
            return new ArrayList<>();
        }
        Map<String, WhereToSee> unique = new LinkedHashMap<>();
        for (WhereToSee item : raw) {
            if (item == null || item.getWhereToSee() == null) {
                continue;
            }
            String trimmed = item.getWhereToSee().trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            String key = normalizeKey(trimmed);
            WhereToSee canonical = getOrCreateWhereToSee(trimmed);
            if ((canonical.getImage() == null || canonical.getImage().isBlank())
                    && item.getImage() != null && !item.getImage().isBlank()) {
                canonical.setImage(item.getImage().trim());
            }
            unique.putIfAbsent(key, canonical);
        }
        return new ArrayList<>(unique.values());
    }

    List<GamePlatform> normalizeGamePlatforms(List<GamePlatform> raw) {
        if (raw == null || raw.isEmpty()) {
            return new ArrayList<>();
        }
        Map<String, GamePlatform> unique = new LinkedHashMap<>();
        for (GamePlatform item : raw) {
            if (item == null || item.getGameplatform() == null) {
                continue;
            }
            String trimmed = item.getGameplatform().trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            String key = normalizeKey(trimmed);
            GamePlatform canonical = getOrCreateGamePlatform(trimmed);
            if ((canonical.getImage() == null || canonical.getImage().isBlank())
                    && item.getImage() != null && !item.getImage().isBlank()) {
                canonical.setImage(item.getImage().trim());
            }
            unique.putIfAbsent(key, canonical);
        }
        return new ArrayList<>(unique.values());
    }

    boolean deleteCategory(String name) {
        String key = normalizeKey(name);
        if (key.isEmpty()) {
            return false;
        }
        Category removed = categoriesByKey.remove(key);
        boolean changed = removed != null;
        for (Artwork artwork : artworks.values()) {
            if (artwork.getCategories() != null) {
                List<Category> updated = new ArrayList<>(artwork.getCategories());
                if (updated.removeIf(c -> c != null && normalizeKey(c.getCategory()).equals(key))) {
                    artwork.setCategories(updated);
                    changed = true;
                }
            }
        }
        return changed;
    }

    boolean deleteFranchise(String name) {
        String key = normalizeKey(name);
        if (key.isEmpty()) {
            return false;
        }
        Franchise removed = franchisesByKey.remove(key);
        boolean changed = removed != null;
        for (Artwork artwork : artworks.values()) {
            if (artwork.getFranchises() != null) {
                List<Franchise> updated = new ArrayList<>(artwork.getFranchises());
                if (updated.removeIf(f -> f != null && normalizeKey(f.getFranchise()).equals(key))) {
                    artwork.setFranchises(updated);
                    changed = true;
                }
            }
        }
        return changed;
    }

    boolean deleteWhereToSee(String name) {
        String key = normalizeKey(name);
        if (key.isEmpty()) {
            return false;
        }
        WhereToSee removed = whereToSeeByKey.remove(key);
        boolean changed = removed != null;
        for (Artwork artwork : artworks.values()) {
            if (artwork instanceof AudioVisual audioVisual && audioVisual.getWhereToSee() != null) {
                List<WhereToSee> updated = new ArrayList<>(audioVisual.getWhereToSee());
                if (updated.removeIf(w -> w != null && normalizeKey(w.getWhereToSee()).equals(key))) {
                    audioVisual.setWhereToSee(updated);
                    changed = true;
                }
            }
        }
        if (removed != null) {
            deleteImageIfUnused(removed.getImage());
        }
        return changed;
    }

    boolean deleteGamePlatform(String name) {
        String key = normalizeKey(name);
        if (key.isEmpty()) {
            return false;
        }
        GamePlatform removed = gamePlatformsByKey.remove(key);
        boolean changed = removed != null;
        for (Artwork artwork : artworks.values()) {
            if (artwork instanceof Videogame videogame && videogame.getPlatform() != null) {
                List<GamePlatform> updated = new ArrayList<>(videogame.getPlatform());
                if (updated.removeIf(p -> p != null && normalizeKey(p.getGameplatform()).equals(key))) {
                    videogame.setPlatform(updated);
                    changed = true;
                }
            }
        }
        if (removed != null) {
            deleteImageIfUnused(removed.getImage());
        }
        return changed;
    }

    boolean isImageInUse(String imagePath) {
        Path target = LocalImageStorage.normalizeManagedPath(imagePath);
        if (target == null) {
            return false;
        }
        for (Artwork artwork : artworks.values()) {
            if (target.equals(LocalImageStorage.normalizeManagedPath(artwork.getImage()))) {
                return true;
            }
        }
        for (WhereToSee service : whereToSeeByKey.values()) {
            if (target.equals(LocalImageStorage.normalizeManagedPath(service.getImage()))) {
                return true;
            }
        }
        for (GamePlatform platform : gamePlatformsByKey.values()) {
            if (target.equals(LocalImageStorage.normalizeManagedPath(platform.getImage()))) {
                return true;
            }
        }
        return false;
    }

    void deleteImageIfUnused(String imagePath) {
        if (imagePath != null && !isImageInUse(imagePath)) {
            LocalImageStorage.deleteIfManaged(imagePath);
        }
    }

    static String normalizeKey(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
