package com.checkflist.ui;

import com.checkflist.model.ReviewState;

import javafx.scene.Node;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

/**
 * Selector segmentado de tres botones para elegir el estado de un registro:
 * {@code Pendiente}, {@code En curso} o {@code Terminado}.
 */
public class StateSelector extends HBox {

    private final ToggleGroup grupo = new ToggleGroup();
    private final ToggleButton botonPendiente = new ToggleButton("Pendiente");
    private final ToggleButton botonEnCurso = new ToggleButton("En curso");
    private final ToggleButton botonTerminado = new ToggleButton("Terminado");

    private Runnable onChange;
    private boolean actualizando;

    /** Crea el selector con «Terminado» seleccionado por defecto. */
    public StateSelector() {
        getStyleClass().add("selector-segmentado");
        setMaxWidth(Region.USE_PREF_SIZE);

        configurarBoton(botonPendiente, ReviewState.PENDING, "segmento-izquierdo");
        configurarBoton(botonEnCurso, ReviewState.WATCHING, "segmento-medio");
        configurarBoton(botonTerminado, ReviewState.DONE, "segmento-derecho");

        getChildren().addAll(botonPendiente, botonEnCurso, botonTerminado);
        grupo.selectToggle(botonTerminado);

        grupo.selectedToggleProperty().addListener((obs, anterior, nuevo) -> {
            if (nuevo == null) {
                Toggle restaurar = anterior != null ? anterior : botonTerminado;
                grupo.selectToggle(restaurar);
                return;
            }
            if (!actualizando && onChange != null) {
                onChange.run();
            }
        });
    }

    private void configurarBoton(ToggleButton boton, ReviewState estado, String clasePosicion) {
        boton.setToggleGroup(grupo);
        boton.setUserData(estado);
        boton.getStyleClass().addAll("boton-segmento", clasePosicion);
        boton.setAccessibleText("Estado: " + Formats.formatReviewState(estado));
        HBox.setHgrow(boton, Priority.NEVER);
    }

    /**
     * Cuando es {@code true}, los tres botones de estado se reparten todo el
     * ancho disponible del contenedor por igual.
     */
    public void setFullWidth(boolean fullWidth) {
        if (fullWidth) {
            setMaxWidth(Double.MAX_VALUE);
            for (ToggleButton boton : new ToggleButton[] { botonPendiente, botonEnCurso, botonTerminado }) {
                boton.setMaxWidth(Double.MAX_VALUE);
                HBox.setHgrow(boton, Priority.ALWAYS);
            }
        } else {
            setMaxWidth(Region.USE_PREF_SIZE);
            for (ToggleButton boton : new ToggleButton[] { botonPendiente, botonEnCurso, botonTerminado }) {
                boton.setMaxWidth(Region.USE_PREF_SIZE);
                HBox.setHgrow(boton, Priority.NEVER);
            }
        }
    }

    /** Devuelve el estado actualmente seleccionado. */
    public ReviewState getState() {
        Toggle seleccionado = grupo.getSelectedToggle();
        return seleccionado != null ? (ReviewState) seleccionado.getUserData() : ReviewState.DONE;
    }

    /** Establece el estado seleccionado. */
    public void setState(ReviewState state) {
        actualizando = true;
        try {
            ReviewState efectivo = state == null ? ReviewState.DONE : state;
            switch (efectivo) {
                case PENDING -> grupo.selectToggle(botonPendiente);
                case WATCHING -> grupo.selectToggle(botonEnCurso);
                case DONE -> grupo.selectToggle(botonTerminado);
            }
        } finally {
            actualizando = false;
        }
    }

    /** Registra un callback opcional cuando cambia el estado seleccionado. */
    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    /** Devuelve el primer botón para asociar con {@code Label.setLabelFor}. */
    public Node getFocusControl() {
        return botonPendiente;
    }
}
