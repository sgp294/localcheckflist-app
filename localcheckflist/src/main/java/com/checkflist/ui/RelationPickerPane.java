package com.checkflist.ui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import com.checkflist.service.PersistenceException;

import javafx.animation.PauseTransition;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * Reusable relation picker with live search and quick creation
 * ({@code + Crear «…»}) when no case-insensitive match exists.
 *
 * <p>Supports multi-selection (categories and franchises) and optional
 * single-selection ({@code 0..1}) with platform/service icons. Entity renaming,
 * icon management, and deletion are intentionally centralized in
 * {@link CatalogView}.</p>
 */
public class RelationPickerPane extends VBox {

    /** Lightweight option rendered by {@link RelationPickerPane}. */
    public record OptionItem(String name, String image) {
        public OptionItem(String name) {
            this(name, null);
        }
    }

    private static final int PICKER_PAGE_SIZE = 40;

    private final boolean multiSelect;
    private final boolean withIcons;
    private final String emptyMessage;
    private final Supplier<List<OptionItem>> loader;
    private final Function<String, OptionItem> creator;
    private final Runnable onSelectionChanged;
    private final Consumer<String> onError;

    private final HBox selectedHeader = new HBox(6);
    private final TextField searchField = new TextField();
    private final Button quickCreateButton = new Button();
    private final VBox listPane = new VBox(5);
    private final FlowPane optionsFlow = new FlowPane(6, 6);
    private final ScrollPane listScroll;
    private final UiUtils.BatchLoader batchLoader = new UiUtils.BatchLoader();
    private final UiUtils.IncrementalList incrementalList;
    private final PauseTransition searchDebounce = new PauseTransition(Duration.millis(120));

    private final Map<String, String> selectedMulti = new LinkedHashMap<>();
    private OptionItem selectedSingle;
    private List<OptionItem> cachedItems = List.of();
    private boolean readOnly;
    private boolean suppressSearchListener;

    private RelationPickerPane(
            boolean multiSelect,
            boolean withIcons,
            String searchPrompt,
            String emptyMessage,
            Supplier<List<OptionItem>> loader,
            Function<String, OptionItem> creator,
            Runnable onSelectionChanged,
            Consumer<String> onError) {
        super(6);
        this.multiSelect = multiSelect;
        this.withIcons = withIcons;
        this.emptyMessage = emptyMessage;
        this.loader = Objects.requireNonNull(loader, "Loader is required");
        this.creator = Objects.requireNonNull(creator, "Creator is required");
        this.onSelectionChanged = onSelectionChanged;
        this.onError = onError;

        getStyleClass().add("relation-picker");
        setMinHeight(0);

        selectedHeader.setAlignment(Pos.CENTER_LEFT);
        if (!multiSelect) {
            getChildren().add(selectedHeader);
        }

        searchDebounce.setOnFinished(event -> renderList());
        sceneProperty().addListener((obs, previous, next) -> {
            if (next == null) {
                searchDebounce.stop();
                batchLoader.cancel();
            }
        });

        searchField.setPromptText(searchPrompt);
        searchField.setAccessibleText(searchPrompt);
        searchField.textProperty().addListener((obs, previous, next) -> {
            if (!suppressSearchListener) {
                searchDebounce.playFromStart();
            }
        });
        searchField.setOnAction(event -> handleSearchEnter());

        quickCreateButton.getStyleClass().add("relation-picker-quick-create");
        quickCreateButton.setMaxWidth(Double.MAX_VALUE);
        quickCreateButton.setVisible(false);
        quickCreateButton.setManaged(false);
        quickCreateButton.setOnAction(event -> handleQuickCreate());

        if (multiSelect) {
            listScroll = UiUtils.createVerticalScroll(listPane, false);
            listScroll.setMinHeight(0);
            VBox.setVgrow(listScroll, Priority.ALWAYS);
            incrementalList = new UiUtils.IncrementalList(
                    batchLoader, listPane, listScroll, PICKER_PAGE_SIZE);
            getChildren().addAll(searchField, quickCreateButton, listScroll);
        } else {
            listScroll = null;
            optionsFlow.setAlignment(Pos.CENTER_LEFT);
            optionsFlow.setMinHeight(Region.USE_PREF_SIZE);
            setMinHeight(Region.USE_PREF_SIZE);
            incrementalList = new UiUtils.IncrementalList(
                    batchLoader, optionsFlow, this, null, PICKER_PAGE_SIZE);
            getChildren().addAll(searchField, quickCreateButton, optionsFlow);
        }
        refresh();
    }

    /** Creates a multi-select relation picker (for categories and franchises). */
    public static RelationPickerPane multiSelect(
            String searchPrompt,
            String emptyMessage,
            Supplier<List<OptionItem>> loader,
            Function<String, OptionItem> creator,
            Runnable onSelectionChanged,
            Consumer<String> onError) {
        return new RelationPickerPane(
                true, false, searchPrompt, emptyMessage, loader, creator, onSelectionChanged, onError);
    }

    /** Creates a single-select ({@code 0..1}) picker displaying icons. */
    public static RelationPickerPane singleSelectWithIcons(
            String searchPrompt,
            String emptyMessage,
            Supplier<List<OptionItem>> loader,
            Function<String, OptionItem> creator,
            Runnable onSelectionChanged,
            Consumer<String> onError) {
        return new RelationPickerPane(
                false, true, searchPrompt, emptyMessage, loader, creator, onSelectionChanged, onError);
    }

    /** Reloads available items from the loader and updates the view. */
    public void refresh() {
        try {
            List<OptionItem> loaded = loader.get();
            cachedItems = loaded != null ? new ArrayList<>(loaded) : List.of();
        } catch (PersistenceException ex) {
            cachedItems = List.of();
            if (onError != null) {
                onError.accept("No se pudieron cargar las opciones desde la base de datos.");
            }
        }
        if (!multiSelect) {
            renderSelectedHeader();
        }
        renderList();
    }

    /** Moves focus into the search input field. */
    public void focusSearch() {
        if (!readOnly && searchField.isVisible()) {
            searchField.requestFocus();
        }
    }

    /** Sets the selected entries in multi-select mode. */
    public void setSelectedNames(Map<String, String> selection) {
        selectedMulti.clear();
        if (selection != null) {
            selectedMulti.putAll(selection);
        }
        renderList();
    }

    /** Returns a copy of the selected map ({@code normalizedKey -> displayName}). */
    public Map<String, String> getSelectedMap() {
        return new LinkedHashMap<>(selectedMulti);
    }

    /** Removes an entry from the multi-select selection and re-renders. */
    public void removeSelected(String normalizedKey) {
        if (selectedMulti.remove(normalizedKey) != null) {
            renderList();
        }
    }

    /** Sets the currently selected item in single-select mode ({@code null} clears it). */
    public void setSelected(OptionItem item) {
        if (item == null || item.name() == null || item.name().isBlank()) {
            selectedSingle = null;
        } else {
            selectedSingle = new OptionItem(item.name().trim(), item.image());
        }
        if (!multiSelect) {
            renderSelectedHeader();
        }
        renderList();
    }

    /** Returns the currently selected item in single-select mode, or {@code null}. */
    public OptionItem getSelected() {
        return selectedSingle;
    }

    /** Enables or disables read-only mode (hides search, quick create, and list). */
    public void setReadOnly(boolean readOnly) {
        this.readOnly = readOnly;
        searchField.setVisible(!readOnly);
        searchField.setManaged(!readOnly);
        if (listScroll != null) {
            listScroll.setVisible(!readOnly);
            listScroll.setManaged(!readOnly);
        } else {
            optionsFlow.setVisible(!readOnly);
            optionsFlow.setManaged(!readOnly);
        }
        if (readOnly) {
            searchDebounce.stop();
            incrementalList.cancel();
            quickCreateButton.setVisible(false);
            quickCreateButton.setManaged(false);
        } else {
            updateQuickCreateVisibility();
            renderList();
        }
        if (!multiSelect) {
            renderSelectedHeader();
        }
    }

    private void renderSelectedHeader() {
        selectedHeader.getChildren().clear();
        if (selectedSingle == null) {
            Label none = new Label(readOnly ? "Sin especificar" : "Ninguna seleccionada");
            none.getStyleClass().add("secondary-text");
            selectedHeader.getChildren().add(none);
            return;
        }

        HBox pill = PlatformBadge.createPill(selectedSingle.name(), selectedSingle.image());
        selectedHeader.getChildren().add(pill);

        if (!readOnly) {
            Button clearButton = new Button("×");
            clearButton.getStyleClass().add("clear-rating-button");
            clearButton.setAccessibleText("Quitar " + selectedSingle.name());
            clearButton.setOnAction(event -> {
                selectedSingle = null;
                renderSelectedHeader();
                renderList();
                notifySelectionChanged();
            });
            selectedHeader.getChildren().add(clearButton);
        }
    }

    private void renderList() {
        searchDebounce.stop();
        incrementalList.cancel();
        updateQuickCreateVisibility();
        if (readOnly) {
            return;
        }

        String filter = UiUtils.normalizeKey(searchField.getText());
        List<OptionItem> filtered = cachedItems.stream()
                .filter(i -> i != null && i.name() != null && !i.name().isBlank())
                .filter(i -> filter.isEmpty() || UiUtils.normalizeKey(i.name()).contains(filter))
                .toList();

        if (filtered.isEmpty()) {
            Label empty = new Label(filter.isEmpty() ? emptyMessage : "Sin coincidencias.");
            empty.getStyleClass().add("secondary-text");
            empty.setWrapText(true);
            if (multiSelect) {
                listPane.getChildren().setAll(empty);
            } else {
                optionsFlow.getChildren().setAll(empty);
            }
            return;
        }

        incrementalList.reset(
                filtered.size(),
                i -> multiSelect ? buildMultiRow(filtered.get(i)) : buildSingleChip(filtered.get(i)));
    }

    private HBox buildMultiRow(OptionItem item) {
        String key = UiUtils.normalizeKey(item.name());
        CheckBox checkBox = new CheckBox();
        checkBox.setSelected(selectedMulti.containsKey(key));
        checkBox.setAccessibleText("Seleccionar " + item.name());
        checkBox.selectedProperty().addListener((obs, previous, checked) -> {
            if (Boolean.TRUE.equals(checked)) {
                selectedMulti.put(key, item.name());
            } else {
                selectedMulti.remove(key);
            }
            notifySelectionChanged();
        });

        Label label = new Label(item.name());
        label.setTextOverrun(OverrunStyle.ELLIPSIS);
        label.setMinWidth(0);
        label.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(label, Priority.ALWAYS);

        HBox row = new HBox(8, checkBox, label);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("checklist-item-row");
        label.setOnMouseClicked(event -> checkBox.setSelected(!checkBox.isSelected()));
        return row;
    }

    private HBox buildSingleChip(OptionItem item) {
        String key = UiUtils.normalizeKey(item.name());
        boolean isSelected = selectedSingle != null
                && UiUtils.normalizeKey(selectedSingle.name()).equals(key);

        HBox chip = new HBox(6);
        chip.setAlignment(Pos.CENTER_LEFT);
        chip.getStyleClass().add("relation-picker-option");
        if (isSelected) {
            chip.getStyleClass().add("relation-picker-option-selected");
        }
        chip.setFocusTraversable(true);

        if (withIcons) {
            chip.getChildren().add(PlatformBadge.createIcon(item.name(), item.image(), 18));
        }

        Label label = new Label(item.name());
        label.setTextOverrun(OverrunStyle.ELLIPSIS);
        label.setMinWidth(Region.USE_PREF_SIZE);
        chip.getChildren().add(label);

        if (isSelected) {
            Label check = new Label("✓");
            check.getStyleClass().add("secondary-text");
            check.setMinWidth(Region.USE_PREF_SIZE);
            chip.getChildren().add(check);
        }

        Runnable toggle = () -> {
            selectedSingle = isSelected ? null : item;
            renderSelectedHeader();
            renderList();
            notifySelectionChanged();
        };
        chip.setOnMouseClicked(event -> toggle.run());
        chip.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER || event.getCode() == KeyCode.SPACE) {
                event.consume();
                toggle.run();
            }
        });
        return chip;
    }

    private void updateQuickCreateVisibility() {
        if (readOnly) {
            quickCreateButton.setVisible(false);
            quickCreateButton.setManaged(false);
            return;
        }
        String raw = searchField.getText() == null ? "" : searchField.getText().trim();
        boolean canCreate = !raw.isEmpty() && findExactMatch(raw).isEmpty();
        quickCreateButton.setVisible(canCreate);
        quickCreateButton.setManaged(canCreate);
        if (canCreate) {
            quickCreateButton.setText("+ Crear «" + raw + "»");
            quickCreateButton.setAccessibleText("Crear " + raw);
        }
    }

    private Optional<OptionItem> findExactMatch(String text) {
        String key = UiUtils.normalizeKey(text);
        return cachedItems.stream()
                .filter(i -> i != null && i.name() != null && UiUtils.normalizeKey(i.name()).equals(key))
                .findFirst();
    }

    private void clearSearchSilently() {
        searchDebounce.stop();
        suppressSearchListener = true;
        try {
            searchField.clear();
        } finally {
            suppressSearchListener = false;
        }
    }

    private void handleSearchEnter() {
        String raw = searchField.getText() == null ? "" : searchField.getText().trim();
        if (raw.isEmpty()) {
            return;
        }
        Optional<OptionItem> exact = findExactMatch(raw);
        if (exact.isPresent()) {
            selectOption(exact.get());
            clearSearchSilently();
            return;
        }
        handleQuickCreate();
    }

    private void handleQuickCreate() {
        String raw = searchField.getText() == null ? "" : searchField.getText().trim();
        if (raw.isEmpty()) {
            return;
        }
        try {
            OptionItem created = creator.apply(raw);
            if (created == null) {
                return;
            }
            selectOption(created);
            clearSearchSilently();
            refresh();
        } catch (PersistenceException | IllegalArgumentException ex) {
            if (onError != null) {
                onError.accept("No se pudo crear «" + raw + "» en la base de datos.");
            }
        }
    }

    private void selectOption(OptionItem item) {
        if (multiSelect) {
            selectedMulti.put(UiUtils.normalizeKey(item.name()), item.name());
            renderList();
        } else {
            selectedSingle = item;
            renderSelectedHeader();
            renderList();
        }
        notifySelectionChanged();
    }

    private void notifySelectionChanged() {
        if (onSelectionChanged != null) {
            onSelectionChanged.run();
        }
    }
}
