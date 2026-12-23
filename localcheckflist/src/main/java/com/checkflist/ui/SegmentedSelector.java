package com.checkflist.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import com.checkflist.model.ArtworkType;
import com.checkflist.model.ReviewState;

import javafx.scene.Node;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

/**
 * Generic segmented control of toggle buttons where one option is always
 * selected.
 */
public class SegmentedSelector<T> extends HBox {

    /** Selectable option inside the segmented control. */
    public record Option<T>(T value, String label, String accessibleText) {
        public Option(T value, String label) {
            this(value, label, label);
        }
    }

    private final ToggleGroup group = new ToggleGroup();
    private final List<ToggleButton> buttons = new ArrayList<>();
    private final T defaultValue;

    private Consumer<T> onChange;
    private boolean updating;

    /** Creates the selector with the given options and selects {@code initialValue}. */
    public SegmentedSelector(List<Option<T>> options, T initialValue) {
        if (options == null || options.isEmpty()) {
            throw new IllegalArgumentException("At least one option is required.");
        }
        getStyleClass().add("segmented-selector");
        setMaxWidth(Region.USE_PREF_SIZE);
        this.defaultValue = initialValue != null ? initialValue : options.get(0).value();

        for (int i = 0; i < options.size(); i++) {
            Option<T> opt = options.get(i);
            String positionClass = i == 0
                    ? "segment-left"
                    : (i == options.size() - 1 ? "segment-right" : "segment-middle");
            ToggleButton button = new ToggleButton(opt.label());
            button.setToggleGroup(group);
            button.setUserData(opt.value());
            button.getStyleClass().addAll("segment-button", positionClass);
            if (opt.accessibleText() != null && !opt.accessibleText().isBlank()) {
                button.setAccessibleText(opt.accessibleText());
            }
            HBox.setHgrow(button, Priority.NEVER);
            buttons.add(button);
        }

        getChildren().addAll(buttons);
        setValue(this.defaultValue);

        group.selectedToggleProperty().addListener((obs, previous, current) -> {
            if (current == null) {
                Toggle restore = previous != null ? previous : buttons.get(0);
                group.selectToggle(restore);
                return;
            }
            if (!updating && onChange != null) {
                onChange.accept(getValue());
            }
        });
    }

    /** Creates a segmented selector for the four artwork types. */
    public static SegmentedSelector<ArtworkType> forArtworkType(ArtworkType initial) {
        List<Option<ArtworkType>> opts = new ArrayList<>();
        for (ArtworkType type : ArtworkType.values()) {
            String label = Formats.formatArtworkType(type);
            opts.add(new Option<>(type, label, "Tipo: " + label));
        }
        return new SegmentedSelector<>(opts, initial != null ? initial : ArtworkType.FILM);
    }

    /** Creates a segmented selector for the three review states. */
    public static SegmentedSelector<ReviewState> forReviewState(ReviewState initial) {
        return new SegmentedSelector<>(List.of(
                new Option<>(ReviewState.PENDING, "Pendiente", "Estado: Pendiente"),
                new Option<>(ReviewState.WATCHING, "En curso", "Estado: En curso"),
                new Option<>(ReviewState.DONE, "Terminado", "Estado: Terminado")),
                initial != null ? initial : ReviewState.DONE);
    }

    /** When {@code true}, distributes available width evenly across all buttons. */
    public void setFullWidth(boolean fullWidth) {
        setMaxWidth(fullWidth ? Double.MAX_VALUE : Region.USE_PREF_SIZE);
        for (ToggleButton button : buttons) {
            button.setMaxWidth(fullWidth ? Double.MAX_VALUE : Region.USE_PREF_SIZE);
            HBox.setHgrow(button, fullWidth ? Priority.ALWAYS : Priority.NEVER);
        }
    }

    /** Returns the currently selected option's value. */
    @SuppressWarnings("unchecked")
    public T getValue() {
        Toggle selected = group.getSelectedToggle();
        return selected != null ? (T) selected.getUserData() : defaultValue;
    }

    /** Selects the option matching {@code value} without firing {@code onChange}. */
    public void setValue(T value) {
        updating = true;
        try {
            for (ToggleButton button : buttons) {
                if (Objects.equals(button.getUserData(), value)) {
                    group.selectToggle(button);
                    return;
                }
            }
            group.selectToggle(buttons.get(0));
        } finally {
            updating = false;
        }
    }

    /** Registers a callback receiving the newly selected value. */
    public void setOnChange(Consumer<T> onChange) {
        this.onChange = onChange;
    }

    /** Registers a no-arg callback invoked when the selected option changes. */
    public void setOnChange(Runnable onChange) {
        this.onChange = onChange == null ? null : ignored -> onChange.run();
    }

    /** Returns the first button for pairing with {@code Label.setLabelFor}. */
    public Node getFocusControl() {
        return buttons.get(0);
    }
}
