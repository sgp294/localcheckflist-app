package com.checkflist.ui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.checkflist.model.Artwork;
import com.checkflist.model.ArtworkType;
import com.checkflist.model.ReviewState;
import com.checkflist.service.ArtworkService;
import com.checkflist.service.CatalogEntry;
import com.checkflist.service.PersistenceException;
import com.checkflist.service.ReviewService;
import com.checkflist.ui.AppPreferences.HistoryGrouping;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Tab;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;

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

    private final MainView view;
    private final ArtworkService artworkService;
    private final ReviewService reviewService;
    private boolean updatingFilters;

    /**
     * Creates the controller and wires event handlers for the main view.
     */
    public MainController(MainView view, ArtworkService artworkService, ReviewService reviewService) {
        this.view = view;
        this.artworkService = artworkService;
        this.reviewService = reviewService;
        CatalogView catalogView = new CatalogView(artworkService);
        catalogView.setOnBack(() -> view.getCatalogButton().setSelected(false));
        catalogView.setOnCreateArtwork(this::openNewArtworkFromCatalog);
        catalogView.setOnEditArtwork(this::openEditArtworkFromCatalog);
        view.setCatalogView(catalogView);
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

        view.getModeSelector().setOnChange(this::reload);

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
            .addListener((obs, previous, next) -> reload());

        view.getFiltersButton().setOnAction(event -> {
            if (view.isFilterDrawerOpen()) {
                view.closeFilterDrawer();
            } else {
                view.openFilterDrawer();
            }
        });

        view.getClearFiltersButton().setOnAction(event -> clearDrawerFilters());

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
        view.getSettingsView().setOnHistoryGroupingChanged(this::reload);
        view.getSettingsView().setOnDataRestored(() -> {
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
            view.getCategoryFilter().setValue(ALL_CATEGORIES);
            view.getFranchiseFilter().setValue(ALL_FRANCHISES);
            view.getPlatformFilter().setValue(ALL_PLATFORMS);
            view.getYearFilter().setValue(ALL_YEARS);
            view.getMonthFilter().setValue(null);
        } finally {
            updatingFilters = false;
        }
        reload();
    }

    private void reloadFilterOptions() {
        updatingFilters = true;
        try {
            ArtworkType type = getActiveType();
            view.configurePlatformFilterForType(type);
            try {
                reloadCombo(view.getCategoryFilter(), ALL_CATEGORIES, artworkService.listCategories(type));
                reloadCombo(view.getFranchiseFilter(), ALL_FRANCHISES, artworkService.listFranchises(type));

                List<String> platforms = type == ArtworkType.BOOK ? List.of() : artworkService.listPlatforms(type);
                reloadCombo(view.getPlatformFilter(), ALL_PLATFORMS, platforms);

                List<String> years = artworkService.listYears(type).stream().map(String::valueOf).toList();
                reloadCombo(view.getYearFilter(), ALL_YEARS, years);
            } catch (PersistenceException ex) {
                reloadCombo(view.getCategoryFilter(), ALL_CATEGORIES, List.of());
                reloadCombo(view.getFranchiseFilter(), ALL_FRANCHISES, List.of());
                reloadCombo(view.getPlatformFilter(), ALL_PLATFORMS, List.of());
                reloadCombo(view.getYearFilter(), ALL_YEARS, List.of());
            }
        } finally {
            updatingFilters = false;
        }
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
        String searchText = view.getSearchField().getText();
        String category = view.getCategoryFilter().getValue();
        String franchise = view.getFranchiseFilter().getValue();
        String platform = type == ArtworkType.BOOK ? ALL_PLATFORMS : view.getPlatformFilter().getValue();
        Integer year = parseSelectedYear();
        Integer month = view.getMonthFilter().getValue();

        view.updateFilterIndicator(countActiveDrawerFilters(category, franchise, platform, year, month));

        List<CatalogEntry> entries;
        try {
            entries = artworkService.listEntries(
                    type,
                    searchText,
                    category,
                    franchise,
                    platform,
                    year,
                    month,
                    pendingMode,
                    AppPreferences.isHistoryNewestFirst());
        } catch (PersistenceException ex) {
            view.showEmptyState(
                    "Error al acceder a la base de datos",
                    "No se pudieron cargar los datos desde SQLite. Comprueba que el archivo de datos sea accesible.");
            return;
        }

        if (entries.isEmpty()) {
            showEmptyMessage(type, pendingMode, searchText, category, franchise, platform, year, month);
            return;
        }

        boolean showType = type == null;
        if (pendingMode) {
            List<ArtworkCard> inProgress = new ArrayList<>();
            List<ArtworkCard> pending = new ArrayList<>();
            for (CatalogEntry entry : entries) {
                ArtworkCard card = new ArtworkCard(
                        entry.artwork(),
                        Optional.ofNullable(entry.record().rating()),
                        Optional.of(entry.record()),
                        true,
                        showType,
                        this::onOpenArtwork);
                if (entry.record().state() == ReviewState.WATCHING) {
                    inProgress.add(card);
                } else {
                    pending.add(card);
                }
            }
            view.showPendingSections(inProgress, pending);
        } else {
            HistoryGrouping grouping = AppPreferences.getHistoryGrouping();
            if (grouping == HistoryGrouping.NONE) {
                List<ArtworkCard> cards = new ArrayList<>(entries.size());
                for (CatalogEntry entry : entries) {
                    cards.add(new ArtworkCard(
                            entry.artwork(),
                            Optional.ofNullable(entry.record().rating()),
                            Optional.of(entry.record()),
                            false,
                            showType,
                            this::onOpenArtwork));
                }
                view.showCards(cards);
            } else {
                Map<String, List<ArtworkCard>> sections = new LinkedHashMap<>();
                for (CatalogEntry entry : entries) {
                    String label = Formats.formatHistorySectionLabel(entry.record(), grouping);
                    ArtworkCard card = new ArtworkCard(
                            entry.artwork(),
                            Optional.ofNullable(entry.record().rating()),
                            Optional.of(entry.record()),
                            false,
                            showType,
                            this::onOpenArtwork);
                    sections.computeIfAbsent(label, k -> new ArrayList<>()).add(card);
                }
                view.showSections(sections);
            }
        }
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

    private int countActiveDrawerFilters(
            String category,
            String franchise,
            String platform,
            Integer year,
            Integer month) {
        int active = 0;
        if (category != null && !ALL_CATEGORIES.equals(category)) {
            active++;
        }
        if (franchise != null && !ALL_FRANCHISES.equals(franchise)) {
            active++;
        }
        if (platform != null && !ALL_PLATFORMS.equals(platform)) {
            active++;
        }
        if (year != null) {
            active++;
        }
        if (month != null) {
            active++;
        }
        return active;
    }

    private void showEmptyMessage(
            ArtworkType type,
            boolean pendingMode,
            String searchText,
            String category,
            String franchise,
            String platform,
            Integer year,
            Integer month) {
        boolean hasFilters = (searchText != null && !searchText.isBlank())
            || countActiveDrawerFilters(category, franchise, platform, year, month) > 0;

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
        DetailView[] ref = new DetailView[1];
        DetailView detail = new DetailView(
                artworkService,
                reviewService,
                artwork.getArtworkId(),
                view::popSubView,
                artworkToEdit -> openArtworkEditor(artworkToEdit, ref[0]),
                artworkForRecord -> openNewRecordForArtwork(artworkForRecord, ref[0]));
        ref[0] = detail;

        view.pushSubView(detail, () -> {
            reloadFilterOptions();
            reload();
        }, detail::confirmClose);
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

    private void openNewArtworkFromCatalog(ArtworkType defaultType) {
        ArtworkFormView[] artworkFormRef = new ArtworkFormView[1];
        ArtworkFormView artworkForm = ArtworkFormView.forCreate(
                artworkService,
                defaultType,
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
