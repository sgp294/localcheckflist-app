package com.checkflist.service;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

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
                null, "El viaje de Chihiro", null,
                artworks.resolveCategories("Animación, Fantasía"),
                artworks.resolveFranchises("Studio Ghibli"),
                125f, artworks.resolveWhereToSee("Netflix")));
        reviews.create(chihiro.getArtworkId(), ReviewState.DONE, "", "2019", 9, "");
        reviews.create(chihiro.getArtworkId(), ReviewState.DONE, "", "2024-03-18", 10,
                "Cada visionado descubre un detalle nuevo en los baños termales y en la música.");

        Artwork duneFilm = artworks.save(new Film(
                null, "Dune: Parte dos", null,
                artworks.resolveCategories("Ciencia ficción, Aventura"),
                artworks.resolveFranchises("Dune"),
                166f, artworks.resolveWhereToSee("Max, Movistar+")));
        reviews.create(duneFilm.getArtworkId(), ReviewState.DONE, "", "2024-03", 9, "");

        Artwork bladeRunner = artworks.save(new Film(
                null, "Blade Runner 2049", null,
                artworks.resolveCategories("Ciencia ficción, Neo-noir"),
                artworks.resolveFranchises("Blade Runner"),
                164f, List.of()));
        reviews.create(bladeRunner.getArtworkId(), ReviewState.DONE, "", "", null, "");

        Artwork anatomia = artworks.save(new Film(
                null, "Anatomía de una caída", null,
                artworks.resolveCategories("Drama, Suspense"),
                List.of(), 151f, artworks.resolveWhereToSee("Filmin")));
        reviews.create(anatomia.getArtworkId(), ReviewState.PENDING, "", "", null, "");

        // Series
        Artwork andor = artworks.save(new Serie(
                null, "Andor", null,
                artworks.resolveCategories("Ciencia ficción, Suspense"),
                artworks.resolveFranchises("Star Wars"),
                48f, artworks.resolveWhereToSee("Disney+"), 2, 24));
        reviews.create(andor.getArtworkId(), ReviewState.WATCHING, "2026-11-10", "", null, "");

        Artwork severance = artworks.save(new Serie(
                null, "Severance", null,
                artworks.resolveCategories("Ciencia ficción, Drama"),
                List.of(), 50f, artworks.resolveWhereToSee("Apple TV+"), 2, 19));
        reviews.create(severance.getArtworkId(), ReviewState.DONE, "", "2025-02-22", 10,
                "Tensión sostenida de principio a fin y una dirección de arte impecable.");

        Artwork chernobyl = artworks.save(new Serie(
                null, "Chernobyl", null,
                artworks.resolveCategories("Drama, Historia"),
                List.of(), 60f, artworks.resolveWhereToSee("Max"), 1, 5));
        reviews.create(chernobyl.getArtworkId(), ReviewState.PENDING, "", "", null, "");

        // Videojuegos
        Artwork hollowKnight = artworks.save(new Videogame(
                null, "Hollow Knight", null,
                artworks.resolveCategories("Metroidvania, Acción"),
                artworks.resolveFranchises("Hollow Knight"),
                2400f, artworks.resolveGamePlatforms("Nintendo Switch, PC")));
        reviews.create(hollowKnight.getArtworkId(), ReviewState.DONE, "", "2021-05-14", 9, "");
        reviews.create(hollowKnight.getArtworkId(), ReviewState.DONE, "", "2023-08", 10,
                "Exploración y ambientación difíciles de superar.");

        Artwork zelda = artworks.save(new Videogame(
                null, "The Legend of Zelda: Tears of the Kingdom", null,
                artworks.resolveCategories("Aventura, Mundo abierto, Fantasía"),
                artworks.resolveFranchises("The Legend of Zelda"),
                3600f, artworks.resolveGamePlatforms("Nintendo Switch")));
        reviews.create(zelda.getArtworkId(), ReviewState.WATCHING, "2026-10", "", 9, "");

        Artwork discoElysium = artworks.save(new Videogame(
                null, "Disco Elysium", null,
                artworks.resolveCategories("Rol, Narrativo"),
                List.of(), 1800f, artworks.resolveGamePlatforms("Steam, Steam Deck")));
        reviews.create(discoElysium.getArtworkId(), ReviewState.PENDING, "", "", null, "");

        // Libros
        Artwork duneBook = artworks.save(new Book(
                null, "Dune", null,
                artworks.resolveCategories("Ciencia ficción, Clásico"),
                artworks.resolveFranchises("Dune"),
                704, 48, List.of(BookFormat.PAPER, BookFormat.DIGITAL)));
        reviews.create(duneBook.getArtworkId(), ReviewState.DONE, "", "2021", 9,
                "Construcción de mundo extraordinaria, con intriga política muy cuidada.");

        Artwork nombreViento = artworks.save(new Book(
                null, "El nombre del viento", null,
                artworks.resolveCategories("Fantasía, Aventura"),
                artworks.resolveFranchises("Crónica del asesino de reyes"),
                872, 92, List.of(BookFormat.PAPER, BookFormat.AUDIOBOOK)));
        reviews.create(nombreViento.getArtworkId(), ReviewState.DONE, "", "2022-11-03", 8, "");

        Artwork hailMary = artworks.save(new Book(
                null, "Proyecto Hail Mary", null,
                artworks.resolveCategories("Ciencia ficción, Aventura"),
                List.of(), 528, 30, List.of(BookFormat.DIGITAL)));
        reviews.create(hailMary.getArtworkId(), ReviewState.PENDING, "", "", null, "");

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

    Map<String, WhereToSee> whereToSeeMap() {
        return whereToSeeByKey;
    }

    Map<String, GamePlatform> gamePlatformsMap() {
        return gamePlatformsByKey;
    }

    Category getOrCreateCategory(String rawName) {
        String trimmed = rawName.trim();
        return categoriesByKey.computeIfAbsent(normalizeKey(trimmed), k -> new Category(nextCategoryId++, trimmed));
    }

    Franchise getOrCreateFranchise(String rawName) {
        String trimmed = rawName.trim();
        return franchisesByKey.computeIfAbsent(normalizeKey(trimmed), k -> new Franchise(nextFranchiseId++, trimmed));
    }

    WhereToSee getOrCreateWhereToSee(String rawName) {
        String trimmed = rawName.trim();
        return whereToSeeByKey.computeIfAbsent(normalizeKey(trimmed), k -> new WhereToSee(nextWhereToSeeId++, trimmed));
    }

    GamePlatform getOrCreateGamePlatform(String rawName) {
        String trimmed = rawName.trim();
        return gamePlatformsByKey.computeIfAbsent(normalizeKey(trimmed), k -> new GamePlatform(nextGamePlatformId++, trimmed));
    }

    List<Category> normalizeCategories(List<Category> raw) {
        return normalizeEntities(raw, Category::getCategory, this::getOrCreateCategory, null);
    }

    List<Franchise> normalizeFranchises(List<Franchise> raw) {
        return normalizeEntities(raw, Franchise::getFranchise, this::getOrCreateFranchise, null);
    }

    List<WhereToSee> normalizeWhereToSee(List<WhereToSee> raw) {
        return normalizeEntities(raw, WhereToSee::getWhereToSee, this::getOrCreateWhereToSee,
                (canonical, incoming) -> mergeImageIfMissing(canonical.getImage(), incoming.getImage(), canonical::setImage));
    }

    List<GamePlatform> normalizeGamePlatforms(List<GamePlatform> raw) {
        return normalizeEntities(raw, GamePlatform::getGameplatform, this::getOrCreateGamePlatform,
                (canonical, incoming) -> mergeImageIfMissing(canonical.getImage(), incoming.getImage(), canonical::setImage));
    }

    WhereToSee saveWhereToSee(String name, String image) {
        return saveMediaEntity(whereToSeeByKey, name, image,
                WhereToSee::getImage, WhereToSee::setImage,
                (n, img) -> new WhereToSee(nextWhereToSeeId++, n, img));
    }

    GamePlatform saveGamePlatform(String name, String image) {
        return saveMediaEntity(gamePlatformsByKey, name, image,
                GamePlatform::getImage, GamePlatform::setImage,
                (n, img) -> new GamePlatform(nextGamePlatformId++, n, img));
    }

    WhereToSee renameWhereToSee(String oldName, String newName) {
        return renameEntity(whereToSeeByKey, oldName, newName, WhereToSee::setWhereToSee);
    }

    GamePlatform renameGamePlatform(String oldName, String newName) {
        return renameEntity(gamePlatformsByKey, oldName, newName, GamePlatform::setGameplatform);
    }

    boolean deleteCategory(String name) {
        return deleteEntity(categoriesByKey, name, null, key -> {
            boolean changed = false;
            for (Artwork artwork : artworks.values()) {
                changed |= removeMatching(artwork.getCategories(),
                        c -> c != null && normalizeKey(c.getCategory()).equals(key),
                        artwork::setCategories);
            }
            return changed;
        });
    }

    boolean deleteFranchise(String name) {
        return deleteEntity(franchisesByKey, name, null, key -> {
            boolean changed = false;
            for (Artwork artwork : artworks.values()) {
                changed |= removeMatching(artwork.getFranchises(),
                        f -> f != null && normalizeKey(f.getFranchise()).equals(key),
                        artwork::setFranchises);
            }
            return changed;
        });
    }

    boolean deleteWhereToSee(String name) {
        return deleteEntity(whereToSeeByKey, name, WhereToSee::getImage, key -> {
            boolean changed = false;
            for (Artwork artwork : artworks.values()) {
                if (artwork instanceof AudioVisual av) {
                    changed |= removeMatching(av.getWhereToSee(),
                            w -> w != null && normalizeKey(w.getWhereToSee()).equals(key),
                            av::setWhereToSee);
                }
            }
            return changed;
        });
    }

    boolean deleteGamePlatform(String name) {
        return deleteEntity(gamePlatformsByKey, name, GamePlatform::getImage, key -> {
            boolean changed = false;
            for (Artwork artwork : artworks.values()) {
                if (artwork instanceof Videogame vg) {
                    changed |= removeMatching(vg.getPlatform(),
                            p -> p != null && normalizeKey(p.getGameplatform()).equals(key),
                            vg::setPlatform);
                }
            }
            return changed;
        });
    }

    boolean isImageInUse(String imagePath) {
        Path target = LocalImageStorage.normalizeManagedPath(imagePath);
        if (target == null) {
            return false;
        }
        return artworks.values().stream().anyMatch(a -> target.equals(LocalImageStorage.normalizeManagedPath(a.getImage())))
                || whereToSeeByKey.values().stream().anyMatch(w -> target.equals(LocalImageStorage.normalizeManagedPath(w.getImage())))
                || gamePlatformsByKey.values().stream().anyMatch(p -> target.equals(LocalImageStorage.normalizeManagedPath(p.getImage())));
    }

    void deleteImageIfUnused(String imagePath) {
        if (imagePath != null && !isImageInUse(imagePath)) {
            LocalImageStorage.deleteIfManaged(imagePath);
        }
    }

    static String normalizeKey(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private <T> List<T> normalizeEntities(
            List<T> raw,
            Function<T, String> nameGetter,
            Function<String, T> canonicalResolver,
            BiConsumer<T, T> mergeExtra) {
        if (raw == null || raw.isEmpty()) {
            return new ArrayList<>();
        }
        Map<String, T> unique = new LinkedHashMap<>();
        for (T item : raw) {
            if (item == null || nameGetter.apply(item) == null) {
                continue;
            }
            String trimmed = nameGetter.apply(item).trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            T canonical = canonicalResolver.apply(trimmed);
            if (mergeExtra != null) {
                mergeExtra.accept(canonical, item);
            }
            unique.putIfAbsent(normalizeKey(trimmed), canonical);
        }
        return new ArrayList<>(unique.values());
    }

    private static void mergeImageIfMissing(String currentImage, String incomingImage, Consumer<String> setter) {
        if ((currentImage == null || currentImage.isBlank()) && incomingImage != null && !incomingImage.isBlank()) {
            setter.accept(incomingImage.trim());
        }
    }

    private <T> T saveMediaEntity(
            Map<String, T> map,
            String name,
            String image,
            Function<T, String> imageGetter,
            BiConsumer<T, String> imageSetter,
            BiFunction<String, String, T> creator) {
        String trimmed = name.trim();
        String cleanImage = (image == null || image.isBlank()) ? null : image.trim();
        String key = normalizeKey(trimmed);
        T existing = map.get(key);
        if (existing != null) {
            String oldImage = imageGetter.apply(existing);
            imageSetter.accept(existing, cleanImage);
            if (oldImage != null && !Objects.equals(oldImage, cleanImage)) {
                deleteImageIfUnused(oldImage);
            }
            return existing;
        }
        T created = creator.apply(trimmed, cleanImage);
        map.put(key, created);
        return created;
    }

    private <T> T renameEntity(
            Map<String, T> map,
            String oldName,
            String newName,
            BiConsumer<T, String> nameSetter) {
        String oldKey = normalizeKey(oldName);
        String cleanNew = newName == null ? "" : newName.trim();
        String newKey = normalizeKey(cleanNew);
        if (oldKey.isEmpty() || newKey.isEmpty()) {
            throw new IllegalArgumentException("El nombre de la plataforma no puede estar vacío.");
        }
        T existing = map.get(oldKey);
        if (existing == null) {
            throw new IllegalArgumentException("No existe la plataforma «" + oldName + "».");
        }
        if (!oldKey.equals(newKey) && map.containsKey(newKey)) {
            throw new IllegalArgumentException("Ya existe una plataforma llamada «" + cleanNew + "».");
        }
        map.remove(oldKey);
        nameSetter.accept(existing, cleanNew);
        map.put(newKey, existing);
        return existing;
    }

    private <T> boolean deleteEntity(
            Map<String, T> map,
            String name,
            Function<T, String> imageGetter,
            Predicate<String> detachFromArtworks) {
        String key = normalizeKey(name);
        if (key.isEmpty()) {
            return false;
        }
        T removed = map.remove(key);
        boolean changed = removed != null;
        changed |= detachFromArtworks.test(key);
        if (removed != null && imageGetter != null) {
            deleteImageIfUnused(imageGetter.apply(removed));
        }
        return changed;
    }

    private static <E> boolean removeMatching(List<E> list, Predicate<E> matcher, Consumer<List<E>> setter) {
        if (list == null) {
            return false;
        }
        List<E> updated = new ArrayList<>(list);
        if (updated.removeIf(matcher)) {
            setter.accept(updated);
            return true;
        }
        return false;
    }
}
