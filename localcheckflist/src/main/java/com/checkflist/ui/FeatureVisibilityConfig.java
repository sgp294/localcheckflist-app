package com.checkflist.ui;

import java.util.Objects;

import com.checkflist.model.ArtworkType;

/**
 * Non-destructive visibility configuration for the 13 optional UI features
 * controlled from Settings → «Funciones». Disabling a feature only hides it
 * from cards, details, forms, filters, and Catalog without deleting data.
 */
public record FeatureVisibilityConfig(
        boolean showCategories,
        boolean showFranchises,
        boolean showFilmDuration,
        boolean showVideogameDuration,
        boolean showSerieSeasonsEpisodes,
        boolean showBookPages,
        boolean showBookChapters,
        boolean showReviewPlatform,
        boolean showReviewSerieSeasons,
        boolean showReviewGameDlc,
        boolean showReviewRating,
        boolean showReviewNotes,
        boolean showReviewDates) {

    /** Descriptor for each configurable optional feature and its preference key. */
    public enum Feature {
        CATEGORIES(
                "feat_show_categories",
                "Categorías",
                "Oculta las categorías en tarjetas, detalle, formularios, filtros y catálogo",
                true),
        FRANCHISES(
                "feat_show_franchises",
                "Franquicias",
                "Oculta las franquicias en tarjetas, detalle, formularios, filtros y catálogo",
                true),
        FILM_DURATION(
                "feat_show_film_duration",
                "Duración de películas y series",
                "Campo de minutos en películas y series",
                true),
        SERIE_SEASONS_EPISODES(
                "feat_show_serie_seasons_episodes",
                "Temporadas y episodios (series)",
                "Número total de temporadas y episodios de cada serie",
                true),
        VIDEOGAME_DURATION(
                "feat_show_videogame_duration",
                "Horas de videojuegos",
                "Duración estimada o jugada en horas",
                true),
        BOOK_PAGES(
                "feat_show_book_pages",
                "Número de páginas (libros)",
                "Cantidad total de páginas del libro",
                true),
        BOOK_CHAPTERS(
                "feat_show_book_chapters",
                "Número de capítulos (libros)",
                "Cantidad total de capítulos del libro",
                true),
        REVIEW_PLATFORM(
                "feat_show_review_platform",
                "Dónde la vi / jugué / leí",
                "Oculta plataforma, streaming, formato de libro y sus secciones en filtros y catálogo",
                false),
        REVIEW_SERIE_SEASONS(
                "feat_show_review_serie_seasons",
                "Temporadas vistas (series)",
                "Etiqueta de temporadas vistas en cada registro de serie",
                false),
        REVIEW_GAME_DLC(
                "feat_show_review_game_dlc",
                "DLCs, expansiones y modpacks",
                "Etiqueta de expansión o DLC en cada registro de videojuego",
                false),
        REVIEW_RATING(
                "feat_show_review_rating",
                "Valoración (1–10)",
                "Oculta estrellas, filtro de valoración y orden «Mejor nota»",
                false),
        REVIEW_NOTES(
                "feat_show_review_notes",
                "Opinión / reseña personal",
                "Notas en curso y reseña privada en los registros",
                false),
        REVIEW_DATES(
                "feat_show_review_dates",
                "Fechas de inicio y fin",
                "Oculta fechas en tarjetas/registros y filtros de año y mes",
                false);

        private final String prefKey;
        private final String label;
        private final String description;
        private final boolean artworkFeature;

        Feature(String prefKey, String label, String description, boolean artworkFeature) {
            this.prefKey = prefKey;
            this.label = label;
            this.description = description;
            this.artworkFeature = artworkFeature;
        }

        /** Preference key persisted via {@link AppPreferences}. */
        public String prefKey() {
            return prefKey;
        }

        /** Spanish title displayed in Settings → «Funciones». */
        public String label() {
            return label;
        }

        /** Spanish subtitle describing what gets hidden. */
        public String description() {
            return description;
        }

        /** {@code true} for artwork-level features, {@code false} for review-level features. */
        public boolean isArtworkFeature() {
            return artworkFeature;
        }
    }

    private static final FeatureVisibilityConfig ALL_ENABLED = new FeatureVisibilityConfig(
            true, true, true, true, true, true, true,
            true, true, true, true, true, true);

    /** Returns a configuration with every optional feature enabled. */
    public static FeatureVisibilityConfig allEnabled() {
        return ALL_ENABLED;
    }

    /** Returns whether {@code feature} is enabled in this configuration. */
    public boolean isEnabled(Feature feature) {
        Objects.requireNonNull(feature, "Feature is required");
        return switch (feature) {
            case CATEGORIES -> showCategories;
            case FRANCHISES -> showFranchises;
            case FILM_DURATION -> showFilmDuration;
            case VIDEOGAME_DURATION -> showVideogameDuration;
            case SERIE_SEASONS_EPISODES -> showSerieSeasonsEpisodes;
            case BOOK_PAGES -> showBookPages;
            case BOOK_CHAPTERS -> showBookChapters;
            case REVIEW_PLATFORM -> showReviewPlatform;
            case REVIEW_SERIE_SEASONS -> showReviewSerieSeasons;
            case REVIEW_GAME_DLC -> showReviewGameDlc;
            case REVIEW_RATING -> showReviewRating;
            case REVIEW_NOTES -> showReviewNotes;
            case REVIEW_DATES -> showReviewDates;
        };
    }

    /** Returns a copy of this configuration with {@code feature} set to {@code enabled}. */
    public FeatureVisibilityConfig with(Feature feature, boolean enabled) {
        Objects.requireNonNull(feature, "Feature is required");
        return switch (feature) {
            case CATEGORIES -> new FeatureVisibilityConfig(
                    enabled, showFranchises, showFilmDuration, showVideogameDuration,
                    showSerieSeasonsEpisodes, showBookPages, showBookChapters,
                    showReviewPlatform, showReviewSerieSeasons, showReviewGameDlc,
                    showReviewRating, showReviewNotes, showReviewDates);
            case FRANCHISES -> new FeatureVisibilityConfig(
                    showCategories, enabled, showFilmDuration, showVideogameDuration,
                    showSerieSeasonsEpisodes, showBookPages, showBookChapters,
                    showReviewPlatform, showReviewSerieSeasons, showReviewGameDlc,
                    showReviewRating, showReviewNotes, showReviewDates);
            case FILM_DURATION -> new FeatureVisibilityConfig(
                    showCategories, showFranchises, enabled, showVideogameDuration,
                    showSerieSeasonsEpisodes, showBookPages, showBookChapters,
                    showReviewPlatform, showReviewSerieSeasons, showReviewGameDlc,
                    showReviewRating, showReviewNotes, showReviewDates);
            case VIDEOGAME_DURATION -> new FeatureVisibilityConfig(
                    showCategories, showFranchises, showFilmDuration, enabled,
                    showSerieSeasonsEpisodes, showBookPages, showBookChapters,
                    showReviewPlatform, showReviewSerieSeasons, showReviewGameDlc,
                    showReviewRating, showReviewNotes, showReviewDates);
            case SERIE_SEASONS_EPISODES -> new FeatureVisibilityConfig(
                    showCategories, showFranchises, showFilmDuration, showVideogameDuration,
                    enabled, showBookPages, showBookChapters,
                    showReviewPlatform, showReviewSerieSeasons, showReviewGameDlc,
                    showReviewRating, showReviewNotes, showReviewDates);
            case BOOK_PAGES -> new FeatureVisibilityConfig(
                    showCategories, showFranchises, showFilmDuration, showVideogameDuration,
                    showSerieSeasonsEpisodes, enabled, showBookChapters,
                    showReviewPlatform, showReviewSerieSeasons, showReviewGameDlc,
                    showReviewRating, showReviewNotes, showReviewDates);
            case BOOK_CHAPTERS -> new FeatureVisibilityConfig(
                    showCategories, showFranchises, showFilmDuration, showVideogameDuration,
                    showSerieSeasonsEpisodes, showBookPages, enabled,
                    showReviewPlatform, showReviewSerieSeasons, showReviewGameDlc,
                    showReviewRating, showReviewNotes, showReviewDates);
            case REVIEW_PLATFORM -> new FeatureVisibilityConfig(
                    showCategories, showFranchises, showFilmDuration, showVideogameDuration,
                    showSerieSeasonsEpisodes, showBookPages, showBookChapters,
                    enabled, showReviewSerieSeasons, showReviewGameDlc,
                    showReviewRating, showReviewNotes, showReviewDates);
            case REVIEW_SERIE_SEASONS -> new FeatureVisibilityConfig(
                    showCategories, showFranchises, showFilmDuration, showVideogameDuration,
                    showSerieSeasonsEpisodes, showBookPages, showBookChapters,
                    showReviewPlatform, enabled, showReviewGameDlc,
                    showReviewRating, showReviewNotes, showReviewDates);
            case REVIEW_GAME_DLC -> new FeatureVisibilityConfig(
                    showCategories, showFranchises, showFilmDuration, showVideogameDuration,
                    showSerieSeasonsEpisodes, showBookPages, showBookChapters,
                    showReviewPlatform, showReviewSerieSeasons, enabled,
                    showReviewRating, showReviewNotes, showReviewDates);
            case REVIEW_RATING -> new FeatureVisibilityConfig(
                    showCategories, showFranchises, showFilmDuration, showVideogameDuration,
                    showSerieSeasonsEpisodes, showBookPages, showBookChapters,
                    showReviewPlatform, showReviewSerieSeasons, showReviewGameDlc,
                    enabled, showReviewNotes, showReviewDates);
            case REVIEW_NOTES -> new FeatureVisibilityConfig(
                    showCategories, showFranchises, showFilmDuration, showVideogameDuration,
                    showSerieSeasonsEpisodes, showBookPages, showBookChapters,
                    showReviewPlatform, showReviewSerieSeasons, showReviewGameDlc,
                    showReviewRating, enabled, showReviewDates);
            case REVIEW_DATES -> new FeatureVisibilityConfig(
                    showCategories, showFranchises, showFilmDuration, showVideogameDuration,
                    showSerieSeasonsEpisodes, showBookPages, showBookChapters,
                    showReviewPlatform, showReviewSerieSeasons, showReviewGameDlc,
                    showReviewRating, showReviewNotes, enabled);
        };
    }

    /** Returns {@code true} when every optional feature is enabled. */
    public boolean isAllEnabled() {
        return equals(ALL_ENABLED);
    }

    /** Returns whether the {@code part_label} tag should be visible for {@code type}. */
    public boolean showPartLabelFor(ArtworkType type) {
        if (type == null) {
            return false;
        }
        return switch (type) {
            case SERIE -> showReviewSerieSeasons;
            case VIDEOGAME -> showReviewGameDlc;
            case FILM, BOOK -> false;
        };
    }

    /** Returns {@code true} if at least one artwork relation section (Categories or Franchises) is visible. */
    public boolean hasAnyArtworkRelation() {
        return showCategories || showFranchises;
    }
}
