package com.checkflist.service;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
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
 * obras junto con sus categorías y franquicias.
 */
public class ArtworkService {

    private static final Collator SPANISH_COLLATOR = Collator.getInstance(Locale.forLanguageTag("es"));

    static {
        SPANISH_COLLATOR.setStrength(Collator.PRIMARY);
    }

    private static final Pattern YEAR_PATTERN = Pattern.compile("^(\\d{4})(?:-(\\d{2}))?(?:-(\\d{2}))?$");

    private final InMemoryStore store;

    /**
     * Crea el servicio apoyado en un almacén en memoria.
     *
     * @param store almacén compartido con {@link ReviewService}
     */
    public ArtworkService(InMemoryStore store) {
        this.store = Objects.requireNonNull(store, "El almacén es obligatorio");
    }

    /**
     * Devuelve las obras que cumplen los filtros indicados.
     *
     * @param type tipo de obra, o {@code null} para incluir todos los tipos
     * @param searchText texto buscado en el título (sin distinguir mayúsculas)
     * @param category nombre de categoría a filtrar, o {@code null}/vacío/«Todas…»
     * @param franchise nombre de franquicia a filtrar, o {@code null}/vacío/«Todas…»
     * @param pendingOnly {@code true} para mostrar pendientes; {@code false} para historial
     * @return lista filtrada de obras
     */
    public List<Artwork> listFiltered(
            ArtworkType type,
            String searchText,
            String category,
            String franchise,
            boolean pendingOnly) {
        return listFiltered(type, searchText, category, franchise, null, null, pendingOnly);
    }

    /**
     * Devuelve las obras que cumplen los filtros indicados, incluyendo año y
     * mes opcionales sobre sus registros del modo activo.
     *
     * @param type tipo de obra, o {@code null} para incluir todos los tipos
     * @param searchText texto buscado en el título (sin distinguir mayúsculas)
     * @param category nombre de categoría a filtrar, o {@code null}/vacío/«Todas…»
     * @param franchise nombre de franquicia a filtrar, o {@code null}/vacío/«Todas…»
     * @param year año de 4 cifras, o {@code null} para todos los años
     * @param month mes de 1 a 12, o {@code null} para todos los meses
     * @param pendingOnly {@code true} para mostrar pendientes; {@code false} para historial
     * @return lista filtrada de obras
     */
    public List<Artwork> listFiltered(
            ArtworkType type,
            String searchText,
            String category,
            String franchise,
            Integer year,
            Integer month,
            boolean pendingOnly) {
        String normalizedSearch = InMemoryStore.normalizeKey(searchText);
        String normalizedCategory = isAllFilter(category) ? "" : InMemoryStore.normalizeKey(category);
        String normalizedFranchise = isAllFilter(franchise) ? "" : InMemoryStore.normalizeKey(franchise);

        List<Artwork> result = new ArrayList<>();
        for (Artwork artwork : store.artworks().values()) {
            if (type != null && artwork.getType() != type) {
                continue;
            }
            if (!matchesMode(artwork.getArtworkId(), pendingOnly)) {
                continue;
            }
            if (!matchesTime(artwork.getArtworkId(), year, month, pendingOnly)) {
                continue;
            }
            if (!normalizedSearch.isEmpty()
                    && !InMemoryStore.normalizeKey(artwork.getTitle()).contains(normalizedSearch)) {
                continue;
            }
            if (!normalizedCategory.isEmpty() && !hasCategory(artwork, normalizedCategory)) {
                continue;
            }
            if (!normalizedFranchise.isEmpty() && !hasFranchise(artwork, normalizedFranchise)) {
                continue;
            }
            result.add(artwork);
        }
        return result;
    }

    /**
     * Devuelve todas las obras ordenadas alfabéticamente en español.
     *
     * @return lista completa de obras
     */
    public List<Artwork> listAll() {
        List<Artwork> result = new ArrayList<>(store.artworks().values());
        result.sort((a, b) -> SPANISH_COLLATOR.compare(
                a.getTitle() == null ? "" : a.getTitle(),
                b.getTitle() == null ? "" : b.getTitle()));
        return result;
    }

    /**
     * Devuelve entradas de catálogo basadas en registros:
     * <ul>
     *   <li>En {@code Pendientes}: obras cuyo último registro es
     *       {@code PENDING} o {@code WATCHING} (una tarjeta por obra,
     *       mostrando primero las que están en curso).</li>
     *   <li>En {@code Historial}: una entrada por cada registro {@code DONE},
     *       ordenadas por fecha de completado (los registros sin fecha al
     *       final).</li>
     * </ul>
     */
    public List<CatalogEntry> listEntries(
            ArtworkType type,
            String searchText,
            String category,
            String franchise,
            Integer year,
            Integer month,
            boolean pendingOnly,
            boolean newestFirst) {
        return listEntries(type, searchText, category, franchise, null, year, month, pendingOnly, newestFirst);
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
            if (!normalizedCategory.isEmpty() && !hasCategory(artwork, normalizedCategory)) {
                continue;
            }
            if (!normalizedFranchise.isEmpty() && !hasFranchise(artwork, normalizedFranchise)) {
                continue;
            }
            if (!normalizedPlatform.isEmpty() && !hasPlatform(artwork, normalizedPlatform)) {
                continue;
            }

            if (pendingOnly) {
                Optional<ReviewRecord> latestOpt = store.records().values().stream()
                        .filter(r -> r.artworkId() == artwork.getArtworkId())
                        .max(Comparator.comparingLong(ReviewRecord::creationOrder));
                if (latestOpt.isPresent()) {
                    ReviewRecord latest = latestOpt.get();
                    boolean isActive = latest.state() == ReviewState.PENDING
                            || latest.state() == ReviewState.WATCHING;
                    if (isActive && recordMatchesTime(latest, year, month)) {
                        entries.add(new CatalogEntry(artwork, latest));
                    }
                }
            } else {
                for (ReviewRecord record : store.records().values()) {
                    if (record.artworkId() != artwork.getArtworkId()) {
                        continue;
                    }
                    if (record.state() == ReviewState.DONE && recordMatchesTime(record, year, month)) {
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
                if (cmp != 0) {
                    return cmp;
                }
                return Long.compare(b.record().creationOrder(), a.record().creationOrder());
            });
        } else {
            entries.sort((a, b) -> compareByCompletionDate(a.record(), b.record(), newestFirst));
        }
        return entries;
    }

    /**
     * Lista los años únicos presentes en las fechas de los registros de las
     * obras del tipo indicado, ordenados del más reciente al más antiguo.
     *
     * @param type tipo de obra, o {@code null} para incluir todas
     * @return años únicos en orden descendente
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

    /**
     * Busca una obra por su identificador.
     *
     * @param artworkId identificador de la obra
     * @return la obra si existe
     */
    public Optional<Artwork> findById(int artworkId) {
        return Optional.ofNullable(store.artworks().get(artworkId));
    }

    /**
     * Guarda una obra nueva o actualiza una existente, reutilizando categorías y
     * franquicias sin distinguir mayúsculas y eliminando duplicados.
     *
     * @param artwork obra a guardar
     * @return la obra guardada con su identificador asignado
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

    /**
     * Borra una obra, todos sus registros asociados y su imagen local si ya no
     * la usa ningún otro elemento.
     *
     * @param artworkId identificador de la obra
     */
    public void delete(int artworkId) {
        Artwork removed = store.artworks().remove(artworkId);
        store.records().values().removeIf(r -> r.artworkId() == artworkId);
        if (removed != null) {
            store.deleteImageIfUnused(removed.getImage());
        }
    }

    /**
     * Lista los nombres únicos de categorías presentes en las obras del tipo
     * indicado, ordenados alfabéticamente en español.
     *
     * @param type tipo de obra, o {@code null} para incluir todas
     * @return nombres de categorías ordenados
     */
    public List<String> listCategories(ArtworkType type) {
        Set<String> names = new LinkedHashSet<>();
        for (Artwork artwork : store.artworks().values()) {
            if (type != null && artwork.getType() != type) {
                continue;
            }
            if (artwork.getCategories() != null) {
                for (Category category : artwork.getCategories()) {
                    if (category != null && category.getCategory() != null && !category.getCategory().isBlank()) {
                        names.add(category.getCategory());
                    }
                }
            }
        }
        List<String> sorted = new ArrayList<>(names);
        sorted.sort(SPANISH_COLLATOR);
        return sorted;
    }

    /**
     * Lista los nombres únicos de franquicias presentes en las obras del tipo
     * indicado, ordenados alfabéticamente en español.
     *
     * @param type tipo de obra, o {@code null} para incluir todas
     * @return nombres de franquicias ordenados
     */
    public List<String> listFranchises(ArtworkType type) {
        Set<String> names = new LinkedHashSet<>();
        for (Artwork artwork : store.artworks().values()) {
            if (type != null && artwork.getType() != type) {
                continue;
            }
            if (artwork.getFranchises() != null) {
                for (Franchise franchise : artwork.getFranchises()) {
                    if (franchise != null && franchise.getFranchise() != null && !franchise.getFranchise().isBlank()) {
                        names.add(franchise.getFranchise());
                    }
                }
            }
        }
        List<String> sorted = new ArrayList<>(names);
        sorted.sort(SPANISH_COLLATOR);
        return sorted;
    }

    /**
     * Convierte una cadena separada por comas en categorías normalizadas y sin
     * duplicados, reutilizando las ya existentes.
     */
    public List<Category> resolveCategories(String csv) {
        if (csv == null || csv.isBlank()) {
            return new ArrayList<>();
        }
        return resolveCategories(Arrays.asList(csv.split(",")));
    }

    /**
     * Convierte una lista de nombres en categorías normalizadas y sin
     * duplicados, reutilizando las ya existentes sin distinguir mayúsculas.
     */
    public List<Category> resolveCategories(List<String> names) {
        if (names == null || names.isEmpty()) {
            return new ArrayList<>();
        }
        List<Category> raw = names.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(store::getOrCreateCategory)
                .toList();
        return store.normalizeCategories(raw);
    }

    /**
     * Convierte una cadena separada por comas en franquicias normalizadas y sin
     * duplicados, reutilizando las ya existentes.
     */
    public List<Franchise> resolveFranchises(String csv) {
        if (csv == null || csv.isBlank()) {
            return new ArrayList<>();
        }
        return resolveFranchises(Arrays.asList(csv.split(",")));
    }

    /**
     * Convierte una lista de nombres en franquicias normalizadas y sin
     * duplicados, reutilizando las ya existentes sin distinguir mayúsculas.
     */
    public List<Franchise> resolveFranchises(List<String> names) {
        if (names == null || names.isEmpty()) {
            return new ArrayList<>();
        }
        List<Franchise> raw = names.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(store::getOrCreateFranchise)
                .toList();
        return store.normalizeFranchises(raw);
    }

    /**
     * Lista todas las categorías del catálogo (incluidas las creadas sin obras
     * aún asignadas), ordenadas alfabéticamente en español.
     */
    public List<String> listAllCategories() {
        List<String> sorted = new ArrayList<>();
        for (Category category : store.categoriesMap().values()) {
            if (category != null && category.getCategory() != null && !category.getCategory().isBlank()) {
                sorted.add(category.getCategory());
            }
        }
        sorted.sort(SPANISH_COLLATOR);
        return sorted;
    }

    /**
     * Lista todas las franquicias del catálogo (incluidas las creadas sin obras
     * aún asignadas), ordenadas alfabéticamente en español.
     */
    public List<String> listAllFranchises() {
        List<String> sorted = new ArrayList<>();
        for (Franchise franchise : store.franchisesMap().values()) {
            if (franchise != null && franchise.getFranchise() != null && !franchise.getFranchise().isBlank()) {
                sorted.add(franchise.getFranchise());
            }
        }
        sorted.sort(SPANISH_COLLATOR);
        return sorted;
    }

    /** Añade una categoría nueva (o devuelve la existente sin distinguir mayúsculas). */
    public Category addCategory(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("El nombre de la categoría es obligatorio.");
        }
        return store.getOrCreateCategory(name);
    }

    /** Añade una franquicia nueva (o devuelve la existente sin distinguir mayúsculas). */
    public Franchise addFranchise(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("El nombre de la franquicia es obligatorio.");
        }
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
     * plataformas de videojuegos) presentes en las obras del tipo indicado,
     * ordenados alfabéticamente en español.
     */
    public List<String> listPlatforms(ArtworkType type) {
        Set<String> names = new LinkedHashSet<>();
        for (Artwork artwork : store.artworks().values()) {
            if (type != null && artwork.getType() != type) {
                continue;
            }
            if (artwork instanceof AudioVisual audioVisual && audioVisual.getWhereToSee() != null) {
                for (WhereToSee service : audioVisual.getWhereToSee()) {
                    if (service != null && service.getWhereToSee() != null && !service.getWhereToSee().isBlank()) {
                        names.add(service.getWhereToSee());
                    }
                }
            } else if (artwork instanceof Videogame videogame && videogame.getPlatform() != null) {
                for (GamePlatform platform : videogame.getPlatform()) {
                    if (platform != null && platform.getGameplatform() != null && !platform.getGameplatform().isBlank()) {
                        names.add(platform.getGameplatform());
                    }
                }
            }
        }
        List<String> sorted = new ArrayList<>(names);
        sorted.sort(SPANISH_COLLATOR);
        return sorted;
    }

    /**
     * Lista todas las plataformas de streaming/visualización registradas,
     * ordenadas alfabéticamente en español.
     */
    public List<WhereToSee> listWhereToSee() {
        List<WhereToSee> list = new ArrayList<>(store.whereToSeeMap().values());
        list.sort((a, b) -> SPANISH_COLLATOR.compare(
                a.getWhereToSee() == null ? "" : a.getWhereToSee(),
                b.getWhereToSee() == null ? "" : b.getWhereToSee()));
        return list;
    }

    /**
     * Lista todas las plataformas de videojuegos registradas, ordenadas
     * alfabéticamente en español.
     */
    public List<GamePlatform> listGamePlatforms() {
        List<GamePlatform> list = new ArrayList<>(store.gamePlatformsMap().values());
        list.sort((a, b) -> SPANISH_COLLATOR.compare(
                a.getGameplatform() == null ? "" : a.getGameplatform(),
                b.getGameplatform() == null ? "" : b.getGameplatform()));
        return list;
    }

    /** Convierte una cadena separada por comas en servicios «Dónde ver» normalizados. */
    public List<WhereToSee> resolveWhereToSee(String csv) {
        if (csv == null || csv.isBlank()) {
            return new ArrayList<>();
        }
        return resolveWhereToSee(Arrays.asList(csv.split(",")));
    }

    /** Convierte una lista de nombres en servicios «Dónde ver» normalizados. */
    public List<WhereToSee> resolveWhereToSee(List<String> names) {
        if (names == null || names.isEmpty()) {
            return new ArrayList<>();
        }
        List<WhereToSee> raw = names.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(store::getOrCreateWhereToSee)
                .toList();
        return store.normalizeWhereToSee(raw);
    }

    /** Convierte una cadena separada por comas en plataformas de juego normalizadas. */
    public List<GamePlatform> resolveGamePlatforms(String csv) {
        if (csv == null || csv.isBlank()) {
            return new ArrayList<>();
        }
        return resolveGamePlatforms(Arrays.asList(csv.split(",")));
    }

    /** Convierte una lista de nombres en plataformas de juego normalizadas. */
    public List<GamePlatform> resolveGamePlatforms(List<String> names) {
        if (names == null || names.isEmpty()) {
            return new ArrayList<>();
        }
        List<GamePlatform> raw = names.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(store::getOrCreateGamePlatform)
                .toList();
        return store.normalizeGamePlatforms(raw);
    }

    /** Crea o actualiza la imagen asociada a un servicio de streaming. */
    public WhereToSee saveWhereToSee(String name, String imagePath) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("El nombre de la plataforma es obligatorio.");
        }
        return store.saveWhereToSee(name, imagePath);
    }

    /** Crea o actualiza la imagen asociada a una plataforma de videojuegos. */
    public GamePlatform saveGamePlatform(String name, String imagePath) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("El nombre de la plataforma es obligatorio.");
        }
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

    private boolean matchesMode(int artworkId, boolean pendingOnly) {
        boolean hasAny = false;
        boolean hasPending = false;
        boolean hasHistory = false;

        for (ReviewRecord record : store.records().values()) {
            if (record.artworkId() != artworkId) {
                continue;
            }
            hasAny = true;
            if (record.state() == ReviewState.PENDING || record.state() == ReviewState.WATCHING) {
                hasPending = true;
            } else {
                hasHistory = true;
            }
        }

        if (pendingOnly) {
            return hasPending;
        }
        // Historial incluye obras terminadas o recién creadas sin registros.
        return hasHistory || !hasAny;
    }

    private boolean matchesTime(int artworkId, Integer year, Integer month, boolean pendingOnly) {
        if (year == null && month == null) {
            return true;
        }
        for (ReviewRecord record : store.records().values()) {
            if (record.artworkId() != artworkId) {
                continue;
            }
            boolean relevant = pendingOnly
                    ? (record.state() == ReviewState.PENDING || record.state() == ReviewState.WATCHING)
                    : record.state() == ReviewState.DONE;
            if (!relevant) {
                continue;
            }
            if (dateMatches(record.endDate(), year, month) || dateMatches(record.beginDate(), year, month)) {
                return true;
            }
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
            // Los registros sin fecha van siempre al final.
            return hasA ? -1 : 1;
        }
        if (hasA) {
            for (int i = 0; i < 3; i++) {
                int cmp = newestFirst
                        ? Integer.compare(dateB[i], dateA[i])
                        : Integer.compare(dateA[i], dateB[i]);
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
        int year = Integer.parseInt(matcher.group(1));
        int month = matcher.group(2) != null ? Integer.parseInt(matcher.group(2)) : 0;
        int day = matcher.group(3) != null ? Integer.parseInt(matcher.group(3)) : 0;
        return new int[] { year, month, day };
    }

    private boolean dateMatches(String rawDate, Integer year, Integer month) {
        if (rawDate == null || rawDate.isBlank()) {
            return false;
        }
        Matcher matcher = YEAR_PATTERN.matcher(rawDate.trim());
        if (!matcher.matches()) {
            return false;
        }
        int dateYear = Integer.parseInt(matcher.group(1));
        if (year != null && dateYear != year) {
            return false;
        }
        if (month != null) {
            String monthGroup = matcher.group(2);
            if (monthGroup == null) {
                return false;
            }
            int dateMonth = Integer.parseInt(monthGroup);
            if (dateMonth != month) {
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
        if (!matcher.matches()) {
            return Optional.empty();
        }
        return Optional.of(Integer.parseInt(matcher.group(1)));
    }

    private boolean hasCategory(Artwork artwork, String normalizedCategory) {
        if (artwork.getCategories() == null) {
            return false;
        }
        for (Category category : artwork.getCategories()) {
            if (category != null && InMemoryStore.normalizeKey(category.getCategory()).equals(normalizedCategory)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasFranchise(Artwork artwork, String normalizedFranchise) {
        if (artwork.getFranchises() == null) {
            return false;
        }
        for (Franchise franchise : artwork.getFranchises()) {
            if (franchise != null && InMemoryStore.normalizeKey(franchise.getFranchise()).equals(normalizedFranchise)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasPlatform(Artwork artwork, String normalizedPlatform) {
        if (artwork instanceof AudioVisual audioVisual && audioVisual.getWhereToSee() != null) {
            for (WhereToSee service : audioVisual.getWhereToSee()) {
                if (service != null && InMemoryStore.normalizeKey(service.getWhereToSee()).equals(normalizedPlatform)) {
                    return true;
                }
            }
        } else if (artwork instanceof Videogame videogame && videogame.getPlatform() != null) {
            for (GamePlatform platform : videogame.getPlatform()) {
                if (platform != null && InMemoryStore.normalizeKey(platform.getGameplatform()).equals(normalizedPlatform)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean isAllFilter(String value) {
        if (value == null || value.isBlank()) {
            return true;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        return normalized.startsWith("todas ");
    }
}
