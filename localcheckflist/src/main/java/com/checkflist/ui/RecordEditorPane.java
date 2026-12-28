package com.checkflist.ui;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import com.checkflist.model.ArtworkType;
import com.checkflist.model.BookFormat;
import com.checkflist.model.GamePlatform;
import com.checkflist.model.ReviewRecord;
import com.checkflist.model.ReviewState;
import com.checkflist.model.WhereToSee;
import com.checkflist.service.ArtworkService;
import com.checkflist.ui.RelationPickerPane.OptionItem;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Reusable editing block for a consumption record with v1.2.0 contextual rules:
 * state-dependent field visibility, smart date auto-fill on state transitions,
 * optional {@code part_label} (seasons / DLC), single review-level origin
 * ({@code 0..1}), and unsaved-changes tracking.
 */
public class RecordEditorPane extends VBox {

    /** Validated values ready to create or update a record. */
    public record Values(
            ReviewState state,
            String beginDate,
            String endDate,
            Integer rating,
            String review,
            String partLabel,
            WhereToSee whereToSee,
            GamePlatform gamePlatform,
            BookFormat bookFormat) {
    }

    private record EditorSnapshot(
            ReviewState state,
            String beginDate,
            String endDate,
            Integer rating,
            String review,
            String partLabel,
            String originKey) {
    }

    private final ArtworkService artworkService;
    private final FeatureVisibilityConfig features = AppPreferences.getFeatureVisibility();

    private final SegmentedSelector<ReviewState> stateSelector = SegmentedSelector.forReviewState(ReviewState.DONE);

    private final Label beginDateLabel = new Label("Fecha de inicio");
    private final PartialDateField beginDateField = new PartialDateField();
    private final VBox beginDateGroup;

    private final Label endDateLabel = new Label("Fecha de fin");
    private final PartialDateField endDateField = new PartialDateField();
    private final VBox endDateGroup;

    private final GridPane datesGrid = new GridPane();

    private final StarRatingControl ratingControl = new StarRatingControl();
    private final VBox ratingGroup;

    private final Label reviewLabel = new Label("Reseña privada");
    private final TextArea reviewArea = new TextArea();
    private final VBox reviewGroup;

    private final Label partLabelTitle = new Label();
    private final TextField partLabelField = new TextField();
    private final VBox partLabelGroup;

    private final Label originTitle = new Label();
    private final VBox originContent = new VBox(6);
    private final VBox originGroup;

    private final RelationPickerPane whereToSeePicker;
    private final RelationPickerPane gamePlatformPicker;

    private final FlowPane bookFormatButtonsPane = new FlowPane(8, 8);
    private final Map<BookFormat, ToggleButton> bookFormatButtons = new EnumMap<>(BookFormat.class);
    private final HBox bookFormatReadOnlyPane = new HBox(6);

    private final Label errorLabel = new Label();

    private ArtworkType artworkType;
    private ReviewState previousState = ReviewState.DONE;
    private BookFormat selectedBookFormat;
    private boolean readOnly;
    private boolean loadingState;
    private EditorSnapshot initialSnapshot;

    /** Builds the editor pane backed by {@code artworkService} for origin lookups/quick creation. */
    public RecordEditorPane(ArtworkService artworkService) {
        super(10);
        this.artworkService = Objects.requireNonNull(artworkService, "Artwork service is required");

        stateSelector.setFullWidth(true);

        beginDateLabel.getStyleClass().add("field-label");
        beginDateLabel.setLabelFor(beginDateField.getFocusControl());
        beginDateGroup = new VBox(5, beginDateLabel, beginDateField);
        beginDateGroup.setMinWidth(0);
        HBox.setHgrow(beginDateGroup, Priority.ALWAYS);

        endDateLabel.getStyleClass().add("field-label");
        endDateLabel.setLabelFor(endDateField.getFocusControl());
        endDateGroup = new VBox(5, endDateLabel, endDateField);
        endDateGroup.setMinWidth(0);
        HBox.setHgrow(endDateGroup, Priority.ALWAYS);

        datesGrid.setHgap(16);
        ColumnConstraints col1 = new ColumnConstraints();
        col1.setPercentWidth(50);
        col1.setHgrow(Priority.ALWAYS);
        ColumnConstraints col2 = new ColumnConstraints();
        col2.setPercentWidth(50);
        col2.setHgrow(Priority.ALWAYS);
        datesGrid.getColumnConstraints().addAll(col1, col2);
        datesGrid.add(beginDateGroup, 0, 0);
        datesGrid.add(endDateGroup, 1, 0);
        datesGrid.setMinHeight(Region.USE_PREF_SIZE);

        ratingControl.setAlignment(Pos.CENTER);
        ratingControl.setMaxWidth(Double.MAX_VALUE);
        ratingGroup = UiUtils.createFieldGroup("Valoración", ratingControl, ratingControl.getFocusControl());
        ratingGroup.setMinHeight(Region.USE_PREF_SIZE);

        reviewLabel.getStyleClass().add("field-label");
        reviewLabel.setLabelFor(reviewArea);
        reviewArea.setPrefRowCount(3);
        reviewArea.setMinHeight(72);
        reviewArea.setWrapText(true);
        reviewArea.setPromptText("Escribe tu reseña o notas personales (opcional)");
        reviewGroup = new VBox(5, reviewLabel, reviewArea);
        reviewGroup.setMinHeight(Region.USE_PREF_SIZE);

        partLabelTitle.getStyleClass().add("field-label");
        partLabelTitle.setLabelFor(partLabelField);
        partLabelGroup = new VBox(5, partLabelTitle, partLabelField);
        partLabelGroup.setMinHeight(Region.USE_PREF_SIZE);
        setNodeVisible(partLabelGroup, false);

        originTitle.getStyleClass().add("field-label");
        originGroup = new VBox(5, originTitle, originContent);
        originGroup.setMinHeight(Region.USE_PREF_SIZE);
        originContent.setMinHeight(Region.USE_PREF_SIZE);
        setNodeVisible(originGroup, false);

        whereToSeePicker = RelationPickerPane.singleSelectWithIcons(
                "Buscar o añadir servicio…",
                "Sin servicios guardados.",
                () -> this.artworkService.listWhereToSee().stream()
                        .map(w -> new OptionItem(w.getWhereToSee(), w.getImage()))
                        .toList(),
                name -> {
                    WhereToSee created = this.artworkService.saveWhereToSee(name, null);
                    return new OptionItem(created.getWhereToSee(), created.getImage());
                },
                this::hideError,
                msg -> showError(msg, null));

        gamePlatformPicker = RelationPickerPane.singleSelectWithIcons(
                "Buscar o añadir plataforma…",
                "Sin plataformas guardadas.",
                () -> this.artworkService.listGamePlatforms().stream()
                        .map(p -> new OptionItem(p.getGameplatform(), p.getImage()))
                        .toList(),
                name -> {
                    GamePlatform created = this.artworkService.saveGamePlatform(name, null);
                    return new OptionItem(created.getGameplatform(), created.getImage());
                },
                this::hideError,
                msg -> showError(msg, null));

        buildBookFormatControls();

        errorLabel.getStyleClass().add("error-message");
        errorLabel.setWrapText(true);
        hideError();

        wireListeners();

        setMinHeight(Region.USE_PREF_SIZE);
        getChildren().addAll(
                UiUtils.createFieldGroup("Estado", stateSelector, stateSelector.getFocusControl()),
                datesGrid,
                partLabelGroup,
                originGroup,
                ratingGroup,
                reviewGroup,
                errorLabel);

        applyStateVisibility(ReviewState.DONE);
        markSaved();
    }

    private void buildBookFormatControls() {
        bookFormatButtonsPane.setAlignment(Pos.CENTER_LEFT);
        bookFormatReadOnlyPane.setAlignment(Pos.CENTER_LEFT);
        for (BookFormat format : BookFormat.values()) {
            String label = Formats.formatBookFormat(format);
            ToggleButton btn = new ToggleButton(label, PlatformBadge.createBookFormatIcon(format, 18));
            btn.setGraphicTextGap(6);
            btn.getStyleClass().add("quick-type-chip");
            btn.setAccessibleText("Formato " + label);
            btn.setOnAction(event -> {
                hideError();
                if (selectedBookFormat == format) {
                    selectedBookFormat = null;
                } else {
                    selectedBookFormat = format;
                }
                syncBookFormatButtons();
            });
            bookFormatButtons.put(format, btn);
            bookFormatButtonsPane.getChildren().add(btn);
        }
    }

    private void wireListeners() {
        stateSelector.setOnChange(newState -> {
            if (loadingState) {
                previousState = newState;
                applyStateVisibility(newState);
                return;
            }
            hideError();
            String today = LocalDate.now().toString();
            if (previousState == ReviewState.PENDING && newState == ReviewState.WATCHING) {
                beginDateField.setDateValue(today);
            } else if (newState == ReviewState.WATCHING && beginDateField.getDateValue().isEmpty()) {
                beginDateField.setDateValue(today);
            } else if (newState == ReviewState.DONE && endDateField.getDateValue().isEmpty()) {
                endDateField.setDateValue(today);
            }
            previousState = newState;
            applyStateVisibility(newState);
        });

        beginDateField.setOnChange(this::hideError);
        endDateField.setOnChange(this::hideError);
        ratingControl.setOnChange(this::hideError);
    }

    /** Configures contextual fields ({@code part_label} and origin selector) for {@code type}. */
    public void setArtworkType(ArtworkType type) {
        this.artworkType = type;

        if (type == ArtworkType.SERIE) {
            partLabelTitle.setText("Temporadas vistas");
            partLabelField.setPromptText("Ej.: T1, T2, Completa");
            setNodeVisible(partLabelGroup, features.showReviewSerieSeasons());
        } else if (type == ArtworkType.VIDEOGAME) {
            partLabelTitle.setText("DLC, expansión o modpack");
            partLabelField.setPromptText("Ej.: Shadow of the Erdtree, Juego base");
            setNodeVisible(partLabelGroup, features.showReviewGameDlc());
        } else {
            partLabelField.clear();
            setNodeVisible(partLabelGroup, false);
        }

        originContent.getChildren().clear();
        if (type == ArtworkType.FILM || type == ArtworkType.SERIE) {
            originTitle.setText("Dónde la vi");
            whereToSeePicker.refresh();
            originContent.getChildren().add(whereToSeePicker);
            setNodeVisible(originGroup, features.showReviewPlatform());
        } else if (type == ArtworkType.VIDEOGAME) {
            originTitle.setText("Plataforma");
            gamePlatformPicker.refresh();
            originContent.getChildren().add(gamePlatformPicker);
            setNodeVisible(originGroup, features.showReviewPlatform());
        } else if (type == ArtworkType.BOOK) {
            originTitle.setText("Formato");
            updateBookFormatDisplay();
            setNodeVisible(originGroup, features.showReviewPlatform());
        } else {
            originTitle.setText("Plataforma / Dónde ver / Formato");
            Label hint = new Label("Selecciona primero una obra para elegir dónde la viste, jugaste o leíste.");
            hint.getStyleClass().add("secondary-text");
            hint.setWrapText(true);
            originContent.getChildren().add(hint);
            setNodeVisible(originGroup, features.showReviewPlatform());
        }
    }

    /** Loads an existing record's data into the controls and resets the unsaved-changes baseline. */
    public void loadRecord(ReviewRecord record) {
        loadingState = true;
        try {
            stateSelector.setValue(record.state());
            previousState = record.state();
            beginDateField.setDateValue(record.beginDate());
            endDateField.setDateValue(record.endDate());
            ratingControl.setRating(record.rating());
            reviewArea.setText(record.review());
            partLabelField.setText(record.partLabel() == null ? "" : record.partLabel());

            whereToSeePicker.setSelected(record.whereToSee() != null
                    ? new OptionItem(record.whereToSee().getWhereToSee(), record.whereToSee().getImage())
                    : null);
            gamePlatformPicker.setSelected(record.gamePlatform() != null
                    ? new OptionItem(record.gamePlatform().getGameplatform(), record.gamePlatform().getImage())
                    : null);
            selectedBookFormat = record.bookFormat();
            updateBookFormatDisplay();
            applyStateVisibility(record.state());
        } finally {
            loadingState = false;
        }
        hideError();
        markSaved();
    }

    /** Initializes the controls for creating a new record and resets the unsaved-changes baseline. */
    public void initForNew(ReviewState defaultState) {
        ReviewState effective = defaultState == null ? ReviewState.DONE : defaultState;
        String today = LocalDate.now().toString();
        loadingState = true;
        try {
            stateSelector.setValue(effective);
            previousState = effective;
            switch (effective) {
                case PENDING -> {
                    beginDateField.setDateValue("");
                    endDateField.setDateValue("");
                }
                case WATCHING -> {
                    beginDateField.setDateValue(today);
                    endDateField.setDateValue("");
                }
                case DONE -> {
                    beginDateField.setDateValue("");
                    endDateField.setDateValue(today);
                }
            }
            ratingControl.setRating(null);
            reviewArea.clear();
            partLabelField.clear();
            whereToSeePicker.setSelected(null);
            gamePlatformPicker.setSelected(null);
            selectedBookFormat = null;
            updateBookFormatDisplay();
            applyStateVisibility(effective);
        } finally {
            loadingState = false;
        }
        hideError();
        markSaved();
    }

    /** Enables or disables read-only mode across all editor controls. */
    public void setReadOnly(boolean readOnly) {
        this.readOnly = readOnly;
        stateSelector.setDisable(readOnly);
        beginDateField.setDisable(readOnly);
        endDateField.setDisable(readOnly);
        ratingControl.setReadOnly(readOnly);
        reviewArea.setEditable(!readOnly);
        reviewArea.setFocusTraversable(!readOnly);
        partLabelField.setEditable(!readOnly);
        partLabelField.setFocusTraversable(!readOnly);
        whereToSeePicker.setReadOnly(readOnly);
        gamePlatformPicker.setReadOnly(readOnly);
        updateBookFormatDisplay();
    }

    /** Adjusts the minimum height of the review text area. */
    public void setMinReviewHeight(double minHeight) {
        reviewArea.setMinHeight(minHeight);
    }

    /** Returns {@code true} if editable values differ from the last loaded/saved snapshot. */
    public boolean hasUnsavedChanges() {
        if (readOnly || initialSnapshot == null) {
            return false;
        }
        return !initialSnapshot.equals(captureSnapshot());
    }

    /** Updates the unsaved-changes baseline to match the current control values. */
    public void markSaved() {
        initialSnapshot = captureSnapshot();
    }

    /**
     * Validates visible fields and returns sanitized values ready to persist,
     * or {@link Optional#empty()} after displaying the corresponding error.
     */
    public Optional<Values> validateAndCollect() {
        hideError();
        ReviewState state = stateSelector.getValue();

        if (features.showReviewDates()) {
            String beginLabel = state == ReviewState.PENDING ? "la fecha de estreno" : "la fecha de inicio";
            Optional<String> beginError = beginDateField.validate(beginLabel);
            if (beginError.isPresent()) {
                showError(beginError.get(), beginDateField.getFocusControl());
                return Optional.empty();
            }
        }

        String endDate = "";
        Integer rating = null;
        String review = "";

        if (state == ReviewState.WATCHING) {
            review = reviewArea.getText() == null ? "" : reviewArea.getText().trim();
        } else if (state == ReviewState.DONE) {
            if (features.showReviewDates()) {
                Optional<String> endError = endDateField.validate("la fecha de fin");
                if (endError.isPresent()) {
                    showError(endError.get(), endDateField.getFocusControl());
                    return Optional.empty();
                }
                Optional<LocalDate> fullBegin = beginDateField.getFullDate();
                Optional<LocalDate> fullEnd = endDateField.getFullDate();
                if (fullBegin.isPresent() && fullEnd.isPresent() && fullEnd.get().isBefore(fullBegin.get())) {
                    showError("La fecha de fin no puede ser anterior a la de inicio.", endDateField.getFocusControl());
                    return Optional.empty();
                }
            }
            endDate = endDateField.getDateValue();
            rating = ratingControl.getRating();
            review = reviewArea.getText() == null ? "" : reviewArea.getText().trim();
        }

        String partLabel = (artworkType == ArtworkType.SERIE || artworkType == ArtworkType.VIDEOGAME)
                ? normalizeOptional(partLabelField.getText())
                : null;

        WhereToSee whereToSee = null;
        GamePlatform gamePlatform = null;
        BookFormat bookFormat = null;
        if ((artworkType == ArtworkType.FILM || artworkType == ArtworkType.SERIE)
                && whereToSeePicker.getSelected() != null) {
            OptionItem item = whereToSeePicker.getSelected();
            whereToSee = new WhereToSee(0, item.name(), item.image());
        } else if (artworkType == ArtworkType.VIDEOGAME && gamePlatformPicker.getSelected() != null) {
            OptionItem item = gamePlatformPicker.getSelected();
            gamePlatform = new GamePlatform(0, item.name(), item.image());
        } else if (artworkType == ArtworkType.BOOK) {
            bookFormat = selectedBookFormat;
        }

        return Optional.of(new Values(
                state,
                beginDateField.getDateValue(),
                endDate,
                rating,
                review,
                partLabel,
                whereToSee,
                gamePlatform,
                bookFormat));
    }

    /** Displays an error message inside the editor block. */
    public void showError(String message, Node focusTarget) {
        UiUtils.showError(errorLabel, message, focusTarget);
    }

    /** Hides the editor's error message. */
    public void hideError() {
        UiUtils.hideError(errorLabel);
    }

    /** Returns the first button in the state selector for error focusing. */
    public Node getStateFocusControl() {
        return stateSelector.getFocusControl();
    }

    private void applyStateVisibility(ReviewState state) {
        ReviewState effective = state == null ? ReviewState.DONE : state;
        boolean showDates = features.showReviewDates();
        setNodeVisible(datesGrid, showDates);
        switch (effective) {
            case PENDING -> {
                beginDateLabel.setText("Fecha de estreno");
                GridPane.setColumnSpan(beginDateGroup, 2);
                setNodeVisible(endDateGroup, false);
                setNodeVisible(ratingGroup, false);
                setNodeVisible(reviewGroup, false);
            }
            case WATCHING -> {
                beginDateLabel.setText("Fecha de inicio");
                GridPane.setColumnSpan(beginDateGroup, 2);
                reviewLabel.setText("Notas personales en curso");
                setNodeVisible(endDateGroup, false);
                setNodeVisible(ratingGroup, false);
                setNodeVisible(reviewGroup, features.showReviewNotes());
            }
            case DONE -> {
                beginDateLabel.setText("Fecha de inicio");
                endDateLabel.setText("Fecha de fin");
                reviewLabel.setText("Reseña privada");
                GridPane.setColumnSpan(beginDateGroup, 1);
                setNodeVisible(endDateGroup, showDates);
                setNodeVisible(ratingGroup, features.showReviewRating());
                setNodeVisible(reviewGroup, features.showReviewNotes());
            }
        }
    }

    private void updateBookFormatDisplay() {
        if (artworkType != ArtworkType.BOOK) {
            return;
        }
        originContent.getChildren().clear();
        if (readOnly) {
            bookFormatReadOnlyPane.getChildren().clear();
            if (selectedBookFormat != null) {
                bookFormatReadOnlyPane.getChildren().add(PlatformBadge.createBookFormatPill(selectedBookFormat));
            } else {
                Label none = new Label("Sin especificar");
                none.getStyleClass().add("secondary-text");
                bookFormatReadOnlyPane.getChildren().add(none);
            }
            originContent.getChildren().add(bookFormatReadOnlyPane);
        } else {
            syncBookFormatButtons();
            originContent.getChildren().add(bookFormatButtonsPane);
        }
    }

    private void syncBookFormatButtons() {
        for (Map.Entry<BookFormat, ToggleButton> entry : bookFormatButtons.entrySet()) {
            entry.getValue().setSelected(entry.getKey() == selectedBookFormat);
        }
    }

    private EditorSnapshot captureSnapshot() {
        String originKey = "";
        if ((artworkType == ArtworkType.FILM || artworkType == ArtworkType.SERIE)
                && whereToSeePicker.getSelected() != null) {
            originKey = "W:" + UiUtils.normalizeKey(whereToSeePicker.getSelected().name());
        } else if (artworkType == ArtworkType.VIDEOGAME && gamePlatformPicker.getSelected() != null) {
            originKey = "G:" + UiUtils.normalizeKey(gamePlatformPicker.getSelected().name());
        } else if (artworkType == ArtworkType.BOOK && selectedBookFormat != null) {
            originKey = "B:" + selectedBookFormat.name();
        }
        return new EditorSnapshot(
                stateSelector.getValue(),
                beginDateField.getDateValue(),
                endDateField.getDateValue(),
                ratingControl.getRating(),
                reviewArea.getText() == null ? "" : reviewArea.getText().trim(),
                partLabelField.getText() == null ? "" : partLabelField.getText().trim(),
                originKey);
    }

    private static void setNodeVisible(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    private static String normalizeOptional(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
