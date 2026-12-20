package com.checkflist.ui;

import com.checkflist.ui.ThemeManager.ThemeMode;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Vista de ajustes mostrada en el área principal inferior cuando se activa el
 * botón «Ajustes» de la barra superior.
 */
public class SettingsView extends ScrollPane {

    private final ToggleGroup grupoTema = new ToggleGroup();
    private final ToggleButton botonSistema = new ToggleButton("Automático");
    private final ToggleButton botonClaro = new ToggleButton("Claro");
    private final ToggleButton botonOscuro = new ToggleButton("Oscuro");

    /** Construye el panel de ajustes con selector de tema y atajos. */
    public SettingsView() {
        getStyleClass().add("zona-desplazamiento");
        setFitToWidth(true);
        setFocusTraversable(false);
        setHbarPolicy(ScrollBarPolicy.NEVER);
        setVbarPolicy(ScrollBarPolicy.AS_NEEDED);

        Label titulo = new Label("Ajustes");
        titulo.getStyleClass().add("titulo-modal");

        VBox tarjetaApariencia = construirSeccionApariencia();
        VBox tarjetaAtajos = construirSeccionAtajos();

        VBox contenido = new VBox(16, new VBox(4, titulo), tarjetaApariencia, tarjetaAtajos);
        contenido.setMaxWidth(680);
        contenido.getStyleClass().add("ajustes-contenedor");

        HBox envoltorio = new HBox(contenido);
        envoltorio.setAlignment(Pos.TOP_CENTER);
        envoltorio.getStyleClass().add("ajustes-fondo");
        HBox.setHgrow(contenido, Priority.ALWAYS);

        setContent(envoltorio);
        sincronizarConTemaActual();
    }

    private VBox construirSeccionApariencia() {
        Label tituloSeccion = new Label("Apariencia");
        tituloSeccion.getStyleClass().add("subtitulo-seccion");

        botonSistema.setToggleGroup(grupoTema);
        botonSistema.setUserData(ThemeMode.SYSTEM);
        botonSistema.getStyleClass().addAll("boton-segmento", "segmento-izquierdo");
        botonSistema.setAccessibleText("Tema automático según el sistema");

        botonClaro.setToggleGroup(grupoTema);
        botonClaro.setUserData(ThemeMode.LIGHT);
        botonClaro.getStyleClass().addAll("boton-segmento", "segmento-medio");
        botonClaro.setAccessibleText("Tema claro");

        botonOscuro.setToggleGroup(grupoTema);
        botonOscuro.setUserData(ThemeMode.DARK);
        botonOscuro.getStyleClass().addAll("boton-segmento", "segmento-derecho");
        botonOscuro.setAccessibleText("Tema oscuro");

        HBox selectorTema = new HBox(botonSistema, botonClaro, botonOscuro);
        selectorTema.getStyleClass().add("selector-segmentado");
        selectorTema.setMaxWidth(Region.USE_PREF_SIZE);

        grupoTema.selectedToggleProperty().addListener((obs, anterior, nuevo) -> {
            if (nuevo == null) {
                Toggle restaurar = anterior != null ? anterior : botonSistema;
                grupoTema.selectToggle(restaurar);
                return;
            }
            ThemeMode modo = (ThemeMode) nuevo.getUserData();
            ThemeManager.setMode(modo);
        });

        Label etiquetaTema = new Label("Tema");
        etiquetaTema.getStyleClass().add("etiqueta-campo");
        etiquetaTema.setLabelFor(botonSistema);

        VBox tarjeta = new VBox(10, tituloSeccion, new VBox(6, etiquetaTema, selectorTema));
        tarjeta.getStyleClass().add("formulario-panel");
        return tarjeta;
    }

    private VBox construirSeccionAtajos() {
        Label tituloSeccion = new Label("Atajos de teclado");
        tituloSeccion.getStyleClass().add("subtitulo-seccion");

        VBox lista = new VBox(8,
                crearFilaAtajo("Ctrl+N", "Crear una nueva obra"),
                crearFilaAtajo("Ctrl+F", "Enfocar el campo de búsqueda"),
                crearFilaAtajo("Esc", "Cerrar el panel de filtros, ficha, ajustes o diálogo activo"),
                crearFilaAtajo("Intro", "Confirmar la acción principal del diálogo"));

        VBox tarjeta = new VBox(12, tituloSeccion, lista);
        tarjeta.getStyleClass().add("formulario-panel");
        return tarjeta;
    }

    private HBox crearFilaAtajo(String combinacion, String descripcion) {
        Label etiquetaTecla = new Label(combinacion);
        etiquetaTecla.getStyleClass().add("atajo-tecla");
        etiquetaTecla.setMinWidth(74);
        etiquetaTecla.setAlignment(Pos.CENTER);

        Label etiquetaDesc = new Label(descripcion);
        etiquetaDesc.getStyleClass().add("texto-atenuado");
        etiquetaDesc.setWrapText(true);

        HBox fila = new HBox(12, etiquetaTecla, etiquetaDesc);
        fila.setAlignment(Pos.CENTER_LEFT);
        return fila;
    }

    /** Refleja el modo de tema actual en el selector segmentado. */
    public void sincronizarConTemaActual() {
        ThemeMode modo = ThemeManager.getMode();
        switch (modo) {
            case SYSTEM -> grupoTema.selectToggle(botonSistema);
            case LIGHT -> grupoTema.selectToggle(botonClaro);
            case DARK -> grupoTema.selectToggle(botonOscuro);
        }
    }
}
