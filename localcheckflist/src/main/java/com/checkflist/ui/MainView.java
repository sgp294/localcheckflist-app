package com.checkflist.ui;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import com.checkflist.model.ArtworkType;

import javafx.animation.Interpolator;
import javafx.animation.TranslateTransition;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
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

    private static final double FILTER_DRAWER_WIDTH = 310;
    private static final Duration DRAWER_ANIMATION_DURATION = Duration.millis(180);
    private static final String FILTER_ICON_SVG =
            "M 1.5 2.5 L 14.5 2.5 L 9.5 8.2 L 9.5 13.5 L 6.5 12 L 6.5 8.2 Z";
    private static final String[] MONTH_NAMES = {
        "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
        "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"
    };

    private final TabPane tabs = new TabPane();
    private final ToggleButton catalogButton = new ToggleButton("Catálogo");
    private final ToggleButton settingsButton = new ToggleButton("⚙ Ajustes");

    private final SegmentedSelector<Boolean> modeSelector = new SegmentedSelector<>(
            List.of(
                    new SegmentedSelector.Option<>(true, "Pendientes", "Mostrar obras pendientes o en curso"),
                    new SegmentedSelector.Option<>(false, "Historial", "Mostrar historial de registros")),
            AppPreferences.isDefaultPending());
    private final TextField searchField = new TextField();
    private final Button filtersButton = new Button("Filtros");
    private final Button newRecordButton = new Button("Nuevo registro");

    // Controls inside the slide-over filter drawer
    private final ComboBox<String> categoryFilter = new ComboBox<>();
    private final ComboBox<String> franchiseFilter = new ComboBox<>();
    private final ComboBox<String> platformFilter = new ComboBox<>();
    private final Label platformFilterLabel = new Label("Plataforma / Dónde ver");
    private VBox platformFilterGroup;
    private final ComboBox<String> yearFilter = new ComboBox<>();
    private final ComboBox<Integer> monthFilter = new ComboBox<>();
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

    private TranslateTransition drawerAnimation;
    private boolean filterDrawerOpen;

    /** Builds the primary visual layout. */
    public MainView() {
        setTop(buildTopBar());

        artworksView.setTop(buildToolbar());
        artworksView.setCenter(buildCenterWithDrawer());
        setCenter(artworksView);
    }

    private HBox buildTopBar() {
        tabs.getStyleClass().add("main-tabs");
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.setAccessibleText("Tipos de obra");
        tabs.getTabs().addAll(
            createTab("Todo", null),
            createTab("Películas", ArtworkType.FILM),
            createTab("Series", ArtworkType.SERIE),
            createTab("Videojuegos", ArtworkType.VIDEOGAME),
            createTab("Libros", ArtworkType.BOOK)
        );
        selectTabByType(AppPreferences.getDefaultTab());
        HBox.setHgrow(tabs, Priority.ALWAYS);

        catalogButton.getStyleClass().add("header-settings-button");
        catalogButton.setAccessibleText("Abrir gestión de catálogo");
        catalogButton.setMinWidth(Region.USE_PREF_SIZE);
        catalogButton.setMaxHeight(Double.MAX_VALUE);

        settingsButton.getStyleClass().add("header-settings-button");
        settingsButton.setAccessibleText("Abrir ajustes");
        settingsButton.setMinWidth(Region.USE_PREF_SIZE);
        settingsButton.setMaxHeight(Double.MAX_VALUE);

        HBox topBar = new HBox(tabs, catalogButton, settingsButton);
        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.setFillHeight(true);
        topBar.getStyleClass().add("top-bar");
        return topBar;
    }

    private Tab createTab(String title, ArtworkType type) {
        Tab tab = new Tab(title);
        tab.setClosable(false);
        tab.setUserData(type);
        return tab;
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

        categoryFilter.setMaxWidth(Double.MAX_VALUE);
        categoryFilter.setAccessibleText("Filtrar por categoría");

        franchiseFilter.setMaxWidth(Double.MAX_VALUE);
        franchiseFilter.setAccessibleText("Filtrar por franquicia");

        platformFilter.setMaxWidth(Double.MAX_VALUE);
        platformFilter.setAccessibleText("Filtrar por plataforma o dónde ver");
        platformFilterLabel.getStyleClass().add("field-label");
        platformFilterLabel.setLabelFor(platformFilter);
        platformFilterGroup = new VBox(5, platformFilterLabel, platformFilter);

        Label timeTitle = new Label("Tiempo");
        timeTitle.getStyleClass().add("section-subtitle");

        yearFilter.setMaxWidth(Double.MAX_VALUE);
        yearFilter.setAccessibleText("Filtrar por año");

        configureMonthFilter();

        VBox scrollFields = new VBox(14,
            UiUtils.createFieldGroup("Categoría", categoryFilter),
            UiUtils.createFieldGroup("Franquicia", franchiseFilter),
            platformFilterGroup,
            timeTitle,
            UiUtils.createFieldGroup("Año", yearFilter),
            UiUtils.createFieldGroup("Mes", monthFilter)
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
        UiUtils.configureComboBox(monthFilter, this::formatMonth);
        monthFilter.setValue(null);
    }

    private String formatMonth(Integer month) {
        if (month == null || month < 1 || month > 12) {
            return "Todos los meses";
        }
        return MONTH_NAMES[month - 1];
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
        }
        showHeaderPanel(catalogView, show);
    }

    private void showHeaderPanel(Node panel, boolean show) {
        if (show) {
            closeFilterDrawer();
            subViewStack.clear();
            setCenter(panel);
            if (!tabs.getStyleClass().contains("inactive-tabs")) {
                tabs.getStyleClass().add("inactive-tabs");
            }
        } else if (!settingsButton.isSelected() && !catalogButton.isSelected()) {
            tabs.getStyleClass().remove("inactive-tabs");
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
        tabs.getStyleClass().remove("inactive-tabs");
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
            tabs.getStyleClass().remove("inactive-tabs");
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

    /** Shows the empty-state message and hides the artworks grid. */
    public void showEmptyState(String title, String subtitle) {
        emptyTitleLabel.setText(title);
        emptySubtitleLabel.setText(subtitle);
        emptyState.setVisible(true);
        emptyState.setManaged(true);
        scrollArea.setVisible(false);
        scrollArea.setManaged(false);
    }

    /** Displays a flat grid of cards (ungrouped history view). */
    public void showCards(List<ArtworkCard> cards) {
        artworksGrid.getChildren().setAll(cards);
        listContainer.getChildren().setAll(artworksGrid);
        showGrid();
    }

    /** Displays in-progress artworks first and pending ones below in separate sections. */
    public void showPendingSections(List<ArtworkCard> inProgress, List<ArtworkCard> pending) {
        Map<String, List<ArtworkCard>> sections = new LinkedHashMap<>();
        sections.put("En curso", inProgress);
        sections.put("Pendientes", pending);
        showSections(sections);
    }

    /** Displays cards grouped under section headers with counters and dividers. */
    public void showSections(Map<String, List<ArtworkCard>> sections) {
        listContainer.getChildren().clear();
        for (Map.Entry<String, List<ArtworkCard>> entry : sections.entrySet()) {
            if (!entry.getValue().isEmpty()) {
                listContainer.getChildren().add(
                        createCardSection(entry.getKey(), entry.getValue()));
            }
        }
        showGrid();
    }

    private VBox createCardSection(String title, List<ArtworkCard> cards) {
        Label header = new Label(title);
        header.getStyleClass().add("section-subtitle");

        Label counter = new Label(String.valueOf(cards.size()));
        counter.getStyleClass().add("section-counter");

        HBox titleRow = new HBox(8, header, counter);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        titleRow.getStyleClass().add("section-header");

        FlowPane grid = new FlowPane(14, 14);
        grid.setAlignment(Pos.TOP_LEFT);
        grid.setRowValignment(VPos.TOP);
        grid.getChildren().setAll(cards);

        return new VBox(12, titleRow, grid);
    }

    /** Shows the artworks grid and hides the empty-state message. */
    private void showGrid() {
        emptyState.setVisible(false);
        emptyState.setManaged(false);
        scrollArea.setVisible(true);
        scrollArea.setManaged(true);
    }

    private void selectTabByType(ArtworkType initialType) {
        for (Tab tab : tabs.getTabs()) {
            if (tab.getUserData() == initialType) {
                tabs.getSelectionModel().select(tab);
                return;
            }
        }
        if (!tabs.getTabs().isEmpty()) {
            tabs.getSelectionModel().select(0);
        }
    }

    /** @return the embedded settings view */
    public SettingsView getSettingsView() {
        return settingsView;
    }

    /** @return the artwork-type tab pane */
    public TabPane getTabs() {
        return tabs;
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

    /** Adjusts the platform filter's label and visibility for the active tab. */
    public void configurePlatformFilterForType(ArtworkType type) {
        if (type == ArtworkType.BOOK) {
            platformFilterGroup.setVisible(false);
            platformFilterGroup.setManaged(false);
            return;
        }
        platformFilterGroup.setVisible(true);
        platformFilterGroup.setManaged(true);
        if (type == ArtworkType.FILM || type == ArtworkType.SERIE) {
            platformFilterLabel.setText("Dónde ver");
        } else if (type == ArtworkType.VIDEOGAME) {
            platformFilterLabel.setText("Plataforma");
        } else {
            platformFilterLabel.setText("Plataforma / Dónde ver");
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
