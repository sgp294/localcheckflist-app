package com.checkflist.service;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import com.checkflist.model.Artwork;
import com.checkflist.model.ArtworkType;
import com.checkflist.model.Category;
import com.checkflist.model.Franchise;
import com.checkflist.model.ReviewState;

/**
 * Servicio provisional en memoria para consultar, filtrar, guardar y borrar
 * obras junto con sus categorías y franquicias.
 */
public class ArtworkService {

    private static final Collator SPANISH_COLLATOR = Collator.getInstance(Locale.forLanguageTag("es"));

    static {
        SPANISH_COLLATOR.setStrength(Collator.PRIMARY);
    }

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

        if (artwork.getArtworkId() == null) {
            artwork.setArtworkId(store.nextArtworkId());
        }
        store.artworks().put(artwork.getArtworkId(), artwork);
        return artwork;
    }

    /**
     * Borra una obra y todos sus registros asociados.
     *
     * @param artworkId identificador de la obra
     */
    public void delete(int artworkId) {
        store.artworks().remove(artworkId);
        store.records().values().removeIf(r -> r.artworkId() == artworkId);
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

    private boolean matchesMode(int artworkId, boolean pendingOnly) {
        boolean hasAny = false;
        boolean hasPending = false;
        boolean hasHistory = false;

        for (ReviewRecord record : store.records().values()) {
            if (record.artworkId() != artworkId) {
                continue;
            }
            hasAny = true;
            if (record.state() == ReviewState.PENDING) {
                hasPending = true;
            } else {
                hasHistory = true;
            }
        }

        if (pendingOnly) {
            return hasPending;
        }
        // Historial incluye obras terminadas, en curso o recién creadas sin registros.
        return hasHistory || !hasAny;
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

    private boolean isAllFilter(String value) {
        if (value == null || value.isBlank()) {
            return true;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        return normalized.startsWith("todas ");
    }
}
