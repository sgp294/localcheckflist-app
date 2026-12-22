package com.checkflist.service;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.checkflist.model.Artwork;
import com.checkflist.model.ArtworkType;
import com.checkflist.model.AudioVisual;
import com.checkflist.model.Category;
import com.checkflist.model.Franchise;
import com.checkflist.model.GamePlatform;
import com.checkflist.model.ReviewState;
import com.checkflist.model.Videogame;
import com.checkflist.model.WhereToSee;

/**
 * Servicio provisional en memoria para consultar, filtrar, guardar y borrar
 * obras junto con sus categorías, franquicias y plataformas.
 */
public class ArtworkService {

    private static final Collator SPANISH_COLLATOR = Collator.getInstance(Locale.forLanguageTag("es"));

    static {
        SPANISH_COLLATOR.setStrength(Collator.PRIMARY);
    }

    private static final Pattern YEAR_PATTERN = Pattern.compile("^(\\d{4})(?:-(\\d{2}))?(?:-(\\d{2}))?$");

    private final InMemoryStore store;

    /** Crea el servicio apoyado en un almacén en memoria. */
    public ArtworkService(InMemoryStore store) {
        this.store = Objects.requireNonNull(store, "El almacén es obligatorio");
    }

    /** Devuelve todas las obras ordenadas alfabéticamente en español. */
    public List<Artwork> listAll() {
        return sortEntities(store.artworks().values(), Artwork::getTitle);
    }

    /**
     * Devuelve entradas de catálogo basadas en registros, filtrando además por
     * plataforma de visualización o de juego cuando se indica.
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
        String normalizedSearch = InMemoryStore.normalizeKey(searchText);
        String normalizedCategory = isAllFilter(category) ? "" : InMemoryStore.normalizeKey(category);
        String normalizedFranchise = isAllFilter(franchise) ? "" : InMemoryStore.normalizeKey(franchise);
        String normalizedPlatform = isAllFilter(platform) ? "" : InMemoryStore.normalizeKey(platform);

        List<CatalogEntry> entries = new ArrayList<>();
        for (Artwork artwork : store.artworks().values()) {
            if (type != null && artwork.getType() != type) {
                continue;
            }
            if (!normalizedSearch.isEmpty()
                    && !InMemoryStore.normalizeKey(artwork.getTitle()).contains(normalizedSearch)) {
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
            if (!normalizedPlatform.isEmpty() && !hasPlatform(artwork, normalizedPlatform)) {
                continue;
            }

            if (pendingOnly) {
                store.records().values().stream()
                        .filter(r -> r.artworkId() == artwork.getArtworkId())
                        .max(Comparator.comparingLong(ReviewRecord::creationOrder))
                        .filter(r -> (r.state() == ReviewState.PENDING || r.state() == ReviewState.WATCHING)
                                && recordMatchesTime(r, year, month))
                        .ifPresent(r -> entries.add(new CatalogEntry(artwork, r)));
            } else {
                for (ReviewRecord record : store.records().values()) {
                    if (record.artworkId() == artwork.getArtworkId()
                            && record.state() == ReviewState.DONE
                            && recordMatchesTime(record, year, month)) {
                        entries.add(new CatalogEntry(artwork, record));
                    }
                }
            }
        }

        if (pendingOnly) {
            entries.sort((a, b) -> {
                int rankA = a.record().state() == ReviewState.WATCHING ? 0 : 1;
                int rankB = b.record().state() == ReviewState.WATCHING ? 0 : 1;
                int cmp = Integer.compare(rankA, rankB);
                return cmp != 0 ? cmp : Long.compare(b.record().creationOrder(), a.record().creationOrder());
            });
        } else {
            entries.sort((a, b) -> compareByCompletionDate(a.record(), b.record(), newestFirst));
        }
        return entries;
    }

    /**
     * Lista los años únicos presentes en las fechas de los registros de las
     * obras del tipo indicado, ordenados del más reciente al más antiguo.
     */
    public List<Integer> listYears(ArtworkType type) {
        Set<Integer> years = new TreeSet<>(Comparator.reverseOrder());
        for (ReviewRecord record : store.records().values()) {
            Artwork artwork = store.artworks().get(record.artworkId());
            if (artwork == null || (type != null && artwork.getType() != type)) {
                continue;
            }
            extractYear(record.beginDate()).ifPresent(years::add);
            extractYear(record.endDate()).ifPresent(years::add);
        }
        return new ArrayList<>(years);
    }

    /** Busca una obra por su identificador. */
    public Optional<Artwork> findById(int artworkId) {
        return Optional.ofNullable(store.artworks().get(artworkId));
    }

    /**
     * Guarda una obra nueva o actualiza una existente, reutilizando categorías,
     * franquicias y plataformas sin distinguir mayúsculas y eliminando duplicados.
     */
    public Artwork save(Artwork artwork) {
        Objects.requireNonNull(artwork, "La obra es obligatoria");
        if (artwork.getTitle() == null || artwork.getTitle().isBlank()) {
            throw new IllegalArgumentException("El título es obligatorio.");
        }
        artwork.setTitle(artwork.getTitle().trim());
        artwork.setCategories(store.normalizeCategories(artwork.getCategories()));
        artwork.setFranchises(store.normalizeFranchises(artwork.getFranchises()));
        if (artwork instanceof AudioVisual audioVisual) {
            audioVisual.setWhereToSee(store.normalizeWhereToSee(audioVisual.getWhereToSee()));
        } else if (artwork instanceof Videogame videogame) {
            videogame.setPlatform(store.normalizeGamePlatforms(videogame.getPlatform()));
        }

        String oldImage = null;
        if (artwork.getArtworkId() == null) {
            artwork.setArtworkId(store.nextArtworkId());
        } else {
            Artwork previous = store.artworks().get(artwork.getArtworkId());
            if (previous != null) {
                oldImage = previous.getImage();
            }
        }
        store.artworks().put(artwork.getArtworkId(), artwork);
        if (oldImage != null && !Objects.equals(oldImage, artwork.getImage())) {
            store.deleteImageIfUnused(oldImage);
        }
        return artwork;
    }

    /** Borra una obra, todos sus registros y su imagen local si no se usa en otro sitio. */
    public void delete(int artworkId) {
        Artwork removed = store.artworks().remove(artworkId);
        store.records().values().removeIf(r -> r.artworkId() == artworkId);
        if (removed != null) {
            store.deleteImageIfUnused(removed.getImage());
        }
    }

    /** Lista los nombres únicos de categorías presentes en las obras del tipo indicado. */
    public List<String> listCategories(ArtworkType type) {
        return collectArtworkNames(type, Artwork::getCategories, Category::getCategory);
    }

    /** Lista los nombres únicos de franquicias presentes en las obras del tipo indicado. */
    public List<String> listFranchises(ArtworkType type) {
        return collectArtworkNames(type, Artwork::getFranchises, Franchise::getFranchise);
    }

    /** Lista todas las categorías del catálogo ordenadas en español. */
    public List<String> listAllCategories() {
        return listCatalogNames(store.categoriesMap().values(), Category::getCategory);
    }

    /** Lista todas las franquicias del catálogo ordenadas en español. */
    public List<String> listAllFranchises() {
        return listCatalogNames(store.franchisesMap().values(), Franchise::getFranchise);
    }

    public List<Category> resolveCategories(String csv) {
        return resolveCsv(csv, this::resolveCategories);
    }

    public List<Category> resolveCategories(List<String> names) {
        return resolveNames(names, store::getOrCreateCategory, store::normalizeCategories);
    }

    public List<Franchise> resolveFranchises(String csv) {
        return resolveCsv(csv, this::resolveFranchises);
    }

    public List<Franchise> resolveFranchises(List<String> names) {
        return resolveNames(names, store::getOrCreateFranchise, store::normalizeFranchises);
    }

    public List<WhereToSee> resolveWhereToSee(String csv) {
        return resolveCsv(csv, this::resolveWhereToSee);
    }

    public List<WhereToSee> resolveWhereToSee(List<String> names) {
        return resolveNames(names, store::getOrCreateWhereToSee, store::normalizeWhereToSee);
    }

    public List<GamePlatform> resolveGamePlatforms(String csv) {
        return resolveCsv(csv, this::resolveGamePlatforms);
    }

    public List<GamePlatform> resolveGamePlatforms(List<String> names) {
        return resolveNames(names, store::getOrCreateGamePlatform, store::normalizeGamePlatforms);
    }

    /** Añade una categoría nueva (o devuelve la existente sin distinguir mayúsculas). */
    public Category addCategory(String name) {
        requireNonBlank(name, "El nombre de la categoría es obligatorio.");
        return store.getOrCreateCategory(name);
    }

    /** Añade una franquicia nueva (o devuelve la existente sin distinguir mayúsculas). */
    public Franchise addFranchise(String name) {
        requireNonBlank(name, "El nombre de la franquicia es obligatorio.");
        return store.getOrCreateFranchise(name);
    }

    /** Elimina una categoría del catálogo y de las obras asociadas. */
    public boolean deleteCategory(String name) {
        return store.deleteCategory(name);
    }

    /** Elimina una franquicia del catálogo y de las obras asociadas. */
    public boolean deleteFranchise(String name) {
        return store.deleteFranchise(name);
    }

    /**
     * Lista los nombres únicos de plataformas (servicios «Dónde ver» y
     * plataformas de videojuegos) presentes en las obras del tipo indicado.
     */
    public List<String> listPlatforms(ArtworkType type) {
        Set<String> names = new LinkedHashSet<>();
        for (Artwork artwork : store.artworks().values()) {
            if (type != null && artwork.getType() != type) {
                continue;
            }
            if (artwork instanceof AudioVisual av) {
                addNonBlankNames(names, av.getWhereToSee(), WhereToSee::getWhereToSee);
            } else if (artwork instanceof Videogame vg) {
                addNonBlankNames(names, vg.getPlatform(), GamePlatform::getGameplatform);
            }
        }
        return sortSpanish(names);
    }

    /** Lista todas las plataformas de streaming/visualización ordenadas en español. */
    public List<WhereToSee> listWhereToSee() {
        return sortEntities(store.whereToSeeMap().values(), WhereToSee::getWhereToSee);
    }

    /** Lista todas las plataformas de videojuegos ordenadas en español. */
    public List<GamePlatform> listGamePlatforms() {
        return sortEntities(store.gamePlatformsMap().values(), GamePlatform::getGameplatform);
    }

    /** Crea o actualiza la imagen asociada a un servicio de streaming. */
    public WhereToSee saveWhereToSee(String name, String imagePath) {
        requireNonBlank(name, "El nombre de la plataforma es obligatorio.");
        return store.saveWhereToSee(name, imagePath);
    }

    /** Crea o actualiza la imagen asociada a una plataforma de videojuegos. */
    public GamePlatform saveGamePlatform(String name, String imagePath) {
        requireNonBlank(name, "El nombre de la plataforma es obligatorio.");
        return store.saveGamePlatform(name, imagePath);
    }

    /** Renombra un servicio «Dónde ver» existente en el catálogo. */
    public WhereToSee renameWhereToSee(String oldName, String newName) {
        return store.renameWhereToSee(oldName, newName);
    }

    /** Renombra una plataforma de videojuegos existente en el catálogo. */
    public GamePlatform renameGamePlatform(String oldName, String newName) {
        return store.renameGamePlatform(oldName, newName);
    }

    /** Elimina un servicio «Dónde ver» del catálogo y de las obras asociadas. */
    public boolean deleteWhereToSee(String name) {
        return store.deleteWhereToSee(name);
    }

    /** Elimina una plataforma de videojuegos del catálogo y de las obras asociadas. */
    public boolean deleteGamePlatform(String name) {
        return store.deleteGamePlatform(name);
    }

    private static void requireNonBlank(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
    }

    private static List<String> sortSpanish(Collection<String> names) {
        List<String> sorted = new ArrayList<>(names);
        sorted.sort(SPANISH_COLLATOR);
        return sorted;
    }

    private static <T> List<T> sortEntities(Collection<T> items, Function<T, String> nameGetter) {
        List<T> list = new ArrayList<>(items);
        list.sort((a, b) -> SPANISH_COLLATOR.compare(
                Objects.toString(nameGetter.apply(a), ""),
                Objects.toString(nameGetter.apply(b), "")));
        return list;
    }

    private <T> List<String> collectArtworkNames(
            ArtworkType type,
            Function<Artwork, List<T>> listGetter,
            Function<T, String> nameGetter) {
        Set<String> names = new LinkedHashSet<>();
        for (Artwork artwork : store.artworks().values()) {
            if (type == null || artwork.getType() == type) {
                addNonBlankNames(names, listGetter.apply(artwork), nameGetter);
            }
        }
        return sortSpanish(names);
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

    private static <T> void addNonBlankNames(Set<String> target, List<T> items, Function<T, String> nameGetter) {
        if (items == null) {
            return;
        }
        for (T item : items) {
            if (item != null) {
                String value = nameGetter.apply(item);
                if (value != null && !value.isBlank()) {
                    target.add(value);
                }
            }
        }
    }

    private static <T> List<T> resolveCsv(String csv, Function<List<String>, List<T>> resolver) {
        return (csv == null || csv.isBlank()) ? new ArrayList<>() : resolver.apply(Arrays.asList(csv.split(",")));
    }

    private static <T> List<T> resolveNames(
            List<String> names,
            Function<String, T> creator,
            UnaryOperator<List<T>> normalizer) {
        if (names == null || names.isEmpty()) {
            return new ArrayList<>();
        }
        List<T> raw = names.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(creator)
                .toList();
        return normalizer.apply(raw);
    }

    private static <T> boolean containsNormalized(
            List<T> items,
            Function<T, String> nameGetter,
            String normalizedTarget) {
        if (items == null) {
            return false;
        }
        for (T item : items) {
            if (item != null && InMemoryStore.normalizeKey(nameGetter.apply(item)).equals(normalizedTarget)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasPlatform(Artwork artwork, String normalizedPlatform) {
        if (artwork instanceof AudioVisual av) {
            return containsNormalized(av.getWhereToSee(), WhereToSee::getWhereToSee, normalizedPlatform);
        }
        if (artwork instanceof Videogame vg) {
            return containsNormalized(vg.getPlatform(), GamePlatform::getGameplatform, normalizedPlatform);
        }
        return false;
    }

    private boolean recordMatchesTime(ReviewRecord record, Integer year, Integer month) {
        if (year == null && month == null) {
            return true;
        }
        return dateMatches(record.endDate(), year, month) || dateMatches(record.beginDate(), year, month);
    }

    private int compareByCompletionDate(ReviewRecord a, ReviewRecord b, boolean newestFirst) {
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
        return Long.compare(b.creationOrder(), a.creationOrder());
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

    private boolean dateMatches(String rawDate, Integer year, Integer month) {
        if (rawDate == null || rawDate.isBlank()) {
            return false;
        }
        Matcher matcher = YEAR_PATTERN.matcher(rawDate.trim());
        if (!matcher.matches()) {
            return false;
        }
        if (year != null && Integer.parseInt(matcher.group(1)) != year) {
            return false;
        }
        if (month != null) {
            String monthGroup = matcher.group(2);
            if (monthGroup == null || Integer.parseInt(monthGroup) != month) {
                return false;
            }
        }
        return true;
    }

    private Optional<Integer> extractYear(String rawDate) {
        if (rawDate == null || rawDate.isBlank()) {
            return Optional.empty();
        }
        Matcher matcher = YEAR_PATTERN.matcher(rawDate.trim());
        return matcher.matches() ? Optional.of(Integer.parseInt(matcher.group(1))) : Optional.empty();
    }

    private boolean isAllFilter(String value) {
        return value == null || value.isBlank() || value.trim().toLowerCase(Locale.ROOT).startsWith("todas ");
    }
}
