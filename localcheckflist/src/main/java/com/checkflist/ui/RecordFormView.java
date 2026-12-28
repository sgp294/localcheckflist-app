package com.checkflist.ui;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import com.checkflist.model.Artwork;
import com.checkflist.model.ArtworkType;
import com.checkflist.model.ReviewRecord;
import com.checkflist.model.ReviewState;
import com.checkflist.service.ArtworkService;
import com.checkflist.service.PersistenceException;
import com.checkflist.service.ReviewService;

import javafx.animation.PauseTransition;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.util.Duration;

/**
 * Embedded view in the main window for creating a consumption record. In
 * catalog mode it shows a filterable list of artworks with quick type filters,
 * live search, direct {@code + Crear «…»} chained creation, and unsaved-changes
 * protection.
 */
public class RecordFormView extends BorderPane {

    private static final double ARTWORKS_COLUMN_WIDTH = 350;
    private static final double MAX_SIMPLE_WIDTH = 720;

    private final ArtworkService artworkService;
    private final ReviewService reviewService;
    private final ReviewState defaultState;
    private final boolean catalogMode;
    private final BiConsumer<ArtworkType, String> onRequestNewArtwork;
    private final Consumer<Artwork> onRequestEditArtwork;
    private final Consumer<ReviewRecord> onSave;
    private final Runnable onBack;

    private final List<Artwork> allArtworks = new ArrayList<>();
    private final TextField searchArtworkField = new TextField();
    private final ToggleGroup typeFilterGroup = new ToggleGroup();
    private final ToggleButton allTypesChip = new ToggleButton("Todo");
    private final Map<ArtworkType, ToggleButton> typeChips = new EnumMap<>(ArtworkType.class);
    private final Button quickCreateArtworkButton = new Button();
    private final VBox artworksList = new VBox(8);
    private final UiUtils.BatchLoader batchLoader = new UiUtils.BatchLoader();
    private UiUtils.IncrementalList incrementalList;
    private final PauseTransition searchDebounce = new PauseTransition(Duration.millis(150));
    private ScrollPane artworksScroll;
    private FeatureVisibilityConfig activeFeatures = FeatureVisibilityConfig.allEnabled();
    private HBox selectedItemNode;
    private boolean suppressSearchListener;

    private Artwork selectedArtwork;
    private final TextField selectedArtworkField = new TextField();
    private final RecordEditorPane editor;
    private boolean savedSuccessfully;

    private RecordFormView(
            ArtworkService artworkService,
            ReviewService reviewService,
            Artwork artwork,
            ReviewState defaultState,
            boolean catalogMode,
            BiConsumer<ArtworkType, String> onRequestNewArtwork,
            Consumer<Artwork> onRequestEditArtwork,
            Consumer<ReviewRecord> onSave,
            Runnable onBack) {
        this.artworkService = Objects.requireNonNull(artworkService, "Artwork service is required");
        this.reviewService = Objects.requireNonNull(reviewService, "Review service is required");
        this.selectedArtwork = artwork;
        this.defaultState = defaultState == null ? ReviewState.DONE : defaultState;
        this.catalogMode = catalogMode;
        this.onRequestNewArtwork = onRequestNewArtwork;
        this.onRequestEditArtwork = onRequestEditArtwork;
        this.onSave = Objects.requireNonNull(onSave, "Save callback is required");
        this.onBack = Objects.requireNonNull(onBack, "Back callback is required");
        this.editor = new RecordEditorPane(artworkService);
        this.searchDebounce.setOnFinished(event -> renderArtworksList());

        sceneProperty().addListener((obs, previous, next) -> {
            if (next == null) {
                cancelPendingWork();
            }
        });

        buildLayout();
    }

    private void cancelPendingWork() {
        searchDebounce.stop();
        if (incrementalList != null) {
            incrementalList.cancel();
        }
        batchLoader.cancel();
    }

    /** Opens the view from the catalog, allowing artwork selection, chained creation, or editing. */
    public static RecordFormView forCreateFromCatalog(
            ArtworkService artworkService,
            ReviewService reviewService,
            ReviewState defaultState,
            BiConsumer<ArtworkType, String> onRequestNewArtwork,
            Consumer<Artwork> onRequestEditArtwork,
            Consumer<ReviewRecord> onSave,
            Runnable onBack) {
        return new RecordFormView(
                artworkService,
                reviewService,
                null,
                defaultState,
                true,
                onRequestNewArtwork,
                onRequestEditArtwork,
                onSave,
                onBack);
    }

    /** Creates the view for adding a new record to a specific artwork. */
    public static RecordFormView forCreate(
            ArtworkService artworkService,
            ReviewService reviewService,
            Artwork artwork,
            Consumer<ReviewRecord> onSave,
            Runnable onBack) {
        Objects.requireNonNull(artwork, "Artwork is required");
        return new RecordFormView(
                artworkService,
                reviewService,
                artwork,
                ReviewState.DONE,
                false,
                null,
                null,
                onSave,
                onBack);
    }

    /** Reloads the artworks list and selects the newly created artwork. */
    public void selectCreatedArtwork(Artwork artwork) {
        if (!catalogMode || artwork == null) {
            return;
        }
        searchDebounce.stop();
        suppressSearchListener = true;
        try {
            searchArtworkField.clear();
        } finally {
            suppressSearchListener = false;
        }
        ArtworkType activeFilter = getSelectedTypeFilter();
        if (activeFilter != null && activeFilter != artwork.getType()) {
            allTypesChip.setSelected(true);
        }
        reloadArtworks(artwork.getArtworkId());
    }

    /** Reloads the list after editing an artwork while preserving filter and selection. */
    public void refreshArtworksAfterEdit(Artwork edited) {
        if (!catalogMode) {
            return;
        }
        Integer selectedId = selectedArtwork != null ? selectedArtwork.getArtworkId() : null;
        if (edited != null && selectedId != null && selectedId.equals(edited.getArtworkId())) {
            selectedArtwork = edited;
        }
        reloadArtworks(selectedId);
    }

    /** Indicates whether there are unsaved modifications in the record editor. */
    public boolean hasUnsavedChanges() {
        return !savedSuccessfully && editor.hasUnsavedChanges();
    }

    /** Prompts before discarding unsaved record changes when closing the view. */
    public boolean confirmClose() {
        if (!hasUnsavedChanges()) {
            return true;
        }
        return ConfirmDialog.show(
                getOwnerWindow(),
                "¿Descartar cambios?",
                "Hay cambios sin guardar en el registro. Si sales ahora, se perderán.",
                "Seguir editando",
                "Descartar",
                true);
    }

    private void buildLayout() {
        VBox formPanel = buildFormPanel();
        Label header = new Label("Nuevo registro");
        header.getStyleClass().add("modal-title");
        VBox.setVgrow(formPanel, Priority.ALWAYS);

        if (catalogMode) {
            VBox rightColumn = new VBox(12, header, formPanel);
            rightColumn.setMinWidth(0);
            rightColumn.setMinHeight(0);
            HBox.setHgrow(rightColumn, Priority.ALWAYS);

            HBox masterDetail = new HBox(16, buildArtworksColumn(), rightColumn);
            masterDetail.getStyleClass().add("master-detail-pane");
            masterDetail.setMinHeight(0);

            setCenter(masterDetail);
            reloadArtworks(null);
        } else {
            Button backButton = new Button("← Volver");
            backButton.setAccessibleText("Volver a la ficha de la obra");
            backButton.setOnAction(event -> onBack.run());

            HBox navBar = new HBox(backButton);
            navBar.setAlignment(Pos.CENTER_LEFT);

            VBox body = new VBox(14, navBar, header, formPanel);
            body.setMaxWidth(MAX_SIMPLE_WIDTH);
            body.getStyleClass().add("detail-body");
            body.setMinHeight(0);
            HBox.setHgrow(body, Priority.ALWAYS);

            HBox wrapper = new HBox(body);
            wrapper.setAlignment(Pos.TOP_CENTER);
            wrapper.getStyleClass().add("center-container");
            setCenter(wrapper);
        }
    }

    private VBox buildArtworksColumn() {
        Button addArtworkButton = new Button("+ Añadir obra");
        addArtworkButton.getStyleClass().add("primary-button");
        addArtworkButton.setMaxWidth(Double.MAX_VALUE);
        addArtworkButton.setAccessibleText("Añadir una nueva obra al catálogo");
        addArtworkButton.setOnAction(event -> requestNewArtwork(getSearchTextTrimmed()));

        searchArtworkField.setPromptText("Buscar obra por título");
        searchArtworkField.setAccessibleText("Filtrar obras por título");
        searchArtworkField.textProperty().addListener((obs, previous, next) -> {
            if (!suppressSearchListener) {
                searchDebounce.playFromStart();
            }
        });

        quickCreateArtworkButton.getStyleClass().add("relation-picker-quick-create");
        quickCreateArtworkButton.setMaxWidth(Double.MAX_VALUE);
        quickCreateArtworkButton.setVisible(false);
        quickCreateArtworkButton.setManaged(false);

        FlowPane typeFiltersRow = buildQuickTypeFilters();

        artworksScroll = UiUtils.createVerticalScroll(artworksList, false);
        VBox.setVgrow(artworksScroll, Priority.ALWAYS);
        incrementalList = new UiUtils.IncrementalList(
                batchLoader,
                artworksList,
                artworksScroll,
                UiUtils.IncrementalList.DEFAULT_PAGE_SIZE);

        Button backButton = new Button("← Volver");
        backButton.setMaxWidth(Double.MAX_VALUE);
        backButton.setAccessibleText("Volver a la lista de obras");
        backButton.setOnAction(event -> onBack.run());

        VBox column = new VBox(
                10,
                addArtworkButton,
                typeFiltersRow,
                searchArtworkField,
                quickCreateArtworkButton,
                artworksScroll,
                backButton);
        column.setMinWidth(ARTWORKS_COLUMN_WIDTH);
        column.setPrefWidth(ARTWORKS_COLUMN_WIDTH);
        column.setMaxWidth(ARTWORKS_COLUMN_WIDTH);
        column.setMinHeight(0);
        return column;
    }

    private FlowPane buildQuickTypeFilters() {
        FlowPane row = new FlowPane(6, 6);
        row.setAlignment(Pos.CENTER_LEFT);

        configureTypeChip(allTypesChip, null);
        allTypesChip.setSelected(true);
        row.getChildren().add(allTypesChip);

        for (ArtworkType type : ArtworkType.values()) {
            ToggleButton chip = new ToggleButton(switch (type) {
                case FILM -> "Películas";
                case SERIE -> "Series";
                case VIDEOGAME -> "Videojuegos";
                case BOOK -> "Libros";
            });
            configureTypeChip(chip, type);
            typeChips.put(type, chip);
            row.getChildren().add(chip);
        }

        typeFilterGroup.selectedToggleProperty().addListener((obs, previous, next) -> renderArtworksList());
        return row;
    }

    private void configureTypeChip(ToggleButton chip, ArtworkType type) {
        chip.setToggleGroup(typeFilterGroup);
        chip.setUserData(type);
        chip.getStyleClass().add("quick-type-chip");
        chip.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            if (chip.isSelected()) {
                event.consume();
            }
        });
    }

    private ArtworkType getSelectedTypeFilter() {
        var selected = typeFilterGroup.getSelectedToggle();
        return selected == null ? null : (ArtworkType) selected.getUserData();
    }

    private String getSearchTextTrimmed() {
        String raw = searchArtworkField.getText();
        return raw == null ? "" : raw.trim();
    }

    private void requestNewArtwork(String initialTitle) {
        if (onRequestNewArtwork != null) {
            onRequestNewArtwork.accept(getSelectedTypeFilter(), initialTitle);
        }
    }

    private VBox buildFormPanel() {
        selectedArtworkField.setEditable(false);
        selectedArtworkField.setFocusTraversable(false);
        selectedArtworkField.setPromptText("Elige la obra que vas a valorar");
        selectedArtworkField.setAccessibleText("Obra seleccionada");
        updateSelectedArtworkField();

        editor.setMinReviewHeight(56);
        editor.setArtworkType(selectedArtwork != null ? selectedArtwork.getType() : null);
        editor.initForNew(defaultState);

        Button cancelButton = new Button("Cancelar");
        cancelButton.setOnAction(event -> onBack.run());

        Button saveButton = new Button("Guardar registro");
        saveButton.getStyleClass().add("primary-button");
        saveButton.setOnAction(event -> save());

        HBox buttonsRow = new HBox(10, cancelButton, saveButton);
        buttonsRow.setAlignment(Pos.CENTER_RIGHT);

        VBox formFields = new VBox(12,
                UiUtils.createFieldGroup("Obra", selectedArtworkField),
                editor);
        formFields.setMinWidth(0);

        ScrollPane formScroll = UiUtils.createVerticalScroll(formFields, false);
        formScroll.setMinHeight(0);
        VBox.setVgrow(formScroll, Priority.ALWAYS);

        VBox panel = new VBox(12, formScroll, buttonsRow);
        panel.getStyleClass().add("form-panel");
        panel.setMinHeight(0);
        return panel;
    }

    private void reloadArtworks(Integer idToSelect) {
        allArtworks.clear();
        try {
            Set<Integer> activePendingIds = reviewService.listActivePendingArtworkIds();
            for (Artwork artwork : artworkService.listAll()) {
                if (!activePendingIds.contains(artwork.getArtworkId())) {
                    allArtworks.add(artwork);
                }
            }
        } catch (PersistenceException ex) {
            editor.showError("No se pudieron cargar las obras desde la base de datos.", null);
        }
        Integer targetId = idToSelect != null
                ? idToSelect
                : (selectedArtwork != null ? selectedArtwork.getArtworkId() : null);
        selectedArtwork = targetId == null ? null : allArtworks.stream()
                .filter(a -> targetId.equals(a.getArtworkId()))
                .findFirst()
                .orElse(null);
        updateSelectedArtworkField();
        editor.setArtworkType(selectedArtwork != null ? selectedArtwork.getType() : null);
        renderArtworksList();
    }

    private void renderArtworksList() {
        searchDebounce.stop();
        activeFeatures = AppPreferences.getFeatureVisibility();
        selectedItemNode = null;

        String rawSearch = getSearchTextTrimmed();
        String filter = UiUtils.normalizeKey(rawSearch);
        ArtworkType typeFilter = getSelectedTypeFilter();
        List<Artwork> visible = allArtworks.stream()
                .filter(a -> typeFilter == null || a.getType() == typeFilter)
                .filter(a -> filter.isEmpty() || UiUtils.normalizeKey(a.getTitle()).contains(filter))
                .toList();

        boolean exactMatchExists = !filter.isEmpty() && visible.stream()
                .anyMatch(a -> UiUtils.normalizeKey(a.getTitle()).equals(filter));
        boolean showQuickCreate = !rawSearch.isEmpty() && !exactMatchExists && onRequestNewArtwork != null;
        quickCreateArtworkButton.setVisible(showQuickCreate);
        quickCreateArtworkButton.setManaged(showQuickCreate);
        if (showQuickCreate) {
            quickCreateArtworkButton.setText("+ Crear «" + rawSearch + "»");
            quickCreateArtworkButton.setAccessibleText("Crear nueva obra " + rawSearch);
            quickCreateArtworkButton.setOnAction(event -> requestNewArtwork(rawSearch));
        }

        if (artworksScroll != null) {
            artworksScroll.setVvalue(0);
        }

        if (visible.isEmpty()) {
            incrementalList.cancel();
            artworksList.getChildren().clear();
            boolean hasFilter = !filter.isEmpty() || typeFilter != null;
            Label empty = new Label(hasFilter
                    ? "No hay obras que coincidan con los filtros."
                    : "Todavía no hay obras. Pulsa «Añadir obra».");
            empty.getStyleClass().add("muted-text");
            empty.setWrapText(true);
            artworksList.getChildren().add(empty);
            return;
        }

        incrementalList.reset(visible.size(), i -> createArtworkItem(visible.get(i)));
    }

    private HBox createArtworkItem(Artwork artwork) {
        CoverView cover = new CoverView(
                artwork.getTitle(),
                artwork.getType(),
                artwork.getImage(),
                CoverView.Size.COMPACT);

        Label title = new Label(artwork.getTitle());
        title.getStyleClass().add("record-status");
        title.setTextOverrun(OverrunStyle.ELLIPSIS);
        title.setMinWidth(0);
        title.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(title, Priority.ALWAYS);

        Button editButton = new Button("Editar");
        editButton.getStyleClass().add("item-edit-button");
        editButton.setMinWidth(Region.USE_PREF_SIZE);
        editButton.setAccessibleText("Editar obra " + artwork.getTitle());
        editButton.setOnAction(event -> {
            event.consume();
            if (onRequestEditArtwork != null) {
                onRequestEditArtwork.accept(artwork);
            }
        });
        editButton.addEventFilter(MouseEvent.MOUSE_CLICKED, MouseEvent::consume);

        HBox titleRow = new HBox(8, title, editButton);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        titleRow.setMaxWidth(Double.MAX_VALUE);

        Label typeChip = new Label(Formats.formatArtworkType(artwork.getType()));
        typeChip.getStyleClass().addAll("type-chip", Formats.typeChipStyleClass(artwork.getType()));
        typeChip.setMinWidth(Region.USE_PREF_SIZE);

        HBox metaRow = new HBox(6, typeChip);
        metaRow.setAlignment(Pos.CENTER_LEFT);
        if (activeFeatures.showFranchises()
                && artwork.getFranchises() != null
                && !artwork.getFranchises().isEmpty()) {
            Label franchise = new Label(artwork.getFranchises().get(0).getFranchise());
            franchise.getStyleClass().add("secondary-text");
            franchise.setTextOverrun(OverrunStyle.ELLIPSIS);
            franchise.setMinWidth(0);
            HBox.setHgrow(franchise, Priority.ALWAYS);
            metaRow.getChildren().add(franchise);
        }

        VBox infoColumn = new VBox(5, titleRow, metaRow);
        infoColumn.setAlignment(Pos.TOP_LEFT);
        infoColumn.setMinWidth(0);
        HBox.setHgrow(infoColumn, Priority.ALWAYS);

        HBox item = new HBox(10, cover, infoColumn);
        item.setAlignment(Pos.TOP_LEFT);
        item.getStyleClass().add("side-list-item");
        item.setFocusTraversable(true);
        if (selectedArtwork != null && Objects.equals(selectedArtwork.getArtworkId(), artwork.getArtworkId())) {
            item.getStyleClass().add("side-list-item-selected");
            selectedItemNode = item;
        }

        Runnable select = () -> {
            if (selectedItemNode != null && selectedItemNode != item) {
                selectedItemNode.getStyleClass().remove("side-list-item-selected");
            }
            selectedArtwork = artwork;
            selectedItemNode = item;
            if (!item.getStyleClass().contains("side-list-item-selected")) {
                item.getStyleClass().add("side-list-item-selected");
            }
            updateSelectedArtworkField();
            editor.setArtworkType(artwork.getType());
            editor.hideError();
        };

        item.setOnMouseClicked(event -> select.run());
        item.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER || event.getCode() == KeyCode.SPACE) {
                event.consume();
                select.run();
            }
        });
        return item;
    }

    private void updateSelectedArtworkField() {
        if (selectedArtwork == null) {
            selectedArtworkField.clear();
        } else {
            selectedArtworkField.setText(selectedArtwork.getTitle()
                    + " (" + Formats.formatArtworkType(selectedArtwork.getType()) + ")");
        }
    }

    private void save() {
        if (selectedArtwork == null) {
            editor.showError("Elige una obra de la lista de la izquierda o pulsa «Añadir obra».", searchArtworkField);
            return;
        }
        Optional<RecordEditorPane.Values> valuesOpt = editor.validateAndCollect();
        if (valuesOpt.isEmpty()) {
            return;
        }
        RecordEditorPane.Values v = valuesOpt.get();
        try {
            ReviewRecord saved = reviewService.create(
                    selectedArtwork.getArtworkId(),
                    v.state(),
                    v.beginDate(),
                    v.endDate(),
                    v.rating(),
                    v.review(),
                    v.partLabel(),
                    v.whereToSee(),
                    v.gamePlatform(),
                    v.bookFormat());
            editor.markSaved();
            savedSuccessfully = true;
            onSave.accept(saved);
        } catch (IllegalStateException ex) {
            editor.showError(
                    "Esta obra ya tiene un registro pendiente o en curso.",
                    editor.getStateFocusControl());
        } catch (PersistenceException | IllegalArgumentException ex) {
            editor.showError("No se pudo guardar el registro en la base de datos.", null);
        }
    }

    private Window getOwnerWindow() {
        return getScene() != null ? getScene().getWindow() : null;
    }
}
