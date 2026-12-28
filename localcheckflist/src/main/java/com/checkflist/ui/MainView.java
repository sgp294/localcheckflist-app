package com.checkflist.ui;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntFunction;

import com.checkflist.model.ArtworkType;
import com.checkflist.model.BookFormat;
import com.checkflist.service.ArtworkSortOption;
import com.checkflist.service.RatingFilter;
import com.checkflist.ui.AppPreferences.TypeTabDisplayMode;

import javafx.animation.Interpolator;
import javafx.animation.TranslateTransition;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.text.TextAlignment;
import javafx.util.Duration;

/**
 * Main view of LocalCheckflist featuring a top tab bar, settings toggle,
 * toolbar, slide-over filter drawer, and a stack of embedded subviews (detail,
 * record form, and artwork form).
 */
public class MainView extends BorderPane {

    private record SubViewEntry(Node node, Runnable onReturn, BooleanSupplier canClose) {
    }

    private record NavTabSpec(ToggleButton button, ArtworkType type, String title, Node graphic) {
    }

    /** Removable active-filter chip displayed beneath the main toolbar. */
    public record ActiveFilterChip(String label, Runnable onRemove) {
    }

    /** Section descriptor supporting lazy card creation and in-place folding. */
    public record SectionData(
            String key,
            String title,
            int count,
            IntFunction<ArtworkCard> cardFactory,
            boolean collapsed,
            boolean collapsible,
            Consumer<Boolean> onCollapsedChanged) {
    }

    private static final int INITIAL_IMMEDIATE_BUDGET = 24;
    private static final int BATCH_SIZE = 24;
    private static final int SECTION_PAGE_SIZE = 48;

    private static final double FILTER_DRAWER_WIDTH = 310;
    private static final Duration DRAWER_ANIMATION_DURATION = Duration.millis(180);
    private static final double HEADER_ICON_SIZE = 16;
    private static final String CHEVRON_DOWN_SVG = "M 4 6 L 8 10 L 12 6";
    private static final String FILTER_ICON_SVG =
            "M 1.5 2.5 L 14.5 2.5 L 9.5 8.2 L 9.5 13.5 L 6.5 12 L 6.5 8.2 Z";
    private static final String ALL_ICON_SVG =
            "M 2 2 L 6.8 2 L 6.8 6.8 L 2 6.8 Z "
            + "M 9.2 2 L 14 2 L 14 6.8 L 9.2 6.8 Z "
            + "M 2 9.2 L 6.8 9.2 L 6.8 14 L 2 14 Z "
            + "M 9.2 9.2 L 14 9.2 L 14 14 L 9.2 14 Z";
    private static final String FILM_ICON_SVG =
            "M 2 2.5 L 14 2.5 L 14 13.5 L 2 13.5 Z "
            + "M 5 2.5 L 5 13.5 M 11 2.5 L 11 13.5 "
            + "M 2 6.2 L 5 6.2 M 2 9.8 L 5 9.8 "
            + "M 11 6.2 L 14 6.2 M 11 9.8 L 14 9.8";
    private static final String SERIE_ICON_SVG =
            "M 2 4.5 L 14 4.5 L 14 12.5 L 2 12.5 Z "
            + "M 5.5 2 L 8 4.5 L 10.5 2 "
            + "M 5.5 14.2 L 10.5 14.2";
    private static final String VIDEOGAME_ICON_SVG =
            "M 3 5.5 L 13 5.5 A 2 2 0 0 1 15 7.5 L 14.5 11.5 A 1.5 1.5 0 0 1 12 12 "
            + "L 10.5 10.5 L 5.5 10.5 L 4 12 A 1.5 1.5 0 0 1 1.5 11.5 L 1 7.5 A 2 2 0 0 1 3 5.5 Z "
            + "M 4.5 7 L 4.5 9 M 3.5 8 L 5.5 8 M 11 7.5 L 11.01 7.5 M 12.2 8.7 L 12.21 8.7";
    private static final String BOOK_ICON_SVG =
            "M 8 4 C 6.6 3 4.3 2.7 2 3.2 L 2 12.8 C 4.3 12.3 6.6 12.6 8 13.6 "
            + "C 9.4 12.6 11.7 12.3 14 12.8 L 14 3.2 C 11.7 2.7 9.4 3 8 4 Z "
            + "M 8 4 L 8 13.6";
    private static final String CATALOG_ICON_SVG =
            "M 8 2 L 14.5 5.5 L 8 9 L 1.5 5.5 Z "
            + "M 1.5 8.5 L 8 12 L 14.5 8.5 "
            + "M 1.5 11.5 L 8 15 L 14.5 11.5";
    private static final String SETTINGS_ICON_SVG =
            "M 6.9 3.3 L 6.9 1.3 L 9.1 1.3 L 9.1 3.3 L 11.5 4.7 L 13.3 3.7 L 14.3 5.6 "
            + "L 12.6 6.6 L 12.6 9.4 L 14.3 10.4 L 13.3 12.3 L 11.5 11.3 L 9.1 12.7 "
            + "L 9.1 14.7 L 6.9 14.7 L 6.9 12.7 L 4.5 11.3 L 2.7 12.3 L 1.7 10.4 "
            + "L 3.4 9.4 L 3.4 6.6 L 1.7 5.6 L 2.7 3.7 L 4.5 4.7 Z "
            + "M 10.1 8 A 2.1 2.1 0 1 1 5.9 8 A 2.1 2.1 0 1 1 10.1 8 Z";

    private final ToggleGroup navTabGroup = new ToggleGroup();
    private final HBox navTabsContainer = new HBox(4);
    private final List<NavTabSpec> navTabSpecs = new ArrayList<>();
    private final ToggleButton catalogButton = new ToggleButton("Catálogo");
    private final ToggleButton settingsButton = new ToggleButton("Ajustes");
    private ArtworkType selectedType;
    private Consumer<ArtworkType> onNavTabActivated;

    private final SegmentedSelector<Boolean> modeSelector = new SegmentedSelector<>(
            List.of(
                    new SegmentedSelector.Option<>(true, "Pendientes", "Mostrar obras pendientes o en curso"),
                    new SegmentedSelector.Option<>(false, "Historial", "Mostrar historial de registros")),
            AppPreferences.isDefaultPending());
    private final TextField searchField = new TextField();
    private final Button filtersButton = new Button("Filtros");
    private final Button newRecordButton = new Button("Nuevo registro");
    private final FlowPane activeFilterChipsBar = new FlowPane(6, 6);

    // Controls inside the slide-over filter drawer
    private final ComboBox<ArtworkSortOption> sortFilter = new ComboBox<>();
    private final ComboBox<RatingFilter> ratingFilter = new ComboBox<>();
    private VBox ratingFilterGroup;
    private final ComboBox<String> categoryFilter = new ComboBox<>();
    private VBox categoryFilterGroup;
    private final ComboBox<String> franchiseFilter = new ComboBox<>();
    private VBox franchiseFilterGroup;
    private final ComboBox<String> platformFilter = new ComboBox<>();
    private final ComboBox<BookFormat> bookFormatFilter = new ComboBox<>();
    private final Label platformFilterLabel = new Label("Plataforma / Dónde ver");
    private VBox platformFilterGroup;
    private final ComboBox<String> yearFilter = new ComboBox<>();
    private final ComboBox<Integer> monthFilter = new ComboBox<>();
    private VBox timeFilterSection;
    private final Button clearFiltersButton = new Button("Limpiar filtros");
    private final Button closeFiltersButton = new Button("Cerrar");
    private final Region filterBackdrop = new Region();
    private final VBox filterDrawer = new VBox(16);

    private final VBox listContainer = new VBox(22);
    private final FlowPane artworksGrid = new FlowPane(14, 14);
    private final ScrollPane scrollArea = new ScrollPane();
    private final VBox emptyState = new VBox(6);
    private final Label emptyTitleLabel = new Label();
    private final Label emptySubtitleLabel = new Label();

    private final BorderPane artworksView = new BorderPane();
    private final SettingsView settingsView = new SettingsView();
    private CatalogView catalogView;
    private final Deque<SubViewEntry> subViewStack = new ArrayDeque<>();
    private final UiUtils.BatchLoader batchLoader = new UiUtils.BatchLoader(BATCH_SIZE);
    private UiUtils.IncrementalList activeFlatList;

    private TranslateTransition drawerAnimation;
    private boolean filterDrawerOpen;

    /** Builds the primary visual layout. */
    public MainView() {
        setTop(buildTopBar());

        activeFilterChipsBar.getStyleClass().add("active-filters-bar");
        activeFilterChipsBar.setAlignment(Pos.CENTER_LEFT);
        activeFilterChipsBar.setVisible(false);
        activeFilterChipsBar.setManaged(false);

        VBox topWorkspace = new VBox(buildToolbar(), activeFilterChipsBar);
        artworksView.setTop(topWorkspace);
        artworksView.setCenter(buildCenterWithDrawer());
        setCenter(artworksView);
    }

    private HBox buildTopBar() {
        navTabsContainer.getStyleClass().add("header-nav-group");
        navTabsContainer.setAlignment(Pos.CENTER_LEFT);
        navTabsContainer.setAccessibleText("Tipos de obra");
        navTabsContainer.getChildren().addAll(
            createNavTab("Todo", null, ALL_ICON_SVG),
            createNavTab("Películas", ArtworkType.FILM, FILM_ICON_SVG),
            createNavTab("Series", ArtworkType.SERIE, SERIE_ICON_SVG),
            createNavTab("Videojuegos", ArtworkType.VIDEOGAME, VIDEOGAME_ICON_SVG),
            createNavTab("Libros", ArtworkType.BOOK, BOOK_ICON_SVG)
        );
        selectTabByType(AppPreferences.getDefaultTab());
        applyTabDisplayMode(AppPreferences.getTypeTabDisplayMode());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Region divider = new Region();
        divider.getStyleClass().add("header-divider");

        catalogButton.getStyleClass().add("header-settings-button");
        catalogButton.setGraphic(createHeaderIcon(CATALOG_ICON_SVG));
        catalogButton.setGraphicTextGap(7);
        catalogButton.setAccessibleText("Abrir gestión de catálogo");
        catalogButton.setMinWidth(Region.USE_PREF_SIZE);

        settingsButton.getStyleClass().add("header-settings-button");
        settingsButton.setGraphic(createHeaderIcon(SETTINGS_ICON_SVG));
        settingsButton.setGraphicTextGap(7);
        settingsButton.setAccessibleText("Abrir ajustes");
        settingsButton.setMinWidth(Region.USE_PREF_SIZE);

        HBox topBar = new HBox(8, navTabsContainer, spacer, divider, catalogButton, settingsButton);
        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.getStyleClass().add("top-bar");
        return topBar;
    }

    private ToggleButton createNavTab(String title, ArtworkType type, String iconSvg) {
        Node graphic = createHeaderIcon(iconSvg);
        ToggleButton button = new ToggleButton(title, graphic);
        button.setToggleGroup(navTabGroup);
        button.setGraphicTextGap(7);
        button.getStyleClass().add("header-nav-button");
        button.setMinWidth(Region.USE_PREF_SIZE);
        button.setAccessibleText(title);
        button.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            if (button.isSelected()) {
                event.consume();
                button.requestFocus();
                if (onNavTabActivated != null) {
                    onNavTabActivated.accept(type);
                }
            }
        });
        button.setOnAction(event -> {
            selectedType = type;
            if (onNavTabActivated != null) {
                onNavTabActivated.accept(type);
            }
        });
        navTabSpecs.add(new NavTabSpec(button, type, title, graphic));
        return button;
    }

    /** Updates artwork-type navigation pills according to the selected display mode. */
    public void applyTabDisplayMode(TypeTabDisplayMode mode) {
        TypeTabDisplayMode effective = mode == null ? TypeTabDisplayMode.ICONS_AND_TEXT : mode;
        for (NavTabSpec spec : navTabSpecs) {
            switch (effective) {
                case ICONS_ONLY -> {
                    spec.button().setText("");
                    spec.button().setGraphic(spec.graphic());
                    spec.button().setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
                    spec.button().setTooltip(new Tooltip(spec.title()));
                }
                case ICONS_AND_TEXT -> {
                    spec.button().setText(spec.title());
                    spec.button().setGraphic(spec.graphic());
                    spec.button().setContentDisplay(ContentDisplay.LEFT);
                    spec.button().setTooltip(null);
                }
                case TEXT_ONLY -> {
                    spec.button().setText(spec.title());
                    spec.button().setGraphic(null);
                    spec.button().setContentDisplay(ContentDisplay.TEXT_ONLY);
                    spec.button().setTooltip(null);
                }
            }
        }
    }

    private StackPane createHeaderIcon(String svgContent) {
        SVGPath icon = new SVGPath();
        icon.setContent(svgContent);
        icon.getStyleClass().add("tab-icon");

        StackPane container = new StackPane(new Group(icon));
        container.setAlignment(Pos.CENTER);
        container.setMinSize(HEADER_ICON_SIZE, HEADER_ICON_SIZE);
        container.setPrefSize(HEADER_ICON_SIZE, HEADER_ICON_SIZE);
        container.setMaxSize(HEADER_ICON_SIZE, HEADER_ICON_SIZE);
        return container;
    }

    private HBox buildToolbar() {
        modeSelector.setMinWidth(Region.USE_PREF_SIZE);

        searchField.setPromptText("Buscar por título");
        searchField.setAccessibleText("Buscar por título");
        searchField.setPrefWidth(260);

        SVGPath filterIcon = new SVGPath();
        filterIcon.setContent(FILTER_ICON_SVG);
        filterIcon.getStyleClass().add("filter-icon");
        filtersButton.setGraphic(filterIcon);
        filtersButton.setGraphicTextGap(7);
        filtersButton.setAccessibleText("Abrir panel de filtros");
        filtersButton.setMinWidth(Region.USE_PREF_SIZE);

        FlowPane filterControls = new FlowPane(8, 8,
            modeSelector,
            searchField,
            filtersButton
        );
        filterControls.setAlignment(Pos.CENTER_LEFT);
        filterControls.setMinWidth(0);
        HBox.setHgrow(filterControls, Priority.ALWAYS);

        newRecordButton.getStyleClass().add("primary-button");
        newRecordButton.setMinWidth(Region.USE_PREF_SIZE);
        newRecordButton.setAccessibleText("Crear nuevo registro (Ctrl+N)");

        HBox toolbar = new HBox(12, filterControls, newRecordButton);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.getStyleClass().add("toolbar");
        return toolbar;
    }

    private StackPane buildCenterWithDrawer() {
        artworksGrid.setAlignment(Pos.TOP_LEFT);
        artworksGrid.setRowValignment(VPos.TOP);

        listContainer.getStyleClass().add("artworks-grid");
        listContainer.getChildren().setAll(artworksGrid);

        scrollArea.setContent(listContainer);
        scrollArea.setFitToWidth(true);
        scrollArea.setFocusTraversable(false);
        scrollArea.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollArea.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scrollArea.getStyleClass().add("scroll-area");

        emptyTitleLabel.getStyleClass().add("empty-state-title");
        emptyTitleLabel.setWrapText(true);
        emptyTitleLabel.setTextAlignment(TextAlignment.CENTER);

        emptySubtitleLabel.getStyleClass().add("muted-text");
        emptySubtitleLabel.setWrapText(true);
        emptySubtitleLabel.setTextAlignment(TextAlignment.CENTER);

        emptyState.setAlignment(Pos.CENTER);
        emptyState.getStyleClass().add("empty-state");
        emptyState.getChildren().addAll(emptyTitleLabel, emptySubtitleLabel);

        buildFilterDrawer();

        StackPane center = new StackPane(scrollArea, emptyState, filterBackdrop, filterDrawer);
        center.getStyleClass().add("center-container");
        StackPane.setAlignment(filterDrawer, Pos.CENTER_RIGHT);

        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(center.widthProperty());
        clip.heightProperty().bind(center.heightProperty());
        center.setClip(clip);

        return center;
    }

    private void buildFilterDrawer() {
        filterBackdrop.getStyleClass().add("filter-drawer-backdrop");
        filterBackdrop.setVisible(false);
        filterBackdrop.setManaged(false);
        filterBackdrop.setOnMouseClicked(event -> closeFilterDrawer());

        Label drawerTitle = new Label("Filtros");
        drawerTitle.getStyleClass().add("section-subtitle");

        Region headerSpacer = new Region();
        HBox.setHgrow(headerSpacer, Priority.ALWAYS);

        closeFiltersButton.setAccessibleText("Cerrar panel de filtros");
        closeFiltersButton.setOnAction(event -> closeFilterDrawer());

        HBox drawerHeader = new HBox(8, drawerTitle, headerSpacer, closeFiltersButton);
        drawerHeader.setAlignment(Pos.CENTER_LEFT);

        sortFilter.setMaxWidth(Double.MAX_VALUE);
        sortFilter.setAccessibleText("Ordenar resultados");
        sortFilter.getItems().setAll(ArtworkSortOption.values());
        UiUtils.configureComboBox(sortFilter, Formats::formatSortOption);
        sortFilter.setValue(ArtworkSortOption.DEFAULT);

        ratingFilter.setMaxWidth(Double.MAX_VALUE);
        ratingFilter.setAccessibleText("Filtrar por valoración");
        ratingFilter.getItems().setAll(RatingFilter.values());
        UiUtils.configureComboBox(ratingFilter, Formats::formatRatingFilter);
        ratingFilter.setValue(RatingFilter.ANY);
        ratingFilterGroup = UiUtils.createFieldGroup("Valoración", ratingFilter);

        categoryFilter.setMaxWidth(Double.MAX_VALUE);
        categoryFilter.setAccessibleText("Filtrar por categoría");

        franchiseFilter.setMaxWidth(Double.MAX_VALUE);
        franchiseFilter.setAccessibleText("Filtrar por franquicia");

        platformFilter.setMaxWidth(Double.MAX_VALUE);
        platformFilter.setAccessibleText("Filtrar por plataforma o dónde ver");

        bookFormatFilter.setMaxWidth(Double.MAX_VALUE);
        bookFormatFilter.setAccessibleText("Filtrar por formato de libro");
        UiUtils.configureComboBox(bookFormatFilter,
                format -> format == null ? "Todos los formatos" : Formats.formatBookFormat(format));
        bookFormatFilter.getItems().setAll((BookFormat) null);
        bookFormatFilter.setValue(null);

        platformFilterLabel.getStyleClass().add("field-label");
        platformFilterLabel.setLabelFor(platformFilter);
        platformFilterGroup = new VBox(5, platformFilterLabel, platformFilter, bookFormatFilter);

        Label timeTitle = new Label("Tiempo");
        timeTitle.getStyleClass().add("section-subtitle");

        yearFilter.setMaxWidth(Double.MAX_VALUE);
        yearFilter.setAccessibleText("Filtrar por año");

        configureMonthFilter();

        categoryFilterGroup = UiUtils.createFieldGroup("Categoría", categoryFilter);
        franchiseFilterGroup = UiUtils.createFieldGroup("Franquicia", franchiseFilter);
        timeFilterSection = new VBox(14,
                timeTitle,
                UiUtils.createFieldGroup("Año", yearFilter),
                UiUtils.createFieldGroup("Mes", monthFilter));

        VBox scrollFields = new VBox(14,
            UiUtils.createFieldGroup("Ordenación", sortFilter),
            ratingFilterGroup,
            categoryFilterGroup,
            franchiseFilterGroup,
            platformFilterGroup,
            timeFilterSection
        );
        scrollFields.getStyleClass().add("filter-drawer-fields");

        ScrollPane drawerScroll = UiUtils.createVerticalScroll(scrollFields, false);
        drawerScroll.getStyleClass().add("filter-drawer-scroll");
        VBox.setVgrow(drawerScroll, Priority.ALWAYS);

        clearFiltersButton.setMaxWidth(Double.MAX_VALUE);
        clearFiltersButton.setAccessibleText("Limpiar todos los filtros");

        filterDrawer.getStyleClass().add("filter-drawer");
        filterDrawer.setMinWidth(FILTER_DRAWER_WIDTH);
        filterDrawer.setPrefWidth(FILTER_DRAWER_WIDTH);
        filterDrawer.setMaxWidth(FILTER_DRAWER_WIDTH);
        filterDrawer.setTranslateX(FILTER_DRAWER_WIDTH);
        filterDrawer.setVisible(false);
        filterDrawer.setManaged(false);
        filterDrawer.getChildren().addAll(drawerHeader, drawerScroll, clearFiltersButton);
    }

    private void configureMonthFilter() {
        monthFilter.setMaxWidth(Double.MAX_VALUE);
        monthFilter.setAccessibleText("Filtrar por mes");
        monthFilter.getItems().add(null);
        for (int month = 1; month <= 12; month++) {
            monthFilter.getItems().add(month);
        }
        UiUtils.configureComboBox(monthFilter, Formats::formatMonthName);
        monthFilter.setValue(null);
    }

    /** Slides the filter drawer open from the right edge. */
    public void openFilterDrawer() {
        if (filterDrawerOpen) {
            return;
        }
        stopDrawerAnimation();
        filterDrawerOpen = true;

        filterBackdrop.setVisible(true);
        filterBackdrop.setManaged(true);
        filterDrawer.setVisible(true);
        filterDrawer.setManaged(true);

        drawerAnimation = new TranslateTransition(DRAWER_ANIMATION_DURATION, filterDrawer);
        drawerAnimation.setFromX(filterDrawer.getTranslateX());
        drawerAnimation.setToX(0);
        drawerAnimation.setInterpolator(Interpolator.EASE_OUT);
        drawerAnimation.setOnFinished(event -> categoryFilter.requestFocus());
        drawerAnimation.play();
    }

    /** Slides the filter drawer closed to the right edge. */
    public void closeFilterDrawer() {
        if (!filterDrawerOpen && !filterDrawer.isVisible()) {
            return;
        }
        stopDrawerAnimation();
        filterDrawerOpen = false;

        drawerAnimation = new TranslateTransition(DRAWER_ANIMATION_DURATION, filterDrawer);
        drawerAnimation.setFromX(filterDrawer.getTranslateX());
        drawerAnimation.setToX(FILTER_DRAWER_WIDTH);
        drawerAnimation.setInterpolator(Interpolator.EASE_IN);
        drawerAnimation.setOnFinished(event -> {
            filterDrawer.setVisible(false);
            filterDrawer.setManaged(false);
            filterBackdrop.setVisible(false);
            filterBackdrop.setManaged(false);
        });
        drawerAnimation.play();
    }

    /** Indicates whether the filter drawer is currently open. */
    public boolean isFilterDrawerOpen() {
        return filterDrawerOpen;
    }

    /** Updates the "Filtros" button label, active highlight, and clear button state. */
    public void updateFilterIndicator(int activeCount) {
        if (activeCount > 0) {
            filtersButton.setText("Filtros (" + activeCount + ")");
            if (!filtersButton.getStyleClass().contains("filters-button-active")) {
                filtersButton.getStyleClass().add("filters-button-active");
            }
            clearFiltersButton.setDisable(false);
        } else {
            filtersButton.setText("Filtros");
            filtersButton.getStyleClass().remove("filters-button-active");
            clearFiltersButton.setDisable(true);
        }
    }

    /** Updates the removable active-filter chips bar beneath the toolbar. */
    public void updateActiveFilterChips(List<ActiveFilterChip> chips, Runnable onClearAll) {
        activeFilterChipsBar.getChildren().clear();
        if (chips == null || chips.isEmpty()) {
            activeFilterChipsBar.setVisible(false);
            activeFilterChipsBar.setManaged(false);
            return;
        }
        for (ActiveFilterChip chip : chips) {
            Button button = new Button(chip.label() + "  ×");
            button.getStyleClass().add("selected-chip");
            button.setAccessibleText("Quitar filtro " + chip.label());
            button.setOnAction(event -> {
                if (chip.onRemove() != null) {
                    chip.onRemove().run();
                }
            });
            activeFilterChipsBar.getChildren().add(button);
        }
        if (chips.size() >= 2 && onClearAll != null) {
            Button clearAll = new Button("Limpiar");
            clearAll.getStyleClass().add("clear-rating-button");
            clearAll.setAccessibleText("Limpiar todos los filtros activos");
            clearAll.setOnAction(event -> onClearAll.run());
            activeFilterChipsBar.getChildren().add(clearAll);
        }
        activeFilterChipsBar.setVisible(true);
        activeFilterChipsBar.setManaged(true);
    }
    /** Assigns the catalog management view displayed when the "Catálogo" button is toggled on. */
    public void setCatalogView(CatalogView catalogView) {
        this.catalogView = catalogView;
    }

    /** @return the "Catálogo" toggle button in the top bar */
    public ToggleButton getCatalogButton() {
        return catalogButton;
    }

    /** Toggles the main workspace between the artworks view and the settings view. */
    public void showSettings(boolean show) {
        if (show) {
            settingsView.open();
        }
        showHeaderPanel(settingsView, show);
    }

    /** Toggles the main workspace between the artworks view and the catalog view. */
    public void showCatalog(boolean show) {
        if (catalogView == null) {
            return;
        }
        if (show) {
            catalogView.open();
        } else {
            catalogView.cancelPendingWork();
        }
        showHeaderPanel(catalogView, show);
    }

    private void showHeaderPanel(Node panel, boolean show) {
        if (show) {
            closeFilterDrawer();
            subViewStack.clear();
            setCenter(panel);
            if (!navTabsContainer.getStyleClass().contains("inactive-tabs")) {
                navTabsContainer.getStyleClass().add("inactive-tabs");
            }
        } else if (!settingsButton.isSelected() && !catalogButton.isSelected()) {
            navTabsContainer.getStyleClass().remove("inactive-tabs");
            setCenter(subViewStack.isEmpty() ? artworksView : subViewStack.peek().node());
        }
    }

    /** Pushes and displays an embedded subview in place of the artworks list. */
    public void pushSubView(Node view, Runnable onReturn, BooleanSupplier canClose) {
        closeFilterDrawer();
        if (settingsButton.isSelected()) {
            settingsButton.setSelected(false);
        }
        if (catalogButton.isSelected()) {
            catalogButton.setSelected(false);
        }
        subViewStack.push(new SubViewEntry(view, onReturn, canClose != null ? canClose : () -> true));
        navTabsContainer.getStyleClass().remove("inactive-tabs");
        setCenter(view);
    }

    /** Closes the top subview if allowed and returns to the previous one. */
    public boolean popSubView() {
        if (subViewStack.isEmpty()) {
            return false;
        }
        SubViewEntry current = subViewStack.peek();
        if (!current.canClose().getAsBoolean()) {
            return false;
        }
        subViewStack.pop();
        if (subViewStack.isEmpty()) {
            setCenter(artworksView);
        } else {
            setCenter(subViewStack.peek().node());
        }
        if (current.onReturn() != null) {
            current.onReturn().run();
        }
        return true;
    }

    /** Checks whether all stacked subviews currently allow closing. */
    public boolean canCloseSubViews() {
        for (SubViewEntry entry : subViewStack) {
            if (!entry.canClose().getAsBoolean()) {
                return false;
            }
        }
        return true;
    }

    /** Closes all stacked subviews if all of them allow closing. */
    public boolean clearSubViews() {
        if (!canCloseSubViews()) {
            return false;
        }
        boolean hadAny = !subViewStack.isEmpty();
        subViewStack.clear();
        if (!settingsButton.isSelected() && !catalogButton.isSelected()) {
            setCenter(artworksView);
            navTabsContainer.getStyleClass().remove("inactive-tabs");
        }
        return hadAny;
    }

    /** Indicates whether any embedded subview (detail, record form, or artwork form) is open. */
    public boolean hasOpenSubViews() {
        return !subViewStack.isEmpty();
    }

    /** Returns the embedded subview currently on top of the stack, or {@code null}. */
    public Node getCurrentSubView() {
        return subViewStack.isEmpty() ? null : subViewStack.peek().node();
    }

    private void stopDrawerAnimation() {
        if (drawerAnimation != null) {
            drawerAnimation.stop();
            drawerAnimation = null;
        }
    }

    private void cancelActiveRender() {
        if (activeFlatList != null) {
            activeFlatList.dispose();
            activeFlatList = null;
        }
        batchLoader.cancel();
    }

    /** Shows the empty-state message and hides the artworks grid. */
    public void showEmptyState(String title, String subtitle) {
        cancelActiveRender();
        emptyTitleLabel.setText(title);
        emptySubtitleLabel.setText(subtitle);
        emptyState.setVisible(true);
        emptyState.setManaged(true);
        scrollArea.setVisible(false);
        scrollArea.setManaged(false);
    }

    /** Displays a flat grid of cards incrementally (ungrouped history view). */
    public void showCards(int count, IntFunction<ArtworkCard> cardFactory) {
        cancelActiveRender();
        artworksGrid.getChildren().clear();
        listContainer.getChildren().setAll(artworksGrid);
        scrollArea.setVvalue(0);
        activeFlatList = new UiUtils.IncrementalList(
                batchLoader,
                artworksGrid,
                listContainer,
                scrollArea,
                UiUtils.IncrementalList.DEFAULT_PAGE_SIZE);
        activeFlatList.reset(count, cardFactory);
        showGrid();
    }

    /** Displays cards grouped under collapsible (unloaded when folded) or flat headers. */
    public void showSections(List<SectionData> sections) {
        cancelActiveRender();
        listContainer.getChildren().clear();
        scrollArea.setVvalue(0);

        List<SectionData> nonEmpty = sections.stream().filter(s -> s.count() > 0).toList();
        if (nonEmpty.size() == 1 && !nonEmpty.get(0).collapsible()) {
            SectionData flat = nonEmpty.get(0);
            Label header = new Label(flat.title());
            header.getStyleClass().add("section-subtitle");
            Label counter = new Label(String.valueOf(flat.count()));
            counter.getStyleClass().add("section-counter");
            HBox titleRow = new HBox(8, header, counter);
            titleRow.setAlignment(Pos.CENTER_LEFT);
            titleRow.getStyleClass().add("section-header");

            FlowPane grid = new FlowPane(14, 14);
            grid.setAlignment(Pos.TOP_LEFT);
            grid.setRowValignment(VPos.TOP);

            VBox block = new VBox(12, titleRow, grid);
            listContainer.getChildren().add(block);
            activeFlatList = new UiUtils.IncrementalList(
                    batchLoader,
                    grid,
                    block,
                    scrollArea,
                    UiUtils.IncrementalList.DEFAULT_PAGE_SIZE);
            activeFlatList.reset(flat.count(), flat.cardFactory());
            showGrid();
            return;
        }

        int[] remainingImmediateBudget = { INITIAL_IMMEDIATE_BUDGET };
        if (nonEmpty.size() > 16) {
            activeFlatList = new UiUtils.IncrementalList(
                    batchLoader,
                    listContainer,
                    listContainer,
                    scrollArea,
                    12);
            activeFlatList.reset(
                    nonEmpty.size(),
                    i -> createCardSection(nonEmpty.get(i), remainingImmediateBudget));
        } else {
            for (SectionData section : nonEmpty) {
                listContainer.getChildren().add(createCardSection(section, remainingImmediateBudget));
            }
        }
        showGrid();
    }

    private VBox createCardSection(SectionData section, int[] remainingImmediateBudget) {
        Label header = new Label(section.title());
        header.getStyleClass().add("section-subtitle");

        Label counter = new Label(String.valueOf(section.count()));
        counter.getStyleClass().add("section-counter");

        Object sectionTag = new Object();
        boolean[] collapsedState = { section.collapsed() };
        FlowPane[] gridRef = { null };
        UiUtils.IncrementalList[] sectionListRef = { null };
        VBox block = new VBox(12);

        Consumer<Boolean> mountGrid = userExpanded -> {
            if (gridRef[0] != null) {
                return;
            }
            FlowPane grid = new FlowPane(14, 14);
            grid.setAlignment(Pos.TOP_LEFT);
            grid.setRowValignment(VPos.TOP);
            gridRef[0] = grid;
            block.getChildren().add(grid);

            if (section.count() > SECTION_PAGE_SIZE) {
                UiUtils.IncrementalList list = new UiUtils.IncrementalList(
                        batchLoader,
                        grid,
                        block,
                        null,
                        SECTION_PAGE_SIZE);
                sectionListRef[0] = list;
                list.reset(section.count(), section.cardFactory());
            } else {
                int sync;
                if (userExpanded) {
                    sync = Math.min(BATCH_SIZE, section.count());
                } else {
                    sync = Math.min(remainingImmediateBudget[0], section.count());
                    remainingImmediateBudget[0] -= sync;
                }
                batchLoader.enqueue(
                        sectionTag,
                        grid,
                        section.count(),
                        section.cardFactory(),
                        sync,
                        userExpanded,
                        null);
            }
        };

        Runnable unmountGrid = () -> {
            batchLoader.cancelTag(sectionTag);
            if (sectionListRef[0] != null) {
                sectionListRef[0].dispose();
                sectionListRef[0] = null;
            }
            if (gridRef[0] != null) {
                block.getChildren().remove(gridRef[0]);
                gridRef[0] = null;
            }
        };

        if (section.collapsible()) {
            SVGPath chevron = new SVGPath();
            chevron.setContent(CHEVRON_DOWN_SVG);
            chevron.getStyleClass().add("section-chevron");
            chevron.setRotate(collapsedState[0] ? -90 : 0);

            StackPane chevronBox = new StackPane(new Group(chevron));
            chevronBox.setMinSize(16, 16);
            chevronBox.setPrefSize(16, 16);
            chevronBox.setMaxSize(16, 16);

            HBox titleContent = new HBox(8, chevronBox, header, counter);
            titleContent.setAlignment(Pos.CENTER_LEFT);

            Button toggleButton = new Button();
            toggleButton.setGraphic(titleContent);
            toggleButton.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            toggleButton.setMaxWidth(Double.MAX_VALUE);
            toggleButton.getStyleClass().add("section-header-button");
            toggleButton.setAccessibleText((collapsedState[0] ? "Desplegar " : "Plegar ") + section.title());
            toggleButton.setOnAction(event -> {
                collapsedState[0] = !collapsedState[0];
                chevron.setRotate(collapsedState[0] ? -90 : 0);
                toggleButton.setAccessibleText((collapsedState[0] ? "Desplegar " : "Plegar ") + section.title());
                if (collapsedState[0]) {
                    unmountGrid.run();
                } else {
                    mountGrid.accept(true);
                }
                if (section.onCollapsedChanged() != null) {
                    section.onCollapsedChanged().accept(collapsedState[0]);
                }
            });
            block.getChildren().add(toggleButton);
        } else {
            HBox titleRow = new HBox(8, header, counter);
            titleRow.setAlignment(Pos.CENTER_LEFT);
            titleRow.getStyleClass().add("section-header");
            block.getChildren().add(titleRow);
        }

        if (!collapsedState[0]) {
            mountGrid.accept(false);
        }
        return block;
    }

    /** Shows the artworks grid and hides the empty-state message. */
    private void showGrid() {
        emptyState.setVisible(false);
        emptyState.setManaged(false);
        scrollArea.setVisible(true);
        scrollArea.setManaged(true);
    }

    private void selectTabByType(ArtworkType initialType) {
        for (NavTabSpec spec : navTabSpecs) {
            if (spec.type() == initialType) {
                selectedType = initialType;
                spec.button().setSelected(true);
                return;
            }
        }
        if (!navTabSpecs.isEmpty()) {
            NavTabSpec first = navTabSpecs.get(0);
            selectedType = first.type();
            first.button().setSelected(true);
        }
    }

    /** Selects {@code type} in the top header bar without triggering activation callbacks. */
    public void selectTypeSilently(ArtworkType type) {
        selectTabByType(type);
    }

    /** Registers the callback invoked when any artwork-type pill is clicked (including the active one). */
    public void setOnNavTabActivated(Consumer<ArtworkType> onNavTabActivated) {
        this.onNavTabActivated = onNavTabActivated;
    }

    /** @return the currently selected artwork type ({@code null} for "Todo") */
    public ArtworkType getSelectedType() {
        return selectedType;
    }

    /** @return the embedded settings view */
    public SettingsView getSettingsView() {
        return settingsView;
    }

    /** @return the settings toggle button on the right side of the top bar */
    public ToggleButton getSettingsButton() {
        return settingsButton;
    }

    /** @return the Pendientes / Historial segmented selector */
    public SegmentedSelector<Boolean> getModeSelector() {
        return modeSelector;
    }

    /** @return {@code true} when the active mode is Pendientes */
    public boolean isPendingMode() {
        return Boolean.TRUE.equals(modeSelector.getValue());
    }

    /** @return the title search text field */
    public TextField getSearchField() {
        return searchField;
    }

    /** @return the button that opens or closes the filter drawer */
    public Button getFiltersButton() {
        return filtersButton;
    }

    /** @return the quick sort combo box inside the filter drawer */
    public ComboBox<ArtworkSortOption> getSortFilter() {
        return sortFilter;
    }

    /** @return the rating filter combo box inside the filter drawer */
    public ComboBox<RatingFilter> getRatingFilter() {
        return ratingFilter;
    }

    /** @return the book format combo box inside the filter drawer */
    public ComboBox<BookFormat> getBookFormatFilter() {
        return bookFormatFilter;
    }

    /** @return the category combo box inside the filter drawer */
    public ComboBox<String> getCategoryFilter() {
        return categoryFilter;
    }

    /** @return the franchise combo box inside the filter drawer */
    public ComboBox<String> getFranchiseFilter() {
        return franchiseFilter;
    }

    /** @return the platform / streaming service combo box inside the filter drawer */
    public ComboBox<String> getPlatformFilter() {
        return platformFilter;
    }

    /** Adapts contextual filters (sort options, rating filter, platform vs book format, and feature toggles). */
    public void configureFiltersForContext(
            ArtworkType type,
            boolean pendingMode,
            FeatureVisibilityConfig features) {
        FeatureVisibilityConfig effective = features == null ? FeatureVisibilityConfig.allEnabled() : features;

        boolean showRating = !pendingMode && effective.showReviewRating();
        ratingFilterGroup.setVisible(showRating);
        ratingFilterGroup.setManaged(showRating);

        categoryFilterGroup.setVisible(effective.showCategories());
        categoryFilterGroup.setManaged(effective.showCategories());

        franchiseFilterGroup.setVisible(effective.showFranchises());
        franchiseFilterGroup.setManaged(effective.showFranchises());

        timeFilterSection.setVisible(effective.showReviewDates());
        timeFilterSection.setManaged(effective.showReviewDates());

        List<ArtworkSortOption> allowedSorts = showRating
                ? List.of(ArtworkSortOption.values())
                : List.of(
                        ArtworkSortOption.DEFAULT,
                        ArtworkSortOption.DATE_DESC,
                        ArtworkSortOption.DATE_ASC,
                        ArtworkSortOption.TITLE_ASC);
        ArtworkSortOption currentSort = sortFilter.getValue();
        if (!sortFilter.getItems().equals(allowedSorts)) {
            sortFilter.getItems().setAll(allowedSorts);
        }
        sortFilter.setValue(currentSort != null && allowedSorts.contains(currentSort)
                ? currentSort
                : ArtworkSortOption.DEFAULT);

        boolean showPlatform = effective.showReviewPlatform();
        boolean isBook = type == ArtworkType.BOOK;
        platformFilterGroup.setVisible(showPlatform);
        platformFilterGroup.setManaged(showPlatform);

        platformFilter.setVisible(showPlatform && !isBook);
        platformFilter.setManaged(showPlatform && !isBook);
        bookFormatFilter.setVisible(showPlatform && isBook);
        bookFormatFilter.setManaged(showPlatform && isBook);

        if (isBook) {
            platformFilterLabel.setText("Formato");
            platformFilterLabel.setLabelFor(bookFormatFilter);
        } else if (type == ArtworkType.FILM || type == ArtworkType.SERIE) {
            platformFilterLabel.setText("Dónde ver");
            platformFilterLabel.setLabelFor(platformFilter);
        } else if (type == ArtworkType.VIDEOGAME) {
            platformFilterLabel.setText("Plataforma");
            platformFilterLabel.setLabelFor(platformFilter);
        } else {
            platformFilterLabel.setText("Plataforma / Dónde ver");
            platformFilterLabel.setLabelFor(platformFilter);
        }
    }

    /** @return the year combo box inside the filter drawer */
    public ComboBox<String> getYearFilter() {
        return yearFilter;
    }

    /** @return the month combo box inside the filter drawer */
    public ComboBox<Integer> getMonthFilter() {
        return monthFilter;
    }

    /** @return the button that clears all filter drawer selections */
    public Button getClearFiltersButton() {
        return clearFiltersButton;
    }

    /** @return the primary button for creating a new record */
    public Button getNewRecordButton() {
        return newRecordButton;
    }
}
