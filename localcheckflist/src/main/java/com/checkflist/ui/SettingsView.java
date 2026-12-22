package com.checkflist.ui;

import java.util.List;

import com.checkflist.model.ArtworkType;
import com.checkflist.ui.AppPreferences.HistoryGrouping;
import com.checkflist.ui.SegmentedSelector.Option;
import com.checkflist.ui.ThemeManager.ColorPreset;
import com.checkflist.ui.ThemeManager.PaletteColors;
import com.checkflist.ui.ThemeManager.ThemeMode;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

/**
 * Vista de ajustes mostrada en el área principal inferior cuando se activa el
 * botón «Ajustes» de la barra superior.
 */
public class SettingsView extends ScrollPane {

    private final SegmentedSelector<ThemeMode> selectorTema = new SegmentedSelector<>(List.of(
            new Option<>(ThemeMode.SYSTEM, "Automático", "Tema automático según el sistema"),
            new Option<>(ThemeMode.LIGHT, "Claro", "Tema claro"),
            new Option<>(ThemeMode.DARK, "Oscuro", "Tema oscuro")),
            ThemeManager.getMode());

    private final ColorPicker claroAcento = new ColorPicker();
    private final ColorPicker claroFondo = new ColorPicker();
    private final ColorPicker claroPanel = new ColorPicker();
    private final ColorPicker claroEstrellas = new ColorPicker();

    private final ColorPicker oscuroAcento = new ColorPicker();
    private final ColorPicker oscuroFondo = new ColorPicker();
    private final ColorPicker oscuroPanel = new ColorPicker();
    private final ColorPicker oscuroEstrellas = new ColorPicker();

    private final ComboBox<ArtworkType> comboPestanaInicial = new ComboBox<>();

    private final SegmentedSelector<Boolean> selectorVistaInicial = new SegmentedSelector<>(List.of(
            new Option<>(true, "Pendientes"),
            new Option<>(false, "Historial")),
            AppPreferences.isDefaultPending());

    private final SegmentedSelector<Boolean> selectorOrdenHistorial = new SegmentedSelector<>(List.of(
            new Option<>(true, "Más recientes"),
            new Option<>(false, "Más antiguos")),
            AppPreferences.isHistoryNewestFirst());

    private final SegmentedSelector<HistoryGrouping> selectorAgrupacionHistorial = new SegmentedSelector<>(List.of(
            new Option<>(HistoryGrouping.NONE, "Sin separar", "Mostrar el historial sin separadores"),
            new Option<>(HistoryGrouping.MONTH, "Mes", "Separar el historial por mes"),
            new Option<>(HistoryGrouping.YEAR, "Año", "Separar el historial por año")),
            AppPreferences.getHistoryGrouping());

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

        VBox contenido = new VBox(16,
                titulo,
                construirSeccionApariencia(),
                construirSeccionInicioYListas(),
                construirSeccionAtajos());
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

        selectorTema.setOnChange(mode -> {
            if (!sincronizando) {
                ThemeManager.setMode(mode);
            }
        });

        FlowPane filaPaletas = new FlowPane(8, 8);
        for (ColorPreset preset : ColorPreset.values()) {
            filaPaletas.getChildren().add(crearBotonPaleta(preset));
        }

        GridPane rejillaColores = new GridPane();
        rejillaColores.setHgap(24);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setPercentWidth(50);
        c1.setHgrow(Priority.ALWAYS);
        ColumnConstraints c2 = new ColumnConstraints();
        c2.setPercentWidth(50);
        c2.setHgrow(Priority.ALWAYS);
        rejillaColores.getColumnConstraints().addAll(c1, c2);
        rejillaColores.add(crearColumnaColores("Modo claro", "claro", true,
                claroAcento, claroFondo, claroPanel, claroEstrellas), 0, 0);
        rejillaColores.add(crearColumnaColores("Modo oscuro", "oscuro", false,
                oscuroAcento, oscuroFondo, oscuroPanel, oscuroEstrellas), 1, 0);

        Button botonRestablecer = new Button("Restablecer colores");
        botonRestablecer.setAccessibleText("Restablecer colores por defecto");
        botonRestablecer.setOnAction(evento -> {
            ThemeManager.resetColors();
            sincronizarConPreferencias();
        });
        HBox filaRestablecer = new HBox(botonRestablecer);
        filaRestablecer.setAlignment(Pos.CENTER_RIGHT);

        VBox tarjeta = new VBox(14,
                tituloSeccion,
                UiUtils.createFieldGroup("Tema", selectorTema, selectorTema.getFocusControl()),
                UiUtils.createFieldGroup("Paletas rápidas", filaPaletas),
                UiUtils.createFieldGroup("Colores personalizados", rejillaColores),
                filaRestablecer);
        tarjeta.getStyleClass().add("formulario-panel");
        return tarjeta;
    }

    private VBox crearColumnaColores(
            String titulo,
            String sufijoModo,
            boolean esClaro,
            ColorPicker acento,
            ColorPicker fondo,
            ColorPicker panel,
            ColorPicker estrellas) {
        Label encabezado = new Label(titulo);
        encabezado.getStyleClass().add("titulo-subgrupo");
        return new VBox(8,
                encabezado,
                crearFilaColor("Acento", acento, "Color de acento en modo " + sufijoModo, esClaro),
                crearFilaColor("Fondo", fondo, "Color de fondo en modo " + sufijoModo, esClaro),
                crearFilaColor("Paneles", panel, "Color de paneles y tarjetas en modo " + sufijoModo, esClaro),
                crearFilaColor("Estrellas", estrellas, "Color de estrellas en modo " + sufijoModo, esClaro));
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
        UiUtils.configureComboBox(comboPestanaInicial, this::formatearPestana);
        comboPestanaInicial.valueProperty().addListener((obs, anterior, nuevo) -> {
            if (!sincronizando) {
                AppPreferences.setDefaultTab(nuevo);
            }
        });

        selectorVistaInicial.setOnChange(pendientes -> {
            if (!sincronizando) {
                AppPreferences.setDefaultPending(pendientes);
            }
        });

        selectorOrdenHistorial.setOnChange(recientes -> {
            if (!sincronizando) {
                AppPreferences.setHistoryNewestFirst(recientes);
                if (onHistoryOrderChanged != null) {
                    onHistoryOrderChanged.run();
                }
            }
        });

        selectorAgrupacionHistorial.setOnChange(grouping -> {
            if (!sincronizando) {
                AppPreferences.setHistoryGrouping(grouping);
                if (onHistoryGroupingChanged != null) {
                    onHistoryGroupingChanged.run();
                }
            }
        });

        VBox tarjeta = new VBox(14,
                tituloSeccion,
                UiUtils.createFieldGroup("Pestaña inicial", comboPestanaInicial),
                UiUtils.createFieldGroup("Vista inicial", selectorVistaInicial, selectorVistaInicial.getFocusControl()),
                UiUtils.createFieldGroup("Orden del historial por fecha de completado",
                        selectorOrdenHistorial, selectorOrdenHistorial.getFocusControl()),
                UiUtils.createFieldGroup("Separadores del historial",
                        selectorAgrupacionHistorial, selectorAgrupacionHistorial.getFocusControl()));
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

    /** Sincroniza todos los controles de ajustes con las preferencias guardadas. */
    public void sincronizarConPreferencias() {
        sincronizando = true;
        try {
            selectorTema.setValue(ThemeManager.getMode());
            cargarPaletaEnPickers(ThemeManager.getLightColors(),
                    claroAcento, claroFondo, claroPanel, claroEstrellas,
                    "#e5b324", "#f1f1f3", "#ffffff", "#c79200");
            cargarPaletaEnPickers(ThemeManager.getDarkColors(),
                    oscuroAcento, oscuroFondo, oscuroPanel, oscuroEstrellas,
                    "#e5b324", "#141619", "#1d2025", "#f0be35");
            comboPestanaInicial.setValue(AppPreferences.getDefaultTab());
            selectorVistaInicial.setValue(AppPreferences.isDefaultPending());
            selectorOrdenHistorial.setValue(AppPreferences.isHistoryNewestFirst());
            selectorAgrupacionHistorial.setValue(AppPreferences.getHistoryGrouping());
        } finally {
            sincronizando = false;
        }
    }

    private void cargarPaletaEnPickers(
            PaletteColors colors,
            ColorPicker acento,
            ColorPicker fondo,
            ColorPicker panel,
            ColorPicker estrellas,
            String defAcento,
            String defFondo,
            String defPanel,
            String defEstrellas) {
        acento.setValue(ThemeManager.parseColor(colors.accent(), Color.web(defAcento)));
        fondo.setValue(ThemeManager.parseColor(colors.background(), Color.web(defFondo)));
        panel.setValue(ThemeManager.parseColor(colors.surface(), Color.web(defPanel)));
        estrellas.setValue(ThemeManager.parseColor(colors.stars(), Color.web(defEstrellas)));
    }
}
