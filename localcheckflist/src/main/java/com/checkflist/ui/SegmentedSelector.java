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
 * Selector segmentado genérico de botones intercambiables donde siempre hay una
 * opción seleccionada.
 */
public class SegmentedSelector<T> extends HBox {

    /** Opción seleccionable dentro del control segmentado. */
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

    /** Crea el selector con las opciones dadas y selecciona {@code initialValue}. */
    public SegmentedSelector(List<Option<T>> options, T initialValue) {
        if (options == null || options.isEmpty()) {
            throw new IllegalArgumentException("Se requiere al menos una opción.");
        }
        getStyleClass().add("selector-segmentado");
        setMaxWidth(Region.USE_PREF_SIZE);
        this.defaultValue = initialValue != null ? initialValue : options.get(0).value();

        for (int i = 0; i < options.size(); i++) {
            Option<T> opt = options.get(i);
            String positionClass = i == 0
                    ? "segmento-izquierdo"
                    : (i == options.size() - 1 ? "segmento-derecho" : "segmento-medio");
            ToggleButton button = new ToggleButton(opt.label());
            button.setToggleGroup(group);
            button.setUserData(opt.value());
            button.getStyleClass().addAll("boton-segmento", positionClass);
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

    /** Crea un selector segmentado para los cuatro tipos de obra. */
    public static SegmentedSelector<ArtworkType> forArtworkType(ArtworkType initial) {
        List<Option<ArtworkType>> opts = new ArrayList<>();
        for (ArtworkType type : ArtworkType.values()) {
            String label = Formats.formatArtworkType(type);
            opts.add(new Option<>(type, label, "Tipo: " + label));
        }
        return new SegmentedSelector<>(opts, initial != null ? initial : ArtworkType.FILM);
    }

    /** Crea un selector segmentado para los tres estados de registro. */
    public static SegmentedSelector<ReviewState> forReviewState(ReviewState initial) {
        return new SegmentedSelector<>(List.of(
                new Option<>(ReviewState.PENDING, "Pendiente", "Estado: Pendiente"),
                new Option<>(ReviewState.WATCHING, "En curso", "Estado: En curso"),
                new Option<>(ReviewState.DONE, "Terminado", "Estado: Terminado")),
                initial != null ? initial : ReviewState.DONE);
    }

    /** Cuando es {@code true}, reparte el ancho disponible por igual entre los botones. */
    public void setFullWidth(boolean fullWidth) {
        setMaxWidth(fullWidth ? Double.MAX_VALUE : Region.USE_PREF_SIZE);
        for (ToggleButton button : buttons) {
            button.setMaxWidth(fullWidth ? Double.MAX_VALUE : Region.USE_PREF_SIZE);
            HBox.setHgrow(button, fullWidth ? Priority.ALWAYS : Priority.NEVER);
        }
    }

    /** Devuelve el valor de la opción actualmente seleccionada. */
    @SuppressWarnings("unchecked")
    public T getValue() {
        Toggle selected = group.getSelectedToggle();
        return selected != null ? (T) selected.getUserData() : defaultValue;
    }

    /** Selecciona la opción con el valor indicado sin disparar {@code onChange}. */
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

    /** Registra un callback que recibe el nuevo valor seleccionado. */
    public void setOnChange(Consumer<T> onChange) {
        this.onChange = onChange;
    }

    /** Registra un callback sin argumentos cuando cambia la opción seleccionada. */
    public void setOnChange(Runnable onChange) {
        this.onChange = onChange == null ? null : ignored -> onChange.run();
    }

    /** Devuelve el primer botón para asociar con {@code Label.setLabelFor}. */
    public Node getFocusControl() {
        return buttons.get(0);
    }
}
