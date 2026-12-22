package com.checkflist.ui;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;

/**
 * Selector interactivo de valoración con 5 estrellas rellenables por mitades,
 * donde cada media estrella equivale a 1 punto (escala de 1 a 10, o sin
 * valorar).
 */
public class StarRatingControl extends HBox {

    private static final int NUM_STARS = 5;
    private static final double STAR_BOX_SIZE = 26.0;
    private static final String STAR_SVG =
            "M 12 1.5 L 15.09 7.76 L 22 8.77 L 17 13.64 L 18.18 20.52 "
            + "L 12 17.27 L 5.82 20.52 L 7 13.64 L 2 8.77 L 8.91 7.76 Z";

    private final HBox filaEstrellas = new HBox(4);
    private final StackPane[] contenedoresRelleno = new StackPane[NUM_STARS];
    private final Rectangle[] recortesRelleno = new Rectangle[NUM_STARS];
    private final Label etiquetaLectura = new Label();
    private final Button botonQuitar = new Button("Quitar");

    private Integer rating;
    private Integer previewRating;
    private boolean readOnly;
    private Runnable onChange;

    /** Crea un control de valoración sin puntuación inicial. */
    public StarRatingControl() {
        super(12);
        setAlignment(Pos.CENTER_LEFT);

        filaEstrellas.getStyleClass().add("selector-estrellas");
        filaEstrellas.setAlignment(Pos.CENTER_LEFT);
        filaEstrellas.setFocusTraversable(true);

        for (int i = 0; i < NUM_STARS; i++) {
            final int indice = i;
            StackPane ranura = crearRanuraEstrella(indice);
            filaEstrellas.getChildren().add(ranura);
        }

        filaEstrellas.setOnMouseExited(evento -> {
            if (readOnly) {
                return;
            }
            previewRating = null;
            actualizarVista();
        });
        filaEstrellas.setOnKeyPressed(this::manejarTeclado);

        etiquetaLectura.setMinWidth(72);

        botonQuitar.getStyleClass().add("boton-quitar-valoracion");
        botonQuitar.setAccessibleText("Quitar valoración");
        botonQuitar.setOnAction(evento -> {
            setRating(null);
            notificarCambio();
        });

        getChildren().addAll(filaEstrellas, etiquetaLectura, botonQuitar);
        actualizarVista();
    }

    private StackPane crearRanuraEstrella(int indice) {
        SVGPath estrellaVacia = new SVGPath();
        estrellaVacia.setContent(STAR_SVG);
        estrellaVacia.getStyleClass().add("estrella-vacia");

        SVGPath estrellaRellena = new SVGPath();
        estrellaRellena.setContent(STAR_SVG);
        estrellaRellena.getStyleClass().add("estrella-rellena");

        // Envolver el relleno en una caja fija de 26×26 para que el recorte al 50% corte exactamente por el eje central.
        Rectangle recorte = new Rectangle(0, 0, STAR_BOX_SIZE, STAR_BOX_SIZE);
        StackPane capaRellena = new StackPane(estrellaRellena);
        capaRellena.setAlignment(Pos.CENTER);
        capaRellena.setMinSize(STAR_BOX_SIZE, STAR_BOX_SIZE);
        capaRellena.setPrefSize(STAR_BOX_SIZE, STAR_BOX_SIZE);
        capaRellena.setMaxSize(STAR_BOX_SIZE, STAR_BOX_SIZE);
        capaRellena.setClip(recorte);
        capaRellena.setMouseTransparent(true);

        contenedoresRelleno[indice] = capaRellena;
        recortesRelleno[indice] = recorte;

        StackPane ranura = new StackPane(estrellaVacia, capaRellena);
        ranura.getStyleClass().add("estrella-ranura");
        ranura.setAlignment(Pos.CENTER);
        ranura.setMinSize(STAR_BOX_SIZE, STAR_BOX_SIZE);
        ranura.setPrefSize(STAR_BOX_SIZE, STAR_BOX_SIZE);
        ranura.setMaxSize(STAR_BOX_SIZE, STAR_BOX_SIZE);

        ranura.setOnMouseMoved((MouseEvent evento) -> {
            if (readOnly) {
                return;
            }
            previewRating = calcularPuntuacion(indice, evento.getX(), ranura.getWidth());
            actualizarVista();
        });

        ranura.setOnMouseClicked((MouseEvent evento) -> {
            if (readOnly) {
                return;
            }
            filaEstrellas.requestFocus();
            int seleccionada = calcularPuntuacion(indice, evento.getX(), ranura.getWidth());
            if (rating != null && rating == seleccionada) {
                rating = null;
            } else {
                rating = seleccionada;
            }
            previewRating = null;
            actualizarVista();
            notificarCambio();
        });

        return ranura;
    }

    private int calcularPuntuacion(int indiceEstrella, double x, double ancho) {
        double mitad = ancho > 0 ? ancho / 2.0 : STAR_BOX_SIZE / 2.0;
        return x < mitad ? indiceEstrella * 2 + 1 : indiceEstrella * 2 + 2;
    }

    private void manejarTeclado(KeyEvent evento) {
        if (readOnly) {
            return;
        }
        KeyCode codigo = evento.getCode();
        switch (codigo) {
            case RIGHT, UP -> {
                evento.consume();
                int nueva = rating == null ? 1 : Math.min(10, rating + 1);
                cambiarValorPorTeclado(nueva);
            }
            case LEFT, DOWN -> {
                evento.consume();
                Integer nueva = (rating == null || rating <= 1) ? null : rating - 1;
                cambiarValorPorTeclado(nueva);
            }
            case BACK_SPACE, DELETE, DIGIT0, NUMPAD0 -> {
                evento.consume();
                cambiarValorPorTeclado(null);
            }
            case DIGIT1, NUMPAD1 -> asignarTeclaDigito(evento, 1);
            case DIGIT2, NUMPAD2 -> asignarTeclaDigito(evento, 2);
            case DIGIT3, NUMPAD3 -> asignarTeclaDigito(evento, 3);
            case DIGIT4, NUMPAD4 -> asignarTeclaDigito(evento, 4);
            case DIGIT5, NUMPAD5 -> asignarTeclaDigito(evento, 5);
            case DIGIT6, NUMPAD6 -> asignarTeclaDigito(evento, 6);
            case DIGIT7, NUMPAD7 -> asignarTeclaDigito(evento, 7);
            case DIGIT8, NUMPAD8 -> asignarTeclaDigito(evento, 8);
            case DIGIT9, NUMPAD9 -> asignarTeclaDigito(evento, 9);
            default -> {
            }
        }
    }

    private void asignarTeclaDigito(KeyEvent evento, int valor) {
        evento.consume();
        cambiarValorPorTeclado(valor);
    }

    private void cambiarValorPorTeclado(Integer nueva) {
        rating = nueva;
        previewRating = null;
        actualizarVista();
        notificarCambio();
    }

    private void actualizarVista() {
        Integer mostrado = previewRating != null ? previewRating : rating;
        int puntos = mostrado == null ? 0 : mostrado;

        for (int i = 0; i < NUM_STARS; i++) {
            int resto = puntos - i * 2;
            if (resto >= 2) {
                contenedoresRelleno[i].setVisible(true);
                recortesRelleno[i].setWidth(STAR_BOX_SIZE);
            } else if (resto == 1) {
                contenedoresRelleno[i].setVisible(true);
                recortesRelleno[i].setWidth(STAR_BOX_SIZE / 2.0);
            } else {
                contenedoresRelleno[i].setVisible(false);
                recortesRelleno[i].setWidth(0);
            }
        }

        if (mostrado == null) {
            etiquetaLectura.setText("Sin valorar");
            etiquetaLectura.getStyleClass().remove("tarjeta-valoracion");
            if (!etiquetaLectura.getStyleClass().contains("texto-atenuado")) {
                etiquetaLectura.getStyleClass().add("texto-atenuado");
            }
        } else {
            etiquetaLectura.setText(mostrado + "/10");
            etiquetaLectura.getStyleClass().remove("texto-atenuado");
            if (!etiquetaLectura.getStyleClass().contains("tarjeta-valoracion")) {
                etiquetaLectura.getStyleClass().add("tarjeta-valoracion");
            }
        }

        boolean hayValoracion = rating != null && !readOnly;
        botonQuitar.setVisible(hayValoracion);
        botonQuitar.setManaged(hayValoracion);

        filaEstrellas.setAccessibleText(rating == null
                ? "Valoración: sin valorar"
                : "Valoración: " + rating + " de 10");
    }

    /** Activa o desactiva el modo de solo lectura manteniendo las estrellas visibles. */
    public void setReadOnly(boolean readOnly) {
        this.readOnly = readOnly;
        this.previewRating = null;
        filaEstrellas.setFocusTraversable(!readOnly);
        actualizarVista();
    }

    /** Devuelve la valoración seleccionada (1..10) o {@code null} si está sin valorar. */
    public Integer getRating() {
        return rating;
    }

    /**
     * Establece la valoración actual ({@code null} o un entero entre 1 y 10).
     *
     * @param rating nueva valoración
     */
    public void setRating(Integer rating) {
        if (rating != null && (rating < 1 || rating > 10)) {
            throw new IllegalArgumentException("La valoración debe estar entre 1 y 10.");
        }
        this.rating = rating;
        this.previewRating = null;
        actualizarVista();
    }

    /** Devuelve el control enfocable para asociarlo con {@code Label.setLabelFor}. */
    public Node getFocusControl() {
        return filaEstrellas;
    }

    /** Registra un callback opcional cuando cambia la valoración confirmada. */
    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    private void notificarCambio() {
        if (onChange != null) {
            onChange.run();
        }
    }
}
