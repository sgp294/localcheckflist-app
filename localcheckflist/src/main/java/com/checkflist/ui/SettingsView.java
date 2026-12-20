package com.checkflist.ui;

import com.checkflist.model.ArtworkType;
import com.checkflist.ui.ThemeManager.ThemeMode;

import javafx.geometry.Pos;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

/**
 * Vista de ajustes mostrada en el área principal inferior cuando se activa el
 * botón «Ajustes» de la barra superior.
 */
public class SettingsView extends ScrollPane {

    private final ToggleGroup grupoTema = new ToggleGroup();
    private final ToggleButton botonSistema = new ToggleButton("Automático");
    private final ToggleButton botonClaro = new ToggleButton("Claro");
    private final ToggleButton botonOscuro = new ToggleButton("Oscuro");

    private final ComboBox<ArtworkType> comboPestanaInicial = new ComboBox<>();

    private final ToggleGroup grupoVistaInicial = new ToggleGroup();
    private final ToggleButton botonVistaPendientes = new ToggleButton("Pendientes");
    private final ToggleButton botonVistaHistorial = new ToggleButton("Historial");

    private final ToggleGroup grupoOrdenHistorial = new ToggleGroup();
    private final ToggleButton botonOrdenRecientes = new ToggleButton("Más recientes");
    private final ToggleButton botonOrdenAntiguos = new ToggleButton("Más antiguos");

    private Runnable onHistoryOrderChanged;
    private boolean sincronizando;

    /** Construye el panel de ajustes con apariencia, inicio/listas y atajos. */
    public SettingsView() {
        getStyleClass().add("zona-desplazamiento");
        setFitToWidth(true);
        setFocusTraversable(false);
        setHbarPolicy(ScrollBarPolicy.NEVER);
        setVbarPolicy(ScrollBarPolicy.AS_NEEDED);

        Label titulo = new Label("Ajustes");
        titulo.getStyleClass().add("titulo-modal");

        VBox tarjetaApariencia = construirSeccionApariencia();
        VBox tarjetaInicio = construirSeccionInicioYListas();
        VBox tarjetaAtajos = construirSeccionAtajos();

        VBox contenido = new VBox(16, titulo, tarjetaApariencia, tarjetaInicio, tarjetaAtajos);
        contenido.setMaxWidth(680);
        contenido.getStyleClass().add("ajustes-contenedor");

        HBox envoltorio = new HBox(contenido);
        envoltorio.setAlignment(Pos.TOP_CENTER);
        envoltorio.getStyleClass().add("ajustes-fondo");
        HBox.setHgrow(contenido, Priority.ALWAYS);

        setContent(envoltorio);
        sincronizarConPreferencias();
    }

    /** Callback que se ejecuta al cambiar el orden del historial. */
    public void setOnHistoryOrderChanged(Runnable onHistoryOrderChanged) {
        this.onHistoryOrderChanged = onHistoryOrderChanged;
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
            if (!sincronizando) {
                ThemeManager.setMode((ThemeMode) nuevo.getUserData());
            }
        });

        Label etiquetaTema = new Label("Tema");
        etiquetaTema.getStyleClass().add("etiqueta-campo");
        etiquetaTema.setLabelFor(botonSistema);

        VBox tarjeta = new VBox(10, tituloSeccion, new VBox(6, etiquetaTema, selectorTema));
        tarjeta.getStyleClass().add("formulario-panel");
        return tarjeta;
    }

    private VBox construirSeccionInicioYListas() {
        Label tituloSeccion = new Label("Inicio y listas");
        tituloSeccion.getStyleClass().add("subtitulo-seccion");

        comboPestanaInicial.getItems().addAll(
                null,
                ArtworkType.FILM,
                ArtworkType.SERIE,
                ArtworkType.VIDEOGAME,
                ArtworkType.BOOK);
        comboPestanaInicial.setMaxWidth(260);
        comboPestanaInicial.setConverter(new StringConverter<>() {
            @Override
            public String toString(ArtworkType type) {
                return formatearPestana(type);
            }

            @Override
            public ArtworkType fromString(String string) {
                return null;
            }
        });
        comboPestanaInicial.setCellFactory(listView -> crearCeldaPestana());
        comboPestanaInicial.setButtonCell(crearCeldaPestana());
        comboPestanaInicial.valueProperty().addListener((obs, anterior, nuevo) -> {
            if (!sincronizando) {
                AppPreferences.setDefaultTab(nuevo);
            }
        });

        Label etiquetaPestana = new Label("Pestaña inicial");
        etiquetaPestana.getStyleClass().add("etiqueta-campo");
        etiquetaPestana.setLabelFor(comboPestanaInicial);

        // Vista inicial
        botonVistaPendientes.setToggleGroup(grupoVistaInicial);
        botonVistaPendientes.getStyleClass().addAll("boton-segmento", "segmento-izquierdo");
        botonVistaHistorial.setToggleGroup(grupoVistaInicial);
        botonVistaHistorial.getStyleClass().addAll("boton-segmento", "segmento-derecho");
        HBox selectorVista = new HBox(botonVistaPendientes, botonVistaHistorial);
        selectorVista.getStyleClass().add("selector-segmentado");
        selectorVista.setMaxWidth(Region.USE_PREF_SIZE);

        grupoVistaInicial.selectedToggleProperty().addListener((obs, anterior, nuevo) -> {
            if (nuevo == null) {
                Toggle restaurar = anterior != null ? anterior : botonVistaPendientes;
                grupoVistaInicial.selectToggle(restaurar);
                return;
            }
            if (!sincronizando) {
                AppPreferences.setDefaultPending(nuevo == botonVistaPendientes);
            }
        });

        Label etiquetaVista = new Label("Vista inicial");
        etiquetaVista.getStyleClass().add("etiqueta-campo");
        etiquetaVista.setLabelFor(botonVistaPendientes);

        // Orden del historial
        botonOrdenRecientes.setToggleGroup(grupoOrdenHistorial);
        botonOrdenRecientes.getStyleClass().addAll("boton-segmento", "segmento-izquierdo");
        botonOrdenAntiguos.setToggleGroup(grupoOrdenHistorial);
        botonOrdenAntiguos.getStyleClass().addAll("boton-segmento", "segmento-derecho");
        HBox selectorOrden = new HBox(botonOrdenRecientes, botonOrdenAntiguos);
        selectorOrden.getStyleClass().add("selector-segmentado");
        selectorOrden.setMaxWidth(Region.USE_PREF_SIZE);

        grupoOrdenHistorial.selectedToggleProperty().addListener((obs, anterior, nuevo) -> {
            if (nuevo == null) {
                Toggle restaurar = anterior != null ? anterior : botonOrdenRecientes;
                grupoOrdenHistorial.selectToggle(restaurar);
                return;
            }
            if (!sincronizando) {
                AppPreferences.setHistoryNewestFirst(nuevo == botonOrdenRecientes);
                if (onHistoryOrderChanged != null) {
                    onHistoryOrderChanged.run();
                }
            }
        });

        Label etiquetaOrden = new Label("Orden del historial por fecha de completado");
        etiquetaOrden.getStyleClass().add("etiqueta-campo");
        etiquetaOrden.setLabelFor(botonOrdenRecientes);

        VBox tarjeta = new VBox(14,
                tituloSeccion,
                new VBox(6, etiquetaPestana, comboPestanaInicial),
                new VBox(6, etiquetaVista, selectorVista),
                new VBox(6, etiquetaOrden, selectorOrden));
        tarjeta.getStyleClass().add("formulario-panel");
        return tarjeta;
    }

    private VBox construirSeccionAtajos() {
        Label tituloSeccion = new Label("Atajos de teclado");
        tituloSeccion.getStyleClass().add("subtitulo-seccion");

        VBox lista = new VBox(8,
                crearFilaAtajo("Ctrl+N", "Crear un nuevo registro"),
                crearFilaAtajo("Ctrl+F", "Enfocar el campo de búsqueda"),
                crearFilaAtajo("Esc", "Cerrar el panel de filtros, ficha, ajustes o diálogo activo"),
                crearFilaAtajo("Intro", "Confirmar la acción principal del diálogo"));

        VBox tarjeta = new VBox(12, tituloSeccion, lista);
        tarjeta.getStyleClass().add("formulario-panel");
        return tarjeta;
    }

    private ListCell<ArtworkType> crearCeldaPestana() {
        return new ListCell<>() {
            @Override
            protected void updateItem(ArtworkType item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : formatearPestana(item));
            }
        };
    }

    private String formatearPestana(ArtworkType type) {
        if (type == null) {
            return "Todo";
        }
        return switch (type) {
            case FILM -> "Películas";
            case SERIE -> "Series";
            case VIDEOGAME -> "Videojuegos";
            case BOOK -> "Libros";
        };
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

    /** Refleja el modo de tema actual y las preferencias en los controles. */
    public void sincronizarConTemaActual() {
        sincronizarConPreferencias();
    }

    /** Sincroniza todos los controles de ajustes con las preferencias guardadas. */
    public void sincronizarConPreferencias() {
        sincronizando = true;
        try {
            switch (ThemeManager.getMode()) {
                case SYSTEM -> grupoTema.selectToggle(botonSistema);
                case LIGHT -> grupoTema.selectToggle(botonClaro);
                case DARK -> grupoTema.selectToggle(botonOscuro);
            }
            comboPestanaInicial.setValue(AppPreferences.getDefaultTab());
            grupoVistaInicial.selectToggle(
                    AppPreferences.isDefaultPending() ? botonVistaPendientes : botonVistaHistorial);
            grupoOrdenHistorial.selectToggle(
                    AppPreferences.isHistoryNewestFirst() ? botonOrdenRecientes : botonOrdenAntiguos);
        } finally {
            sincronizando = false;
        }
    }
}
