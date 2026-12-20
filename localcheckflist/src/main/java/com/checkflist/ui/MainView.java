package com.checkflist.ui;

import com.checkflist.model.ArtworkType;

import javafx.animation.Interpolator;
import javafx.animation.TranslateTransition;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.text.TextAlignment;
import javafx.util.Duration;
import javafx.util.StringConverter;

/**
 * Vista principal de LocalCheckflist con pestañas por tipo, botón de ajustes a
 * la derecha de la cabecera, barra de herramientas compacta, panel lateral
 * desplegable de filtros (categoría, franquicia y tiempo) y cuadrícula de
 * obras.
 */
public class MainView extends BorderPane {

    private static final double ANCHO_PANEL_FILTROS = 310;
    private static final Duration DURACION_PANEL = Duration.millis(180);
    private static final String ICONO_FILTRO_SVG =
            "M 1.5 2.5 L 14.5 2.5 L 9.5 8.2 L 9.5 13.5 L 6.5 12 L 6.5 8.2 Z";
    private static final String[] NOMBRES_MESES = {
        "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
        "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"
    };

    private final TabPane pestanas = new TabPane();
    private final ToggleButton botonAjustes = new ToggleButton("⚙ Ajustes");

    private final ToggleGroup grupoModo = new ToggleGroup();
    private final ToggleButton botonHistorial = new ToggleButton("Historial");
    private final ToggleButton botonPendientes = new ToggleButton("Pendientes");
    private final TextField campoBusqueda = new TextField();
    private final Button botonFiltros = new Button("Filtros");
    private final Button botonNuevoRegistro = new Button("Nuevo registro");

    // Controles dentro del panel lateral desplegable de filtros
    private final ComboBox<String> filtroCategoria = new ComboBox<>();
    private final ComboBox<String> filtroFranquicia = new ComboBox<>();
    private final ComboBox<String> filtroAnio = new ComboBox<>();
    private final ComboBox<Integer> filtroMes = new ComboBox<>();
    private final Button botonLimpiarFiltros = new Button("Limpiar filtros");
    private final Button botonCerrarFiltros = new Button("Cerrar");
    private final Region capaFondoFiltros = new Region();
    private final VBox panelFiltros = new VBox(16);

    private final FlowPane cuadriculaObras = new FlowPane(12, 12);
    private final ScrollPane zonaDesplazamiento = new ScrollPane();
    private final VBox estadoVacio = new VBox(6);
    private final Label etiquetaVacioTitulo = new Label();
    private final Label etiquetaVacioSubtitulo = new Label();

    private final BorderPane vistaObras = new BorderPane();
    private final SettingsView vistaAjustes = new SettingsView();
    private DetailView vistaDetalleActual;

    private TranslateTransition animacionPanel;
    private boolean panelFiltrosAbierto;

    /** Construye la estructura visual principal. */
    public MainView() {
        setTop(construirBarraSuperior());

        vistaObras.setTop(construirBarraHerramientas());
        vistaObras.setCenter(construirCentroConPanel());
        setCenter(vistaObras);
    }

    private HBox construirBarraSuperior() {
        pestanas.getStyleClass().add("pestanas-principales");
        pestanas.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        pestanas.setAccessibleText("Tipos de obra");
        pestanas.getTabs().addAll(
            crearPestana("Todo", null),
            crearPestana("Películas", ArtworkType.FILM),
            crearPestana("Series", ArtworkType.SERIE),
            crearPestana("Videojuegos", ArtworkType.VIDEOGAME),
            crearPestana("Libros", ArtworkType.BOOK)
        );
        seleccionarPestanaPorTipo(AppPreferences.getDefaultTab());
        HBox.setHgrow(pestanas, Priority.ALWAYS);

        botonAjustes.getStyleClass().add("boton-ajustes-cabecera");
        botonAjustes.setAccessibleText("Abrir ajustes");
        botonAjustes.setMinWidth(Region.USE_PREF_SIZE);

        HBox barraSuperior = new HBox(pestanas, botonAjustes);
        barraSuperior.setAlignment(Pos.BOTTOM_LEFT);
        barraSuperior.getStyleClass().add("barra-superior");
        return barraSuperior;
    }

    private Tab crearPestana(String titulo, ArtworkType tipo) {
        Tab tab = new Tab(titulo);
        tab.setClosable(false);
        tab.setUserData(tipo);
        return tab;
    }

    private HBox construirBarraHerramientas() {
        boolean iniciarEnPendientes = AppPreferences.isDefaultPending();
        botonPendientes.setToggleGroup(grupoModo);
        botonPendientes.getStyleClass().addAll("boton-segmento", "segmento-izquierdo");
        botonPendientes.setSelected(iniciarEnPendientes);
        botonPendientes.setAccessibleText("Mostrar obras pendientes o en curso");

        botonHistorial.setToggleGroup(grupoModo);
        botonHistorial.getStyleClass().addAll("boton-segmento", "segmento-derecho");
        botonHistorial.setSelected(!iniciarEnPendientes);
        botonHistorial.setAccessibleText("Mostrar historial de registros");

        HBox selectorSegmentado = new HBox(botonPendientes, botonHistorial);
        selectorSegmentado.getStyleClass().add("selector-segmentado");
        selectorSegmentado.setMinWidth(Region.USE_PREF_SIZE);

        campoBusqueda.setPromptText("Buscar por título");
        campoBusqueda.setAccessibleText("Buscar por título");
        campoBusqueda.setPrefWidth(260);
        campoBusqueda.getStyleClass().add("campo-busqueda");

        SVGPath iconoFiltro = new SVGPath();
        iconoFiltro.setContent(ICONO_FILTRO_SVG);
        iconoFiltro.getStyleClass().add("icono-filtro");
        botonFiltros.setGraphic(iconoFiltro);
        botonFiltros.setGraphicTextGap(7);
        botonFiltros.setAccessibleText("Abrir panel de filtros");
        botonFiltros.setMinWidth(Region.USE_PREF_SIZE);

        FlowPane barraFiltros = new FlowPane(8, 8,
            crearFiltroConEtiqueta("Vista", selectorSegmentado, botonPendientes),
            crearFiltroConEtiqueta("Buscar", campoBusqueda, campoBusqueda),
            crearFiltroConEtiqueta("Opciones", botonFiltros, botonFiltros)
        );
        barraFiltros.setAlignment(Pos.BOTTOM_LEFT);
        barraFiltros.setMinWidth(0);
        barraFiltros.getStyleClass().add("barra-filtros");
        HBox.setHgrow(barraFiltros, Priority.ALWAYS);

        botonNuevoRegistro.getStyleClass().add("boton-principal");
        botonNuevoRegistro.setMinWidth(Region.USE_PREF_SIZE);
        botonNuevoRegistro.setAccessibleText("Crear nuevo registro (Ctrl+N)");

        HBox barraHerramientas = new HBox(12, barraFiltros, botonNuevoRegistro);
        barraHerramientas.setAlignment(Pos.BOTTOM_LEFT);
        barraHerramientas.getStyleClass().add("barra-herramientas");
        return barraHerramientas;
    }

    private VBox crearFiltroConEtiqueta(String texto, Node control, Node destinoFoco) {
        Label etiqueta = new Label(texto);
        etiqueta.getStyleClass().add("etiqueta-filtro");
        etiqueta.setLabelFor(destinoFoco);
        return new VBox(3, etiqueta, control);
    }

    private StackPane construirCentroConPanel() {
        cuadriculaObras.getStyleClass().add("cuadricula-obras");
        cuadriculaObras.setAlignment(Pos.TOP_LEFT);

        zonaDesplazamiento.setContent(cuadriculaObras);
        zonaDesplazamiento.setFitToWidth(true);
        zonaDesplazamiento.setFocusTraversable(false);
        zonaDesplazamiento.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        zonaDesplazamiento.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        zonaDesplazamiento.getStyleClass().add("zona-desplazamiento");

        etiquetaVacioTitulo.getStyleClass().add("estado-vacio-titulo");
        etiquetaVacioTitulo.setWrapText(true);
        etiquetaVacioTitulo.setTextAlignment(TextAlignment.CENTER);

        etiquetaVacioSubtitulo.getStyleClass().add("estado-vacio-subtitulo");
        etiquetaVacioSubtitulo.setWrapText(true);
        etiquetaVacioSubtitulo.setTextAlignment(TextAlignment.CENTER);

        estadoVacio.setAlignment(Pos.CENTER);
        estadoVacio.getStyleClass().add("estado-vacio");
        estadoVacio.getChildren().addAll(etiquetaVacioTitulo, etiquetaVacioSubtitulo);

        construirPanelFiltros();

        StackPane centro = new StackPane(zonaDesplazamiento, estadoVacio, capaFondoFiltros, panelFiltros);
        centro.getStyleClass().add("contenedor-central");
        StackPane.setAlignment(panelFiltros, Pos.CENTER_RIGHT);

        // Recortar el contenedor para que el panel deslizable no salga de sus límites.
        Rectangle recorte = new Rectangle();
        recorte.widthProperty().bind(centro.widthProperty());
        recorte.heightProperty().bind(centro.heightProperty());
        centro.setClip(recorte);

        return centro;
    }

    private void construirPanelFiltros() {
        capaFondoFiltros.getStyleClass().add("fondo-panel-filtros");
        capaFondoFiltros.setVisible(false);
        capaFondoFiltros.setManaged(false);
        capaFondoFiltros.setOnMouseClicked(evento -> cerrarPanelFiltros());

        Label tituloPanel = new Label("Filtros");
        tituloPanel.getStyleClass().add("subtitulo-seccion");

        Region espaciadorCabecera = new Region();
        HBox.setHgrow(espaciadorCabecera, Priority.ALWAYS);

        botonCerrarFiltros.setAccessibleText("Cerrar panel de filtros");
        botonCerrarFiltros.setOnAction(evento -> cerrarPanelFiltros());

        HBox cabeceraPanel = new HBox(8, tituloPanel, espaciadorCabecera, botonCerrarFiltros);
        cabeceraPanel.setAlignment(Pos.CENTER_LEFT);

        filtroCategoria.setMaxWidth(Double.MAX_VALUE);
        filtroCategoria.setAccessibleText("Filtrar por categoría");
        filtroCategoria.getStyleClass().add("desplegable-filtro");

        filtroFranquicia.setMaxWidth(Double.MAX_VALUE);
        filtroFranquicia.setAccessibleText("Filtrar por franquicia");
        filtroFranquicia.getStyleClass().add("desplegable-filtro");

        Label tituloTiempo = new Label("Tiempo");
        tituloTiempo.getStyleClass().add("subtitulo-seccion");

        filtroAnio.setMaxWidth(Double.MAX_VALUE);
        filtroAnio.setAccessibleText("Filtrar por año");
        filtroAnio.getStyleClass().add("desplegable-filtro");

        configurarFiltroMes();

        VBox camposScroll = new VBox(14,
            crearCampoPanel("Categoría", filtroCategoria),
            crearCampoPanel("Franquicia", filtroFranquicia),
            tituloTiempo,
            crearCampoPanel("Año", filtroAnio),
            crearCampoPanel("Mes", filtroMes)
        );
        camposScroll.getStyleClass().add("panel-filtros-campos");

        ScrollPane scrollFiltros = new ScrollPane(camposScroll);
        scrollFiltros.setFitToWidth(true);
        scrollFiltros.setFocusTraversable(false);
        scrollFiltros.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollFiltros.getStyleClass().add("scroll-panel-filtros");
        VBox.setVgrow(scrollFiltros, Priority.ALWAYS);

        botonLimpiarFiltros.setMaxWidth(Double.MAX_VALUE);
        botonLimpiarFiltros.setAccessibleText("Limpiar todos los filtros");

        panelFiltros.getStyleClass().add("panel-filtros-lateral");
        panelFiltros.setMinWidth(ANCHO_PANEL_FILTROS);
        panelFiltros.setPrefWidth(ANCHO_PANEL_FILTROS);
        panelFiltros.setMaxWidth(ANCHO_PANEL_FILTROS);
        panelFiltros.setTranslateX(ANCHO_PANEL_FILTROS);
        panelFiltros.setVisible(false);
        panelFiltros.setManaged(false);
        panelFiltros.getChildren().addAll(cabeceraPanel, scrollFiltros, botonLimpiarFiltros);
    }

    private void configurarFiltroMes() {
        filtroMes.setMaxWidth(Double.MAX_VALUE);
        filtroMes.setAccessibleText("Filtrar por mes");
        filtroMes.getStyleClass().add("desplegable-filtro");
        filtroMes.getItems().add(null);
        for (int mes = 1; mes <= 12; mes++) {
            filtroMes.getItems().add(mes);
        }
        filtroMes.setConverter(new StringConverter<>() {
            @Override
            public String toString(Integer mes) {
                return formatearMes(mes);
            }

            @Override
            public Integer fromString(String string) {
                return null;
            }
        });
        filtroMes.setCellFactory(listView -> crearCeldaMes());
        filtroMes.setButtonCell(crearCeldaMes());
        filtroMes.setValue(null);
    }

    private ListCell<Integer> crearCeldaMes() {
        return new ListCell<>() {
            @Override
            protected void updateItem(Integer item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : formatearMes(item));
            }
        };
    }

    private String formatearMes(Integer mes) {
        if (mes == null || mes < 1 || mes > 12) {
            return "Todos los meses";
        }
        return NOMBRES_MESES[mes - 1];
    }

    private VBox crearCampoPanel(String textoEtiqueta, Node control) {
        Label etiqueta = new Label(textoEtiqueta);
        etiqueta.getStyleClass().add("etiqueta-campo");
        etiqueta.setLabelFor(control);
        return new VBox(5, etiqueta, control);
    }

    /** Despliega el panel lateral de filtros de derecha a izquierda. */
    public void abrirPanelFiltros() {
        if (panelFiltrosAbierto) {
            return;
        }
        detenerAnimacionPanel();
        panelFiltrosAbierto = true;

        capaFondoFiltros.setVisible(true);
        capaFondoFiltros.setManaged(true);
        panelFiltros.setVisible(true);
        panelFiltros.setManaged(true);

        animacionPanel = new TranslateTransition(DURACION_PANEL, panelFiltros);
        animacionPanel.setFromX(panelFiltros.getTranslateX());
        animacionPanel.setToX(0);
        animacionPanel.setInterpolator(Interpolator.EASE_OUT);
        animacionPanel.setOnFinished(evento -> filtroCategoria.requestFocus());
        animacionPanel.play();
    }

    /** Oculta el panel lateral de filtros deslizándolo hacia la derecha. */
    public void cerrarPanelFiltros() {
        if (!panelFiltrosAbierto && !panelFiltros.isVisible()) {
            return;
        }
        detenerAnimacionPanel();
        panelFiltrosAbierto = false;

        animacionPanel = new TranslateTransition(DURACION_PANEL, panelFiltros);
        animacionPanel.setFromX(panelFiltros.getTranslateX());
        animacionPanel.setToX(ANCHO_PANEL_FILTROS);
        animacionPanel.setInterpolator(Interpolator.EASE_IN);
        animacionPanel.setOnFinished(evento -> {
            panelFiltros.setVisible(false);
            panelFiltros.setManaged(false);
            capaFondoFiltros.setVisible(false);
            capaFondoFiltros.setManaged(false);
        });
        animacionPanel.play();
    }

    /** Indica si el panel lateral de filtros está abierto actualmente. */
    public boolean estaPanelFiltrosAbierto() {
        return panelFiltrosAbierto;
    }

    /** Actualiza la etiqueta y el resaltado del botón «Filtros». */
    public void actualizarIndicadorFiltros(int activos) {
        if (activos > 0) {
            botonFiltros.setText("Filtros (" + activos + ")");
            if (!botonFiltros.getStyleClass().contains("boton-filtros-activo")) {
                botonFiltros.getStyleClass().add("boton-filtros-activo");
            }
            botonLimpiarFiltros.setDisable(false);
        } else {
            botonFiltros.setText("Filtros");
            botonFiltros.getStyleClass().remove("boton-filtros-activo");
            botonLimpiarFiltros.setDisable(true);
        }
    }

    /** Alterna el área inferior entre la vista de obras y el menú de ajustes. */
    public void mostrarAjustes(boolean mostrar) {
        if (mostrar) {
            cerrarPanelFiltros();
            vistaDetalleActual = null;
            vistaAjustes.sincronizarConTemaActual();
            setCenter(vistaAjustes);
            if (!pestanas.getStyleClass().contains("pestanas-inactivas")) {
                pestanas.getStyleClass().add("pestanas-inactivas");
            }
        } else {
            vistaDetalleActual = null;
            setCenter(vistaObras);
            pestanas.getStyleClass().remove("pestanas-inactivas");
        }
    }

    /** Muestra la ficha integrada de una obra en el lugar de las listas. */
    public void mostrarDetalle(DetailView detalle) {
        cerrarPanelFiltros();
        vistaDetalleActual = detalle;
        if (botonAjustes.isSelected()) {
            botonAjustes.setSelected(false);
        }
        setCenter(detalle);
        pestanas.getStyleClass().remove("pestanas-inactivas");
    }

    /** Cierra la ficha integrada y regresa a la vista de listas de obras. */
    public void cerrarDetalle() {
        vistaDetalleActual = null;
        if (!botonAjustes.isSelected()) {
            setCenter(vistaObras);
            pestanas.getStyleClass().remove("pestanas-inactivas");
        }
    }

    /** Indica si actualmente se está mostrando la ficha integrada de una obra. */
    public boolean estaDetalleAbierto() {
        return vistaDetalleActual != null;
    }

    private void detenerAnimacionPanel() {
        if (animacionPanel != null) {
            animacionPanel.stop();
            animacionPanel = null;
        }
    }

    /** Muestra el mensaje de estado vacío y oculta la cuadrícula. */
    public void mostrarEstadoVacio(String titulo, String subtitulo) {
        etiquetaVacioTitulo.setText(titulo);
        etiquetaVacioSubtitulo.setText(subtitulo);
        estadoVacio.setVisible(true);
        estadoVacio.setManaged(true);
        zonaDesplazamiento.setVisible(false);
        zonaDesplazamiento.setManaged(false);
    }

    /** Muestra la cuadrícula de obras y oculta el mensaje de estado vacío. */
    public void mostrarCuadricula() {
        estadoVacio.setVisible(false);
        estadoVacio.setManaged(false);
        zonaDesplazamiento.setVisible(true);
        zonaDesplazamiento.setManaged(true);
    }

    /** @return el panel de pestañas de tipos de obra */
    public TabPane getPestanas() {
        return pestanas;
    }

    /** @return el botón de ajustes situado a la derecha de la barra superior */
    public ToggleButton getBotonAjustes() {
        return botonAjustes;
    }

    /** @return el grupo del selector segmentado historial/pendientes */
    public ToggleGroup getGrupoModo() {
        return grupoModo;
    }

    /** @return el botón segmentado de historial */
    public ToggleButton getBotonHistorial() {
        return botonHistorial;
    }

    /** @return el botón segmentado de pendientes */
    public ToggleButton getBotonPendientes() {
        return botonPendientes;
    }

    /** @return el campo de búsqueda por título */
    public TextField getCampoBusqueda() {
        return campoBusqueda;
    }

    /** @return el botón que abre o cierra el panel lateral de filtros */
    public Button getBotonFiltros() {
        return botonFiltros;
    }

    /** @return el desplegable de categorías del panel lateral */
    public ComboBox<String> getFiltroCategoria() {
        return filtroCategoria;
    }

    /** @return el desplegable de franquicias del panel lateral */
    public ComboBox<String> getFiltroFranquicia() {
        return filtroFranquicia;
    }

    /** @return el desplegable de años del panel lateral */
    public ComboBox<String> getFiltroAnio() {
        return filtroAnio;
    }

    /** @return el desplegable de meses del panel lateral */
    public ComboBox<Integer> getFiltroMes() {
        return filtroMes;
    }

    /** @return el botón para limpiar todos los filtros del panel lateral */
    public Button getBotonLimpiarFiltros() {
        return botonLimpiarFiltros;
    }

    private void seleccionarPestanaPorTipo(ArtworkType tipoInicial) {
        for (Tab tab : pestanas.getTabs()) {
            if (tab.getUserData() == tipoInicial) {
                pestanas.getSelectionModel().select(tab);
                return;
            }
        }
        if (!pestanas.getTabs().isEmpty()) {
            pestanas.getSelectionModel().select(0);
        }
    }

    /** @return la vista de ajustes integrada */
    public SettingsView getVistaAjustes() {
        return vistaAjustes;
    }

    /** @return el botón principal para crear un nuevo registro */
    public Button getBotonNuevoRegistro() {
        return botonNuevoRegistro;
    }

    /** @return el panel de flujo que alojará las tarjetas de obras */
    public FlowPane getCuadriculaObras() {
        return cuadriculaObras;
    }
}
