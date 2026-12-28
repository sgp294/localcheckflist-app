package com.checkflist.ui;

import java.text.Collator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import com.checkflist.model.Artwork;
import com.checkflist.model.ArtworkType;
import com.checkflist.model.BookFormat;
import com.checkflist.model.ReviewState;
import com.checkflist.service.ArtworkService;
import com.checkflist.service.ArtworkSortOption;
import com.checkflist.service.AvailableFilterOptions;
import com.checkflist.service.CatalogEntry;
import com.checkflist.service.PersistenceException;
import com.checkflist.service.RatingFilter;
import com.checkflist.service.ReviewService;
import com.checkflist.ui.AppPreferences.HistoryGrouping;
import com.checkflist.ui.MainView.ActiveFilterChip;
import com.checkflist.ui.MainView.SectionData;

import javafx.animation.PauseTransition;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Tab;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.util.Duration;

/**
 * Controller for {@link MainView}.
 *
 * <p>Manages tabs, settings view, live search, the slide-over filter drawer,
 * and the stack of embedded subviews (detail view, record form, and artwork
 * form).</p>
 */
public class MainController {

    /** Default option for the category filter. */
    public static final String ALL_CATEGORIES = "Todas las categorías";

    /** Default option for the franchise filter. */
    public static final String ALL_FRANCHISES = "Todas las franquicias";

    /** Default option for the platform or streaming service filter. */
    public static final String ALL_PLATFORMS = "Todas las plataformas";

    /** Default option for the year filter. */
    public static final String ALL_YEARS = "Todos los años";

    private static final Collator SPANISH_COLLATOR = Collator.getInstance(Locale.forLanguageTag("es"));

    static {
        SPANISH_COLLATOR.setStrength(Collator.PRIMARY);
    }

    private final MainView view;
    private final ArtworkService artworkService;
    private final ReviewService reviewService;
    private final CatalogView catalogView;
    private boolean updatingFilters;
    private boolean inProgressSectionCollapsed;
    private boolean pendingSectionCollapsed = AppPreferences.isCollapsePendingDefault();
    private final Map<String, Boolean> historySectionCollapseOverrides = new HashMap<>();
    private final PauseTransition searchDebounce = new PauseTransition(Duration.millis(150));

    /**
     * Creates the controller and wires event handlers for the main view.
     */
    public MainController(MainView view, ArtworkService artworkService, ReviewService reviewService) {
        this.view = view;
        this.artworkService = artworkService;
        this.reviewService = reviewService;
        this.searchDebounce.setOnFinished(event -> reload());
        this.catalogView = new CatalogView(artworkService);
        this.catalogView.setOnBack(() -> view.getCatalogButton().setSelected(false));
        this.catalogView.setOnCreateArtwork(this::openNewArtworkFromCatalog);
        this.catalogView.setOnEditArtwork(this::openEditArtworkFromCatalog);
        this.catalogView.setOnOpenArtwork(this::openArtworkDetailFromCatalog);
        view.setCatalogView(this.catalogView);
        reloadFilterOptions();
        bindEvents();
        reload();
    }

    /**
     * Installs global keyboard shortcuts for the main window: {@code Ctrl+N}
     * (new record), {@code Ctrl+F} (focus search), and {@code Esc} (close
     * filter drawer, active lightbox, embedded search, subview, or settings).
     */
    public void installShortcuts(Scene scene) {
        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                if (view.isFilterDrawerOpen()) {
                    event.consume();
                    view.closeFilterDrawer();
                } else if (view.getCurrentSubView() instanceof DetailView detail
                        && detail.isCoverLightboxOpen()) {
                    event.consume();
                    detail.closeCoverLightbox();
                } else if (view.getCurrentSubView() instanceof ArtworkFormView form
                        && form.isCoverLightboxOpen()) {
                    event.consume();
                    form.closeCoverLightbox();
                } else if (view.getCurrentSubView() instanceof ArtworkFormView form
                        && form.isWebSearchOpen()) {
                    event.consume();
                    form.closeWebSearch();
                } else if (view.hasOpenSubViews()) {
                    event.consume();
                    view.popSubView();
                } else if (view.getSettingsButton().isSelected()) {
                    event.consume();
                    view.getSettingsButton().setSelected(false);
                } else if (view.getCatalogButton().isSelected()) {
                    event.consume();
                    view.getCatalogButton().setSelected(false);
                }
                return;
            }

            boolean modifier = (event.isControlDown() || event.isShortcutDown())
                    && !event.isAltDown()
                    && !event.isShiftDown();
            if (!modifier) {
                return;
            }
            if (event.getCode() == KeyCode.N) {
                event.consume();
                onNewRecordClicked();
            } else if (event.getCode() == KeyCode.F) {
                event.consume();
                if (!view.clearSubViews() && view.hasOpenSubViews()) {
                    return;
                }
                if (view.getSettingsButton().isSelected()) {
                    view.getSettingsButton().setSelected(false);
                }
                if (view.getCatalogButton().isSelected()) {
                    view.getCatalogButton().setSelected(false);
                }
                reloadFilterOptions();
                reload();
                view.getSearchField().requestFocus();
                view.getSearchField().selectAll();
            }
        });
    }

    private void bindEvents() {
        view.getCatalogButton().selectedProperty().addListener((obs, previous, active) -> {
            if (active && !view.canCloseSubViews()) {
                view.getCatalogButton().setSelected(false);
                return;
            }
            if (active && view.getSettingsButton().isSelected()) {
                view.getSettingsButton().setSelected(false);
            }
            view.showCatalog(active);
            if (!active && !view.getSettingsButton().isSelected()) {
                reloadFilterOptions();
                reload();
            }
        });

        view.getSettingsButton().selectedProperty().addListener((obs, previous, active) -> {
            if (active && !view.canCloseSubViews()) {
                view.getSettingsButton().setSelected(false);
                return;
            }
            if (active && view.getCatalogButton().isSelected()) {
                view.getCatalogButton().setSelected(false);
            }
            view.showSettings(active);
            if (!active && !view.getCatalogButton().isSelected()) {
                reloadFilterOptions();
                reload();
            }
        });

        // Return to the list when clicking any tab (including the already selected one).
        view.getTabs().addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            if (isClickInsideTab(event.getTarget())) {
                if (view.hasOpenSubViews()) {
                    if (view.clearSubViews()) {
                        reloadFilterOptions();
                        reload();
                    }
                } else if (view.getSettingsButton().isSelected()) {
                    view.getSettingsButton().setSelected(false);
                } else if (view.getCatalogButton().isSelected()) {
                    view.getCatalogButton().setSelected(false);
                }
            }
        });

        view.getModeSelector().setOnChange(() -> {
            reloadFilterOptions();
            reload();
        });

        view.getTabs().getSelectionModel().selectedItemProperty()
            .addListener((obs, previous, next) -> {
                if (view.hasOpenSubViews()) {
                    view.clearSubViews();
                }
                if (view.getSettingsButton().isSelected()) {
                    view.getSettingsButton().setSelected(false);
                }
                if (view.getCatalogButton().isSelected()) {
                    view.getCatalogButton().setSelected(false);
                }
                reloadFilterOptions();
                reload();
            });

        view.getSearchField().textProperty()
            .addListener((obs, previous, next) -> searchDebounce.playFromStart());

        view.getFiltersButton().setOnAction(event -> {
            if (view.isFilterDrawerOpen()) {
                view.closeFilterDrawer();
            } else {
                view.openFilterDrawer();
            }
        });

        view.getClearFiltersButton().setOnAction(event -> clearDrawerFilters());

        view.getSortFilter().valueProperty()
            .addListener((obs, previous, next) -> {
                if (!updatingFilters) {
                    reload();
                }
            });

        view.getRatingFilter().valueProperty()
            .addListener((obs, previous, next) -> {
                if (!updatingFilters) {
                    reload();
                }
            });

        view.getBookFormatFilter().valueProperty()
            .addListener((obs, previous, next) -> {
                if (!updatingFilters) {
                    reload();
                }
            });

        view.getCategoryFilter().valueProperty()
            .addListener((obs, previous, next) -> {
                if (!updatingFilters) {
                    reload();
                }
            });

        view.getFranchiseFilter().valueProperty()
            .addListener((obs, previous, next) -> {
                if (!updatingFilters) {
                    reload();
                }
            });

        view.getPlatformFilter().valueProperty()
            .addListener((obs, previous, next) -> {
                if (!updatingFilters) {
                    reload();
                }
            });

        view.getYearFilter().valueProperty()
            .addListener((obs, previous, next) -> {
                if (!updatingFilters) {
                    reload();
                }
            });

        view.getMonthFilter().valueProperty()
            .addListener((obs, previous, next) -> {
                if (!updatingFilters) {
                    reload();
                }
            });

        view.getSettingsView().setOnBack(() -> view.getSettingsButton().setSelected(false));
        view.getSettingsView().setOnHistoryOrderChanged(this::reload);
        view.getSettingsView().setOnHistoryGroupingChanged(() -> {
            historySectionCollapseOverrides.clear();
            reload();
        });
        view.getSettingsView().setOnTabDisplayModeChanged(
                () -> view.applyTabDisplayMode(AppPreferences.getTypeTabDisplayMode()));
        view.getSettingsView().setOnFeatureVisibilityChanged(() -> {
            resetHiddenDrawerFilters();
            catalogView.applyFeatureVisibility();
            reloadFilterOptions();
            reload();
        });
        view.getSettingsView().setOnDataRestored(() -> {
            UiUtils.clearImageCache();
            reloadFilterOptions();
            reload();
        });

        view.getNewRecordButton().setOnAction(event -> onNewRecordClicked());
    }

    private boolean isClickInsideTab(Object target) {
        if (!(target instanceof Node node)) {
            return false;
        }
        Node current = node;
        while (current != null && current != view.getTabs()) {
            if (current.getStyleClass().contains("tab")) {
                return true;
            }
            current = current.getParent();
        }
        return false;
    }

    private void clearDrawerFilters() {
        updatingFilters = true;
        try {
            view.getSortFilter().setValue(ArtworkSortOption.DEFAULT);
            view.getRatingFilter().setValue(RatingFilter.ANY);
            view.getCategoryFilter().setValue(ALL_CATEGORIES);
            view.getFranchiseFilter().setValue(ALL_FRANCHISES);
            view.getPlatformFilter().setValue(ALL_PLATFORMS);
            view.getBookFormatFilter().setValue(null);
            view.getYearFilter().setValue(ALL_YEARS);
            view.getMonthFilter().setValue(null);
        } finally {
            updatingFilters = false;
        }
        reloadFilterOptions();
        reload();
    }

    private void resetHiddenDrawerFilters() {
        FeatureVisibilityConfig features = AppPreferences.getFeatureVisibility();
        updatingFilters = true;
        try {
            if (!features.showCategories()) {
                view.getCategoryFilter().setValue(ALL_CATEGORIES);
            }
            if (!features.showFranchises()) {
                view.getFranchiseFilter().setValue(ALL_FRANCHISES);
            }
            if (!features.showReviewPlatform()) {
                view.getPlatformFilter().setValue(ALL_PLATFORMS);
                view.getBookFormatFilter().setValue(null);
            }
            if (!features.showReviewRating()) {
                view.getRatingFilter().setValue(RatingFilter.ANY);
                if (view.getSortFilter().getValue() == ArtworkSortOption.RATING_DESC) {
                    view.getSortFilter().setValue(ArtworkSortOption.DEFAULT);
                }
            }
            if (!features.showReviewDates()) {
                view.getYearFilter().setValue(ALL_YEARS);
                view.getMonthFilter().setValue(null);
            }
        } finally {
            updatingFilters = false;
        }
    }

    private void reloadFilterOptions() {
        updatingFilters = true;
        try {
            ArtworkType type = getActiveType();
            boolean pendingMode = view.isPendingMode();
            FeatureVisibilityConfig features = AppPreferences.getFeatureVisibility();
            view.configureFiltersForContext(type, pendingMode, features);

            String selectedCategory = view.getCategoryFilter().getValue();
            String selectedFranchise = view.getFranchiseFilter().getValue();
            String selectedPlatform = type == ArtworkType.BOOK ? null : view.getPlatformFilter().getValue();
            BookFormat selectedBookFormat = type == ArtworkType.BOOK ? view.getBookFormatFilter().getValue() : null;
            Integer selectedYear = parseSelectedYear();

            try {
                AvailableFilterOptions options = artworkService.getAvailableFilterOptions(
                        type,
                        pendingMode,
                        selectedCategory,
                        selectedFranchise,
                        selectedPlatform,
                        selectedBookFormat,
                        selectedYear);

                reloadCombo(view.getCategoryFilter(), ALL_CATEGORIES, options.categories());
                reloadCombo(view.getFranchiseFilter(), ALL_FRANCHISES, options.franchises());

                List<String> platforms = switch (type == null ? ArtworkType.FILM : type) {
                    case BOOK -> List.of();
                    case VIDEOGAME -> options.gamePlatforms();
                    case FILM, SERIE -> type == null
                            ? mergePlatformLists(options.whereToSee(), options.gamePlatforms())
                            : options.whereToSee();
                };
                reloadCombo(view.getPlatformFilter(), ALL_PLATFORMS, platforms);

                reloadBookFormatCombo(options.bookFormats());

                List<String> years = options.years().stream().map(String::valueOf).toList();
                reloadCombo(view.getYearFilter(), ALL_YEARS, years);
            } catch (PersistenceException ex) {
                reloadCombo(view.getCategoryFilter(), ALL_CATEGORIES, List.of());
                reloadCombo(view.getFranchiseFilter(), ALL_FRANCHISES, List.of());
                reloadCombo(view.getPlatformFilter(), ALL_PLATFORMS, List.of());
                reloadBookFormatCombo(List.of());
                reloadCombo(view.getYearFilter(), ALL_YEARS, List.of());
            }
        } finally {
            updatingFilters = false;
        }
    }

    private List<String> mergePlatformLists(List<String> a, List<String> b) {
        Map<String, String> merged = new LinkedHashMap<>();
        for (String name : a) {
            merged.putIfAbsent(UiUtils.normalizeKey(name), name);
        }
        for (String name : b) {
            merged.putIfAbsent(UiUtils.normalizeKey(name), name);
        }
        List<String> sorted = new ArrayList<>(merged.values());
        sorted.sort(SPANISH_COLLATOR);
        return sorted;
    }

    private void reloadBookFormatCombo(List<BookFormat> availableFormats) {
        BookFormat previous = view.getBookFormatFilter().getValue();
        List<BookFormat> items = new ArrayList<>(availableFormats.size() + 1);
        items.add(null);
        items.addAll(availableFormats);
        view.getBookFormatFilter().getItems().setAll(items);
        view.getBookFormatFilter().setValue(previous != null && items.contains(previous) ? previous : null);
    }

    private void reloadCombo(ComboBox<String> combo, String allOption, List<String> options) {
        String previous = combo.getValue();
        List<String> all = new ArrayList<>(options.size() + 1);
        all.add(allOption);
        all.addAll(options);
        combo.getItems().setAll(all);
        combo.setValue(previous != null && all.contains(previous) ? previous : allOption);
    }

    /** Re-queries the service with active filters and refreshes the card grid. */
    public void reload() {
        ArtworkType type = getActiveType();
        boolean pendingMode = view.isPendingMode();
        FeatureVisibilityConfig features = AppPreferences.getFeatureVisibility();
        String searchText = view.getSearchField().getText();
        String category = features.showCategories() ? view.getCategoryFilter().getValue() : ALL_CATEGORIES;
        String franchise = features.showFranchises() ? view.getFranchiseFilter().getValue() : ALL_FRANCHISES;
        String platform = (!features.showReviewPlatform() || type == ArtworkType.BOOK)
                ? ALL_PLATFORMS
                : view.getPlatformFilter().getValue();
        BookFormat bookFormat = (!features.showReviewPlatform() || type != ArtworkType.BOOK)
                ? null
                : view.getBookFormatFilter().getValue();
        RatingFilter ratingFilter = (pendingMode || !features.showReviewRating())
                ? RatingFilter.ANY
                : Optional.ofNullable(view.getRatingFilter().getValue()).orElse(RatingFilter.ANY);
        ArtworkSortOption sortOption = Optional.ofNullable(view.getSortFilter().getValue())
                .orElse(ArtworkSortOption.DEFAULT);
        if ((pendingMode || !features.showReviewRating()) && sortOption == ArtworkSortOption.RATING_DESC) {
            sortOption = ArtworkSortOption.DEFAULT;
        }
        Integer year = features.showReviewDates() ? parseSelectedYear() : null;
        Integer month = features.showReviewDates() ? view.getMonthFilter().getValue() : null;

        List<ActiveFilterChip> activeChips = buildActiveFilterChips(
                category, franchise, platform, bookFormat, ratingFilter, year, month, sortOption, pendingMode);
        view.updateFilterIndicator(activeChips.size());
        view.updateActiveFilterChips(activeChips, this::clearDrawerFilters);

        List<CatalogEntry> entries;
        try {
            entries = artworkService.listEntries(
                    type,
                    searchText,
                    category,
                    franchise,
                    platform,
                    bookFormat,
                    ratingFilter,
                    year,
                    month,
                    pendingMode,
                    AppPreferences.isHistoryNewestFirst(),
                    sortOption);
        } catch (PersistenceException ex) {
            view.showEmptyState(
                    "Error al acceder a la base de datos",
                    "No se pudieron cargar los datos desde SQLite. Comprueba que el archivo de datos sea accesible.");
            return;
        }

        if (entries.isEmpty()) {
            showEmptyMessage(searchText, activeChips.size(), type, pendingMode);
            return;
        }

        boolean showType = type == null;
        boolean forceExpand = (searchText != null && !searchText.isBlank()) || !activeChips.isEmpty();

        if (pendingMode) {
            List<CatalogEntry> inProgressEntries = new ArrayList<>();
            List<CatalogEntry> pendingEntries = new ArrayList<>();
            for (CatalogEntry entry : entries) {
                if (entry.record().state() == ReviewState.WATCHING) {
                    inProgressEntries.add(entry);
                } else {
                    pendingEntries.add(entry);
                }
            }
            List<SectionData> sections = List.of(
                    new SectionData(
                            "WATCHING",
                            "En curso",
                            inProgressEntries.size(),
                            i -> createCard(inProgressEntries.get(i), true, showType, features),
                            !forceExpand && inProgressSectionCollapsed,
                            true,
                            collapsed -> inProgressSectionCollapsed = collapsed),
                    new SectionData(
                            "PENDING",
                            "Pendientes",
                            pendingEntries.size(),
                            i -> createCard(pendingEntries.get(i), true, showType, features),
                            !forceExpand && pendingSectionCollapsed,
                            true,
                            collapsed -> pendingSectionCollapsed = collapsed));
            view.showSections(sections);
        } else if (sortOption == ArtworkSortOption.RATING_DESC) {
            view.showSections(List.of(new SectionData(
                    "FLAT_RATING",
                    "Mejor valoradas",
                    entries.size(),
                    i -> createCard(entries.get(i), false, showType, features),
                    false,
                    false,
                    null)));
        } else if (sortOption == ArtworkSortOption.TITLE_ASC) {
            view.showSections(List.of(new SectionData(
                    "FLAT_TITLE",
                    "Orden alfabético",
                    entries.size(),
                    i -> createCard(entries.get(i), false, showType, features),
                    false,
                    false,
                    null)));
        } else {
            HistoryGrouping grouping = AppPreferences.getHistoryGrouping();
            if (grouping == HistoryGrouping.NONE) {
                view.showCards(entries.size(), i -> createCard(entries.get(i), false, showType, features));
            } else {
                Map<String, List<CatalogEntry>> grouped = new LinkedHashMap<>();
                for (CatalogEntry entry : entries) {
                    String label = Formats.formatHistorySectionLabel(entry.record(), grouping);
                    grouped.computeIfAbsent(label, k -> new ArrayList<>()).add(entry);
                }
                List<SectionData> sections = new ArrayList<>(grouped.size());
                boolean collapsePast = AppPreferences.isCollapsePastHistoryDefault();
                for (Map.Entry<String, List<CatalogEntry>> group : grouped.entrySet()) {
                    String label = group.getKey();
                    List<CatalogEntry> groupEntries = group.getValue();
                    boolean defaultCollapsed = collapsePast && !Formats.isCurrentHistorySection(label, grouping);
                    boolean isCollapsed = !forceExpand
                            && historySectionCollapseOverrides.getOrDefault(label, defaultCollapsed);
                    sections.add(new SectionData(
                            label,
                            label,
                            groupEntries.size(),
                            i -> createCard(groupEntries.get(i), false, showType, features),
                            isCollapsed,
                            true,
                            collapsed -> historySectionCollapseOverrides.put(label, collapsed)));
                }
                view.showSections(sections);
            }
        }
    }

    private ArtworkCard createCard(
            CatalogEntry entry,
            boolean pendingOnly,
            boolean showType,
            FeatureVisibilityConfig features) {
        return new ArtworkCard(
                entry.artwork(),
                Optional.ofNullable(entry.record().rating()),
                Optional.of(entry.record()),
                pendingOnly,
                showType,
                features,
                this::onOpenArtwork);
    }

    private List<ActiveFilterChip> buildActiveFilterChips(
            String category,
            String franchise,
            String platform,
            BookFormat bookFormat,
            RatingFilter ratingFilter,
            Integer year,
            Integer month,
            ArtworkSortOption sortOption,
            boolean pendingMode) {
        List<ActiveFilterChip> chips = new ArrayList<>();
        if (category != null && !ALL_CATEGORIES.equals(category)) {
            chips.add(new ActiveFilterChip(category, () -> removeFilterAndReload(
                    () -> view.getCategoryFilter().setValue(ALL_CATEGORIES))));
        }
        if (franchise != null && !ALL_FRANCHISES.equals(franchise)) {
            chips.add(new ActiveFilterChip(franchise, () -> removeFilterAndReload(
                    () -> view.getFranchiseFilter().setValue(ALL_FRANCHISES))));
        }
        if (bookFormat != null) {
            chips.add(new ActiveFilterChip(Formats.formatBookFormat(bookFormat), () -> removeFilterAndReload(
                    () -> view.getBookFormatFilter().setValue(null))));
        } else if (platform != null && !ALL_PLATFORMS.equals(platform)) {
            chips.add(new ActiveFilterChip(platform, () -> removeFilterAndReload(
                    () -> view.getPlatformFilter().setValue(ALL_PLATFORMS))));
        }
        if (!pendingMode && ratingFilter != null && ratingFilter != RatingFilter.ANY) {
            chips.add(new ActiveFilterChip(Formats.formatRatingFilter(ratingFilter), () -> removeFilterAndReload(
                    () -> view.getRatingFilter().setValue(RatingFilter.ANY))));
        }
        if (year != null) {
            chips.add(new ActiveFilterChip(String.valueOf(year), () -> removeFilterAndReload(
                    () -> view.getYearFilter().setValue(ALL_YEARS))));
        }
        if (month != null) {
            chips.add(new ActiveFilterChip(Formats.formatMonthName(month), () -> removeFilterAndReload(
                    () -> view.getMonthFilter().setValue(null))));
        }
        if (sortOption != null && sortOption != ArtworkSortOption.DEFAULT) {
            chips.add(new ActiveFilterChip("Orden: " + Formats.formatSortOption(sortOption), () -> removeFilterAndReload(
                    () -> view.getSortFilter().setValue(ArtworkSortOption.DEFAULT))));
        }
        return chips;
    }

    private void removeFilterAndReload(Runnable clearAction) {
        updatingFilters = true;
        try {
            clearAction.run();
        } finally {
            updatingFilters = false;
        }
        reloadFilterOptions();
        reload();
    }

    private Integer parseSelectedYear() {
        String value = view.getYearFilter().getValue();
        if (value == null || ALL_YEARS.equals(value)) {
            return null;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private void showEmptyMessage(
            String searchText,
            int activeFilterCount,
            ArtworkType type,
            boolean pendingMode) {
        boolean hasFilters = (searchText != null && !searchText.isBlank()) || activeFilterCount > 0;

        if (hasFilters) {
            view.showEmptyState(
                "No hay obras que coincidan con los filtros actuales",
                "Prueba a cambiar la búsqueda o a limpiar los filtros del panel lateral."
            );
            return;
        }

        String section = Formats.formatArtworkTypePluralLower(type);
        String mode = pendingMode ? "pendientes" : "en el historial";

        String title = type == null
            ? "Todavía no hay obras " + mode
            : "Todavía no hay " + section + " " + mode;

        String subtitle = pendingMode
            ? "Las obras que marques como pendientes o en curso aparecerán aquí."
            : "Usa el botón «Nuevo registro» para añadir tu primer registro.";

        view.showEmptyState(title, subtitle);
    }

    private ArtworkType getActiveType() {
        Tab tab = view.getTabs().getSelectionModel().getSelectedItem();
        if (tab == null || tab.getUserData() == null) {
            return null;
        }
        return (ArtworkType) tab.getUserData();
    }

    private void onOpenArtwork(Artwork artwork) {
        pushDetailView(artwork, () -> {
            reloadFilterOptions();
            reload();
        });
    }

    private void openArtworkDetailFromCatalog(Artwork artwork) {
        pushDetailView(artwork, () -> {
            reloadFilterOptions();
            reload();
            view.getCatalogButton().setSelected(true);
        });
    }

    private void pushDetailView(Artwork artwork, Runnable onReturn) {
        DetailView[] ref = new DetailView[1];
        DetailView detail = new DetailView(
                artworkService,
                reviewService,
                artwork.getArtworkId(),
                view::popSubView,
                artworkToEdit -> openArtworkEditor(artworkToEdit, ref[0]),
                artworkForRecord -> openNewRecordForArtwork(artworkForRecord, ref[0]));
        ref[0] = detail;

        view.pushSubView(detail, onReturn, detail::confirmClose);
    }

    private void openArtworkEditor(Artwork artwork, DetailView detail) {
        ArtworkFormView[] ref = new ArtworkFormView[1];
        ArtworkFormView form = ArtworkFormView.forEdit(
                artworkService,
                artwork,
                saved -> view.popSubView(),
                view::popSubView);
        ref[0] = form;

        view.pushSubView(form, detail::refresh, () -> ref[0].confirmClose());
    }

    private void openNewRecordForArtwork(Artwork artwork, DetailView detail) {
        RecordFormView form = RecordFormView.forCreate(
                artworkService,
                reviewService,
                artwork,
                saved -> view.popSubView(),
                view::popSubView);
        view.pushSubView(form, detail::refresh, form::confirmClose);
    }

    private void onNewRecordClicked() {
        if (!view.canCloseSubViews()) {
            return;
        }
        ReviewState initialState = view.isPendingMode()
                ? ReviewState.PENDING
                : ReviewState.DONE;

        RecordFormView[] recordFormRef = new RecordFormView[1];
        RecordFormView recordForm = RecordFormView.forCreateFromCatalog(
                artworkService,
                reviewService,
                initialState,
                (requestedType, initialTitle) -> openNewArtworkFromRecord(recordFormRef[0], requestedType, initialTitle),
                artworkToEdit -> openEditArtworkFromRecord(artworkToEdit, recordFormRef[0]),
                saved -> view.popSubView(),
                view::popSubView);
        recordFormRef[0] = recordForm;

        view.pushSubView(recordForm, () -> {
            reloadFilterOptions();
            reload();
        }, recordForm::confirmClose);
    }

    private void openNewArtworkFromRecord(RecordFormView recordForm, ArtworkType requestedType, String initialTitle) {
        ArtworkFormView[] artworkFormRef = new ArtworkFormView[1];
        ArtworkFormView artworkForm = ArtworkFormView.forCreate(
                artworkService,
                requestedType != null ? requestedType : getActiveType(),
                initialTitle,
                created -> {
                    recordForm.selectCreatedArtwork(created);
                    view.popSubView();
                },
                view::popSubView);
        artworkFormRef[0] = artworkForm;

        view.pushSubView(artworkForm, null, () -> artworkFormRef[0].confirmClose());
    }

    private void openEditArtworkFromRecord(Artwork artwork, RecordFormView recordForm) {
        ArtworkFormView[] artworkFormRef = new ArtworkFormView[1];
        ArtworkFormView artworkForm = ArtworkFormView.forEdit(
                artworkService,
                artwork,
                edited -> {
                    recordForm.refreshArtworksAfterEdit(edited);
                    view.popSubView();
                },
                view::popSubView);
        artworkFormRef[0] = artworkForm;

        view.pushSubView(artworkForm, null, () -> artworkFormRef[0].confirmClose());
    }

    private void openNewArtworkFromCatalog(ArtworkType defaultType, String initialTitle) {
        ArtworkFormView[] artworkFormRef = new ArtworkFormView[1];
        ArtworkFormView artworkForm = ArtworkFormView.forCreate(
                artworkService,
                defaultType,
                initialTitle,
                created -> view.popSubView(),
                view::popSubView);
        artworkFormRef[0] = artworkForm;

        view.pushSubView(artworkForm, () -> view.getCatalogButton().setSelected(true),
                () -> artworkFormRef[0].confirmClose());
    }

    private void openEditArtworkFromCatalog(Artwork artwork) {
        ArtworkFormView[] artworkFormRef = new ArtworkFormView[1];
        ArtworkFormView artworkForm = ArtworkFormView.forEdit(
                artworkService,
                artwork,
                edited -> view.popSubView(),
                view::popSubView);
        artworkFormRef[0] = artworkForm;

        view.pushSubView(artworkForm, () -> view.getCatalogButton().setSelected(true),
                () -> artworkFormRef[0].confirmClose());
    }
}
