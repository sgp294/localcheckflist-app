package com.checkflist.ui;

import java.io.File;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import com.checkflist.model.Artwork;
import com.checkflist.model.ArtworkType;
import com.checkflist.service.ArtworkService;
import com.checkflist.service.CatalogCounts;
import com.checkflist.service.CoverSearchService;
import com.checkflist.service.LocalImageStorage;
import com.checkflist.service.PersistenceException;

import javafx.animation.PauseTransition;
import javafx.concurrent.Task;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javafx.stage.Window;
import javafx.util.Duration;

/**
 * Master-detail catalog management view shown when the "Catálogo" button in
 * the top bar is toggled on. Allows managing artworks, categories, franchises,
 * streaming services, and game platforms without opening a record form.
 */
public class CatalogView extends BorderPane {

    private static final double OPTIONS_COLUMN_WIDTH = 270;
    private static final double SECTION_ICON_SIZE = 18;

    private static final String ARTWORKS_ICON_SVG =
            "M 2.5 2 L 13.5 2 L 13.5 14 L 2.5 14 Z M 5.5 2 L 5.5 14 M 2.5 6 L 5.5 6 M 2.5 10 L 5.5 10";

    private static final String TAG_ICON_SVG =
            "M 2 2 L 8.5 2 L 14.5 8 L 8.5 14 L 2 7.5 Z M 5.5 5.5 A 1 1 0 1 1 5.49 5.5";

    private static final String LAYERS_ICON_SVG =
            "M 8 2 L 14.5 5.5 L 8 9 L 1.5 5.5 Z "
            + "M 1.5 8.5 L 8 12 L 14.5 8.5 "
            + "M 1.5 11.5 L 8 15 L 14.5 11.5";

    private static final String TV_ICON_SVG =
            "M 1.5 3.5 L 14.5 3.5 L 14.5 11.5 L 1.5 11.5 Z "
            + "M 5 14 L 11 14 M 8 11.5 L 8 14";

    private static final String GAMEPAD_ICON_SVG =
            "M 3 5.5 L 13 5.5 A 2 2 0 0 1 15 7.5 L 14.5 11.5 A 1.5 1.5 0 0 1 12 12 "
            + "L 10.5 10.5 L 5.5 10.5 L 4 12 A 1.5 1.5 0 0 1 1.5 11.5 L 1 7.5 A 2 2 0 0 1 3 5.5 Z "
            + "M 4.5 7 L 4.5 9 M 3.5 8 L 5.5 8 M 11 7.5 L 11.01 7.5 M 12.2 8.7 L 12.21 8.7";

    private enum Section {
        ARTWORKS("Obras", ARTWORKS_ICON_SVG, "Buscar obra por título", "obra"),
        CATEGORIES("Categorías", TAG_ICON_SVG, "Filtrar o nueva categoría", "categoría"),
        FRANCHISES("Franquicias", LAYERS_ICON_SVG, "Filtrar o nueva franquicia", "franquicia"),
        STREAMING("Servicios de streaming", TV_ICON_SVG, "Filtrar o nuevo servicio", "servicio"),
        GAME_PLATFORMS("Plataformas de videojuegos", GAMEPAD_ICON_SVG, "Filtrar o nueva plataforma", "plataforma");

        private final String label;
        private final String iconSvg;
        private final String prompt;
        private final String singular;

        Section(String label, String iconSvg, String prompt, String singular) {
            this.label = label;
            this.iconSvg = iconSvg;
            this.prompt = prompt;
            this.singular = singular;
        }

        boolean hasIcons() {
            return this == STREAMING || this == GAME_PLATFORMS;
        }
    }

    private record EntryItem(String name, String image) {
    }

    private final ArtworkService artworkService;
    private final CoverSearchService coverSearchService = new CoverSearchService();

    private final Map<Section, Button> sectionButtons = new EnumMap<>(Section.class);
    private final Map<Section, Label> sectionCountLabels = new EnumMap<>(Section.class);
    private final Label sectionTitleLabel = new Label();
    private final ComboBox<ArtworkType> artworkTypeFilter = new ComboBox<>();
    private final TextField filterField = new TextField();
    private final Button primaryActionButton = new Button("+ Añadir");
    private final Label statusLabel = new Label();
    private final VBox listPane = new VBox(6);
    private final ScrollPane contentScroll;

    private final UiUtils.BatchLoader batchLoader = new UiUtils.BatchLoader();
    private final UiUtils.IncrementalList incrementalList;
    private final PauseTransition filterDebounce = new PauseTransition(Duration.millis(150));
    private List<Artwork> cachedArtworks = List.of();
    private List<EntryItem> cachedItems = List.of();
    private boolean sectionLoaded;
    private boolean suppressFilterListener;

    private FeatureVisibilityConfig activeFeatures = FeatureVisibilityConfig.allEnabled();
    private Section activeSection = Section.ARTWORKS;
    private String editingItemName;
    private Runnable onBack;
    private BiConsumer<ArtworkType, String> onCreateArtwork;
    private Consumer<Artwork> onEditArtwork;
    private Consumer<Artwork> onOpenArtwork;

    /** Creates the catalog management view backed by {@code artworkService}. */
    public CatalogView(ArtworkService artworkService) {
        this.artworkService = Objects.requireNonNull(artworkService, "Artwork service is required");
        this.filterDebounce.setOnFinished(event -> renderFilteredList());

        VBox optionsColumn = buildOptionsColumn();

        VBox contentPanel = buildContentPanel();
        contentScroll = UiUtils.createVerticalScroll(contentPanel, false);
        contentScroll.setMinWidth(0);
        HBox.setHgrow(contentScroll, Priority.ALWAYS);
        incrementalList = new UiUtils.IncrementalList(
                batchLoader,
                listPane,
                contentScroll,
                UiUtils.IncrementalList.DEFAULT_PAGE_SIZE);

        HBox masterDetail = new HBox(16, optionsColumn, contentScroll);
        masterDetail.getStyleClass().add("master-detail-pane");
        masterDetail.setMinHeight(0);
        setCenter(masterDetail);

        applyFeatureVisibility();
        applySectionChrome(Section.ARTWORKS);
    }

    /** Shows or hides catalog sections according to Settings → «Funciones». */
    public void applyFeatureVisibility() {
        activeFeatures = AppPreferences.getFeatureVisibility();
        for (Map.Entry<Section, Button> entry : sectionButtons.entrySet()) {
            boolean visible = isSectionVisible(entry.getKey(), activeFeatures);
            Button button = entry.getValue();
            button.setVisible(visible);
            button.setManaged(visible);
        }
        if (!isSectionVisible(activeSection, activeFeatures)) {
            applySectionChrome(Section.ARTWORKS);
            if (sectionLoaded) {
                reloadSectionFromDb();
            }
        }
    }

    private boolean isSectionVisible(Section section, FeatureVisibilityConfig features) {
        return switch (section) {
            case ARTWORKS -> true;
            case CATEGORIES -> features.showCategories();
            case FRANCHISES -> features.showFranchises();
            case STREAMING, GAME_PLATFORMS -> features.showReviewPlatform();
        };
    }

    /** Callback invoked when the "← Volver" button is clicked. */
    public void setOnBack(Runnable onBack) {
        this.onBack = onBack;
    }

    /** Callback invoked when the user clicks "+ Nueva obra" inside the artworks section. */
    public void setOnCreateArtwork(BiConsumer<ArtworkType, String> onCreateArtwork) {
        this.onCreateArtwork = onCreateArtwork;
    }

    /** Callback invoked when the user clicks "Editar" on an artwork row. */
    public void setOnEditArtwork(Consumer<Artwork> onEditArtwork) {
        this.onEditArtwork = onEditArtwork;
    }

    /** Callback invoked when the user clicks an artwork row to open its detail view. */
    public void setOnOpenArtwork(Consumer<Artwork> onOpenArtwork) {
        this.onOpenArtwork = onOpenArtwork;
    }

    /** Cancels pending progressive row rendering, timers, and releases cached section rows. */
    public void cancelPendingWork() {
        incrementalList.cancel();
        batchLoader.cancel();
        filterDebounce.stop();
        cachedArtworks = List.of();
        cachedItems = List.of();
        sectionLoaded = false;
        listPane.getChildren().clear();
    }

    /** Resets transient editing state and refreshes the active catalog section. */
    public void open() {
        cancelPendingWork();
        applyFeatureVisibility();
        editingItemName = null;
        UiUtils.hideError(statusLabel);
        contentScroll.setVvalue(0);
        reloadSectionFromDb();
    }

    private VBox buildOptionsColumn() {
        Label title = new Label("Catálogo");
        title.getStyleClass().add("modal-title");

        VBox optionsList = new VBox(8);
        for (Section section : Section.values()) {
            Button button = createSectionButton(section);
            sectionButtons.put(section, button);
            optionsList.getChildren().add(button);
        }

        ScrollPane optionsScroll = UiUtils.createVerticalScroll(optionsList, false);
        VBox.setVgrow(optionsScroll, Priority.ALWAYS);

        Button backButton = new Button("← Volver");
        backButton.setMaxWidth(Double.MAX_VALUE);
        backButton.setAccessibleText("Volver a la lista de obras");
        backButton.setOnAction(event -> {
            if (onBack != null) {
                onBack.run();
            }
        });

        VBox leftColumn = new VBox(10, title, backButton, optionsScroll);
        leftColumn.setMinWidth(OPTIONS_COLUMN_WIDTH);
        leftColumn.setPrefWidth(OPTIONS_COLUMN_WIDTH);
        leftColumn.setMaxWidth(OPTIONS_COLUMN_WIDTH);
        leftColumn.setMinHeight(0);
        return leftColumn;
    }

    private Button createSectionButton(Section section) {
        Label text = new Label(section.label);
        text.getStyleClass().add("settings-option-text");
        text.setTextOverrun(OverrunStyle.ELLIPSIS);
        text.setMinWidth(0);
        text.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(text, Priority.ALWAYS);

        Label countLabel = new Label("0");
        countLabel.getStyleClass().add("section-counter");
        countLabel.setMinWidth(Region.USE_PREF_SIZE);
        sectionCountLabels.put(section, countLabel);

        HBox content = new HBox(10, createSectionIcon(section.iconSvg), text, countLabel);
        content.setAlignment(Pos.CENTER_LEFT);
        content.setMaxWidth(Double.MAX_VALUE);

        Button button = new Button();
        button.setGraphic(content);
        button.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        button.setMaxWidth(Double.MAX_VALUE);
        button.getStyleClass().add("side-list-item");
        button.setAccessibleText(section.label);
        button.setOnAction(event -> selectSection(section));
        return button;
    }

    private void refreshSectionCounts() {
        CatalogCounts counts;
        try {
            counts = artworkService.getCatalogCounts();
        } catch (PersistenceException ex) {
            return;
        }
        updateSectionCount(Section.ARTWORKS, counts.artworks());
        updateSectionCount(Section.CATEGORIES, counts.categories());
        updateSectionCount(Section.FRANCHISES, counts.franchises());
        updateSectionCount(Section.STREAMING, counts.whereToSee());
        updateSectionCount(Section.GAME_PLATFORMS, counts.gamePlatforms());
    }

    private void updateSectionCount(Section section, int count) {
        Label label = sectionCountLabels.get(section);
        if (label != null) {
            label.setText(String.valueOf(count));
        }
        Button button = sectionButtons.get(section);
        if (button != null) {
            button.setAccessibleText(section.label + " (" + count + ")");
        }
    }

    private StackPane createSectionIcon(String svgContent) {
        SVGPath icon = new SVGPath();
        icon.setContent(svgContent);
        icon.getStyleClass().add("settings-icon");

        StackPane container = new StackPane(new Group(icon));
        container.setAlignment(Pos.CENTER);
        container.setMinSize(SECTION_ICON_SIZE, SECTION_ICON_SIZE);
        container.setPrefSize(SECTION_ICON_SIZE, SECTION_ICON_SIZE);
        container.setMaxSize(SECTION_ICON_SIZE, SECTION_ICON_SIZE);
        return container;
    }

    private VBox buildContentPanel() {
        sectionTitleLabel.getStyleClass().add("section-subtitle");

        artworkTypeFilter.getItems().addAll(
                null,
                ArtworkType.FILM,
                ArtworkType.SERIE,
                ArtworkType.VIDEOGAME,
                ArtworkType.BOOK);
        artworkTypeFilter.setValue(null);
        artworkTypeFilter.setAccessibleText("Filtrar obras por tipo");
        artworkTypeFilter.setMinWidth(Region.USE_PREF_SIZE);
        UiUtils.configureComboBox(
                artworkTypeFilter,
                type -> type == null ? "Todos los tipos" : Formats.formatArtworkType(type));
        artworkTypeFilter.valueProperty().addListener((obs, previous, next) -> {
            if (activeSection == Section.ARTWORKS && sectionLoaded) {
                filterDebounce.stop();
                renderFilteredList();
            }
        });

        primaryActionButton.getStyleClass().add("primary-button");
        primaryActionButton.setMinWidth(Region.USE_PREF_SIZE);
        primaryActionButton.setOnAction(event -> handleAdd());

        filterField.setOnAction(event -> {
            if (activeSection != Section.ARTWORKS) {
                handleAdd();
            }
        });
        filterField.textProperty().addListener((obs, previous, next) -> {
            if (!suppressFilterListener && sectionLoaded) {
                filterDebounce.playFromStart();
            }
        });
        HBox.setHgrow(filterField, Priority.ALWAYS);

        HBox actionBar = new HBox(8, artworkTypeFilter, filterField, primaryActionButton);
        actionBar.setAlignment(Pos.CENTER_LEFT);

        statusLabel.setWrapText(true);
        UiUtils.hideError(statusLabel);

        VBox card = new VBox(12, sectionTitleLabel, actionBar, statusLabel, listPane);
        card.getStyleClass().add("form-panel");
        return card;
    }

    private void applySectionChrome(Section section) {
        activeSection = section;
        clearFilterSilently();
        filterField.setPromptText(section.prompt);
        filterField.setAccessibleText(section.prompt);
        sectionTitleLabel.setText(section.label);
        UiUtils.hideError(statusLabel);

        boolean isArtworks = section == Section.ARTWORKS;
        artworkTypeFilter.setVisible(isArtworks);
        artworkTypeFilter.setManaged(isArtworks);
        primaryActionButton.setText(isArtworks ? "+ Nueva obra" : "+ Añadir");

        for (Map.Entry<Section, Button> entry : sectionButtons.entrySet()) {
            Button button = entry.getValue();
            if (entry.getKey() == section) {
                if (!button.getStyleClass().contains("side-list-item-selected")) {
                    button.getStyleClass().add("side-list-item-selected");
                }
            } else {
                button.getStyleClass().remove("side-list-item-selected");
            }
        }
    }

    private void clearFilterSilently() {
        suppressFilterListener = true;
        try {
            filterField.clear();
        } finally {
            suppressFilterListener = false;
        }
    }

    private void selectSection(Section section) {
        if (section == null) {
            return;
        }
        cancelPendingWork();
        editingItemName = null;
        applySectionChrome(section);
        contentScroll.setVvalue(0);
        reloadSectionFromDb();
    }

    private void reloadSectionFromDb() {
        cancelPendingWork();
        listPane.getChildren().clear();
        sectionLoaded = false;
        try {
            if (activeSection == Section.ARTWORKS) {
                cachedArtworks = artworkService.listAll();
            } else {
                cachedItems = loadSectionItems(activeSection);
            }
        } catch (PersistenceException ex) {
            showStatus(activeSection == Section.ARTWORKS
                    ? "No se pudieron cargar las obras desde la base de datos."
                    : "No se pudieron cargar los datos desde la base de datos.", true);
            return;
        }
        sectionLoaded = true;
        refreshSectionCounts();
        renderFilteredList();
    }

    private void renderFilteredList() {
        if (!sectionLoaded) {
            reloadSectionFromDb();
            return;
        }
        incrementalList.cancel();
        listPane.getChildren().clear();
        if (activeSection == Section.ARTWORKS) {
            renderArtworksList();
        } else {
            renderItemsList();
        }
    }

    private void renderItemsList() {
        String filter = UiUtils.normalizeKey(filterField.getText());
        List<EntryItem> filtered = cachedItems.stream()
                .filter(item -> filter.isEmpty() || UiUtils.normalizeKey(item.name()).contains(filter))
                .toList();

        if (filtered.isEmpty()) {
            Label empty = new Label(filter.isEmpty()
                    ? "Todavía no hay elementos en esta sección."
                    : "No hay elementos que coincidan.");
            empty.getStyleClass().add("secondary-text");
            listPane.getChildren().add(empty);
            return;
        }

        incrementalList.reset(filtered.size(), i -> buildItemCard(filtered.get(i)));
    }

    private void renderArtworksList() {
        activeFeatures = AppPreferences.getFeatureVisibility();
        ArtworkType typeFilter = artworkTypeFilter.getValue();
        String textFilter = UiUtils.normalizeKey(filterField.getText());
        List<Artwork> filtered = cachedArtworks.stream()
                .filter(a -> typeFilter == null || a.getType() == typeFilter)
                .filter(a -> textFilter.isEmpty() || UiUtils.normalizeKey(a.getTitle()).contains(textFilter))
                .toList();

        if (filtered.isEmpty()) {
            Label empty = new Label((textFilter.isEmpty() && typeFilter == null)
                    ? "Todavía no hay obras en el catálogo."
                    : "No hay obras que coincidan con el filtro.");
            empty.getStyleClass().add("secondary-text");
            listPane.getChildren().add(empty);
            return;
        }

        incrementalList.reset(filtered.size(), i -> buildArtworkRow(filtered.get(i)));
    }

    private HBox buildArtworkRow(Artwork artwork) {
        CoverView cover = new CoverView(
                artwork.getTitle(),
                artwork.getType(),
                artwork.getImage(),
                CoverView.Size.COMPACT);

        Label titleLabel = new Label(artwork.getTitle());
        titleLabel.getStyleClass().add("section-subtitle");
        titleLabel.setTextOverrun(OverrunStyle.ELLIPSIS);
        titleLabel.setMaxWidth(Double.MAX_VALUE);

        Label typeBadge = new Label(Formats.formatArtworkType(artwork.getType()));
        typeBadge.getStyleClass().addAll("type-chip", Formats.typeChipStyleClass(artwork.getType()));

        HBox metaRow = new HBox(6, typeBadge);
        metaRow.setAlignment(Pos.CENTER_LEFT);
        String details = Formats.formatArtworkDetails(artwork, activeFeatures);
        if (!details.isBlank()) {
            Label detailsLabel = new Label(details);
            detailsLabel.getStyleClass().add("secondary-text");
            detailsLabel.setTextOverrun(OverrunStyle.ELLIPSIS);
            metaRow.getChildren().add(detailsLabel);
        }

        VBox info = new VBox(4, titleLabel, metaRow);
        info.setAlignment(Pos.CENTER_LEFT);
        info.setMinWidth(0);
        HBox.setHgrow(info, Priority.ALWAYS);

        Button editButton = new Button("Editar");
        editButton.getStyleClass().add("item-edit-button");
        editButton.setMinWidth(Region.USE_PREF_SIZE);
        editButton.setAccessibleText("Editar " + artwork.getTitle());
        editButton.setOnAction(event -> {
            event.consume();
            if (onEditArtwork != null) {
                onEditArtwork.accept(artwork);
            }
        });
        editButton.addEventFilter(MouseEvent.MOUSE_CLICKED, MouseEvent::consume);

        Button deleteButton = new Button("Eliminar");
        deleteButton.getStyleClass().addAll("danger-button", "item-edit-button");
        deleteButton.setMinWidth(Region.USE_PREF_SIZE);
        deleteButton.setAccessibleText("Eliminar " + artwork.getTitle());
        deleteButton.setOnAction(event -> {
            event.consume();
            handleDeleteArtwork(artwork);
        });
        deleteButton.addEventFilter(MouseEvent.MOUSE_CLICKED, MouseEvent::consume);

        HBox row = new HBox(10, cover, info, editButton, deleteButton);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().addAll("checklist-item-row", "clickable-row");
        row.setFocusTraversable(true);
        row.setAccessibleText("Abrir detalle de " + artwork.getTitle());
        Runnable openDetail = () -> {
            if (onOpenArtwork != null) {
                onOpenArtwork.accept(artwork);
            }
        };
        row.setOnMouseClicked(event -> openDetail.run());
        row.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER || event.getCode() == KeyCode.SPACE) {
                event.consume();
                openDetail.run();
            }
        });
        return row;
    }

    private void handleDeleteArtwork(Artwork artwork) {
        boolean confirmed = ConfirmDialog.show(
                getOwnerWindow(),
                "¿Borrar la obra?",
                "Se borrarán «" + artwork.getTitle()
                        + "», todos sus registros y su portada local si no se usa en ningún otro sitio.",
                "Cancelar",
                "Borrar obra",
                true);
        if (!confirmed) {
            return;
        }
        try {
            artworkService.delete(artwork.getArtworkId());
            UiUtils.hideError(statusLabel);
            reloadSectionFromDb();
        } catch (PersistenceException ex) {
            ConfirmDialog.showError(
                    getOwnerWindow(),
                    "Error al borrar la obra",
                    "No se pudo borrar la obra en la base de datos.");
        }
    }

    private List<EntryItem> loadSectionItems(Section section) {
        return switch (section) {
            case CATEGORIES -> artworkService.listAllCategories().stream()
                    .map(name -> new EntryItem(name, null))
                    .toList();
            case FRANCHISES -> artworkService.listAllFranchises().stream()
                    .map(name -> new EntryItem(name, null))
                    .toList();
            case STREAMING -> artworkService.listWhereToSee().stream()
                    .map(w -> new EntryItem(w.getWhereToSee(), w.getImage()))
                    .toList();
            case GAME_PLATFORMS -> artworkService.listGamePlatforms().stream()
                    .map(p -> new EntryItem(p.getGameplatform(), p.getImage()))
                    .toList();
            case ARTWORKS -> List.of();
        };
    }

    private VBox buildItemCard(EntryItem item) {
        String key = UiUtils.normalizeKey(item.name());
        boolean isExpanded = editingItemName != null && UiUtils.normalizeKey(editingItemName).equals(key);

        HBox row = new HBox(10);
        row.setAlignment(Pos.CENTER_LEFT);

        if (activeSection.hasIcons()) {
            row.getChildren().add(PlatformBadge.createIcon(item.name(), item.image(), 24));
        }

        Label nameLabel = new Label(item.name());
        nameLabel.setTextOverrun(OverrunStyle.ELLIPSIS);
        nameLabel.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(nameLabel, Priority.ALWAYS);

        Button editButton = new Button(isExpanded ? "Cerrar" : "Editar");
        editButton.getStyleClass().add("item-edit-button");
        editButton.setMinWidth(Region.USE_PREF_SIZE);
        editButton.setAccessibleText("Editar " + item.name());
        editButton.setOnAction(event -> {
            editingItemName = isExpanded ? null : item.name();
            renderFilteredList();
        });

        Button deleteButton = new Button("Eliminar");
        deleteButton.getStyleClass().addAll("danger-button", "item-edit-button");
        deleteButton.setMinWidth(Region.USE_PREF_SIZE);
        deleteButton.setAccessibleText("Eliminar " + item.name());
        deleteButton.setOnAction(event -> handleDelete(item));

        row.getChildren().addAll(nameLabel, editButton, deleteButton);

        VBox card = new VBox(8, row);
        card.getStyleClass().add("checklist-item-row");
        if (isExpanded) {
            card.getStyleClass().add("checklist-item-row-expanded");
            card.getChildren().add(buildInlineEditor(item));
        }
        return card;
    }

    private VBox buildInlineEditor(EntryItem item) {
        TextField nameField = new TextField(item.name());
        nameField.setPromptText("Nuevo nombre");
        nameField.setAccessibleText("Editar nombre de " + item.name());
        HBox.setHgrow(nameField, Priority.ALWAYS);

        Button saveNameButton = new Button("Guardar");
        saveNameButton.getStyleClass().addAll("primary-button", "item-edit-button");
        saveNameButton.setMinWidth(Region.USE_PREF_SIZE);

        Label editorError = new Label();
        editorError.getStyleClass().add("error-message");
        editorError.setWrapText(true);
        UiUtils.hideError(editorError);

        Runnable saveName = () -> handleRename(item, nameField, editorError);
        nameField.setOnAction(event -> saveName.run());
        saveNameButton.setOnAction(event -> saveName.run());

        HBox nameRow = new HBox(6, nameField, saveNameButton);
        nameRow.setAlignment(Pos.CENTER_LEFT);

        VBox body = new VBox(6, nameRow);
        body.getStyleClass().add("expanded-platform-editor");

        if (activeSection.hasIcons()) {
            TextField urlField = new TextField();
            urlField.setPromptText("https://ejemplo.com/logo.png");
            urlField.setAccessibleText("URL directa del icono");
            HBox.setHgrow(urlField, Priority.ALWAYS);

            Button urlButton = new Button("URL");
            urlButton.getStyleClass().add("item-edit-button");
            urlButton.setMinWidth(Region.USE_PREF_SIZE);
            urlButton.setOnAction(event -> {
                String trimmedUrl = urlField.getText() == null ? "" : urlField.getText().trim();
                if (!(trimmedUrl.startsWith("http://") || trimmedUrl.startsWith("https://"))) {
                    UiUtils.showError(editorError, "Introduce una URL válida (http:// o https://).", urlField);
                    return;
                }
                UiUtils.hideError(editorError);
                runIconTask(item.name(), "Descargando imagen de «" + item.name() + "»…",
                        "No se pudo descargar el icono desde esa URL.", "catalog-icon-download",
                        () -> coverSearchService.downloadToFolder(
                                trimmedUrl, null, item.name(), LocalImageStorage.getPlatformIconsDir()));
            });

            Button fileButton = new Button("Buscar en local");
            fileButton.getStyleClass().add("item-edit-button");
            fileButton.setOnAction(event -> {
                File file = UiUtils.chooseImageFile(getOwnerWindow(), "Elegir imagen para " + item.name());
                if (file != null) {
                    runIconTask(item.name(), "Copiando imagen de «" + item.name() + "»…",
                            "No se pudo copiar la imagen seleccionada.", "catalog-icon-copy",
                            () -> LocalImageStorage.copyToManagedFolder(file, LocalImageStorage.getPlatformIconsDir()));
                }
            });

            Button removeButton = new Button("Quitar imagen");
            removeButton.getStyleClass().addAll("danger-button", "item-edit-button");
            removeButton.setDisable(item.image() == null || item.image().isBlank());
            removeButton.setOnAction(event -> saveIcon(item.name(), null));

            HBox urlRow = new HBox(6, urlField, urlButton);
            urlRow.setAlignment(Pos.CENTER_LEFT);
            HBox imageActionsRow = new HBox(6, fileButton, removeButton);
            imageActionsRow.setAlignment(Pos.CENTER_LEFT);
            body.getChildren().addAll(urlRow, imageActionsRow);
        }

        body.getChildren().add(editorError);
        return body;
    }

    private void handleAdd() {
        if (activeSection == Section.ARTWORKS) {
            if (onCreateArtwork != null) {
                String initialTitle = filterField.getText() == null ? "" : filterField.getText().trim();
                onCreateArtwork.accept(artworkTypeFilter.getValue(), initialTitle);
            }
            return;
        }
        String raw = filterField.getText();
        if (raw == null || raw.isBlank()) {
            filterField.requestFocus();
            return;
        }
        String trimmed = raw.trim();
        try {
            switch (activeSection) {
                case CATEGORIES -> artworkService.addCategory(trimmed);
                case FRANCHISES -> artworkService.addFranchise(trimmed);
                case STREAMING -> artworkService.saveWhereToSee(trimmed, null);
                case GAME_PLATFORMS -> artworkService.saveGamePlatform(trimmed, null);
                case ARTWORKS -> {
                }
            }
            UiUtils.hideError(statusLabel);
            clearFilterSilently();
            reloadSectionFromDb();
        } catch (PersistenceException ex) {
            showStatus("No se pudo guardar el elemento en la base de datos.", true);
        }
    }

    private void handleRename(EntryItem item, TextField nameField, Label editorError) {
        String newName = nameField.getText() == null ? "" : nameField.getText().trim();
        if (newName.isEmpty()) {
            UiUtils.showError(editorError, "El nombre no puede estar vacío.", nameField);
            return;
        }
        try {
            switch (activeSection) {
                case CATEGORIES -> artworkService.renameCategory(item.name(), newName);
                case FRANCHISES -> artworkService.renameFranchise(item.name(), newName);
                case STREAMING -> artworkService.renameWhereToSee(item.name(), newName);
                case GAME_PLATFORMS -> artworkService.renameGamePlatform(item.name(), newName);
                case ARTWORKS -> {
                }
            }
            editingItemName = null;
            UiUtils.hideError(statusLabel);
            reloadSectionFromDb();
        } catch (PersistenceException ex) {
            UiUtils.showError(editorError, "No se pudo renombrar en la base de datos.", nameField);
        } catch (IllegalArgumentException ex) {
            String message = "Ya existe " + (activeSection == Section.STREAMING ? "un " : "una ")
                    + activeSection.singular + " llamada «" + newName + "» o el nombre no es válido.";
            UiUtils.showError(editorError, message, nameField);
        }
    }

    private void handleDelete(EntryItem item) {
        String extra = activeSection.hasIcons()
                ? " y su imagen local si no se usa en ningún otro sitio."
                : " y se quitará de todas las obras que la tengan.";
        boolean confirmed = ConfirmDialog.show(
                getOwnerWindow(),
                "¿Eliminar " + activeSection.singular + "?",
                "Se eliminará «" + item.name() + "» del catálogo" + extra,
                "Cancelar",
                "Eliminar",
                true);
        if (!confirmed) {
            return;
        }
        try {
            switch (activeSection) {
                case CATEGORIES -> artworkService.deleteCategory(item.name());
                case FRANCHISES -> artworkService.deleteFranchise(item.name());
                case STREAMING -> artworkService.deleteWhereToSee(item.name());
                case GAME_PLATFORMS -> artworkService.deleteGamePlatform(item.name());
                case ARTWORKS -> {
                }
            }
            if (editingItemName != null
                    && UiUtils.normalizeKey(editingItemName).equals(UiUtils.normalizeKey(item.name()))) {
                editingItemName = null;
            }
            UiUtils.hideError(statusLabel);
            reloadSectionFromDb();
        } catch (PersistenceException ex) {
            ConfirmDialog.showError(
                    getOwnerWindow(),
                    "Error al eliminar",
                    "No se pudo eliminar el elemento en la base de datos.");
        }
    }

    private void runIconTask(
            String name,
            String progressMessage,
            String errorMessage,
            String threadName,
            Callable<String> action) {
        showStatus(progressMessage, false);
        Task<String> task = new Task<>() {
            @Override
            protected String call() throws Exception {
                return action.call();
            }
        };
        task.setOnSucceeded(event -> {
            String storedPath = task.getValue();
            if (saveIcon(name, storedPath)) {
                UiUtils.hideError(statusLabel);
            } else if (storedPath != null && !storedPath.isBlank()) {
                artworkService.deleteImageIfUnused(storedPath);
            }
        });
        task.setOnFailed(event -> showStatus(errorMessage, true));
        UiUtils.runDaemonTask(task, threadName);
    }

    private boolean saveIcon(String name, String path) {
        try {
            if (activeSection == Section.GAME_PLATFORMS) {
                artworkService.saveGamePlatform(name, path);
            } else {
                artworkService.saveWhereToSee(name, path);
            }
            if (path != null && !path.isBlank()) {
                UiUtils.invalidateImageCache(path);
            }
            reloadSectionFromDb();
            return true;
        } catch (PersistenceException ex) {
            showStatus("No se pudo guardar el icono en la base de datos.", true);
            return false;
        }
    }

    private void showStatus(String message, boolean isError) {
        statusLabel.setText(message);
        statusLabel.getStyleClass().removeAll("secondary-text", "error-message");
        statusLabel.getStyleClass().add(isError ? "error-message" : "secondary-text");
        statusLabel.setVisible(true);
        statusLabel.setManaged(true);
    }

    private Window getOwnerWindow() {
        return getScene() != null ? getScene().getWindow() : null;
    }
}
