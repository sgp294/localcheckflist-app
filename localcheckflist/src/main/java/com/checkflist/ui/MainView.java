package com.checkflist.ui;

import com.checkflist.model.ArtworkType;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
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
import javafx.scene.text.TextAlignment;

/**
 * Vista principal de LocalCheckflist con pestañas por tipo, barra de filtros
 * adaptable, cuadrícula de obras y mensaje de estado vacío centrado.
 */
public class MainView extends BorderPane {

    private final TabPane pestanas = new TabPane();
    private final ToggleGroup grupoModo = new ToggleGroup();
    private final ToggleButton botonHistorial = new ToggleButton("Historial");
    private final ToggleButton botonPendientes = new ToggleButton("Pendientes");
    private final TextField campoBusqueda = new TextField();
    private final ComboBox<String> filtroCategoria = new ComboBox<>();
    private final ComboBox<String> filtroFranquicia = new ComboBox<>();
    private final Button botonNuevaObra = new Button("Nueva obra");
    private final FlowPane cuadriculaObras = new FlowPane(12, 12);
    private final ScrollPane zonaDesplazamiento = new ScrollPane();
    private final VBox estadoVacio = new VBox(6);
    private final Label etiquetaVacioTitulo = new Label();
    private final Label etiquetaVacioSubtitulo = new Label();

    /** Construye la estructura visual principal vacía. */
    public MainView() {
        configurarPestanas();
        HBox barraHerramientas = construirBarraHerramientas();

        VBox encabezado = new VBox(pestanas, barraHerramientas);
        setTop(encabezado);

        StackPane centro = construirCentro();
        setCenter(centro);
    }

    private void configurarPestanas() {
        pestanas.getStyleClass().add("pestanas-principales");
        pestanas.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        pestanas.setAccessibleText("Tipos de obra");

        pestanas.getTabs().addAll(
            crearPestana("Películas", ArtworkType.FILM),
            crearPestana("Series", ArtworkType.SERIE),
            crearPestana("Videojuegos", ArtworkType.VIDEOGAME),
            crearPestana("Libros", ArtworkType.BOOK),
            crearPestana("Todo", null)
        );
    }

    private Tab crearPestana(String titulo, ArtworkType tipo) {
        Tab tab = new Tab(titulo);
        tab.setClosable(false);
        tab.setUserData(tipo);
        return tab;
    }

    private HBox construirBarraHerramientas() {
        botonHistorial.setToggleGroup(grupoModo);
        botonHistorial.getStyleClass().addAll("boton-segmento", "segmento-izquierdo");
        botonHistorial.setSelected(true);
        botonHistorial.setAccessibleText("Mostrar historial de obras");

        botonPendientes.setToggleGroup(grupoModo);
        botonPendientes.getStyleClass().addAll("boton-segmento", "segmento-derecho");
        botonPendientes.setAccessibleText("Mostrar obras pendientes");

        HBox selectorSegmentado = new HBox(botonHistorial, botonPendientes);
        selectorSegmentado.getStyleClass().add("selector-segmentado");
        selectorSegmentado.setMinWidth(Region.USE_PREF_SIZE);

        campoBusqueda.setPromptText("Buscar por título");
        campoBusqueda.setAccessibleText("Buscar por título");
        campoBusqueda.setPrefWidth(220);
        campoBusqueda.getStyleClass().add("campo-busqueda");

        filtroCategoria.setPrefWidth(190);
        filtroCategoria.setAccessibleText("Filtrar por categoría");
        filtroCategoria.getStyleClass().add("desplegable-filtro");

        filtroFranquicia.setPrefWidth(190);
        filtroFranquicia.setAccessibleText("Filtrar por franquicia");
        filtroFranquicia.getStyleClass().add("desplegable-filtro");

        FlowPane barraFiltros = new FlowPane(8, 8,
            crearFiltroConEtiqueta("Vista", selectorSegmentado, botonHistorial),
            crearFiltroConEtiqueta("Buscar", campoBusqueda, campoBusqueda),
            crearFiltroConEtiqueta("Categoría", filtroCategoria, filtroCategoria),
            crearFiltroConEtiqueta("Franquicia", filtroFranquicia, filtroFranquicia)
        );
        barraFiltros.setAlignment(Pos.BOTTOM_LEFT);
        barraFiltros.setMinWidth(0);
        barraFiltros.getStyleClass().add("barra-filtros");
        HBox.setHgrow(barraFiltros, Priority.ALWAYS);

        botonNuevaObra.getStyleClass().add("boton-principal");
        botonNuevaObra.setMinWidth(Region.USE_PREF_SIZE);
        botonNuevaObra.setAccessibleText("Añadir nueva obra (Ctrl+N)");

        HBox barraHerramientas = new HBox(12, barraFiltros, botonNuevaObra);
        barraHerramientas.setAlignment(Pos.BOTTOM_LEFT);
        barraHerramientas.getStyleClass().add("barra-herramientas");
        return barraHerramientas;
    }

    private VBox crearFiltroConEtiqueta(String texto, javafx.scene.Node control, javafx.scene.Node destinoFoco) {
        Label etiqueta = new Label(texto);
        etiqueta.getStyleClass().add("etiqueta-filtro");
        etiqueta.setLabelFor(destinoFoco);
        return new VBox(3, etiqueta, control);
    }

    private StackPane construirCentro() {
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

        StackPane centro = new StackPane(zonaDesplazamiento, estadoVacio);
        centro.getStyleClass().add("contenedor-central");
        return centro;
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

    /** @return el desplegable de categorías */
    public ComboBox<String> getFiltroCategoria() {
        return filtroCategoria;
    }

    /** @return el desplegable de franquicias */
    public ComboBox<String> getFiltroFranquicia() {
        return filtroFranquicia;
    }

    /** @return el botón principal para crear una nueva obra */
    public Button getBotonNuevaObra() {
        return botonNuevaObra;
    }

    /** @return el panel de flujo que alojará las tarjetas de obras */
    public FlowPane getCuadriculaObras() {
        return cuadriculaObras;
    }
}
