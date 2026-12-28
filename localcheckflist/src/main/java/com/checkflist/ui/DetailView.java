package com.checkflist.ui;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

import com.checkflist.model.Artwork;
import com.checkflist.model.Category;
import com.checkflist.model.Franchise;
import com.checkflist.model.ReviewRecord;
import com.checkflist.model.ReviewState;
import com.checkflist.service.ArtworkService;
import com.checkflist.service.PersistenceException;
import com.checkflist.service.ReviewService;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/**
 * Integrated master-detail view for an artwork: scrollable records list on the
 * left (with "Añadir registro" above) and artwork header + selected record
 * editor on the right.
 */
public class DetailView extends StackPane {

    private static final double RECORDS_COLUMN_WIDTH = 270;

    private final ArtworkService artworkService;
    private final ReviewService reviewService;
    private final int artworkId;
    private final Runnable onBack;
    private final Consumer<Artwork> onEditArtworkCallback;
    private final Consumer<Artwork> onAddRecordCallback;

    private final BorderPane mainContent = new BorderPane();
    private final Button addRecordButton = new Button("Añadir registro");
    private final Label recordsListTitle = new Label("Registros");
    private final VBox recordsList = new VBox(8);
    private final UiUtils.BatchLoader recordsBatchLoader = new UiUtils.BatchLoader();
    private UiUtils.IncrementalList recordsIncrementalList;

    private final VBox headerContainer = new VBox();
    private final VBox selectedRecordContainer = new VBox();
    private final CoverLightbox coverLightbox = new CoverLightbox();

    private Artwork currentArtwork;
    private FeatureVisibilityConfig currentFeatures = FeatureVisibilityConfig.allEnabled();
    private Integer selectedRecordId;
    private boolean editingCompletedRecord;
    private RecordEditorPane activeEditor;

    /** Creates the integrated master-detail view for the given artwork. */
    public DetailView(
            ArtworkService artworkService,
            ReviewService reviewService,
            int artworkId,
            Runnable onBack,
            Consumer<Artwork> onEditArtwork,
            Consumer<Artwork> onAddRecord) {
        this.artworkService = Objects.requireNonNull(artworkService, "Artwork service is required");
        this.reviewService = Objects.requireNonNull(reviewService, "Review service is required");
        this.artworkId = artworkId;
        this.onBack = Objects.requireNonNull(onBack, "Back callback is required");
        this.onEditArtworkCallback = Objects.requireNonNull(onEditArtwork, "Edit artwork callback is required");
        this.onAddRecordCallback = Objects.requireNonNull(onAddRecord, "Add record callback is required");

        buildLayout();
        refresh();
    }

    private void buildLayout() {
        Button backButton = new Button("← Volver");
        backButton.setMaxWidth(Double.MAX_VALUE);
        backButton.setAccessibleText("Volver a la lista de obras");
        backButton.setOnAction(event -> onBack.run());

        addRecordButton.getStyleClass().add("primary-button");
        addRecordButton.setMaxWidth(Double.MAX_VALUE);
        addRecordButton.setAccessibleText("Añadir un nuevo registro a esta obra");
        addRecordButton.setOnAction(event -> handleAddRecord());

        recordsListTitle.getStyleClass().add("section-subtitle");

        ScrollPane recordsScroll = UiUtils.createVerticalScroll(recordsList, false);
        VBox.setVgrow(recordsScroll, Priority.ALWAYS);
        recordsIncrementalList = new UiUtils.IncrementalList(
                recordsBatchLoader, recordsList, recordsScroll, 30);
        sceneProperty().addListener((obs, previous, next) -> {
            if (next == null) {
                recordsIncrementalList.cancel();
                recordsBatchLoader.cancel();
            }
        });

        VBox leftColumn = new VBox(10, addRecordButton, recordsListTitle, recordsScroll, backButton);
        leftColumn.setMinWidth(RECORDS_COLUMN_WIDTH);
        leftColumn.setPrefWidth(RECORDS_COLUMN_WIDTH);
        leftColumn.setMaxWidth(RECORDS_COLUMN_WIDTH);
        leftColumn.setMinHeight(0);

        VBox.setVgrow(selectedRecordContainer, Priority.ALWAYS);
        headerContainer.setMinHeight(Region.USE_PREF_SIZE);

        VBox rightColumn = new VBox(12, headerContainer, selectedRecordContainer);
        rightColumn.setMinWidth(0);

        ScrollPane rightScroll = UiUtils.createVerticalScroll(rightColumn, false);
        rightScroll.setMinWidth(0);
        HBox.setHgrow(rightScroll, Priority.ALWAYS);

        HBox masterDetail = new HBox(16, leftColumn, rightScroll);
        masterDetail.getStyleClass().add("master-detail-pane");
        masterDetail.setMinHeight(0);

        mainContent.setCenter(masterDetail);
        getChildren().setAll(mainContent, coverLightbox);
    }

    /** Re-queries the services and refreshes the entire detail view. */
    public void refresh() {
        coverLightbox.close();
        try {
            Optional<Artwork> artworkOpt = artworkService.findById(artworkId);
            if (artworkOpt.isEmpty()) {
                onBack.run();
                return;
            }
            currentArtwork = artworkOpt.get();
            currentFeatures = AppPreferences.getFeatureVisibility();

            List<ReviewRecord> records = reviewService.listByArtwork(artworkId);
            Optional<ReviewRecord> activeRecord = reviewService.getActivePendingRecord(artworkId);

            addRecordButton.setDisable(activeRecord.isPresent());
            addRecordButton.setTooltip(activeRecord.isPresent()
                    ? new Tooltip("Completa o borra el registro actual antes de añadir otro.")
                    : null);

            resolveSelectedRecord(records, activeRecord);
            updateHeader(records);
            updateRecordsList(records);
            updateSelectedRecordPanel(records, activeRecord);
        } catch (PersistenceException ex) {
            ConfirmDialog.showError(
                    getOwnerWindow(),
                    "Error al cargar la obra",
                    "No se pudieron leer los datos de la obra desde la base de datos.");
            if (currentArtwork == null) {
                onBack.run();
            }
        }
    }

    private void resolveSelectedRecord(
            List<ReviewRecord> records,
            Optional<ReviewRecord> activeRecord) {
        if (records.isEmpty()) {
            selectedRecordId = null;
            return;
        }
        if (selectedRecordId != null
                && records.stream().anyMatch(r -> r.id() == selectedRecordId)) {
            return;
        }
        selectedRecordId = activeRecord.isPresent()
                ? activeRecord.get().id()
                : records.get(0).id();
    }

    private void updateHeader(List<ReviewRecord> records) {
        CoverView cover = new CoverView(
                currentArtwork.getTitle(),
                currentArtwork.getType(),
                currentArtwork.getImage(),
                CoverView.Size.DETAIL);

        Node coverNode = cover;
        if (cover.hasImage()) {
            Button coverButton = new Button();
            coverButton.setGraphic(cover);
            coverButton.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            coverButton.getStyleClass().add("zoomable-cover-button");
            coverButton.setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
            coverButton.setTooltip(new Tooltip("Ver portada ampliada"));
            coverButton.setAccessibleText("Ver portada ampliada de " + currentArtwork.getTitle());
            coverButton.setOnAction(event ->
                    coverLightbox.open(cover.getLoadedImage(), currentArtwork.getTitle(), this, coverButton));
            coverNode = coverButton;
        }

        Label title = new Label(currentArtwork.getTitle());
        title.getStyleClass().add("modal-title");
        title.setWrapText(true);

        StringBuilder summary = new StringBuilder()
                .append(Formats.formatArtworkType(currentArtwork.getType()));
        String details = Formats.formatArtworkDetails(currentArtwork, currentFeatures);
        if (!details.isEmpty()) {
            summary.append(" · ").append(details);
        }
        Label summaryLabel = new Label(summary.toString());
        summaryLabel.getStyleClass().add("muted-text");
        summaryLabel.setWrapText(true);

        int times = (int) records.stream()
                .filter(r -> r.state() == ReviewState.DONE)
                .count();
        Label timesLabel = new Label(Formats.formatTimesForType(currentArtwork.getType(), times));
        timesLabel.getStyleClass().add("detail-times-label");

        VBox infoColumn = new VBox(6, title, summaryLabel, timesLabel);
        infoColumn.setAlignment(Pos.TOP_LEFT);
        infoColumn.setMinWidth(0);
        HBox.setHgrow(infoColumn, Priority.ALWAYS);

        if (currentFeatures.showFranchises()
                && currentArtwork.getFranchises() != null
                && !currentArtwork.getFranchises().isEmpty()) {
            FlowPane franchisesPane = new FlowPane(6, 6);
            franchisesPane.setAlignment(Pos.CENTER_LEFT);
            for (Franchise franchise : currentArtwork.getFranchises()) {
                Label chip = new Label(franchise.getFranchise());
                chip.getStyleClass().add("franchise-chip");
                franchisesPane.getChildren().add(chip);
            }
            infoColumn.getChildren().add(franchisesPane);
        }

        if (currentFeatures.showReviewRating()) {
            infoColumn.getChildren().add(createAverageRatingNode(records));
        }

        Button editArtworkButton = new Button("Editar obra");
        editArtworkButton.setMaxWidth(Double.MAX_VALUE);
        editArtworkButton.setAccessibleText("Editar datos de la obra");
        editArtworkButton.setOnAction(event -> onEditArtworkCallback.accept(currentArtwork));

        Button deleteArtworkButton = new Button("Borrar obra");
        deleteArtworkButton.getStyleClass().add("danger-button");
        deleteArtworkButton.setMaxWidth(Double.MAX_VALUE);
        deleteArtworkButton.setAccessibleText("Borrar esta obra y todos sus registros");
        deleteArtworkButton.setOnAction(event -> handleDeleteArtwork());

        VBox actionsColumn = new VBox(8, editArtworkButton, deleteArtworkButton);
        actionsColumn.setAlignment(Pos.TOP_RIGHT);
        actionsColumn.setMinWidth(Region.USE_PREF_SIZE);

        HBox topRow = new HBox(14, coverNode, infoColumn, actionsColumn);
        topRow.setAlignment(Pos.TOP_LEFT);

        VBox header = new VBox(10, topRow);
        header.getStyleClass().add("form-panel");

        if (currentFeatures.showCategories()
                && currentArtwork.getCategories() != null
                && !currentArtwork.getCategories().isEmpty()) {
            FlowPane categoriesRow = new FlowPane(6, 6);
            categoriesRow.setAlignment(Pos.CENTER_LEFT);
            categoriesRow.setMaxWidth(Double.MAX_VALUE);
            categoriesRow.getStyleClass().add("card-categories-row");
            for (Category category : currentArtwork.getCategories()) {
                Label chip = new Label(category.getCategory());
                chip.getStyleClass().add("category-chip");
                categoriesRow.getChildren().add(chip);
            }
            header.getChildren().add(categoriesRow);
        }

        headerContainer.getChildren().setAll(header);
    }

    private Node createAverageRatingNode(List<ReviewRecord> records) {
        int ratedCount = 0;
        long sum = 0;
        for (ReviewRecord record : records) {
            if (record.rating() != null) {
                sum += record.rating();
                ratedCount++;
            }
        }
        if (ratedCount == 0) {
            Label unrated = new Label("Valoración media: sin valorar");
            unrated.getStyleClass().add("secondary-text");
            return unrated;
        }
        double average = (double) sum / ratedCount;
        Label star = new Label("★ " + Formats.formatAverageRating(average));
        star.getStyleClass().add("card-rating");
        Label base = new Label("/10");
        base.getStyleClass().add("secondary-text");
        String countWord = ratedCount == 1 ? " valoración)" : " valoraciones)";
        Label meta = new Label(" · Media (" + ratedCount + countWord);
        meta.getStyleClass().add("secondary-text");

        HBox row = new HBox(2, star, base, meta);
        row.setAlignment(Pos.BASELINE_LEFT);
        return row;
    }

    private void updateRecordsList(List<ReviewRecord> records) {
        recordsListTitle.setText("Registros (" + records.size() + ")");
        recordsIncrementalList.cancel();
        recordsList.getChildren().clear();

        if (records.isEmpty()) {
            Label empty = new Label("Sin registros todavía.");
            empty.getStyleClass().add("muted-text");
            recordsList.getChildren().add(empty);
            return;
        }

        recordsIncrementalList.reset(records.size(), i -> createRecordListItem(records.get(i)));
    }

    private Button createRecordListItem(ReviewRecord record) {
        Label stateLabel = new Label(Formats.formatReviewState(record.state()));
        stateLabel.getStyleClass().add("record-status");

        HBox topRow = new HBox(6, stateLabel);
        topRow.setAlignment(Pos.CENTER_LEFT);
        if (currentFeatures.showReviewRating()) {
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);

            Label ratingLabel = new Label(record.rating() != null ? "★ " + record.rating() + "/10" : "Sin valorar");
            ratingLabel.getStyleClass().add(record.rating() != null ? "card-rating" : "secondary-text");
            ratingLabel.setMinWidth(Region.USE_PREF_SIZE);
            topRow.getChildren().addAll(spacer, ratingLabel);
        }

        VBox content = new VBox(4, topRow);
        content.setMaxWidth(Double.MAX_VALUE);

        String dateRange = currentFeatures.showReviewDates() ? Formats.formatRecordDateRange(record) : "";
        if (!dateRange.isEmpty()) {
            Label datesLabel = new Label(dateRange);
            datesLabel.getStyleClass().add("secondary-text");
            datesLabel.setTextOverrun(OverrunStyle.ELLIPSIS);
            content.getChildren().add(datesLabel);
        }

        HBox metaRow = createRecordMetaRow(record);
        if (metaRow != null) {
            content.getChildren().add(metaRow);
        }

        if (currentFeatures.showReviewNotes() && !record.review().isBlank()) {
            Label preview = new Label(record.review().replace('\n', ' '));
            preview.getStyleClass().add("muted-text");
            preview.setTextOverrun(OverrunStyle.ELLIPSIS);
            content.getChildren().add(preview);
        }

        Button item = new Button();
        item.setGraphic(content);
        item.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        item.setMaxWidth(Double.MAX_VALUE);
        item.getStyleClass().add("side-list-item");
        if (selectedRecordId != null && record.id() == selectedRecordId) {
            item.getStyleClass().add("side-list-item-selected");
        }
        String accessibleText = Formats.formatReviewState(record.state())
                + (dateRange.isEmpty() ? "" : ", " + dateRange);
        item.setAccessibleText(accessibleText);
        item.setOnAction(event -> {
            if (selectedRecordId == null || selectedRecordId != record.id()) {
                if (!confirmClose()) {
                    return;
                }
                try {
                    List<ReviewRecord> current = reviewService.listByArtwork(artworkId);
                    Optional<ReviewRecord> active = reviewService.getActivePendingRecord(artworkId);
                    selectedRecordId = record.id();
                    editingCompletedRecord = false;
                    updateRecordsList(current);
                    updateSelectedRecordPanel(current, active);
                } catch (PersistenceException ex) {
                    ConfirmDialog.showError(
                            getOwnerWindow(),
                            "Error al cargar el registro",
                            "No se pudo leer el registro desde la base de datos.");
                }
            }
        });
        return item;
    }

    private HBox createRecordMetaRow(ReviewRecord record) {
        boolean showPlatform = currentFeatures.showReviewPlatform();
        boolean hasWhere = showPlatform && record.whereToSee() != null
                && record.whereToSee().getWhereToSee() != null
                && !record.whereToSee().getWhereToSee().isBlank();
        boolean hasPlatform = showPlatform && record.gamePlatform() != null
                && record.gamePlatform().getGameplatform() != null
                && !record.gamePlatform().getGameplatform().isBlank();
        boolean hasFormat = showPlatform && record.bookFormat() != null;
        boolean hasPart = currentFeatures.showPartLabelFor(currentArtwork.getType())
                && record.partLabel() != null
                && !record.partLabel().isBlank();

        if (!hasWhere && !hasPlatform && !hasFormat && !hasPart) {
            return null;
        }

        HBox metaRow = new HBox(6);
        metaRow.setAlignment(Pos.CENTER_LEFT);

        if (hasWhere) {
            metaRow.getChildren().add(PlatformBadge.createPill(
                    record.whereToSee().getWhereToSee(), record.whereToSee().getImage()));
        } else if (hasPlatform) {
            metaRow.getChildren().add(PlatformBadge.createPill(
                    record.gamePlatform().getGameplatform(), record.gamePlatform().getImage()));
        } else if (hasFormat) {
            metaRow.getChildren().add(PlatformBadge.createBookFormatPill(record.bookFormat()));
        }

        if (hasPart) {
            Label partChip = new Label(record.partLabel());
            partChip.getStyleClass().addAll("part-tag-chip", "card-franchise-chip");
            partChip.setTextOverrun(OverrunStyle.ELLIPSIS);
            partChip.setMinWidth(0);
            partChip.setTooltip(new Tooltip(record.partLabel()));
            metaRow.getChildren().add(partChip);
        }
        return metaRow;
    }

    private void updateSelectedRecordPanel(
            List<ReviewRecord> records,
            Optional<ReviewRecord> activeRecordOpt) {
        Optional<ReviewRecord> selectedOpt = records.stream()
                .filter(r -> selectedRecordId != null && r.id() == selectedRecordId)
                .findFirst();

        if (selectedOpt.isEmpty()) {
            activeEditor = null;
            Label emptyTitle = new Label("Sin registros todavía");
            emptyTitle.getStyleClass().add("section-subtitle");
            Label hint = new Label("Pulsa «Añadir registro» a la izquierda para registrar la primera vez.");
            hint.getStyleClass().add("muted-text");
            hint.setWrapText(true);

            VBox emptyPanel = new VBox(8, emptyTitle, hint);
            emptyPanel.setAlignment(Pos.CENTER);
            emptyPanel.getStyleClass().addAll("form-panel", "detail-empty-panel");
            VBox.setVgrow(emptyPanel, Priority.ALWAYS);

            selectedRecordContainer.getChildren().setAll(emptyPanel);
            return;
        }

        ReviewRecord record = selectedOpt.get();
        boolean readOnly = record.state() == ReviewState.DONE && !editingCompletedRecord;
        Label panelTitle = new Label(switch (record.state()) {
            case WATCHING -> "Registro en curso";
            case PENDING -> "Registro pendiente";
            case DONE -> "Registro terminado";
        });
        panelTitle.getStyleClass().add("section-subtitle");

        RecordEditorPane editor = new RecordEditorPane(artworkService);
        editor.setArtworkType(currentArtwork.getType());
        editor.loadRecord(record);
        editor.setReadOnly(readOnly);
        activeEditor = readOnly ? null : editor;

        Button deleteButton = new Button("Borrar registro");
        deleteButton.getStyleClass().add("danger-button");
        deleteButton.setOnAction(event -> {
            boolean confirmed = ConfirmDialog.show(
                    getOwnerWindow(),
                    "¿Borrar el registro?",
                    "Se eliminará este registro de consumo junto con sus fechas, valoración y reseña.",
                    "Cancelar",
                    "Borrar registro",
                    true);
            if (!confirmed) {
                return;
            }
            try {
                reviewService.delete(record.id());
                selectedRecordId = null;
                editingCompletedRecord = false;
                refresh();
            } catch (PersistenceException ex) {
                ConfirmDialog.showError(
                        getOwnerWindow(),
                        "Error al borrar el registro",
                        "No se pudo borrar el registro en la base de datos.");
            }
        });

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox buttonsRow = new HBox(8, deleteButton, spacer);
        buttonsRow.setAlignment(Pos.CENTER_LEFT);

        if (readOnly) {
            Button editButton = new Button("Editar");
            editButton.getStyleClass().add("primary-button");
            editButton.setOnAction(event -> {
                editingCompletedRecord = true;
                updateSelectedRecordPanel(records, activeRecordOpt);
            });
            buttonsRow.getChildren().add(editButton);
        } else {
            if (editingCompletedRecord) {
                Button cancelButton = new Button("Cancelar");
                cancelButton.setOnAction(event -> {
                    if (!confirmClose()) {
                        return;
                    }
                    editingCompletedRecord = false;
                    updateSelectedRecordPanel(records, activeRecordOpt);
                });
                buttonsRow.getChildren().add(cancelButton);
            }

            Button saveButton = new Button("Guardar cambios");
            saveButton.getStyleClass().add("primary-button");
            saveButton.setOnAction(event -> {
                Optional<RecordEditorPane.Values> valuesOpt = editor.validateAndCollect();
                if (valuesOpt.isEmpty()) {
                    return;
                }
                RecordEditorPane.Values values = valuesOpt.get();
                boolean movingToPending = values.state() == ReviewState.PENDING
                        || values.state() == ReviewState.WATCHING;
                if (movingToPending
                        && activeRecordOpt.isPresent()
                        && activeRecordOpt.get().id() != record.id()) {
                    editor.showError(
                            "Ya existe otro registro pendiente o en curso en esta obra. Complétalo o bórralo antes.",
                            editor.getStateFocusControl());
                    return;
                }
                try {
                    reviewService.update(
                            record.id(),
                            values.state(),
                            values.beginDate(),
                            values.endDate(),
                            values.rating(),
                            values.review(),
                            values.partLabel(),
                            values.whereToSee(),
                            values.gamePlatform(),
                            values.bookFormat());
                    editor.markSaved();
                    selectedRecordId = record.id();
                    editingCompletedRecord = false;
                    refresh();
                } catch (IllegalStateException ex) {
                    editor.showError(
                            "Ya existe otro registro pendiente o en curso en esta obra. Complétalo o bórralo antes.",
                            editor.getStateFocusControl());
                } catch (PersistenceException | IllegalArgumentException ex) {
                    editor.showError("No se pudieron guardar los cambios en la base de datos.", null);
                }
            });
            buttonsRow.getChildren().add(saveButton);
        }

        VBox panel = new VBox(10, panelTitle, editor, buttonsRow);
        panel.getStyleClass().add("form-panel");
        panel.setMinHeight(Region.USE_PREF_SIZE);
        VBox.setVgrow(panel, Priority.ALWAYS);
        selectedRecordContainer.getChildren().setAll(panel);
    }

    /** Checks whether the active record editor has unsaved changes and prompts if so. */
    public boolean confirmClose() {
        if (activeEditor == null || !activeEditor.hasUnsavedChanges()) {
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

    /** Indicates whether the enlarged cover lightbox is currently open. */
    public boolean isCoverLightboxOpen() {
        return coverLightbox.isOpen();
    }

    /** Closes the enlarged cover lightbox and restores focus. */
    public void closeCoverLightbox() {
        coverLightbox.close();
    }

    private void handleDeleteArtwork() {
        boolean confirmed = ConfirmDialog.show(
                getOwnerWindow(),
                "¿Borrar la obra?",
                "Se borrarán también todos sus registros y sus relaciones con categorías, franquicias y formatos.",
                "Cancelar",
                "Borrar obra",
                true);
        if (confirmed) {
            try {
                artworkService.delete(artworkId);
                onBack.run();
            } catch (PersistenceException ex) {
                ConfirmDialog.showError(
                        getOwnerWindow(),
                        "Error al borrar la obra",
                        "No se pudo borrar la obra en la base de datos.");
            }
        }
    }

    private void handleAddRecord() {
        try {
            if (reviewService.isCurrentlyPending(artworkId)) {
                return;
            }
        } catch (PersistenceException ex) {
            ConfirmDialog.showError(
                    getOwnerWindow(),
                    "Error de base de datos",
                    "No se pudo comprobar el estado actual de la obra.");
            return;
        }
        onAddRecordCallback.accept(currentArtwork);
    }

    private Window getOwnerWindow() {
        return getScene() != null ? getScene().getWindow() : null;
    }
}
