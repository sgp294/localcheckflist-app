package com.checkflist.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.checkflist.model.ArtworkType;
import com.checkflist.model.Book;
import com.checkflist.model.Film;
import com.checkflist.model.Serie;
import com.checkflist.model.Videogame;
import com.checkflist.ui.FeatureVisibilityConfig.Feature;

/**
 * Unit tests for {@link FeatureVisibilityConfig} and its integration with
 * {@link Formats#formatArtworkDetails(com.checkflist.model.Artwork, FeatureVisibilityConfig)}.
 */
class FeatureVisibilityConfigTest {

    @Test
    void allEnabledDefaultsAndSingleFeatureToggle() {
        FeatureVisibilityConfig all = FeatureVisibilityConfig.allEnabled();
        assertTrue(all.isAllEnabled());
        assertTrue(all.hasAnyArtworkRelation());
        assertEquals(13, Feature.values().length);

        for (Feature feature : Feature.values()) {
            assertTrue(all.isEnabled(feature));
            FeatureVisibilityConfig toggled = all.with(feature, false);
            assertFalse(toggled.isEnabled(feature));
            assertFalse(toggled.isAllEnabled());
            for (Feature other : Feature.values()) {
                if (other != feature) {
                    assertTrue(toggled.isEnabled(other));
                }
            }
        }
    }

    @Test
    void partLabelAndArtworkRelationHelpers() {
        FeatureVisibilityConfig config = FeatureVisibilityConfig.allEnabled()
                .with(Feature.REVIEW_SERIE_SEASONS, false)
                .with(Feature.CATEGORIES, false);

        assertFalse(config.showPartLabelFor(ArtworkType.SERIE));
        assertTrue(config.showPartLabelFor(ArtworkType.VIDEOGAME));
        assertFalse(config.showPartLabelFor(ArtworkType.FILM));
        assertFalse(config.showPartLabelFor(ArtworkType.BOOK));
        assertFalse(config.showPartLabelFor(null));

        assertTrue(config.hasAnyArtworkRelation());
        FeatureVisibilityConfig noRelations = config.with(Feature.FRANCHISES, false);
        assertFalse(noRelations.hasAnyArtworkRelation());
    }

    @Test
    void formatArtworkDetailsRespectsFeatureToggles() {
        Film film = new Film(1, "Arrival", null, List.of(), List.of(), 116f);
        Serie serie = new Serie(2, "Severance", null, List.of(), List.of(), 50f, 2, 19);
        Videogame game = new Videogame(3, "Hades", null, List.of(), List.of(), 25f);
        Book book = new Book(4, "Dune", null, List.of(), List.of(), 688, 48);

        FeatureVisibilityConfig all = FeatureVisibilityConfig.allEnabled();
        assertEquals("116 min", Formats.formatArtworkDetails(film, all));
        assertEquals("50 min · 2 temporadas · 19 episodios", Formats.formatArtworkDetails(serie, all));
        assertEquals("25 h", Formats.formatArtworkDetails(game, all));
        assertEquals("688 páginas · 48 capítulos", Formats.formatArtworkDetails(book, all));

        FeatureVisibilityConfig noFilmDur = all.with(Feature.FILM_DURATION, false);
        assertEquals("", Formats.formatArtworkDetails(film, noFilmDur));
        assertEquals("2 temporadas · 19 episodios", Formats.formatArtworkDetails(serie, noFilmDur));

        FeatureVisibilityConfig noSeasons = all.with(Feature.SERIE_SEASONS_EPISODES, false);
        assertEquals("50 min", Formats.formatArtworkDetails(serie, noSeasons));

        FeatureVisibilityConfig noGameDur = all.with(Feature.VIDEOGAME_DURATION, false);
        assertEquals("", Formats.formatArtworkDetails(game, noGameDur));

        FeatureVisibilityConfig onlyPages = all.with(Feature.BOOK_CHAPTERS, false);
        assertEquals("688 páginas", Formats.formatArtworkDetails(book, onlyPages));

        FeatureVisibilityConfig onlyChapters = all.with(Feature.BOOK_PAGES, false);
        assertEquals("48 capítulos", Formats.formatArtworkDetails(book, onlyChapters));

        FeatureVisibilityConfig noBookMeta = onlyPages.with(Feature.BOOK_PAGES, false);
        assertEquals("", Formats.formatArtworkDetails(book, noBookMeta));
    }
}
