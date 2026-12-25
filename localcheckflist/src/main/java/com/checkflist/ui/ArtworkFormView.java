package com.checkflist.ui;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.Function;

import com.checkflist.model.Artwork;
import com.checkflist.model.ArtworkType;
import com.checkflist.model.Book;
import com.checkflist.model.BookFormat;
import com.checkflist.model.Category;
import com.checkflist.model.Film;
import com.checkflist.model.Franchise;
import com.checkflist.model.GamePlatform;
import com.checkflist.model.Serie;
import com.checkflist.model.Videogame;
import com.checkflist.model.WhereToSee;
import com.checkflist.service.ArtworkService;
import com.checkflist.service.CoverSearchService;
import com.checkflist.service.LocalImageStorage;
import com.checkflist.service.PersistenceException;
import com.checkflist.service.WebCoverResult;

import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.stage.Window;

/**
 * Embedded 3-column resizable view for creating or editing an artwork:
 * cover preview / web search (left), main form (center), and 3-tab selection
 * panel (right).
 */
public class ArtworkFormView extends StackPane {

    private record ArtworkDraft(
            ArtworkType type,
            String title,
            List<Category> categories,
            List<Franchise> franchises,
            Integer duration,
            Integer seasons,
            Integer episodes,
            Integer pages,
            Integer chapters,
            List<BookFormat> formats,
            List<WhereToSee> whereToSee,
            List<GamePlatform> gamePlatforms) {
    }

    private static final double PREVIEW_COVER_WIDTH = 140;
    private static final double PREVIEW_COVER_HEIGHT = 202;

    private final ArtworkService artworkService;
    private final CoverSearchService coverSearchService = new CoverSearchService();
    private final Artwork existingArtwork;
    private final Consumer<Artwork> onSave;
    private final Runnable onBack;

    // Column 1: cover preview + action buttons + embedded web search
    private final StackPane previewContainer = new StackPane();
    private final Button zoomablePreviewButton = new Button();
    private final Label imagePathLabel = new Label("Sin imagen guardada");
    private final Button webSearchButton = new Button("Buscar en internet");
    private final Button localFileButton = new Button("Buscar en local");
    private final Button removeImageButton = new Button("Quitar");
    private final CoverSearchPane webSearchPane;
    private final Button backButton = new Button("← Volver");

    // Column 2: center form
    private final SegmentedSelector<ArtworkType> typeSelector = SegmentedSelector.forArtworkType(ArtworkType.FILM);
    private final TextField titleField = new TextField();
    private final Label imageStatusLabel = new Label();
    private final VBox typeSpecificSection = new VBox(12);
    private final TextField durationField = new TextField();
    private final TextField seasonsField = new TextField();
    private final TextField episodesField = new TextField();
    private final TextField pagesField = new TextField();
    private final TextField chaptersField = new TextField();

    private final FlowPane categoryChips = new FlowPane(6, 6);
    private final FlowPane franchiseChips = new FlowPane(6, 6);
    private final Label thirdSectionLabel = new Label("Dónde ver");
    private final FlowPane thirdSectionChips = new FlowPane(6, 6);

    private final Label errorLabel = new Label();
    private final Button cancelButton = new Button("Cancelar");
    private final Button saveButton = new Button("Guardar obra");

    // Column 3: 3-tab side panel
    private final ToggleGroup sideTabGroup = new ToggleGroup();
    private final ToggleButton categoriesTabButton = createSideTabButton("Categorías");
    private final ToggleButton franchisesTabButton = createSideTabButton("Franquicias");
    private final ToggleButton thirdTabButton = createSideTabButton("Plataformas");
    private final StackPane sideTabContentHost = new StackPane();
    private VBox categoriesTabContent;
    private VBox franchisesTabContent;
    private VBox thirdTabContent;

    private final TextField categoriesFilter = new TextField();
    private final VBox categoriesListPane = new VBox(6);
    private final TextField franchisesFilter = new TextField();
    private final VBox franchisesListPane = new VBox(6);
    private final Button addThirdButton = new Button("+ Añadir");
    private final TextField thirdFilter = new TextField();
    private final VBox thirdListPane = new VBox(6);
    private final Label thirdIconStatusLabel = new Label();

    private final CoverLightbox coverLightbox = new CoverLightbox();

    // Selected state (kept in sync between form chips and side tabs)
    private final Map<String, String> selectedCategories = new LinkedHashMap<>();
    private final Map<String, String> selectedFranchises = new LinkedHashMap<>();
    private final Map<String, String> selectedWhereToSee = new LinkedHashMap<>();
    private final Map<String, String> selectedGamePlatforms = new LinkedHashMap<>();
    private final Set<BookFormat> selectedBookFormats = EnumSet.noneOf(BookFormat.class);

    private File selectedImageFile;
    private WebCoverResult selectedWebCover;
    private Image selectedWebThumbnail;
    private Image currentPreviewImage;
    private String currentImagePath;
    private String imageError;
    private String editingPlatformName;
    private boolean editingPlatformIsGame;
    private boolean copyInProgress;

    private ArtworkFormView(
            ArtworkService artworkService,
            ArtworkType defaultType,
            Artwork existingArtwork,
            Consumer<Artwork> onSave,
            Runnable onBack) {
        this.artworkService = Objects.requireNonNull(artworkService, "Artwork service is required");
        this.existingArtwork = existingArtwork;
        this.onSave = Objects.requireNonNull(onSave, "Save callback is required");
        this.onBack = Objects.requireNonNull(onBack, "Back callback is required");
        this.webSearchPane = new CoverSearchPane(coverSearchService, this::onWebCoverSelected);

        setMinHeight(0);
        sceneProperty().addListener((obs, previous, next) -> {
            if (next == null) {
                webSearchPane.cancel();
            }
        });

        buildLayout(defaultType, existingArtwork != null);
    }

    /** Creates the embedded view in artwork creation mode. */
    public static ArtworkFormView forCreate(
            ArtworkService artworkService,
            ArtworkType defaultType,
            Consumer<Artwork> onSave,
            Runnable onBack) {
        return new ArtworkFormView(
                artworkService, defaultType != null ? defaultType : ArtworkType.FILM, null, onSave, onBack);
    }

    /** Creates the embedded view in artwork editing mode. */
    public static ArtworkFormView forEdit(
            ArtworkService artworkService,
            Artwork existing,
            Consumer<Artwork> onSave,
            Runnable onBack) {
        Objects.requireNonNull(existing, "Artwork to edit is required");
        return new ArtworkFormView(artworkService, existing.getType(), existing, onSave, onBack);
    }

    public boolean isCopying() {
        return copyInProgress;
    }

    public boolean isWebSearchOpen() {
        return webSearchPane.isOpen();
    }

    public void closeWebSearch() {
        webSearchPane.close();
    }

    public boolean isCoverLightboxOpen() {
        return coverLightbox.isOpen();
    }

    public void closeCoverLightbox() {
        coverLightbox.close();
    }

    private void buildLayout(ArtworkType defaultType, boolean editing) {
        VBox leftColumn = buildLeftColumn();
        ScrollPane centerColumn = buildCenterColumn(defaultType, editing);
        VBox rightColumn = buildRightColumn();

        if (editing) {
            loadExistingData();
        }
        updateViewForType(typeSelector.getValue());
        updatePreviewAndImageStatus();
        refreshAll();

        SplitPane mainSplit = new SplitPane(leftColumn, centerColumn, rightColumn);
        mainSplit.getStyleClass().add("artwork-form-split");
        mainSplit.setDividerPositions(0.26, 0.72);
        SplitPane.setResizableWithParent(leftColumn, false);
        SplitPane.setResizableWithParent(rightColumn, false);

        getChildren().setAll(mainSplit, coverLightbox);
        if (!editing) {
            Platform.runLater(titleField::requestFocus);
        }
    }

    // =========================================================================
    // Column 1: Image preview + path + action buttons + embedded web search
    // =========================================================================

    private VBox buildLeftColumn() {
        previewContainer.setMinSize(PREVIEW_COVER_WIDTH, PREVIEW_COVER_HEIGHT);
        previewContainer.setPrefSize(PREVIEW_COVER_WIDTH, PREVIEW_COVER_HEIGHT);
        previewContainer.setMaxSize(PREVIEW_COVER_WIDTH, PREVIEW_COVER_HEIGHT);
        previewContainer.getStyleClass().addAll("artwork-cover", "cover-preview");

        Rectangle clip = new Rectangle(PREVIEW_COVER_WIDTH, PREVIEW_COVER_HEIGHT);
        clip.setArcWidth(12);
        clip.setArcHeight(12);
        previewContainer.setClip(clip);

        zoomablePreviewButton.setGraphic(previewContainer);
        zoomablePreviewButton.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        zoomablePreviewButton.getStyleClass().add("zoomable-cover-button");
        zoomablePreviewButton.setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        zoomablePreviewButton.setAccessibleText("Ver portada ampliada");
        zoomablePreviewButton.setOnAction(event -> {
            String title = titleField.getText() == null || titleField.getText().isBlank()
                    ? "Vista previa de portada"
                    : titleField.getText().trim();
            coverLightbox.open(currentPreviewImage, title, this, zoomablePreviewButton);
        });

        HBox previewFrame = new HBox(zoomablePreviewButton);
        previewFrame.setAlignment(Pos.CENTER);

        imagePathLabel.getStyleClass().add("secondary-text");
        imagePathLabel.setWrapText(true);
        imagePathLabel.setMaxWidth(Double.MAX_VALUE);

        webSearchButton.setMaxWidth(Double.MAX_VALUE);
        webSearchButton.setAccessibleText("Buscar portada en internet");
        localFileButton.setMaxWidth(Double.MAX_VALUE);
        localFileButton.setAccessibleText("Elegir archivo de imagen local");
        localFileButton.setOnAction(event -> chooseLocalImage());

        removeImageButton.getStyleClass().add("danger-solid-button");
        removeImageButton.setMaxWidth(Double.MAX_VALUE);
        removeImageButton.setAccessibleText("Quitar la imagen de portada");
        removeImageButton.setOnAction(event -> removeImage());

        VBox imageCard = new VBox(10,
                previewFrame,
                imagePathLabel,
                new VBox(6, webSearchButton, localFileButton, removeImageButton));
        imageCard.getStyleClass().add("form-panel");

        VBox scrollContent = new VBox(10, imageCard, webSearchPane);
        scrollContent.setMinWidth(0);

        ScrollPane leftScroll = UiUtils.createVerticalScroll(scrollContent, false);
        VBox.setVgrow(leftScroll, Priority.ALWAYS);

        webSearchButton.setOnAction(event -> {
            if (webSearchPane.isOpen()) {
                webSearchPane.close();
                leftScroll.setVvalue(0.0);
            } else {
                webSearchPane.open(typeSelector.getValue(), titleField.getText());
                Platform.runLater(() -> leftScroll.setVvalue(1.0));
            }
        });

        backButton.setMaxWidth(Double.MAX_VALUE);
        backButton.setAccessibleText("Volver a la vista anterior");
        backButton.setOnAction(event -> cancelIfAllowed());

        VBox column = new VBox(10, leftScroll, backButton);
        column.getStyleClass().add("artwork-form-left-column");
        column.setMinWidth(210);
        column.setPrefWidth(275);
        column.setMinHeight(0);
        return column;
    }

    // =========================================================================
    // Column 2: Center form
    // =========================================================================

    private ScrollPane buildCenterColumn(ArtworkType defaultType, boolean editing) {
        Label header = new Label(editing ? "Editar obra" : "Nueva obra");
        header.getStyleClass().add("modal-title");

        typeSelector.setFullWidth(true);
        typeSelector.setValue(defaultType);
        typeSelector.setDisable(editing);
        typeSelector.setOnChange(newType -> {
            UiUtils.hideError(errorLabel);
            webSearchPane.setArtworkType(newType);
            updateViewForType(newType);
            refreshAll();
        });

        titleField.setPromptText("Título de la obra");
        durationField.setPromptText("Ej.: 125");
        seasonsField.setPromptText("Ej.: 2");
        episodesField.setPromptText("Ej.: 24");
        pagesField.setPromptText("Ej.: 450");
        chaptersField.setPromptText("Ej.: 32");
        imageStatusLabel.setWrapText(true);

        VBox categoriesSection = buildSelectionSection(
                new Label("Categorías"), categoryChips, () -> openTab(categoriesTabButton, categoriesFilter));
        VBox franchisesSection = buildSelectionSection(
                new Label("Franquicias"), franchiseChips, () -> openTab(franchisesTabButton, franchisesFilter));
        VBox thirdSection = buildSelectionSection(
                thirdSectionLabel, thirdSectionChips,
                () -> openTab(thirdTabButton, typeSelector.getValue() == ArtworkType.BOOK ? null : thirdFilter));

        errorLabel.getStyleClass().add("error-message");
        errorLabel.setWrapText(true);
        UiUtils.hideError(errorLabel);

        cancelButton.setOnAction(event -> cancelIfAllowed());
        saveButton.getStyleClass().add("primary-button");
        saveButton.setOnAction(event -> save());

        HBox actionsRow = new HBox(10, cancelButton, saveButton);
        actionsRow.setAlignment(Pos.CENTER_RIGHT);

        VBox formPanel = new VBox(12,
                UiUtils.createFieldGroup("Tipo", typeSelector, typeSelector.getFocusControl()),
                UiUtils.createFieldGroup("Título", titleField),
                UiUtils.createFieldGroup("Imagen (opcional)", imageStatusLabel, webSearchButton),
                typeSpecificSection,
                categoriesSection,
                franchisesSection,
                thirdSection,
                errorLabel,
                actionsRow);
        formPanel.getStyleClass().add("form-panel");
        VBox.setVgrow(formPanel, Priority.ALWAYS);

        VBox content = new VBox(10, header, formPanel);
        content.setMinWidth(0);

        ScrollPane scroll = UiUtils.createVerticalScroll(content, true);
        scroll.getStyleClass().add("artwork-form-center-column");
        scroll.setMinWidth(260);
        HBox.setHgrow(scroll, Priority.ALWAYS);
        return scroll;
    }

    private VBox buildSelectionSection(Label label, FlowPane chips, Runnable addAction) {
        label.getStyleClass().add("field-label");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button addButton = new Button("+ Añadir");
        addButton.getStyleClass().add("section-add-button");
        addButton.setMinWidth(Region.USE_PREF_SIZE);
        addButton.setOnAction(event -> addAction.run());

        HBox header = new HBox(8, label, spacer, addButton);
        header.setAlignment(Pos.CENTER_LEFT);

        chips.setAlignment(Pos.CENTER_LEFT);
        return new VBox(6, header, chips);
    }

    // =========================================================================
    // Column 3: 3-tab side panel
    // =========================================================================

    private ToggleButton createSideTabButton(String label) {
        ToggleButton button = new ToggleButton(label);
        button.setToggleGroup(sideTabGroup);
        button.getStyleClass().add("side-panel-tab-button");
        button.setMinWidth(0);
        button.setPrefWidth(0);
        button.setMaxWidth(Double.MAX_VALUE);
        button.setTextOverrun(OverrunStyle.ELLIPSIS);
        HBox.setHgrow(button, Priority.ALWAYS);
        button.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            if (button.isSelected()) {
                event.consume();
            }
        });
        return button;
    }

    private VBox buildRightColumn() {
        categoriesTabContent = buildTextTabContent(
                categoriesFilter, "Filtrar o nueva categoría", categoriesListPane,
                () -> addTextEntry(categoriesFilter, selectedCategories,
                        raw -> artworkService.addCategory(raw).getCategory()));

        franchisesTabContent = buildTextTabContent(
                franchisesFilter, "Filtrar o nueva franquicia", franchisesListPane,
                () -> addTextEntry(franchisesFilter, selectedFranchises,
                        raw -> artworkService.addFranchise(raw).getFranchise()));

        thirdTabContent = buildThirdTabContent();

        HBox tabBar = new HBox(categoriesTabButton, franchisesTabButton, thirdTabButton);
        tabBar.getStyleClass().add("side-panel-tab-bar");
        tabBar.setFillHeight(true);

        sideTabContentHost.setMinHeight(0);
        sideTabContentHost.getChildren().setAll(categoriesTabContent);
        categoriesTabButton.setSelected(true);
        VBox.setVgrow(sideTabContentHost, Priority.ALWAYS);

        sideTabGroup.selectedToggleProperty().addListener((obs, previous, next) -> {
            if (next == categoriesTabButton) {
                sideTabContentHost.getChildren().setAll(categoriesTabContent);
            } else if (next == franchisesTabButton) {
                sideTabContentHost.getChildren().setAll(franchisesTabContent);
            } else if (next == thirdTabButton) {
                sideTabContentHost.getChildren().setAll(thirdTabContent);
            }
        });

        VBox column = new VBox(tabBar, sideTabContentHost);
        column.getStyleClass().add("artwork-right-panel");
        column.setMinWidth(225);
        column.setPrefWidth(295);
        column.setMinHeight(0);
        return column;
    }

    private VBox buildTextTabContent(
            TextField filterField,
            String prompt,
            VBox listPane,
            Runnable addAction) {
        Button addButton = new Button("+ Añadir");
        addButton.getStyleClass().add("primary-button");
        addButton.setMaxWidth(Double.MAX_VALUE);
        addButton.setOnAction(event -> addAction.run());

        filterField.setPromptText(prompt);
        filterField.setAccessibleText(prompt);
        filterField.textProperty().addListener((obs, previous, next) -> refreshSideLists());
        filterField.setOnAction(event -> addAction.run());

        ScrollPane scroll = UiUtils.createVerticalScroll(listPane, false);
        scroll.setMinHeight(0);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        VBox content = new VBox(8, addButton, filterField, scroll);
        content.getStyleClass().add("side-tab-content");
        content.setMinHeight(0);
        return content;
    }

    private VBox buildThirdTabContent() {
        addThirdButton.getStyleClass().add("primary-button");
        addThirdButton.setMaxWidth(Double.MAX_VALUE);
        addThirdButton.setOnAction(event -> addNewPlatform());

        thirdFilter.setPromptText("Filtrar o añadir plataforma");
        thirdFilter.setAccessibleText("Filtrar o añadir plataforma");
        thirdFilter.textProperty().addListener((obs, previous, next) -> refreshThirdList());
        thirdFilter.setOnAction(event -> addNewPlatform());

        thirdIconStatusLabel.getStyleClass().add("secondary-text");
        thirdIconStatusLabel.setWrapText(true);
        UiUtils.hideError(thirdIconStatusLabel);

        ScrollPane scroll = UiUtils.createVerticalScroll(thirdListPane, false);
        scroll.setMinHeight(0);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        VBox content = new VBox(8, addThirdButton, thirdFilter, thirdIconStatusLabel, scroll);
        content.getStyleClass().add("side-tab-content");
        content.setMinHeight(0);
        return content;
    }

    private void openTab(ToggleButton button, TextField focusTarget) {
        button.setSelected(true);
        if (focusTarget != null && focusTarget.isVisible()) {
            focusTarget.requestFocus();
        }
    }

    // =========================================================================
    // Loading and type-specific form updates
    // =========================================================================

    private void loadExistingData() {
        titleField.setText(existingArtwork.getTitle());
        currentImagePath = existingArtwork.getImage();
        loadNamesIntoMap(existingArtwork.getCategories(), Category::getCategory, selectedCategories);
        loadNamesIntoMap(existingArtwork.getFranchises(), Franchise::getFranchise, selectedFranchises);

        switch (existingArtwork) {
            case Film film -> {
                setFloatField(durationField, film.getDuration());
                loadNamesIntoMap(film.getWhereToSee(), WhereToSee::getWhereToSee, selectedWhereToSee);
            }
            case Serie serie -> {
                setFloatField(durationField, serie.getDuration());
                setIntField(seasonsField, serie.getNumSeason());
                setIntField(episodesField, serie.getNumEpisodes());
                loadNamesIntoMap(serie.getWhereToSee(), WhereToSee::getWhereToSee, selectedWhereToSee);
            }
            case Videogame game -> {
                setFloatField(durationField, game.getDuration());
                loadNamesIntoMap(game.getPlatform(), GamePlatform::getGameplatform, selectedGamePlatforms);
            }
            case Book book -> {
                setIntField(pagesField, book.getNumPages());
                setIntField(chaptersField, book.getNumChapters());
                if (book.getFormats() != null) {
                    selectedBookFormats.addAll(book.getFormats());
                }
            }
            default -> {
            }
        }
    }

    private static <T> void loadNamesIntoMap(
            List<T> items,
            Function<T, String> nameGetter,
            Map<String, String> target) {
        if (items == null) {
            return;
        }
        for (T item : items) {
            if (item != null) {
                String name = nameGetter.apply(item);
                if (name != null && !name.isBlank()) {
                    target.put(UiUtils.normalizeKey(name), name.trim());
                }
            }
        }
    }

    private static void setFloatField(TextField field, Float value) {
        if (value != null && value > 0) {
            field.setText(String.valueOf(Math.round(value)));
        }
    }

    private static void setIntField(TextField field, Integer value) {
        if (value != null) {
            field.setText(String.valueOf(value));
        }
    }

    private void updateViewForType(ArtworkType type) {
        typeSpecificSection.getChildren().clear();
        boolean isBook = type == ArtworkType.BOOK;

        switch (type) {
            case FILM -> {
                typeSpecificSection.getChildren().add(UiUtils.createFieldGroup("Duración (minutos)", durationField));
                configureThirdLabels("Dónde ver", "Plataformas", "Filtrar o añadir servicio");
            }
            case SERIE -> {
                typeSpecificSection.getChildren().addAll(
                        UiUtils.createFieldGroup("Duración (minutos)", durationField),
                        createFieldPair("Temporadas", seasonsField, "Episodios", episodesField));
                configureThirdLabels("Dónde ver", "Plataformas", "Filtrar o añadir servicio");
            }
            case VIDEOGAME -> {
                typeSpecificSection.getChildren().add(UiUtils.createFieldGroup("Duración (minutos)", durationField));
                configureThirdLabels("Jugado en", "Plataformas", "Filtrar o añadir consola");
            }
            case BOOK -> {
                typeSpecificSection.getChildren().add(
                        createFieldPair("Páginas", pagesField, "Capítulos", chaptersField));
                configureThirdLabels("Formatos", "Formatos", null);
            }
        }

        addThirdButton.setVisible(!isBook);
        addThirdButton.setManaged(!isBook);
        thirdFilter.setVisible(!isBook);
        thirdFilter.setManaged(!isBook);
        editingPlatformName = null;
    }

    private HBox createFieldPair(String label1, TextField field1, String label2, TextField field2) {
        VBox g1 = UiUtils.createFieldGroup(label1, field1);
        VBox g2 = UiUtils.createFieldGroup(label2, field2);
        HBox.setHgrow(g1, Priority.ALWAYS);
        HBox.setHgrow(g2, Priority.ALWAYS);
        return new HBox(12, g1, g2);
    }

    private void configureThirdLabels(String formLabel, String tabTitle, String prompt) {
        thirdSectionLabel.setText(formLabel);
        thirdTabButton.setText(tabTitle);
        if (prompt != null) {
            thirdFilter.setPromptText(prompt);
        }
    }

    // =========================================================================
    // Synchronization between side lists and form chips
    // =========================================================================

    private void refreshAll() {
        refreshChips();
        refreshSideLists();
    }

    private void refreshChips() {
        refreshTextChips(categoryChips, selectedCategories);
        refreshTextChips(franchiseChips, selectedFranchises);
        refreshThirdChips();
    }

    private void refreshTextChips(FlowPane container, Map<String, String> selection) {
        container.getChildren().clear();
        if (selection.isEmpty()) {
            container.getChildren().add(emptyLabel("Ninguna seleccionada"));
            return;
        }
        for (Map.Entry<String, String> entry : selection.entrySet()) {
            String key = entry.getKey();
            String name = entry.getValue();
            Button chip = new Button(name + "  ×");
            chip.getStyleClass().add("selected-chip");
            chip.setAccessibleText("Quitar " + name);
            chip.setOnAction(event -> {
                selection.remove(key);
                refreshAll();
            });
            container.getChildren().add(chip);
        }
    }

    private void refreshThirdChips() {
        thirdSectionChips.getChildren().clear();
        ArtworkType type = typeSelector.getValue();
        if (type == ArtworkType.BOOK) {
            if (selectedBookFormats.isEmpty()) {
                thirdSectionChips.getChildren().add(emptyLabel("Ninguno seleccionado"));
                return;
            }
            for (BookFormat format : BookFormat.values()) {
                if (selectedBookFormats.contains(format)) {
                    thirdSectionChips.getChildren().add(createIconChip(
                            PlatformBadge.createBookFormatIcon(format, 18),
                            Formats.formatBookFormat(format),
                            () -> {
                                selectedBookFormats.remove(format);
                                refreshThirdChips();
                                refreshThirdList();
                            }));
                }
            }
            return;
        }

        boolean isGame = type == ArtworkType.VIDEOGAME;
        Map<String, String> selection = isGame ? selectedGamePlatforms : selectedWhereToSee;
        if (selection.isEmpty()) {
            thirdSectionChips.getChildren().add(emptyLabel("Ninguna seleccionada"));
            return;
        }
        Map<String, String> images = getPlatformImageMap(isGame);
        for (Map.Entry<String, String> entry : selection.entrySet()) {
            String key = entry.getKey();
            String name = entry.getValue();
            thirdSectionChips.getChildren().add(createIconChip(
                    PlatformBadge.createIcon(name, images.get(key), 18),
                    name,
                    () -> {
                        selection.remove(key);
                        refreshThirdChips();
                        refreshThirdList();
                    }));
        }
    }

    private Button createIconChip(Node icon, String name, Runnable onRemove) {
        HBox content = new HBox(6, icon, new Label(name), new Label("×"));
        content.setAlignment(Pos.CENTER_LEFT);
        Button chip = new Button();
        chip.setGraphic(content);
        chip.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        chip.getStyleClass().addAll("selected-chip", "platform-chip-selected");
        chip.setAccessibleText("Quitar " + name);
        chip.setOnAction(event -> onRemove.run());
        return chip;
    }

    private static Label emptyLabel(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("secondary-text");
        return label;
    }

    private void refreshSideLists() {
        try {
            refreshTextList(
                    categoriesListPane, artworkService.listAllCategories(),
                    categoriesFilter.getText(), selectedCategories, "categoría",
                    name -> confirmDelete("¿Eliminar categoría?",
                            "Se eliminará «" + name + "» del catálogo y se quitará de todas las obras que la tengan.",
                            () -> {
                                try {
                                    artworkService.deleteCategory(name);
                                    selectedCategories.remove(UiUtils.normalizeKey(name));
                                    refreshAll();
                                } catch (PersistenceException ex) {
                                    ConfirmDialog.showError(
                                            getOwnerWindow(),
                                            "Error al eliminar",
                                            "No se pudo eliminar el elemento en la base de datos.");
                                }
                            }));
            refreshTextList(
                    franchisesListPane, artworkService.listAllFranchises(),
                    franchisesFilter.getText(), selectedFranchises, "franquicia",
                    name -> confirmDelete("¿Eliminar franquicia?",
                            "Se eliminará «" + name + "» del catálogo y se quitará de todas las obras que la tengan.",
                            () -> {
                                try {
                                    artworkService.deleteFranchise(name);
                                    selectedFranchises.remove(UiUtils.normalizeKey(name));
                                    refreshAll();
                                } catch (PersistenceException ex) {
                                    ConfirmDialog.showError(
                                            getOwnerWindow(),
                                            "Error al eliminar",
                                            "No se pudo eliminar el elemento en la base de datos.");
                                }
                            }));
            refreshThirdList();
        } catch (PersistenceException ex) {
            UiUtils.showError(
                    errorLabel,
                    "No se pudieron cargar las categorías, franquicias o plataformas desde la base de datos.",
                    null);
        }
    }

    private void refreshTextList(
            VBox target,
            List<String> allItems,
            String filterText,
            Map<String, String> selection,
            String typeName,
            Consumer<String> onDelete) {
        String filter = UiUtils.normalizeKey(filterText);
        List<String> filtered = allItems.stream()
                .filter(n -> filter.isEmpty() || UiUtils.normalizeKey(n).contains(filter))
                .toList();

        target.getChildren().clear();
        if (filtered.isEmpty()) {
            Label empty = new Label(filter.isEmpty()
                    ? "Sin elementos todavía."
                    : "Sin coincidencias. Pulsa «Añadir» para crear.");
            empty.getStyleClass().add("muted-text");
            empty.setWrapText(true);
            target.getChildren().add(empty);
            return;
        }

        for (String name : filtered) {
            String key = UiUtils.normalizeKey(name);
            CheckBox checkBox = new CheckBox();
            checkBox.setSelected(selection.containsKey(key));
            checkBox.setAccessibleText("Seleccionar " + typeName + " " + name);
            checkBox.selectedProperty().addListener((obs, previous, checked) -> {
                if (Boolean.TRUE.equals(checked)) {
                    selection.put(key, name);
                } else {
                    selection.remove(key);
                }
                refreshChips();
            });

            Label label = new Label(name);
            label.setTextOverrun(OverrunStyle.ELLIPSIS);
            label.setMinWidth(0);
            label.setMaxWidth(Double.MAX_VALUE);
            label.setOnMouseClicked(event -> checkBox.setSelected(!checkBox.isSelected()));
            HBox.setHgrow(label, Priority.ALWAYS);

            Button deleteButton = new Button("Eliminar");
            deleteButton.getStyleClass().addAll("danger-button", "item-edit-button");
            deleteButton.setMinWidth(Region.USE_PREF_SIZE);
            deleteButton.setAccessibleText("Eliminar " + typeName + " " + name);
            deleteButton.setOnAction(event -> onDelete.accept(name));

            HBox row = new HBox(8, checkBox, label, deleteButton);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("checklist-item-row");
            target.getChildren().add(row);
        }
    }

    private void refreshThirdList() {
        thirdListPane.getChildren().clear();
        ArtworkType type = typeSelector.getValue();
        if (type == ArtworkType.BOOK) {
            for (BookFormat format : BookFormat.values()) {
                String formatName = Formats.formatBookFormat(format);
                CheckBox checkBox = new CheckBox();
                checkBox.setSelected(selectedBookFormats.contains(format));
                checkBox.setAccessibleText("Seleccionar formato " + formatName);
                checkBox.selectedProperty().addListener((obs, previous, checked) -> {
                    if (Boolean.TRUE.equals(checked)) {
                        selectedBookFormats.add(format);
                    } else {
                        selectedBookFormats.remove(format);
                    }
                    refreshThirdChips();
                });

                Label label = new Label(formatName);
                label.setMaxWidth(Double.MAX_VALUE);
                label.setOnMouseClicked(event -> checkBox.setSelected(!checkBox.isSelected()));
                HBox.setHgrow(label, Priority.ALWAYS);

                HBox row = new HBox(8, checkBox, PlatformBadge.createBookFormatIcon(format, 22), label);
                row.setAlignment(Pos.CENTER_LEFT);
                row.getStyleClass().add("checklist-item-row");
                thirdListPane.getChildren().add(row);
            }
            return;
        }

        boolean isGame = type == ArtworkType.VIDEOGAME;
        String filter = UiUtils.normalizeKey(thirdFilter.getText());
        Map<String, String> selection = isGame ? selectedGamePlatforms : selectedWhereToSee;
        List<PlatformBadge.Item> filtered = loadPlatforms(isGame).stream()
                .filter(i -> filter.isEmpty() || UiUtils.normalizeKey(i.name()).contains(filter))
                .toList();

        if (filtered.isEmpty()) {
            Label empty = new Label(filter.isEmpty()
                    ? "Sin plataformas todavía."
                    : "Sin coincidencias. Pulsa «Añadir» para crear.");
            empty.getStyleClass().add("muted-text");
            empty.setWrapText(true);
            thirdListPane.getChildren().add(empty);
            return;
        }

        for (PlatformBadge.Item item : filtered) {
            String key = UiUtils.normalizeKey(item.name());
            boolean isExpanded = editingPlatformName != null
                    && editingPlatformIsGame == isGame
                    && UiUtils.normalizeKey(editingPlatformName).equals(key);

            CheckBox checkBox = new CheckBox();
            checkBox.setSelected(selection.containsKey(key));
            checkBox.setAccessibleText("Seleccionar " + item.name());
            checkBox.selectedProperty().addListener((obs, previous, checked) -> {
                if (Boolean.TRUE.equals(checked)) {
                    selection.put(key, item.name());
                } else {
                    selection.remove(key);
                }
                refreshThirdChips();
            });

            Runnable toggleEditor = () -> {
                editingPlatformName = isExpanded ? null : item.name();
                editingPlatformIsGame = isGame;
                refreshThirdList();
            };

            Button iconButton = new Button();
            iconButton.setGraphic(PlatformBadge.createIcon(item.name(), item.image(), 22));
            iconButton.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            iconButton.getStyleClass().add("platform-icon-button");
            iconButton.setTooltip(new Tooltip(isExpanded ? "Cerrar edición" : "Editar " + item.name()));
            iconButton.setAccessibleText(isExpanded ? "Cerrar edición de " + item.name() : "Editar " + item.name());
            iconButton.setOnAction(event -> toggleEditor.run());

            Label label = new Label(item.name());
            label.setTextOverrun(OverrunStyle.ELLIPSIS);
            label.setMinWidth(0);
            label.setMaxWidth(Double.MAX_VALUE);
            label.setOnMouseClicked(event -> checkBox.setSelected(!checkBox.isSelected()));
            HBox.setHgrow(label, Priority.ALWAYS);

            Button editButton = new Button(isExpanded ? "Cerrar" : "Editar");
            editButton.getStyleClass().add("item-edit-button");
            editButton.setMinWidth(Region.USE_PREF_SIZE);
            editButton.setAccessibleText(isExpanded ? "Cerrar edición de " + item.name() : "Editar " + item.name());
            editButton.setOnAction(event -> toggleEditor.run());

            Button deleteButton = new Button("Eliminar");
            deleteButton.getStyleClass().addAll("danger-button", "item-edit-button");
            deleteButton.setMinWidth(Region.USE_PREF_SIZE);
            deleteButton.setAccessibleText("Eliminar " + item.name());
            deleteButton.setOnAction(event -> confirmDelete(
                    "¿Eliminar plataforma?",
                    "Se eliminará «" + item.name() + "» del catálogo y su imagen local si no se usa en ningún otro sitio.",
                    () -> {
                        try {
                            if (isGame) {
                                artworkService.deleteGamePlatform(item.name());
                                selectedGamePlatforms.remove(key);
                            } else {
                                artworkService.deleteWhereToSee(item.name());
                                selectedWhereToSee.remove(key);
                            }
                            if (editingPlatformName != null && UiUtils.normalizeKey(editingPlatformName).equals(key)) {
                                editingPlatformName = null;
                            }
                            refreshThirdChips();
                            refreshThirdList();
                        } catch (PersistenceException ex) {
                            ConfirmDialog.showError(
                                    getOwnerWindow(),
                                    "Error al eliminar plataforma",
                                    "No se pudo eliminar la plataforma en la base de datos.");
                        }
                    }));

            HBox actions = new HBox(4, editButton, deleteButton);
            actions.setAlignment(Pos.CENTER_RIGHT);
            actions.setMinWidth(Region.USE_PREF_SIZE);

            HBox row = new HBox(8, checkBox, iconButton, label, actions);
            row.setAlignment(Pos.CENTER_LEFT);

            VBox itemCard = new VBox(8, row);
            itemCard.getStyleClass().add("checklist-item-row");
            if (isExpanded) {
                itemCard.getStyleClass().add("checklist-item-row-expanded");
                itemCard.getChildren().add(buildPlatformEditorBody(item, isGame));
            }
            thirdListPane.getChildren().add(itemCard);
        }
    }

    // =========================================================================
    // Add, inline edit, and delete actions
    // =========================================================================

    private void addTextEntry(
            TextField field,
            Map<String, String> selection,
            Function<String, String> creator) {
        String raw = field.getText();
        if (raw == null || raw.isBlank()) {
            field.requestFocus();
            return;
        }
        String created;
        try {
            created = creator.apply(raw.trim());
        } catch (PersistenceException ex) {
            UiUtils.showError(errorLabel, "No se pudo guardar el elemento en la base de datos.", field);
            return;
        }
        selection.put(UiUtils.normalizeKey(created), created);
        field.clear();
        refreshAll();
    }

    private void addNewPlatform() {
        String raw = thirdFilter.getText();
        if (raw == null || raw.isBlank()) {
            thirdFilter.requestFocus();
            return;
        }
        String trimmed = raw.trim();
        boolean isGame = typeSelector.getValue() == ArtworkType.VIDEOGAME;
        try {
            String img = getPlatformImageMap(isGame).get(UiUtils.normalizeKey(trimmed));
            if (isGame) {
                GamePlatform created = artworkService.saveGamePlatform(trimmed, img);
                selectedGamePlatforms.put(UiUtils.normalizeKey(created.getGameplatform()), created.getGameplatform());
            } else {
                WhereToSee created = artworkService.saveWhereToSee(trimmed, img);
                selectedWhereToSee.put(UiUtils.normalizeKey(created.getWhereToSee()), created.getWhereToSee());
            }
            UiUtils.hideError(thirdIconStatusLabel);
            thirdFilter.clear();
            refreshThirdChips();
            refreshThirdList();
        } catch (PersistenceException ex) {
            showIconStatus("No se pudo guardar la plataforma en la base de datos.", true);
        }
    }

    private void confirmDelete(String title, String message, Runnable action) {
        if (ConfirmDialog.show(getOwnerWindow(), title, message, "Cancelar", "Eliminar", true)) {
            action.run();
        }
    }

    private VBox buildPlatformEditorBody(PlatformBadge.Item item, boolean isGame) {
        TextField nameField = new TextField(item.name());
        nameField.setPromptText("Nombre de la plataforma");
        nameField.setAccessibleText("Editar nombre de " + item.name());
        HBox.setHgrow(nameField, Priority.ALWAYS);

        Button saveNameButton = new Button("Guardar");
        saveNameButton.getStyleClass().addAll("primary-button", "item-edit-button");
        saveNameButton.setMinWidth(Region.USE_PREF_SIZE);

        Label editorError = new Label();
        editorError.getStyleClass().add("error-message");
        editorError.setWrapText(true);
        UiUtils.hideError(editorError);

        Runnable saveName = () -> {
            String newName = nameField.getText() == null ? "" : nameField.getText().trim();
            if (newName.isEmpty()) {
                UiUtils.showError(editorError, "El nombre no puede estar vacío.", nameField);
                return;
            }
            try {
                String oldKey = UiUtils.normalizeKey(item.name());
                String newKey = UiUtils.normalizeKey(newName);
                if (isGame) {
                    GamePlatform renamed = artworkService.renameGamePlatform(item.name(), newName);
                    if (selectedGamePlatforms.remove(oldKey) != null) {
                        selectedGamePlatforms.put(newKey, renamed.getGameplatform());
                    }
                    editingPlatformName = renamed.getGameplatform();
                } else {
                    WhereToSee renamed = artworkService.renameWhereToSee(item.name(), newName);
                    if (selectedWhereToSee.remove(oldKey) != null) {
                        selectedWhereToSee.put(newKey, renamed.getWhereToSee());
                    }
                    editingPlatformName = renamed.getWhereToSee();
                }
                refreshThirdChips();
                refreshThirdList();
            } catch (PersistenceException ex) {
                UiUtils.showError(
                        editorError,
                        "No se pudo renombrar la plataforma en la base de datos.",
                        nameField);
            } catch (IllegalArgumentException ex) {
                String oldKey = UiUtils.normalizeKey(item.name());
                String newKey = UiUtils.normalizeKey(newName);
                boolean nameTaken = !oldKey.equals(newKey) && getPlatformImageMap(isGame).containsKey(newKey);
                String userMessage = nameTaken
                        ? "Ya existe una plataforma llamada «" + newName + "»."
                        : "No se pudo renombrar la plataforma.";
                UiUtils.showError(editorError, userMessage, nameField);
            }
        };
        nameField.setOnAction(event -> saveName.run());
        saveNameButton.setOnAction(event -> saveName.run());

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
                    "No se pudo descargar el icono desde esa URL.", "platform-icon-download", isGame,
                    () -> coverSearchService.downloadToFolder(
                            trimmedUrl, null, item.name(), LocalImageStorage.getPlatformIconsDir()));
        });

        Button fileButton = new Button("Buscar en local");
        fileButton.getStyleClass().add("item-edit-button");
        fileButton.setOnAction(event -> {
            File file = UiUtils.chooseImageFile(getOwnerWindow(), "Elegir imagen para " + item.name());
            if (file != null) {
                runIconTask(item.name(), "Copiando imagen de «" + item.name() + "»…",
                        "No se pudo copiar la imagen de la plataforma.", "platform-icon-copy", isGame,
                        () -> LocalImageStorage.copyToManagedFolder(file, LocalImageStorage.getPlatformIconsDir()));
            }
        });

        Button removeButton = new Button("Quitar imagen");
        removeButton.getStyleClass().addAll("danger-button", "item-edit-button");
        removeButton.setDisable(item.image() == null || item.image().isBlank());
        removeButton.setOnAction(event -> savePlatformIcon(item.name(), null, isGame));

        HBox nameRow = new HBox(6, nameField, saveNameButton);
        nameRow.setAlignment(Pos.CENTER_LEFT);
        HBox urlRow = new HBox(6, urlField, urlButton);
        urlRow.setAlignment(Pos.CENTER_LEFT);
        HBox imageActionsRow = new HBox(6, fileButton, removeButton);
        imageActionsRow.setAlignment(Pos.CENTER_LEFT);

        VBox body = new VBox(6, nameRow, urlRow, imageActionsRow, editorError);
        body.getStyleClass().add("expanded-platform-editor");
        return body;
    }

    private void runIconTask(
            String name,
            String progressMessage,
            String errorMessage,
            String threadName,
            boolean isGame,
            Callable<String> action) {
        showIconStatus(progressMessage, false);
        Task<String> task = new Task<>() {
            @Override
            protected String call() throws Exception {
                return action.call();
            }
        };
        task.setOnSucceeded(event -> {
            if (savePlatformIcon(name, task.getValue(), isGame)) {
                UiUtils.hideError(thirdIconStatusLabel);
            }
        });
        task.setOnFailed(event -> showIconStatus(errorMessage, true));
        UiUtils.runDaemonTask(task, threadName);
    }

    private boolean savePlatformIcon(String name, String path, boolean isGame) {
        try {
            if (isGame) {
                artworkService.saveGamePlatform(name, path);
            } else {
                artworkService.saveWhereToSee(name, path);
            }
            refreshThirdChips();
            refreshThirdList();
            return true;
        } catch (PersistenceException ex) {
            showIconStatus("No se pudo guardar el icono en la base de datos.", true);
            return false;
        }
    }

    private void showIconStatus(String message, boolean isError) {
        thirdIconStatusLabel.setText(message);
        thirdIconStatusLabel.getStyleClass().removeAll("secondary-text", "error-message");
        thirdIconStatusLabel.getStyleClass().add(isError ? "error-message" : "secondary-text");
        thirdIconStatusLabel.setVisible(true);
        thirdIconStatusLabel.setManaged(true);
    }

    // =========================================================================
    // Artwork cover image handling
    // =========================================================================

    private void onWebCoverSelected(WebCoverResult result, Image thumbnail) {
        if (result == null) {
            return;
        }
        selectedWebCover = result;
        selectedWebThumbnail = thumbnail;
        selectedImageFile = null;
        imageError = null;
        updatePreviewAndImageStatus();
    }

    private void chooseLocalImage() {
        File selected = UiUtils.chooseImageFile(getOwnerWindow(), "Elegir imagen de portada");
        if (selected == null) {
            return;
        }
        selectedImageFile = selected;
        selectedWebCover = null;
        selectedWebThumbnail = null;
        imageError = null;
        updatePreviewAndImageStatus();
    }

    private void removeImage() {
        selectedImageFile = null;
        selectedWebCover = null;
        selectedWebThumbnail = null;
        currentImagePath = null;
        imageError = null;
        updatePreviewAndImageStatus();
    }

    private void updatePreviewAndImageStatus() {
        Image image = null;
        String pathText = "Sin imagen guardada";
        boolean hasImage = false;

        if (selectedImageFile != null) {
            hasImage = true;
            pathText = selectedImageFile.getAbsolutePath();
            image = UiUtils.tryLoadImage(selectedImageFile.toURI().toString());
            if (image == null) {
                imageError = "El archivo seleccionado no es una imagen válida.";
            }
        } else if (selectedWebCover != null) {
            hasImage = true;
            pathText = "Pendiente de guardar en " + LocalImageStorage.getCoversDir() + " (" + selectedWebCover.source() + ")";
            image = selectedWebThumbnail;
        } else if (currentImagePath != null && !currentImagePath.isBlank()) {
            hasImage = true;
            String trimmed = currentImagePath.trim();
            if (trimmed.startsWith("http:") || trimmed.startsWith("https:") || trimmed.startsWith("file:")) {
                pathText = trimmed;
            } else {
                Path resolved = LocalImageStorage.resolveLocalPath(trimmed);
                pathText = resolved != null ? resolved.toString() : trimmed;
            }
            image = UiUtils.tryLoadImage(trimmed);
        }

        currentPreviewImage = image;
        if (image != null) {
            ImageView view = new ImageView(image);
            view.setFitWidth(PREVIEW_COVER_WIDTH);
            view.setFitHeight(PREVIEW_COVER_HEIGHT);
            view.setPreserveRatio(true);
            view.setSmooth(true);
            previewContainer.getChildren().setAll(view);
            zoomablePreviewButton.setDisable(false);
            zoomablePreviewButton.setTooltip(new Tooltip("Ver portada ampliada"));
        } else {
            Label empty = new Label(hasImage ? "Sin vista previa" : "Sin imagen");
            empty.getStyleClass().add("muted-text");
            previewContainer.getChildren().setAll(empty);
            zoomablePreviewButton.setDisable(true);
            zoomablePreviewButton.setTooltip(null);
        }

        imagePathLabel.setText(pathText);
        imagePathLabel.setTooltip(hasImage ? new Tooltip(pathText) : null);
        removeImageButton.setDisable(copyInProgress || !hasImage);

        imageStatusLabel.getStyleClass().removeAll("image-status-ok", "muted-text", "error-message");
        if (imageError != null && !imageError.isBlank()) {
            imageStatusLabel.setText(imageError);
            imageStatusLabel.getStyleClass().add("error-message");
        } else if (hasImage) {
            imageStatusLabel.setText("✓ Imagen insertada");
            imageStatusLabel.getStyleClass().add("image-status-ok");
        } else {
            imageStatusLabel.setText("Inserte una imagen en el visor de la izquierda");
            imageStatusLabel.getStyleClass().add("muted-text");
        }
    }

    // =========================================================================
    // Validation and persistence
    // =========================================================================

    private void save() {
        UiUtils.hideError(errorLabel);
        String title = titleField.getText();
        if (title == null || title.isBlank()) {
            UiUtils.showError(errorLabel, "El título es obligatorio.", titleField);
            return;
        }

        ArtworkType type = typeSelector.getValue();
        Integer duration = null;
        Integer seasons = null;
        Integer episodes = null;
        Integer pages = null;
        Integer chapters = null;

        switch (type) {
            case FILM, VIDEOGAME -> {
                Optional<Integer> d = readPositiveInteger(durationField,
                        "La duración debe ser un número entero positivo.");
                if (d == null) {
                    return;
                }
                duration = d.orElse(null);
            }
            case SERIE -> {
                Optional<Integer> d = readPositiveInteger(durationField,
                        "La duración debe ser un número entero positivo.");
                Optional<Integer> s = d == null ? null : readPositiveInteger(seasonsField,
                        "El número de temporadas debe ser un número entero positivo.");
                Optional<Integer> e = s == null ? null : readPositiveInteger(episodesField,
                        "El número de episodios debe ser un número entero positivo.");
                if (e == null) {
                    return;
                }
                duration = d.orElse(null);
                seasons = s.orElse(null);
                episodes = e.orElse(null);
            }
            case BOOK -> {
                Optional<Integer> p = readPositiveInteger(pagesField,
                        "El número de páginas debe ser un número entero positivo.");
                Optional<Integer> c = p == null ? null : readPositiveInteger(chaptersField,
                        "El número de capítulos debe ser un número entero positivo.");
                if (c == null) {
                    return;
                }
                pages = p.orElse(null);
                chapters = c.orElse(null);
            }
        }

        ArtworkDraft draft;
        try {
            draft = new ArtworkDraft(
                    type,
                    title.trim(),
                    artworkService.resolveCategories(new ArrayList<>(selectedCategories.values())),
                    artworkService.resolveFranchises(new ArrayList<>(selectedFranchises.values())),
                    duration, seasons, episodes, pages, chapters,
                    type == ArtworkType.BOOK ? new ArrayList<>(selectedBookFormats) : List.of(),
                    (type == ArtworkType.FILM || type == ArtworkType.SERIE)
                            ? artworkService.resolveWhereToSee(new ArrayList<>(selectedWhereToSee.values()))
                            : List.of(),
                    type == ArtworkType.VIDEOGAME
                            ? artworkService.resolveGamePlatforms(new ArrayList<>(selectedGamePlatforms.values()))
                            : List.of());
        } catch (PersistenceException ex) {
            UiUtils.showError(
                    errorLabel,
                    "No se pudieron guardar las relaciones de la obra en la base de datos.",
                    null);
            return;
        }

        if (selectedImageFile != null) {
            File source = selectedImageFile;
            saveWithImageAsync(
                    () -> LocalImageStorage.copyToManagedFolder(source, LocalImageStorage.getCoversDir()),
                    "cover-copy",
                    "No se pudo copiar la imagen seleccionada.",
                    draft);
        } else if (selectedWebCover != null) {
            WebCoverResult web = selectedWebCover;
            saveWithImageAsync(
                    () -> coverSearchService.downloadToCovers(web.fullUrl(), web.fallbackUrl(), draft.title()),
                    "cover-download",
                    "No se pudo descargar la portada de internet.",
                    draft);
        } else {
            persistArtwork(draft, currentImagePath);
        }
    }

    private void saveWithImageAsync(
            Callable<String> imageAction,
            String threadName,
            String errorMessage,
            ArtworkDraft draft) {
        setCopyInProgress(true);
        Task<String> task = new Task<>() {
            @Override
            protected String call() throws Exception {
                return imageAction.call();
            }
        };
        task.setOnSucceeded(event -> {
            setCopyInProgress(false);
            imageError = null;
            persistArtwork(draft, task.getValue());
        });
        task.setOnFailed(event -> {
            setCopyInProgress(false);
            imageError = errorMessage;
            updatePreviewAndImageStatus();
        });
        UiUtils.runDaemonTask(task, threadName);
    }

    private void persistArtwork(ArtworkDraft draft, String imagePath) {
        Integer id = existingArtwork != null ? existingArtwork.getArtworkId() : null;
        Float durationFloat = draft.duration() != null ? draft.duration().floatValue() : null;
        Artwork artwork = switch (draft.type()) {
            case FILM -> new Film(id, draft.title(), imagePath, draft.categories(), draft.franchises(),
                    durationFloat, draft.whereToSee());
            case SERIE -> new Serie(id, draft.title(), imagePath, draft.categories(), draft.franchises(),
                    durationFloat, draft.whereToSee(), draft.seasons(), draft.episodes());
            case VIDEOGAME -> new Videogame(id, draft.title(), imagePath, draft.categories(), draft.franchises(),
                    durationFloat, draft.gamePlatforms());
            case BOOK -> new Book(id, draft.title(), imagePath, draft.categories(), draft.franchises(),
                    draft.pages(), draft.chapters(), draft.formats());
        };
        try {
            Artwork saved = artworkService.save(artwork);
            webSearchPane.cancel();
            onSave.accept(saved);
        } catch (PersistenceException | IllegalArgumentException ex) {
            UiUtils.showError(errorLabel, "No se pudo guardar la obra en la base de datos.", null);
        }
    }

    // =========================================================================
    // Internal helpers
    // =========================================================================

    private List<PlatformBadge.Item> loadPlatforms(boolean isGame) {
        if (isGame) {
            return artworkService.listGamePlatforms().stream()
                    .map(p -> new PlatformBadge.Item(p.getGameplatform(), p.getImage()))
                    .toList();
        }
        return artworkService.listWhereToSee().stream()
                .map(w -> new PlatformBadge.Item(w.getWhereToSee(), w.getImage()))
                .toList();
    }

    private Map<String, String> getPlatformImageMap(boolean isGame) {
        Map<String, String> map = new LinkedHashMap<>();
        for (PlatformBadge.Item item : loadPlatforms(isGame)) {
            map.put(UiUtils.normalizeKey(item.name()), item.image());
        }
        return map;
    }

    private Optional<Integer> readPositiveInteger(TextField field, String errorMessage) {
        String raw = field.getText();
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value <= 0) {
                UiUtils.showError(errorLabel, errorMessage, field);
                return null;
            }
            return Optional.of(value);
        } catch (NumberFormatException ex) {
            UiUtils.showError(errorLabel, errorMessage, field);
            return null;
        }
    }

    private void setCopyInProgress(boolean inProgress) {
        copyInProgress = inProgress;
        saveButton.setDisable(inProgress);
        cancelButton.setDisable(inProgress);
        backButton.setDisable(inProgress);
        webSearchButton.setDisable(inProgress);
        localFileButton.setDisable(inProgress);
        updatePreviewAndImageStatus();
    }

    private void cancelIfAllowed() {
        if (!copyInProgress) {
            webSearchPane.cancel();
            onBack.run();
        }
    }

    private Window getOwnerWindow() {
        return getScene() != null ? getScene().getWindow() : null;
    }
}
