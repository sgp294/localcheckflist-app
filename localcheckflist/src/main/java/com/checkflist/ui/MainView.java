package com.checkflist.ui;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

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
 * Vista principal de LocalCheckflist con barra de pestañas superior, botón de
 * ajustes, barra de herramientas limpia, panel lateral desplegable de filtros y
 * pila de vistas integradas (ficha de obra, registro y formulario de obra).
 */
public class MainView extends BorderPane {

    private record SubViewEntry(Node node, Runnable onReturn, BooleanSupplier canClose) {
    }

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
    private final ComboBox<String> filtroPlataforma = new ComboBox<>();
    private final Label etiquetaFiltroPlataforma = new Label("Plataforma / Dónde ver");
    private VBox grupoFiltroPlataforma;
    private final ComboBox<String> filtroAnio = new ComboBox<>();
    private final ComboBox<Integer> filtroMes = new ComboBox<>();
    private final Button botonLimpiarFiltros = new Button("Limpiar filtros");
    private final Button botonCerrarFiltros = new Button("Cerrar");
    private final Region capaFondoFiltros = new Region();
    private final VBox panelFiltros = new VBox(16);

    private final VBox contenedorLista = new VBox(22);
    private final FlowPane cuadriculaObras = new FlowPane(14, 14);
    private final ScrollPane zonaDesplazamiento = new ScrollPane();
    private final VBox estadoVacio = new VBox(6);
    private final Label etiquetaVacioTitulo = new Label();
    private final Label etiquetaVacioSubtitulo = new Label();

    private final BorderPane vistaObras = new BorderPane();
    private final SettingsView vistaAjustes = new SettingsView();
    private final Deque<SubViewEntry> pilaVistas = new ArrayDeque<>();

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
        botonAjustes.setMaxHeight(Double.MAX_VALUE);

        HBox barraSuperior = new HBox(pestanas, botonAjustes);
        barraSuperior.setAlignment(Pos.CENTER_LEFT);
        barraSuperior.setFillHeight(true);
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
            selectorSegmentado,
            campoBusqueda,
            botonFiltros
        );
        barraFiltros.setAlignment(Pos.CENTER_LEFT);
        barraFiltros.setMinWidth(0);
        barraFiltros.getStyleClass().add("barra-filtros");
        HBox.setHgrow(barraFiltros, Priority.ALWAYS);

        botonNuevoRegistro.getStyleClass().add("boton-principal");
        botonNuevoRegistro.setMinWidth(Region.USE_PREF_SIZE);
        botonNuevoRegistro.setAccessibleText("Crear nuevo registro (Ctrl+N)");

        HBox barraHerramientas = new HBox(12, barraFiltros, botonNuevoRegistro);
        barraHerramientas.setAlignment(Pos.CENTER_LEFT);
        barraHerramientas.getStyleClass().add("barra-herramientas");
        return barraHerramientas;
    }

    private StackPane construirCentroConPanel() {
        cuadriculaObras.setAlignment(Pos.TOP_LEFT);

        contenedorLista.getStyleClass().add("cuadricula-obras");
        contenedorLista.getChildren().setAll(cuadriculaObras);

        zonaDesplazamiento.setContent(contenedorLista);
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

        filtroPlataforma.setMaxWidth(Double.MAX_VALUE);
        filtroPlataforma.setAccessibleText("Filtrar por plataforma o dónde ver");
        filtroPlataforma.getStyleClass().add("desplegable-filtro");
        etiquetaFiltroPlataforma.getStyleClass().add("etiqueta-campo");
        etiquetaFiltroPlataforma.setLabelFor(filtroPlataforma);
        grupoFiltroPlataforma = new VBox(5, etiquetaFiltroPlataforma, filtroPlataforma);

        Label tituloTiempo = new Label("Tiempo");
        tituloTiempo.getStyleClass().add("subtitulo-seccion");

        filtroAnio.setMaxWidth(Double.MAX_VALUE);
        filtroAnio.setAccessibleText("Filtrar por año");
        filtroAnio.getStyleClass().add("desplegable-filtro");

        configurarFiltroMes();

        VBox camposScroll = new VBox(14,
            crearCampoPanel("Categoría", filtroCategoria),
            crearCampoPanel("Franquicia", filtroFranquicia),
            grupoFiltroPlataforma,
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
            pilaVistas.clear();
            vistaAjustes.sincronizarConPreferencias();
            setCenter(vistaAjustes);
            if (!pestanas.getStyleClass().contains("pestanas-inactivas")) {
                pestanas.getStyleClass().add("pestanas-inactivas");
            }
        } else {
            pestanas.getStyleClass().remove("pestanas-inactivas");
            setCenter(pilaVistas.isEmpty() ? vistaObras : pilaVistas.peek().node());
        }
    }

    /** Apila y muestra una vista integrada en el lugar de las listas. */
    public void pushSubView(Node vista, Runnable onReturn, BooleanSupplier canClose) {
        cerrarPanelFiltros();
        if (botonAjustes.isSelected()) {
            botonAjustes.setSelected(false);
        }
        pilaVistas.push(new SubViewEntry(vista, onReturn, canClose != null ? canClose : () -> true));
        pestanas.getStyleClass().remove("pestanas-inactivas");
        setCenter(vista);
    }

    /** Cierra la subvista superior si lo permite y regresa a la anterior. */
    public boolean popSubView() {
        if (pilaVistas.isEmpty()) {
            return false;
        }
        SubViewEntry actual = pilaVistas.peek();
        if (!actual.canClose().getAsBoolean()) {
            return false;
        }
        pilaVistas.pop();
        if (pilaVistas.isEmpty()) {
            setCenter(vistaObras);
        } else {
            setCenter(pilaVistas.peek().node());
        }
        if (actual.onReturn() != null) {
            actual.onReturn().run();
        }
        return true;
    }

    /** Comprueba si todas las subvistas apiladas permiten cerrarse. */
    public boolean puedeCerrarSubVistas() {
        for (SubViewEntry entry : pilaVistas) {
            if (!entry.canClose().getAsBoolean()) {
                return false;
            }
        }
        return true;
    }

    /** Cierra todas las subvistas apiladas si todas lo permiten. */
    public boolean clearSubViews() {
        if (!puedeCerrarSubVistas()) {
            return false;
        }
        boolean habia = !pilaVistas.isEmpty();
        pilaVistas.clear();
        if (!botonAjustes.isSelected()) {
            setCenter(vistaObras);
            pestanas.getStyleClass().remove("pestanas-inactivas");
        }
        return habia;
    }

    /** Indica si hay alguna subvista integrada abierta (ficha, registro u obra). */
    public boolean tieneSubVistasAbiertas() {
        return !pilaVistas.isEmpty();
    }

    /** Devuelve la subvista integrada que se muestra en la parte superior de la pila, o {@code null}. */
    public Node getSubVistaActual() {
        return pilaVistas.isEmpty() ? null : pilaVistas.peek().node();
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

    /** Muestra la cuadrícula simple de tarjetas (vista Historial). */
    public void mostrarTarjetas(List<ArtworkCard> tarjetas) {
        cuadriculaObras.getChildren().setAll(tarjetas);
        contenedorLista.getChildren().setAll(cuadriculaObras);
        mostrarCuadricula();
    }

    /** Muestra las obras en curso primero y las pendientes debajo en bloques separados. */
    public void mostrarSeccionesPendientes(List<ArtworkCard> enCurso, List<ArtworkCard> pendientes) {
        contenedorLista.getChildren().clear();
        if (!enCurso.isEmpty()) {
            contenedorLista.getChildren().add(crearSeccionTarjetas("En curso", enCurso));
        }
        if (!pendientes.isEmpty()) {
            contenedorLista.getChildren().add(crearSeccionTarjetas("Pendientes", pendientes));
        }
        mostrarCuadricula();
    }

    /** Muestra las tarjetas agrupadas bajo encabezados con contador y separador. */
    public void mostrarSecciones(Map<String, List<ArtworkCard>> secciones) {
        contenedorLista.getChildren().clear();
        for (Map.Entry<String, List<ArtworkCard>> entrada : secciones.entrySet()) {
            if (!entrada.getValue().isEmpty()) {
                contenedorLista.getChildren().add(
                        crearSeccionTarjetas(entrada.getKey(), entrada.getValue()));
            }
        }
        mostrarCuadricula();
    }

    private VBox crearSeccionTarjetas(String titulo, List<ArtworkCard> tarjetas) {
        Label encabezado = new Label(titulo);
        encabezado.getStyleClass().add("subtitulo-seccion");

        Label contador = new Label(String.valueOf(tarjetas.size()));
        contador.getStyleClass().add("contador-seccion");

        HBox filaTitulo = new HBox(8, encabezado, contador);
        filaTitulo.setAlignment(Pos.CENTER_LEFT);
        filaTitulo.getStyleClass().add("encabezado-seccion");

        FlowPane rejilla = new FlowPane(14, 14);
        rejilla.setAlignment(Pos.TOP_LEFT);
        rejilla.getChildren().setAll(tarjetas);

        return new VBox(12, filaTitulo, rejilla);
    }

    /** Muestra la cuadrícula de obras y oculta el mensaje de estado vacío. */
    public void mostrarCuadricula() {
        estadoVacio.setVisible(false);
        estadoVacio.setManaged(false);
        zonaDesplazamiento.setVisible(true);
        zonaDesplazamiento.setManaged(true);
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

    /** @return el desplegable de plataformas o dónde ver del panel lateral */
    public ComboBox<String> getFiltroPlataforma() {
        return filtroPlataforma;
    }

    /** Ajusta la etiqueta y visibilidad del filtro de plataformas según la pestaña activa. */
    public void configurarFiltroPlataformaPorTipo(ArtworkType tipo) {
        if (tipo == ArtworkType.BOOK) {
            grupoFiltroPlataforma.setVisible(false);
            grupoFiltroPlataforma.setManaged(false);
            return;
        }
        grupoFiltroPlataforma.setVisible(true);
        grupoFiltroPlataforma.setManaged(true);
        if (tipo == ArtworkType.FILM || tipo == ArtworkType.SERIE) {
            etiquetaFiltroPlataforma.setText("Dónde ver");
        } else if (tipo == ArtworkType.VIDEOGAME) {
            etiquetaFiltroPlataforma.setText("Plataforma");
        } else {
            etiquetaFiltroPlataforma.setText("Plataforma / Dónde ver");
        }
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

    /** @return el botón principal para crear un nuevo registro */
    public Button getBotonNuevoRegistro() {
        return botonNuevoRegistro;
    }

    /** @return el panel de flujo que alojará las tarjetas de obras */
    public FlowPane getCuadriculaObras() {
        return cuadriculaObras;
    }
}
