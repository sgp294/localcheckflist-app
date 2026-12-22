package com.checkflist.ui;

import com.checkflist.model.ArtworkType;

import javafx.scene.Node;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

/**
 * Selector segmentado de cuatro botones intercambiables para elegir el tipo de
 * obra: {@code Película}, {@code Serie}, {@code Videojuego} o {@code Libro}.
 */
public class TypeSelector extends HBox {

    private final ToggleGroup grupo = new ToggleGroup();
    private final ToggleButton botonPelicula = new ToggleButton("Película");
    private final ToggleButton botonSerie = new ToggleButton("Serie");
    private final ToggleButton botonVideojuego = new ToggleButton("Videojuego");
    private final ToggleButton botonLibro = new ToggleButton("Libro");

    private Runnable onChange;
    private boolean actualizando;

    /** Crea el selector con «Película» seleccionado por defecto. */
    public TypeSelector() {
        getStyleClass().add("selector-segmentado");
        setMaxWidth(Region.USE_PREF_SIZE);

        configurarBoton(botonPelicula, ArtworkType.FILM, "segmento-izquierdo");
        configurarBoton(botonSerie, ArtworkType.SERIE, "segmento-medio");
        configurarBoton(botonVideojuego, ArtworkType.VIDEOGAME, "segmento-medio");
        configurarBoton(botonLibro, ArtworkType.BOOK, "segmento-derecho");

        getChildren().addAll(botonPelicula, botonSerie, botonVideojuego, botonLibro);
        grupo.selectToggle(botonPelicula);

        grupo.selectedToggleProperty().addListener((obs, anterior, nuevo) -> {
            if (nuevo == null) {
                Toggle restaurar = anterior != null ? anterior : botonPelicula;
                grupo.selectToggle(restaurar);
                return;
            }
            if (!actualizando && onChange != null) {
                onChange.run();
            }
        });
    }

    private void configurarBoton(ToggleButton boton, ArtworkType tipo, String clasePosicion) {
        boton.setToggleGroup(grupo);
        boton.setUserData(tipo);
        boton.getStyleClass().addAll("boton-segmento", clasePosicion);
        boton.setAccessibleText("Tipo: " + Formats.formatArtworkType(tipo));
        HBox.setHgrow(boton, Priority.NEVER);
    }

    /**
     * Cuando es {@code true}, los cuatro botones de tipo se reparten todo el
     * ancho disponible del contenedor por igual.
     */
    public void setFullWidth(boolean fullWidth) {
        if (fullWidth) {
            setMaxWidth(Double.MAX_VALUE);
            for (ToggleButton boton : new ToggleButton[] {
                    botonPelicula, botonSerie, botonVideojuego, botonLibro }) {
                boton.setMaxWidth(Double.MAX_VALUE);
                HBox.setHgrow(boton, Priority.ALWAYS);
            }
        } else {
            setMaxWidth(Region.USE_PREF_SIZE);
            for (ToggleButton boton : new ToggleButton[] {
                    botonPelicula, botonSerie, botonVideojuego, botonLibro }) {
                boton.setMaxWidth(Region.USE_PREF_SIZE);
                HBox.setHgrow(boton, Priority.NEVER);
            }
        }
    }

    /** Devuelve el tipo de obra actualmente seleccionado. */
    public ArtworkType getType() {
        Toggle seleccionado = grupo.getSelectedToggle();
        return seleccionado != null ? (ArtworkType) seleccionado.getUserData() : ArtworkType.FILM;
    }

    /** Establece el tipo de obra seleccionado. */
    public void setType(ArtworkType type) {
        actualizando = true;
        try {
            ArtworkType efectivo = type == null ? ArtworkType.FILM : type;
            switch (efectivo) {
                case FILM -> grupo.selectToggle(botonPelicula);
                case SERIE -> grupo.selectToggle(botonSerie);
                case VIDEOGAME -> grupo.selectToggle(botonVideojuego);
                case BOOK -> grupo.selectToggle(botonLibro);
            }
        } finally {
            actualizando = false;
        }
    }

    /** Registra un callback opcional cuando cambia el tipo seleccionado. */
    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    /** Devuelve el primer botón para asociar con {@code Label.setLabelFor}. */
    public Node getFocusControl() {
        return botonPelicula;
    }
}
