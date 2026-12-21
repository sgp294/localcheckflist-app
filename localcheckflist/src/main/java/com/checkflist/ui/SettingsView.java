package com.checkflist.ui;

import com.checkflist.model.ArtworkType;
import com.checkflist.ui.AppPreferences.HistoryGrouping;
import com.checkflist.ui.ThemeManager.ColorPreset;
import com.checkflist.ui.ThemeManager.PaletteColors;
import com.checkflist.ui.ThemeManager.ThemeMode;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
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

    // Selectores de color para modo claro
    private final ColorPicker claroAcento = new ColorPicker();
    private final ColorPicker claroFondo = new ColorPicker();
    private final ColorPicker claroPanel = new ColorPicker();
    private final ColorPicker claroEstrellas = new ColorPicker();

    // Selectores de color para modo oscuro
    private final ColorPicker oscuroAcento = new ColorPicker();
    private final ColorPicker oscuroFondo = new ColorPicker();
    private final ColorPicker oscuroPanel = new ColorPicker();
    private final ColorPicker oscuroEstrellas = new ColorPicker();

    private final ComboBox<ArtworkType> comboPestanaInicial = new ComboBox<>();

    private final ToggleGroup grupoVistaInicial = new ToggleGroup();
    private final ToggleButton botonVistaPendientes = new ToggleButton("Pendientes");
    private final ToggleButton botonVistaHistorial = new ToggleButton("Historial");

    private final ToggleGroup grupoOrdenHistorial = new ToggleGroup();
    private final ToggleButton botonOrdenRecientes = new ToggleButton("Más recientes");
    private final ToggleButton botonOrdenAntiguos = new ToggleButton("Más antiguos");

    private final ToggleGroup grupoAgrupacionHistorial = new ToggleGroup();
    private final ToggleButton botonAgruparNinguno = new ToggleButton("Sin separar");
    private final ToggleButton botonAgruparMes = new ToggleButton("Mes");
    private final ToggleButton botonAgruparAnio = new ToggleButton("Año");

    private Runnable onHistoryOrderChanged;
    private Runnable onHistoryGroupingChanged;
    private boolean sincronizando;

    /** Construye el panel de ajustes con apariencia, colores, inicio/listas y atajos. */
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

    /** Callback que se ejecuta al cambiar el modo de separadores del historial. */
    public void setOnHistoryGroupingChanged(Runnable onHistoryGroupingChanged) {
        this.onHistoryGroupingChanged = onHistoryGroupingChanged;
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

        // Paletas rápidas
        Label etiquetaPaletas = new Label("Paletas rápidas");
        etiquetaPaletas.getStyleClass().add("etiqueta-campo");
        FlowPane filaPaletas = new FlowPane(8, 8);
        for (ColorPreset preset : ColorPreset.values()) {
            Button botonPaleta = crearBotonPaleta(preset);
            filaPaletas.getChildren().add(botonPaleta);
        }

        // Selectores de color individuales por modo
        Label tituloClaro = new Label("Modo claro");
        tituloClaro.getStyleClass().add("titulo-subgrupo");

        Label tituloOscuro = new Label("Modo oscuro");
        tituloOscuro.getStyleClass().add("titulo-subgrupo");

        VBox colClaro = new VBox(8,
                tituloClaro,
                crearFilaColor("Acento", claroAcento, "Color de acento en modo claro", true),
                crearFilaColor("Fondo", claroFondo, "Color de fondo en modo claro", true),
                crearFilaColor("Paneles", claroPanel, "Color de paneles y tarjetas en modo claro", true),
                crearFilaColor("Estrellas", claroEstrellas, "Color de estrellas en modo claro", true));

        VBox colOscuro = new VBox(8,
                tituloOscuro,
                crearFilaColor("Acento", oscuroAcento, "Color de acento en modo oscuro", false),
                crearFilaColor("Fondo", oscuroFondo, "Color de fondo en modo oscuro", false),
                crearFilaColor("Paneles", oscuroPanel, "Color de paneles y tarjetas en modo oscuro", false),
                crearFilaColor("Estrellas", oscuroEstrellas, "Color de estrellas en modo oscuro", false));

        GridPane rejillaColores = new GridPane();
        rejillaColores.setHgap(24);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setPercentWidth(50);
        c1.setHgrow(Priority.ALWAYS);
        ColumnConstraints c2 = new ColumnConstraints();
        c2.setPercentWidth(50);
        c2.setHgrow(Priority.ALWAYS);
        rejillaColores.getColumnConstraints().addAll(c1, c2);
        rejillaColores.add(colClaro, 0, 0);
        rejillaColores.add(colOscuro, 1, 0);

        Button botonRestablecer = new Button("Restablecer colores");
        botonRestablecer.setAccessibleText("Restablecer colores por defecto");
        botonRestablecer.setOnAction(evento -> {
            ThemeManager.resetColors();
            sincronizarConPreferencias();
        });
        HBox filaRestablecer = new HBox(botonRestablecer);
        filaRestablecer.setAlignment(Pos.CENTER_RIGHT);

        Label etiquetaPersonalizar = new Label("Colores personalizados");
        etiquetaPersonalizar.getStyleClass().add("etiqueta-campo");

        VBox tarjeta = new VBox(14,
                tituloSeccion,
                new VBox(6, etiquetaTema, selectorTema),
                new VBox(6, etiquetaPaletas, filaPaletas),
                new VBox(8, etiquetaPersonalizar, rejillaColores),
                filaRestablecer);
        tarjeta.getStyleClass().add("formulario-panel");
        return tarjeta;
    }

    private Button crearBotonPaleta(ColorPreset preset) {
        Circle muestra = new Circle(6, ThemeManager.parseColor(preset.getDark().accent(), Color.GOLD));
        muestra.getStyleClass().add("muestra-paleta");

        Button boton = new Button(preset.getLabel(), muestra);
        boton.setGraphicTextGap(8);
        boton.setAccessibleText("Aplicar paleta " + preset.getLabel());
        boton.setOnAction(evento -> {
            ThemeManager.applyPreset(preset);
            sincronizarConPreferencias();
        });
        return boton;
    }

    private HBox crearFilaColor(String texto, ColorPicker picker, String textoAccesible, boolean esClaro) {
        Label etiqueta = new Label(texto);
        etiqueta.getStyleClass().add("texto-atenuado");
        etiqueta.setLabelFor(picker);
        etiqueta.setMinWidth(68);

        picker.setAccessibleText(textoAccesible);
        picker.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(picker, Priority.ALWAYS);
        picker.setOnAction(evento -> {
            if (!sincronizando) {
                guardarColoresDesdePickers(esClaro);
            }
        });

        HBox fila = new HBox(10, etiqueta, picker);
        fila.setAlignment(Pos.CENTER_LEFT);
        return fila;
    }

    private void guardarColoresDesdePickers(boolean esClaro) {
        if (esClaro) {
            ThemeManager.setLightColors(new PaletteColors(
                    ThemeManager.toHex(claroAcento.getValue()),
                    ThemeManager.toHex(claroFondo.getValue()),
                    ThemeManager.toHex(claroPanel.getValue()),
                    ThemeManager.toHex(claroEstrellas.getValue())));
        } else {
            ThemeManager.setDarkColors(new PaletteColors(
                    ThemeManager.toHex(oscuroAcento.getValue()),
                    ThemeManager.toHex(oscuroFondo.getValue()),
                    ThemeManager.toHex(oscuroPanel.getValue()),
                    ThemeManager.toHex(oscuroEstrellas.getValue())));
        }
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

        botonAgruparNinguno.setToggleGroup(grupoAgrupacionHistorial);
        botonAgruparNinguno.setUserData(HistoryGrouping.NONE);
        botonAgruparNinguno.getStyleClass().addAll("boton-segmento", "segmento-izquierdo");
        botonAgruparNinguno.setAccessibleText("Mostrar el historial sin separadores");

        botonAgruparMes.setToggleGroup(grupoAgrupacionHistorial);
        botonAgruparMes.setUserData(HistoryGrouping.MONTH);
        botonAgruparMes.getStyleClass().addAll("boton-segmento", "segmento-medio");
        botonAgruparMes.setAccessibleText("Separar el historial por mes");

        botonAgruparAnio.setToggleGroup(grupoAgrupacionHistorial);
        botonAgruparAnio.setUserData(HistoryGrouping.YEAR);
        botonAgruparAnio.getStyleClass().addAll("boton-segmento", "segmento-derecho");
        botonAgruparAnio.setAccessibleText("Separar el historial por año");

        HBox selectorAgrupacion = new HBox(botonAgruparNinguno, botonAgruparMes, botonAgruparAnio);
        selectorAgrupacion.getStyleClass().add("selector-segmentado");
        selectorAgrupacion.setMaxWidth(Region.USE_PREF_SIZE);

        grupoAgrupacionHistorial.selectedToggleProperty().addListener((obs, anterior, nuevo) -> {
            if (nuevo == null) {
                Toggle restaurar = anterior != null ? anterior : botonAgruparMes;
                grupoAgrupacionHistorial.selectToggle(restaurar);
                return;
            }
            if (!sincronizando) {
                AppPreferences.setHistoryGrouping((HistoryGrouping) nuevo.getUserData());
                if (onHistoryGroupingChanged != null) {
                    onHistoryGroupingChanged.run();
                }
            }
        });

        Label etiquetaAgrupacion = new Label("Separadores del historial");
        etiquetaAgrupacion.getStyleClass().add("etiqueta-campo");
        etiquetaAgrupacion.setLabelFor(botonAgruparNinguno);

        VBox tarjeta = new VBox(14,
                tituloSeccion,
                new VBox(6, etiquetaPestana, comboPestanaInicial),
                new VBox(6, etiquetaVista, selectorVista),
                new VBox(6, etiquetaOrden, selectorOrden),
                new VBox(6, etiquetaAgrupacion, selectorAgrupacion));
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

            PaletteColors claros = ThemeManager.getLightColors();
            claroAcento.setValue(ThemeManager.parseColor(claros.accent(), Color.web("#e5b324")));
            claroFondo.setValue(ThemeManager.parseColor(claros.background(), Color.web("#f1f1f3")));
            claroPanel.setValue(ThemeManager.parseColor(claros.surface(), Color.web("#ffffff")));
            claroEstrellas.setValue(ThemeManager.parseColor(claros.stars(), Color.web("#c79200")));

            PaletteColors oscuros = ThemeManager.getDarkColors();
            oscuroAcento.setValue(ThemeManager.parseColor(oscuros.accent(), Color.web("#e5b324")));
            oscuroFondo.setValue(ThemeManager.parseColor(oscuros.background(), Color.web("#141619")));
            oscuroPanel.setValue(ThemeManager.parseColor(oscuros.surface(), Color.web("#1d2025")));
            oscuroEstrellas.setValue(ThemeManager.parseColor(oscuros.stars(), Color.web("#f0be35")));

            comboPestanaInicial.setValue(AppPreferences.getDefaultTab());
            grupoVistaInicial.selectToggle(
                    AppPreferences.isDefaultPending() ? botonVistaPendientes : botonVistaHistorial);
            grupoOrdenHistorial.selectToggle(
                    AppPreferences.isHistoryNewestFirst() ? botonOrdenRecientes : botonOrdenAntiguos);
            switch (AppPreferences.getHistoryGrouping()) {
                case NONE -> grupoAgrupacionHistorial.selectToggle(botonAgruparNinguno);
                case MONTH -> grupoAgrupacionHistorial.selectToggle(botonAgruparMes);
                case YEAR -> grupoAgrupacionHistorial.selectToggle(botonAgruparAnio);
            }
        } finally {
            sincronizando = false;
        }
    }
}
