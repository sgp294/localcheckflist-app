package com.checkflist.ui;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.checkflist.model.ArtworkType;
import com.checkflist.ui.AppPreferences.HistoryGrouping;
import com.checkflist.ui.SegmentedSelector.Option;
import com.checkflist.ui.ThemeManager.ColorPreset;
import com.checkflist.ui.ThemeManager.PaletteColors;
import com.checkflist.ui.ThemeManager.ThemeMode;

import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.control.Button;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.SVGPath;

/**
 * Vista de ajustes maestro-detalle mostrada en el área principal inferior
 * cuando se activa el botón «Ajustes» de la barra superior.
 */
public class SettingsView extends BorderPane {

    private static final double ANCHO_COLUMNA_OPCIONES = 270;
    private static final double TAMANO_ICONO_SECCION = 18;

    private static final String ICONO_ENGRANAJE_SVG =
            "M 6.9 3.3 L 6.9 1.3 L 9.1 1.3 L 9.1 3.3 L 11.5 4.7 L 13.3 3.7 L 14.3 5.6 "
            + "L 12.6 6.6 L 12.6 9.4 L 14.3 10.4 L 13.3 12.3 L 11.5 11.3 L 9.1 12.7 "
            + "L 9.1 14.7 L 6.9 14.7 L 6.9 12.7 L 4.5 11.3 L 2.7 12.3 L 1.7 10.4 "
            + "L 3.4 9.4 L 3.4 6.6 L 1.7 5.6 L 2.7 3.7 L 4.5 4.7 Z "
            + "M 10.1 8 A 2.1 2.1 0 1 1 5.9 8 A 2.1 2.1 0 1 1 10.1 8 Z";

    private static final String ICONO_PALETA_SVG =
            "M 8 1.5 A 6.5 6.5 0 0 0 8 14.5 C 9.1 14.5 9.5 13.8 9.5 13.1 "
            + "C 9.5 12.6 9.3 12.3 9.3 11.9 C 9.3 11.2 9.9 10.7 10.7 10.7 "
            + "L 12.1 10.7 A 2.4 2.4 0 0 0 14.5 8.3 C 14.5 4.4 11.6 1.5 8 1.5 Z "
            + "M 4.7 7.6 L 4.75 7.6 M 6.3 4.7 L 6.35 4.7 M 9.7 4.7 L 9.75 4.7 M 11.3 7.3 L 11.35 7.3";

    private static final String ICONO_TECLADO_SVG =
            "M 2.6 3.2 L 13.4 3.2 A 1.4 1.4 0 0 1 14.8 4.6 L 14.8 11.4 "
            + "A 1.4 1.4 0 0 1 13.4 12.8 L 2.6 12.8 A 1.4 1.4 0 0 1 1.2 11.4 "
            + "L 1.2 4.6 A 1.4 1.4 0 0 1 2.6 3.2 Z "
            + "M 3.8 6.2 L 4.3 6.2 M 6.4 6.2 L 6.9 6.2 M 9.1 6.2 L 9.6 6.2 M 11.7 6.2 L 12.2 6.2 "
            + "M 3.8 9.8 L 4.3 9.8 M 6.0 9.8 L 10.0 9.8 M 11.7 9.8 L 12.2 9.8";

    private enum Seccion {
        INICIO_Y_LISTAS("Inicio y listas", ICONO_ENGRANAJE_SVG),
        APARIENCIA("Apariencia", ICONO_PALETA_SVG),
        ATAJOS("Atajos de teclado", ICONO_TECLADO_SVG);

        private final String etiqueta;
        private final String iconoSvg;

        Seccion(String etiqueta, String iconoSvg) {
            this.etiqueta = etiqueta;
            this.iconoSvg = iconoSvg;
        }
    }

    private final Map<Seccion, Button> botonesSeccion = new EnumMap<>(Seccion.class);
    private final Map<Seccion, VBox> panelesSeccion = new EnumMap<>(Seccion.class);
    private final VBox contenedorSeccion = new VBox();
    private final ScrollPane scrollContenido;
    private Seccion seccionActiva;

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

    private Runnable onBack;
    private Runnable onHistoryOrderChanged;
    private Runnable onHistoryGroupingChanged;
    private boolean sincronizando;

    /** Construye la vista de ajustes con menú lateral y panel de contenido. */
    public SettingsView() {
        panelesSeccion.put(Seccion.INICIO_Y_LISTAS, construirSeccionInicioYListas());
        panelesSeccion.put(Seccion.APARIENCIA, construirSeccionApariencia());
        panelesSeccion.put(Seccion.ATAJOS, construirSeccionAtajos());

        VBox columnaOpciones = construirColumnaOpciones();

        contenedorSeccion.setMinWidth(0);
        scrollContenido = UiUtils.createVerticalScroll(contenedorSeccion, false);
        scrollContenido.setMinWidth(0);
        HBox.setHgrow(scrollContenido, Priority.ALWAYS);

        HBox maestroDetalle = new HBox(16, columnaOpciones, scrollContenido);
        maestroDetalle.getStyleClass().add("ficha-maestro-detalle");
        maestroDetalle.setMinHeight(0);
        setCenter(maestroDetalle);

        abrir();
    }

    /** Callback que se ejecuta al pulsar el botón «← Volver». */
    public void setOnBack(Runnable onBack) {
        this.onBack = onBack;
    }

    /** Callback que se ejecuta al cambiar el orden del historial. */
    public void setOnHistoryOrderChanged(Runnable onHistoryOrderChanged) {
        this.onHistoryOrderChanged = onHistoryOrderChanged;
    }

    /** Callback que se ejecuta al cambiar el modo de separadores del historial. */
    public void setOnHistoryGroupingChanged(Runnable onHistoryGroupingChanged) {
        this.onHistoryGroupingChanged = onHistoryGroupingChanged;
    }

    /** Abre los ajustes en la sección por defecto y sincroniza las preferencias. */
    public void abrir() {
        seleccionarSeccion(Seccion.INICIO_Y_LISTAS);
        scrollContenido.setVvalue(0);
        sincronizarConPreferencias();
    }

    private VBox construirColumnaOpciones() {
        Label titulo = new Label("Ajustes");
        titulo.getStyleClass().add("titulo-modal");

        VBox listaOpciones = new VBox(8);
        for (Seccion seccion : Seccion.values()) {
            Button boton = crearBotonSeccion(seccion);
            botonesSeccion.put(seccion, boton);
            listaOpciones.getChildren().add(boton);
        }

        ScrollPane scrollOpciones = UiUtils.createVerticalScroll(listaOpciones, false);
        VBox.setVgrow(scrollOpciones, Priority.ALWAYS);

        Button botonVolver = new Button("← Volver");
        botonVolver.setMaxWidth(Double.MAX_VALUE);
        botonVolver.setAccessibleText("Volver a la lista de obras");
        botonVolver.setOnAction(evento -> {
            if (onBack != null) {
                onBack.run();
            }
        });

        VBox columnaIzquierda = new VBox(10, titulo, botonVolver, scrollOpciones);
        columnaIzquierda.setMinWidth(ANCHO_COLUMNA_OPCIONES);
        columnaIzquierda.setPrefWidth(ANCHO_COLUMNA_OPCIONES);
        columnaIzquierda.setMaxWidth(ANCHO_COLUMNA_OPCIONES);
        columnaIzquierda.setMinHeight(0);
        return columnaIzquierda;
    }

    private Button crearBotonSeccion(Seccion seccion) {
        Label texto = new Label(seccion.etiqueta);
        texto.getStyleClass().add("opcion-ajustes-texto");

        HBox contenido = new HBox(10, crearIconoSeccion(seccion.iconoSvg), texto);
        contenido.setAlignment(Pos.CENTER_LEFT);

        Button boton = new Button();
        boton.setGraphic(contenido);
        boton.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        boton.setMaxWidth(Double.MAX_VALUE);
        boton.getStyleClass().add("item-lista-lateral");
        boton.setAccessibleText(seccion.etiqueta);
        boton.setOnAction(evento -> seleccionarSeccion(seccion));
        return boton;
    }

    private StackPane crearIconoSeccion(String svgContent) {
        SVGPath icono = new SVGPath();
        icono.setContent(svgContent);
        icono.getStyleClass().add("icono-ajustes");

        StackPane contenedor = new StackPane(new Group(icono));
        contenedor.setAlignment(Pos.CENTER);
        contenedor.setMinSize(TAMANO_ICONO_SECCION, TAMANO_ICONO_SECCION);
        contenedor.setPrefSize(TAMANO_ICONO_SECCION, TAMANO_ICONO_SECCION);
        contenedor.setMaxSize(TAMANO_ICONO_SECCION, TAMANO_ICONO_SECCION);
        return contenedor;
    }

    private void seleccionarSeccion(Seccion seccion) {
        if (seccion == null || seccion == seccionActiva) {
            return;
        }
        seccionActiva = seccion;
        for (Map.Entry<Seccion, Button> entry : botonesSeccion.entrySet()) {
            Button boton = entry.getValue();
            if (entry.getKey() == seccion) {
                if (!boton.getStyleClass().contains("item-lista-lateral-seleccionado")) {
                    boton.getStyleClass().add("item-lista-lateral-seleccionado");
                }
            } else {
                boton.getStyleClass().remove("item-lista-lateral-seleccionado");
            }
        }
        contenedorSeccion.getChildren().setAll(panelesSeccion.get(seccion));
        scrollContenido.setVvalue(0);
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

    /** Sincroniza todos los controles de ajustes con las preferencias guardadas sin cambiar de sección. */
    private void sincronizarConPreferencias() {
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
