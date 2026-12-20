package com.checkflist.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.checkflist.model.Artwork;
import com.checkflist.model.Book;
import com.checkflist.model.BookFormat;
import com.checkflist.model.Category;
import com.checkflist.model.Film;
import com.checkflist.model.Franchise;
import com.checkflist.model.ReviewState;
import com.checkflist.model.Serie;
import com.checkflist.model.Videogame;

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

    private int nextArtworkId = 1;
    private int nextRecordId = 1;
    private int nextCategoryId = 1;
    private int nextFranchiseId = 1;
    private long nextCreationOrder = 1;

    /** Crea un almacén vacío. */
    public InMemoryStore() {
    }

    /** Crea un almacén precargado con datos de prueba representativos. */
    public static InMemoryStore withSampleData() {
        InMemoryStore store = new InMemoryStore();
        ArtworkService artworks = new ArtworkService(store);
        ReviewService reviews = new ReviewService(store);

        // Películas
        Artwork chihiro = artworks.save(new Film(
                null,
                "El viaje de Chihiro",
                null,
                artworks.resolveCategories("Animación, Fantasía"),
                artworks.resolveFranchises("Studio Ghibli"),
                125f,
                List.of()));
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
                List.of()));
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
                List.of()));
        reviews.create(anatomia.getArtworkId(), ReviewState.PENDING, "", "", null, "", RepeatAction.ADD);

        // Series
        Artwork andor = artworks.save(new Serie(
                null,
                "Andor",
                null,
                artworks.resolveCategories("Ciencia ficción, Suspense"),
                artworks.resolveFranchises("Star Wars"),
                48f,
                List.of(),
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
                List.of(),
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
                List.of(),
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
                List.of()));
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
                List.of()));
        reviews.create(zelda.getArtworkId(), ReviewState.WATCHING, "2026-10", "", 9, "", RepeatAction.ADD);

        Artwork discoElysium = artworks.save(new Videogame(
                null,
                "Disco Elysium",
                null,
                artworks.resolveCategories("Rol, Narrativo"),
                List.of(),
                1800f,
                List.of()));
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

    static String normalizeKey(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
