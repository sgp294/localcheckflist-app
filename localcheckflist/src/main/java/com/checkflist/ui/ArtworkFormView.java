package com.checkflist.ui;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.Function;

import com.checkflist.model.Artwork;
import com.checkflist.model.ArtworkType;
import com.checkflist.model.Book;
import com.checkflist.model.BookFormat;
import com.checkflist.model.Category;
import com.checkflist.model.Film;
import com.checkflist.model.Franchise;
import com.checkflist.model.GamePlatform;
import com.checkflist.model.Serie;
import com.checkflist.model.Videogame;
import com.checkflist.model.WhereToSee;
import com.checkflist.service.ArtworkService;
import com.checkflist.service.CoverSearchService;
import com.checkflist.service.LocalImageStorage;
import com.checkflist.service.WebCoverResult;

import javafx.beans.binding.Bindings;
import javafx.concurrent.Task;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.stage.Window;

/**
 * Vista integrada de 3 columnas redimensionables para dar de alta o editar una
 * obra: vista previa/búsqueda web (izquierda), formulario central (centro) y
 * panel de 3 pestañas de selección (derecha).
 */
public class ArtworkFormView extends StackPane {

    private record ArtworkDraft(
            ArtworkType tipo,
            String titulo,
            List<Category> categorias,
            List<Franchise> franquicias,
            Integer duracion,
            Integer temporadas,
            Integer episodios,
            Integer paginas,
            Integer capitulos,
            List<BookFormat> formatos,
            List<WhereToSee> dondeVer,
            List<GamePlatform> plataformasJuego) {
    }

    private static final double ANCHO_PORTADA_PREVIA = 140;
    private static final double ALTO_PORTADA_PREVIA = 202;

    private final ArtworkService artworkService;
    private final CoverSearchService coverSearchService = new CoverSearchService();
    private final Artwork obraExistente;
    private final Consumer<Artwork> alGuardar;
    private final Runnable alVolver;

    // Columna 1: vista previa + botones + búsqueda web integrada
    private final StackPane contenedorPrevia = new StackPane();
    private final Button botonPreviaAmpliable = new Button();
    private final Label etiquetaRutaImagen = new Label("Sin imagen guardada");
    private final Button botonBuscarWeb = new Button("Buscar en internet");
    private final Button botonElegirLocal = new Button("Buscar en local");
    private final Button botonQuitarImagen = new Button("Quitar");
    private final CoverSearchPane panelBusquedaWeb;
    private final Button botonVolver = new Button("← Volver");

    // Columna 2: formulario central
    private final SegmentedSelector<ArtworkType> selectorTipo = SegmentedSelector.forArtworkType(ArtworkType.FILM);
    private final TextField campoTitulo = new TextField();
    private final Label etiquetaEstadoImagen = new Label();
    private final VBox bloqueEspecifico = new VBox(12);
    private final TextField campoDuracion = new TextField();
    private final TextField campoTemporadas = new TextField();
    private final TextField campoEpisodios = new TextField();
    private final TextField campoPaginas = new TextField();
    private final TextField campoCapitulos = new TextField();

    private final FlowPane chipsCategorias = new FlowPane(6, 6);
    private final FlowPane chipsFranquicias = new FlowPane(6, 6);
    private final Label etiquetaBloqueTercero = new Label("Dónde ver");
    private final FlowPane chipsTercero = new FlowPane(6, 6);

    private final Label etiquetaError = new Label();
    private final Button botonCancelar = new Button("Cancelar");
    private final Button botonGuardar = new Button("Guardar obra");

    // Columna 3: panel lateral de 3 pestañas
    private final TabPane pestanasLateral = new TabPane();
    private final Tab tabCategorias = new Tab("Categorías");
    private final Tab tabFranquicias = new Tab("Franquicias");
    private final Tab tabTercero = new Tab("Dónde ver");

    private final TextField filtroCategorias = new TextField();
    private final VBox listaCategoriasPane = new VBox(6);
    private final TextField filtroFranquicias = new TextField();
    private final VBox listaFranquiciasPane = new VBox(6);
    private final Button botonAnadirTercero = new Button("+ Añadir");
    private final TextField filtroTercero = new TextField();
    private final VBox listaTerceroPane = new VBox(6);
    private final Label estadoIconoTercero = new Label();

    private final CoverLightbox visorPortada = new CoverLightbox();

    // Estado seleccionado (sincronizado entre formulario y pestañas)
    private final Map<String, String> categoriasSeleccionadas = new LinkedHashMap<>();
    private final Map<String, String> franquiciasSeleccionadas = new LinkedHashMap<>();
    private final Map<String, String> dondeVerSeleccionados = new LinkedHashMap<>();
    private final Map<String, String> plataformasSeleccionadas = new LinkedHashMap<>();
    private final Set<BookFormat> formatosSeleccionados = EnumSet.noneOf(BookFormat.class);

    private File archivoImagenSeleccionado;
    private WebCoverResult portadaWebSeleccionada;
    private Image miniaturaWebSeleccionada;
    private Image imagenPreviaActual;
    private String rutaImagenActual;
    private String errorImagen;
    private String plataformaEnEdicion;
    private boolean plataformaEnEdicionEsJuego;
    private boolean copiaEnCurso;

    private ArtworkFormView(
            ArtworkService artworkService,
            ArtworkType defaultType,
            Artwork obraExistente,
            Consumer<Artwork> alGuardar,
            Runnable alVolver) {
        this.artworkService = Objects.requireNonNull(artworkService, "El servicio de obras es obligatorio");
        this.obraExistente = obraExistente;
        this.alGuardar = Objects.requireNonNull(alGuardar, "El callback de guardado es obligatorio");
        this.alVolver = Objects.requireNonNull(alVolver, "El callback de volver es obligatorio");
        this.panelBusquedaWeb = new CoverSearchPane(coverSearchService, this::alSeleccionarPortadaWeb);

        getStyleClass().add("obra-form-tres-columnas");
        setMinHeight(0);
        sceneProperty().addListener((obs, anterior, nueva) -> {
            if (nueva == null) {
                panelBusquedaWeb.cancelar();
            }
        });

        construirEstructura(defaultType, obraExistente != null);
    }

    /** Crea la vista integrada en modo alta de obra. */
    public static ArtworkFormView forCreate(
            ArtworkService artworkService,
            ArtworkType defaultType,
            Consumer<Artwork> alGuardar,
            Runnable alVolver) {
        return new ArtworkFormView(
                artworkService, defaultType != null ? defaultType : ArtworkType.FILM, null, alGuardar, alVolver);
    }

    /** Crea la vista integrada en modo edición de obra existente. */
    public static ArtworkFormView forEdit(
            ArtworkService artworkService,
            Artwork existing,
            Consumer<Artwork> alGuardar,
            Runnable alVolver) {
        Objects.requireNonNull(existing, "La obra a editar es obligatoria");
        return new ArtworkFormView(artworkService, existing.getType(), existing, alGuardar, alVolver);
    }

    public boolean estaCopiando() {
        return copiaEnCurso;
    }

    public boolean estaBusquedaWebAbierta() {
        return panelBusquedaWeb.estaAbierto();
    }

    public void cerrarBusquedaWeb() {
        panelBusquedaWeb.cerrar();
    }

    public boolean estaVisorPortadaAbierto() {
        return visorPortada.isOpen();
    }

    public void cerrarVisorPortada() {
        visorPortada.close();
    }

    private void construirEstructura(ArtworkType defaultType, boolean editando) {
        VBox columnaIzquierda = construirColumnaIzquierda();
        ScrollPane columnaCentro = construirColumnaCentro(defaultType, editando);
        VBox columnaDerecha = construirColumnaDerecha();

        if (editando) {
            cargarDatosExistentes();
        }
        actualizarVistaPorTipo(selectorTipo.getValue());
        actualizarVistaPreviaYEstadoImagen();
        refrescarTodo();

        SplitPane splitPrincipal = new SplitPane(columnaIzquierda, columnaCentro, columnaDerecha);
        splitPrincipal.getStyleClass().add("obra-form-split");
        splitPrincipal.setDividerPositions(0.26, 0.72);
        SplitPane.setResizableWithParent(columnaIzquierda, false);
        SplitPane.setResizableWithParent(columnaDerecha, false);

        getChildren().setAll(splitPrincipal, visorPortada);
    }

    // =========================================================================
    // Columna 1: Vista previa de imagen + ruta + botones + búsqueda web
    // =========================================================================

    private VBox construirColumnaIzquierda() {
        contenedorPrevia.setMinSize(ANCHO_PORTADA_PREVIA, ALTO_PORTADA_PREVIA);
        contenedorPrevia.setPrefSize(ANCHO_PORTADA_PREVIA, ALTO_PORTADA_PREVIA);
        contenedorPrevia.setMaxSize(ANCHO_PORTADA_PREVIA, ALTO_PORTADA_PREVIA);
        contenedorPrevia.getStyleClass().addAll("portada-obra", "vista-previa-portada");

        Rectangle clip = new Rectangle(ANCHO_PORTADA_PREVIA, ALTO_PORTADA_PREVIA);
        clip.setArcWidth(12);
        clip.setArcHeight(12);
        contenedorPrevia.setClip(clip);

        botonPreviaAmpliable.setGraphic(contenedorPrevia);
        botonPreviaAmpliable.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        botonPreviaAmpliable.getStyleClass().add("boton-portada-ampliable");
        botonPreviaAmpliable.setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        botonPreviaAmpliable.setAccessibleText("Ver portada ampliada");
        botonPreviaAmpliable.setOnAction(evento -> {
            String titulo = campoTitulo.getText() == null || campoTitulo.getText().isBlank()
                    ? "Vista previa de portada"
                    : campoTitulo.getText().trim();
            visorPortada.open(imagenPreviaActual, titulo, this, botonPreviaAmpliable);
        });

        HBox marcoPrevia = new HBox(botonPreviaAmpliable);
        marcoPrevia.setAlignment(Pos.CENTER);

        etiquetaRutaImagen.getStyleClass().add("tarjeta-fecha");
        etiquetaRutaImagen.setWrapText(true);
        etiquetaRutaImagen.setMaxWidth(Double.MAX_VALUE);

        botonBuscarWeb.setMaxWidth(Double.MAX_VALUE);
        botonBuscarWeb.setAccessibleText("Buscar portada en internet");
        botonBuscarWeb.setOnAction(evento -> {
            if (panelBusquedaWeb.estaAbierto()) {
                panelBusquedaWeb.cerrar();
            } else {
                panelBusquedaWeb.abrir(selectorTipo.getValue(), campoTitulo.getText());
            }
        });

        botonElegirLocal.setMaxWidth(Double.MAX_VALUE);
        botonElegirLocal.setAccessibleText("Elegir archivo de imagen local");
        botonElegirLocal.setOnAction(evento -> elegirImagenLocal());

        botonQuitarImagen.getStyleClass().add("boton-peligro-solido");
        botonQuitarImagen.setMaxWidth(Double.MAX_VALUE);
        botonQuitarImagen.setAccessibleText("Quitar la imagen de portada");
        botonQuitarImagen.setOnAction(evento -> quitarImagen());

        VBox tarjetaImagen = new VBox(10,
                marcoPrevia,
                etiquetaRutaImagen,
                new VBox(6, botonBuscarWeb, botonElegirLocal, botonQuitarImagen));
        tarjetaImagen.getStyleClass().add("formulario-panel");

        VBox.setVgrow(panelBusquedaWeb, Priority.ALWAYS);

        botonVolver.setMaxWidth(Double.MAX_VALUE);
        botonVolver.setAccessibleText("Volver a la vista anterior");
        botonVolver.setOnAction(evento -> cancelarSiPermitido());

        VBox columna = new VBox(10, tarjetaImagen, panelBusquedaWeb, botonVolver);
        columna.getStyleClass().add("obra-form-columna-izq");
        columna.setMinWidth(210);
        columna.setPrefWidth(275);
        columna.setMinHeight(0);
        return columna;
    }

    // =========================================================================
    // Columna 2: Formulario central
    // =========================================================================

    private ScrollPane construirColumnaCentro(ArtworkType defaultType, boolean editando) {
        Label encabezado = new Label(editando ? "Editar obra" : "Nueva obra");
        encabezado.getStyleClass().add("titulo-modal");

        selectorTipo.setFullWidth(true);
        selectorTipo.setValue(defaultType);
        selectorTipo.setDisable(editando);
        selectorTipo.setOnChange(nuevoTipo -> {
            UiUtils.hideError(etiquetaError);
            panelBusquedaWeb.setArtworkType(nuevoTipo);
            actualizarVistaPorTipo(nuevoTipo);
            refrescarTodo();
        });

        campoTitulo.setPromptText("Título de la obra");
        campoDuracion.setPromptText("Ej.: 125");
        campoTemporadas.setPromptText("Ej.: 2");
        campoEpisodios.setPromptText("Ej.: 24");
        campoPaginas.setPromptText("Ej.: 450");
        campoCapitulos.setPromptText("Ej.: 32");
        etiquetaEstadoImagen.setWrapText(true);

        VBox seccionCategorias = construirBloqueSeleccion(
                new Label("Categorías"), chipsCategorias, () -> abrirPestana(tabCategorias, filtroCategorias));
        VBox seccionFranquicias = construirBloqueSeleccion(
                new Label("Franquicias"), chipsFranquicias, () -> abrirPestana(tabFranquicias, filtroFranquicias));
        VBox seccionTercero = construirBloqueSeleccion(
                etiquetaBloqueTercero, chipsTercero,
                () -> abrirPestana(tabTercero, selectorTipo.getValue() == ArtworkType.BOOK ? null : filtroTercero));

        etiquetaError.getStyleClass().add("mensaje-error");
        etiquetaError.setWrapText(true);
        UiUtils.hideError(etiquetaError);

        botonCancelar.setOnAction(evento -> cancelarSiPermitido());
        botonGuardar.getStyleClass().add("boton-principal");
        botonGuardar.setOnAction(evento -> guardar());

        HBox filaAcciones = new HBox(10, botonCancelar, botonGuardar);
        filaAcciones.setAlignment(Pos.CENTER_RIGHT);

        VBox panelFormulario = new VBox(12,
                UiUtils.createFieldGroup("Tipo", selectorTipo, selectorTipo.getFocusControl()),
                UiUtils.createFieldGroup("Título", campoTitulo),
                UiUtils.createFieldGroup("Imagen (opcional)", etiquetaEstadoImagen, botonBuscarWeb),
                bloqueEspecifico,
                seccionCategorias,
                seccionFranquicias,
                seccionTercero,
                etiquetaError,
                filaAcciones);
        panelFormulario.getStyleClass().add("formulario-panel");
        VBox.setVgrow(panelFormulario, Priority.ALWAYS);

        VBox contenido = new VBox(10, encabezado, panelFormulario);
        contenido.setMinWidth(0);

        ScrollPane scroll = UiUtils.createVerticalScroll(contenido, true);
        scroll.getStyleClass().add("obra-form-columna-centro");
        scroll.setMinWidth(260);
        HBox.setHgrow(scroll, Priority.ALWAYS);
        return scroll;
    }

    private VBox construirBloqueSeleccion(Label etiqueta, FlowPane chips, Runnable accionAnadir) {
        etiqueta.getStyleClass().add("etiqueta-campo");
        Region espaciador = new Region();
        HBox.setHgrow(espaciador, Priority.ALWAYS);

        Button botonAnadir = new Button("+ Añadir");
        botonAnadir.getStyleClass().add("boton-anadir-seccion");
        botonAnadir.setMinWidth(Region.USE_PREF_SIZE);
        botonAnadir.setOnAction(evento -> accionAnadir.run());

        HBox cabecera = new HBox(8, etiqueta, espaciador, botonAnadir);
        cabecera.setAlignment(Pos.CENTER_LEFT);

        chips.setAlignment(Pos.CENTER_LEFT);
        return new VBox(6, cabecera, chips);
    }

    // =========================================================================
    // Columna 3: Panel de 3 pestañas
    // =========================================================================

    private VBox construirColumnaDerecha() {
        tabCategorias.setClosable(false);
        tabCategorias.setContent(construirContenidoTabTexto(
                filtroCategorias, "Filtrar o nueva categoría", listaCategoriasPane,
                () -> anadirEntradaTexto(filtroCategorias, categoriasSeleccionadas,
                        raw -> artworkService.addCategory(raw).getCategory())));

        tabFranquicias.setClosable(false);
        tabFranquicias.setContent(construirContenidoTabTexto(
                filtroFranquicias, "Filtrar o nueva franquicia", listaFranquiciasPane,
                () -> anadirEntradaTexto(filtroFranquicias, franquiciasSeleccionadas,
                        raw -> artworkService.addFranchise(raw).getFranchise())));

        tabTercero.setClosable(false);
        tabTercero.setContent(construirContenidoTabTercero());

        pestanasLateral.getStyleClass().add("pestanas-panel-lateral");
        pestanasLateral.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        pestanasLateral.getTabs().setAll(tabCategorias, tabFranquicias, tabTercero);

        var anchoTab = Bindings.createDoubleBinding(
                () -> Math.max(40.0, (pestanasLateral.getWidth() - 6.0) / 3.0),
                pestanasLateral.widthProperty());
        pestanasLateral.tabMinWidthProperty().bind(anchoTab);
        pestanasLateral.tabMaxWidthProperty().bind(anchoTab);
        VBox.setVgrow(pestanasLateral, Priority.ALWAYS);

        VBox columna = new VBox(pestanasLateral);
        columna.getStyleClass().add("panel-derecho-obra");
        columna.setMinWidth(225);
        columna.setPrefWidth(295);
        columna.setMinHeight(0);
        return columna;
    }

    private VBox construirContenidoTabTexto(
            TextField campoFiltro,
            String prompt,
            VBox listaPane,
            Runnable accionAnadir) {
        Button botonAnadir = new Button("+ Añadir");
        botonAnadir.getStyleClass().add("boton-principal");
        botonAnadir.setMaxWidth(Double.MAX_VALUE);
        botonAnadir.setOnAction(evento -> accionAnadir.run());

        campoFiltro.setPromptText(prompt);
        campoFiltro.setAccessibleText(prompt);
        campoFiltro.textProperty().addListener((obs, anterior, nuevo) -> refrescarListasLaterales());
        campoFiltro.setOnAction(evento -> accionAnadir.run());

        ScrollPane scroll = UiUtils.createVerticalScroll(listaPane, false);
        scroll.setMinHeight(0);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        VBox contenido = new VBox(8, botonAnadir, campoFiltro, scroll);
        contenido.getStyleClass().add("contenido-tab-lateral");
        contenido.setMinHeight(0);
        return contenido;
    }

    private VBox construirContenidoTabTercero() {
        botonAnadirTercero.getStyleClass().add("boton-principal");
        botonAnadirTercero.setMaxWidth(Double.MAX_VALUE);
        botonAnadirTercero.setOnAction(evento -> anadirNuevaPlataforma());

        filtroTercero.setPromptText("Filtrar o añadir plataforma");
        filtroTercero.setAccessibleText("Filtrar o añadir plataforma");
        filtroTercero.textProperty().addListener((obs, anterior, nuevo) -> refrescarListaTercera());
        filtroTercero.setOnAction(evento -> anadirNuevaPlataforma());

        estadoIconoTercero.getStyleClass().add("tarjeta-fecha");
        estadoIconoTercero.setWrapText(true);
        UiUtils.hideError(estadoIconoTercero);

        ScrollPane scroll = UiUtils.createVerticalScroll(listaTerceroPane, false);
        scroll.setMinHeight(0);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        VBox contenido = new VBox(8, botonAnadirTercero, filtroTercero, estadoIconoTercero, scroll);
        contenido.getStyleClass().add("contenido-tab-lateral");
        contenido.setMinHeight(0);
        return contenido;
    }

    private void abrirPestana(Tab tab, TextField enfocar) {
        pestanasLateral.getSelectionModel().select(tab);
        if (enfocar != null && enfocar.isVisible()) {
            enfocar.requestFocus();
        }
    }

    // =========================================================================
    // Carga y actualización por tipo
    // =========================================================================

    private void cargarDatosExistentes() {
        campoTitulo.setText(obraExistente.getTitle());
        rutaImagenActual = obraExistente.getImage();
        cargarNombresEnMapa(obraExistente.getCategories(), Category::getCategory, categoriasSeleccionadas);
        cargarNombresEnMapa(obraExistente.getFranchises(), Franchise::getFranchise, franquiciasSeleccionadas);

        switch (obraExistente) {
            case Film film -> {
                setFloatField(campoDuracion, film.getDuration());
                cargarNombresEnMapa(film.getWhereToSee(), WhereToSee::getWhereToSee, dondeVerSeleccionados);
            }
            case Serie serie -> {
                setFloatField(campoDuracion, serie.getDuration());
                setIntField(campoTemporadas, serie.getNumSeason());
                setIntField(campoEpisodios, serie.getNumEpisodes());
                cargarNombresEnMapa(serie.getWhereToSee(), WhereToSee::getWhereToSee, dondeVerSeleccionados);
            }
            case Videogame game -> {
                setFloatField(campoDuracion, game.getDuration());
                cargarNombresEnMapa(game.getPlatform(), GamePlatform::getGameplatform, plataformasSeleccionadas);
            }
            case Book book -> {
                setIntField(campoPaginas, book.getNumPages());
                setIntField(campoCapitulos, book.getNumChapters());
                if (book.getFormats() != null) {
                    formatosSeleccionados.addAll(book.getFormats());
                }
            }
            default -> {
            }
        }
    }

    private static <T> void cargarNombresEnMapa(
            List<T> items,
            Function<T, String> nameGetter,
            Map<String, String> target) {
        if (items == null) {
            return;
        }
        for (T item : items) {
            if (item != null) {
                String name = nameGetter.apply(item);
                if (name != null && !name.isBlank()) {
                    target.put(UiUtils.normalizeKey(name), name.trim());
                }
            }
        }
    }

    private static void setFloatField(TextField field, Float value) {
        if (value != null && value > 0) {
            field.setText(String.valueOf(Math.round(value)));
        }
    }

    private static void setIntField(TextField field, Integer value) {
        if (value != null) {
            field.setText(String.valueOf(value));
        }
    }

    private void actualizarVistaPorTipo(ArtworkType tipo) {
        bloqueEspecifico.getChildren().clear();
        boolean esLibro = tipo == ArtworkType.BOOK;

        switch (tipo) {
            case FILM -> {
                bloqueEspecifico.getChildren().add(UiUtils.createFieldGroup("Duración (minutos)", campoDuracion));
                configurarEtiquetasTercero("Dónde ver", "Dónde ver", "Filtrar o añadir servicio");
            }
            case SERIE -> {
                bloqueEspecifico.getChildren().addAll(
                        UiUtils.createFieldGroup("Duración (minutos)", campoDuracion),
                        crearParCampos("Temporadas", campoTemporadas, "Episodios", campoEpisodios));
                configurarEtiquetasTercero("Dónde ver", "Dónde ver", "Filtrar o añadir servicio");
            }
            case VIDEOGAME -> {
                bloqueEspecifico.getChildren().add(UiUtils.createFieldGroup("Duración (minutos)", campoDuracion));
                configurarEtiquetasTercero("Jugado en", "Plataformas", "Filtrar o añadir consola");
            }
            case BOOK -> {
                bloqueEspecifico.getChildren().add(
                        crearParCampos("Páginas", campoPaginas, "Capítulos", campoCapitulos));
                configurarEtiquetasTercero("Formatos", "Formatos", null);
            }
        }

        botonAnadirTercero.setVisible(!esLibro);
        botonAnadirTercero.setManaged(!esLibro);
        filtroTercero.setVisible(!esLibro);
        filtroTercero.setManaged(!esLibro);
        plataformaEnEdicion = null;
    }

    private HBox crearParCampos(String label1, TextField field1, String label2, TextField field2) {
        VBox g1 = UiUtils.createFieldGroup(label1, field1);
        VBox g2 = UiUtils.createFieldGroup(label2, field2);
        HBox.setHgrow(g1, Priority.ALWAYS);
        HBox.setHgrow(g2, Priority.ALWAYS);
        return new HBox(12, g1, g2);
    }

    private void configurarEtiquetasTercero(String labelForm, String tabTitle, String prompt) {
        etiquetaBloqueTercero.setText(labelForm);
        tabTercero.setText(tabTitle);
        if (prompt != null) {
            filtroTercero.setPromptText(prompt);
        }
    }

    // =========================================================================
    // Sincronización de listas laterales y chips del formulario
    // =========================================================================

    private void refrescarTodo() {
        refrescarChips();
        refrescarListasLaterales();
    }

    private void refrescarChips() {
        refrescarChipsTexto(chipsCategorias, categoriasSeleccionadas);
        refrescarChipsTexto(chipsFranquicias, franquiciasSeleccionadas);
        refrescarChipsTercero();
    }

    private void refrescarChipsTexto(FlowPane contenedor, Map<String, String> seleccion) {
        contenedor.getChildren().clear();
        if (seleccion.isEmpty()) {
            contenedor.getChildren().add(etiquetaVacia("Ninguna seleccionada"));
            return;
        }
        for (Map.Entry<String, String> entry : seleccion.entrySet()) {
            String key = entry.getKey();
            String nombre = entry.getValue();
            Button chip = new Button(nombre + "  ×");
            chip.getStyleClass().add("chip-seleccionado");
            chip.setAccessibleText("Quitar " + nombre);
            chip.setOnAction(evento -> {
                seleccion.remove(key);
                refrescarTodo();
            });
            contenedor.getChildren().add(chip);
        }
    }

    private void refrescarChipsTercero() {
        chipsTercero.getChildren().clear();
        ArtworkType tipo = selectorTipo.getValue();
        if (tipo == ArtworkType.BOOK) {
            if (formatosSeleccionados.isEmpty()) {
                chipsTercero.getChildren().add(etiquetaVacia("Ninguno seleccionado"));
                return;
            }
            for (BookFormat format : BookFormat.values()) {
                if (formatosSeleccionados.contains(format)) {
                    chipsTercero.getChildren().add(crearChipIcono(
                            PlatformBadge.createBookFormatIcon(format, 18),
                            Formats.formatBookFormat(format),
                            () -> {
                                formatosSeleccionados.remove(format);
                                refrescarChipsTercero();
                                refrescarListaTercera();
                            }));
                }
            }
            return;
        }

        boolean esJuego = tipo == ArtworkType.VIDEOGAME;
        Map<String, String> seleccion = esJuego ? plataformasSeleccionadas : dondeVerSeleccionados;
        if (seleccion.isEmpty()) {
            chipsTercero.getChildren().add(etiquetaVacia("Ninguna seleccionada"));
            return;
        }
        Map<String, String> imagenes = obtenerMapaImagenes(esJuego);
        for (Map.Entry<String, String> entry : seleccion.entrySet()) {
            String key = entry.getKey();
            String nombre = entry.getValue();
            chipsTercero.getChildren().add(crearChipIcono(
                    PlatformBadge.createIcon(nombre, imagenes.get(key), 18),
                    nombre,
                    () -> {
                        seleccion.remove(key);
                        refrescarChipsTercero();
                        refrescarListaTercera();
                    }));
        }
    }

    private Button crearChipIcono(Node icono, String nombre, Runnable alQuitar) {
        HBox contenido = new HBox(6, icono, new Label(nombre), new Label("×"));
        contenido.setAlignment(Pos.CENTER_LEFT);
        Button chip = new Button();
        chip.setGraphic(contenido);
        chip.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        chip.getStyleClass().addAll("chip-seleccionado", "chip-plataforma-seleccionado");
        chip.setAccessibleText("Quitar " + nombre);
        chip.setOnAction(evento -> alQuitar.run());
        return chip;
    }

    private static Label etiquetaVacia(String texto) {
        Label vacio = new Label(texto);
        vacio.getStyleClass().add("tarjeta-fecha");
        return vacio;
    }

    private void refrescarListasLaterales() {
        refrescarListaTexto(
                listaCategoriasPane, artworkService.listAllCategories(),
                filtroCategorias.getText(), categoriasSeleccionadas, "categoría",
                nombre -> confirmarBorrado("¿Eliminar categoría?",
                        "Se eliminará «" + nombre + "» del catálogo y se quitará de todas las obras que la tengan.",
                        () -> {
                            artworkService.deleteCategory(nombre);
                            categoriasSeleccionadas.remove(UiUtils.normalizeKey(nombre));
                            refrescarTodo();
                        }));
        refrescarListaTexto(
                listaFranquiciasPane, artworkService.listAllFranchises(),
                filtroFranquicias.getText(), franquiciasSeleccionadas, "franquicia",
                nombre -> confirmarBorrado("¿Eliminar franquicia?",
                        "Se eliminará «" + nombre + "» del catálogo y se quitará de todas las obras que la tengan.",
                        () -> {
                            artworkService.deleteFranchise(nombre);
                            franquiciasSeleccionadas.remove(UiUtils.normalizeKey(nombre));
                            refrescarTodo();
                        }));
        refrescarListaTercera();
    }

    private void refrescarListaTexto(
            VBox destino,
            List<String> todas,
            String textoFiltro,
            Map<String, String> seleccion,
            String nombreTipo,
            Consumer<String> alEliminar) {
        String filtro = UiUtils.normalizeKey(textoFiltro);
        List<String> filtradas = todas.stream()
                .filter(n -> filtro.isEmpty() || UiUtils.normalizeKey(n).contains(filtro))
                .toList();

        destino.getChildren().clear();
        if (filtradas.isEmpty()) {
            Label vacio = new Label(filtro.isEmpty()
                    ? "Sin elementos todavía."
                    : "Sin coincidencias. Pulsa «Añadir» para crear.");
            vacio.getStyleClass().add("texto-atenuado");
            vacio.setWrapText(true);
            destino.getChildren().add(vacio);
            return;
        }

        for (String nombre : filtradas) {
            String key = UiUtils.normalizeKey(nombre);
            CheckBox casilla = new CheckBox();
            casilla.setSelected(seleccion.containsKey(key));
            casilla.setAccessibleText("Seleccionar " + nombreTipo + " " + nombre);
            casilla.selectedProperty().addListener((obs, anterior, marcado) -> {
                if (Boolean.TRUE.equals(marcado)) {
                    seleccion.put(key, nombre);
                } else {
                    seleccion.remove(key);
                }
                refrescarChips();
            });

            Label etiqueta = new Label(nombre);
            etiqueta.setTextOverrun(OverrunStyle.ELLIPSIS);
            etiqueta.setMinWidth(0);
            etiqueta.setMaxWidth(Double.MAX_VALUE);
            etiqueta.setOnMouseClicked(evento -> casilla.setSelected(!casilla.isSelected()));
            HBox.setHgrow(etiqueta, Priority.ALWAYS);

            Button botonEliminar = new Button("Eliminar");
            botonEliminar.getStyleClass().addAll("boton-peligro", "boton-item-editar");
            botonEliminar.setMinWidth(Region.USE_PREF_SIZE);
            botonEliminar.setAccessibleText("Eliminar " + nombreTipo + " " + nombre);
            botonEliminar.setOnAction(evento -> alEliminar.accept(nombre));

            HBox fila = new HBox(8, casilla, etiqueta, botonEliminar);
            fila.setAlignment(Pos.CENTER_LEFT);
            fila.getStyleClass().add("fila-checklist-item");
            destino.getChildren().add(fila);
        }
    }

    private void refrescarListaTercera() {
        listaTerceroPane.getChildren().clear();
        ArtworkType tipo = selectorTipo.getValue();
        if (tipo == ArtworkType.BOOK) {
            for (BookFormat format : BookFormat.values()) {
                String nombreFormato = Formats.formatBookFormat(format);
                CheckBox casilla = new CheckBox();
                casilla.setSelected(formatosSeleccionados.contains(format));
                casilla.setAccessibleText("Seleccionar formato " + nombreFormato);
                casilla.selectedProperty().addListener((obs, anterior, marcado) -> {
                    if (Boolean.TRUE.equals(marcado)) {
                        formatosSeleccionados.add(format);
                    } else {
                        formatosSeleccionados.remove(format);
                    }
                    refrescarChipsTercero();
                });

                Label etiqueta = new Label(nombreFormato);
                etiqueta.setMaxWidth(Double.MAX_VALUE);
                etiqueta.setOnMouseClicked(evento -> casilla.setSelected(!casilla.isSelected()));
                HBox.setHgrow(etiqueta, Priority.ALWAYS);

                HBox fila = new HBox(8, casilla, PlatformBadge.createBookFormatIcon(format, 22), etiqueta);
                fila.setAlignment(Pos.CENTER_LEFT);
                fila.getStyleClass().add("fila-checklist-item");
                listaTerceroPane.getChildren().add(fila);
            }
            return;
        }

        boolean esJuego = tipo == ArtworkType.VIDEOGAME;
        String filtro = UiUtils.normalizeKey(filtroTercero.getText());
        Map<String, String> seleccion = esJuego ? plataformasSeleccionadas : dondeVerSeleccionados;
        List<PlatformBadge.Item> filtrados = cargarPlataformas(esJuego).stream()
                .filter(i -> filtro.isEmpty() || UiUtils.normalizeKey(i.name()).contains(filtro))
                .toList();

        if (filtrados.isEmpty()) {
            Label vacio = new Label(filtro.isEmpty()
                    ? "Sin plataformas todavía."
                    : "Sin coincidencias. Pulsa «Añadir» para crear.");
            vacio.getStyleClass().add("texto-atenuado");
            vacio.setWrapText(true);
            listaTerceroPane.getChildren().add(vacio);
            return;
        }

        for (PlatformBadge.Item item : filtrados) {
            String key = UiUtils.normalizeKey(item.name());
            boolean estaExpandido = plataformaEnEdicion != null
                    && plataformaEnEdicionEsJuego == esJuego
                    && UiUtils.normalizeKey(plataformaEnEdicion).equals(key);

            CheckBox casilla = new CheckBox();
            casilla.setSelected(seleccion.containsKey(key));
            casilla.setAccessibleText("Seleccionar " + item.name());
            casilla.selectedProperty().addListener((obs, anterior, marcado) -> {
                if (Boolean.TRUE.equals(marcado)) {
                    seleccion.put(key, item.name());
                } else {
                    seleccion.remove(key);
                }
                refrescarChipsTercero();
            });

            Runnable alternarEditor = () -> {
                plataformaEnEdicion = estaExpandido ? null : item.name();
                plataformaEnEdicionEsJuego = esJuego;
                refrescarListaTercera();
            };

            Button botonIcono = new Button();
            botonIcono.setGraphic(PlatformBadge.createIcon(item.name(), item.image(), 22));
            botonIcono.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            botonIcono.getStyleClass().add("boton-icono-plataforma");
            botonIcono.setTooltip(new Tooltip(estaExpandido ? "Cerrar edición" : "Editar " + item.name()));
            botonIcono.setAccessibleText(estaExpandido ? "Cerrar edición de " + item.name() : "Editar " + item.name());
            botonIcono.setOnAction(evento -> alternarEditor.run());

            Label etiqueta = new Label(item.name());
            etiqueta.setTextOverrun(OverrunStyle.ELLIPSIS);
            etiqueta.setMinWidth(0);
            etiqueta.setMaxWidth(Double.MAX_VALUE);
            etiqueta.setOnMouseClicked(evento -> casilla.setSelected(!casilla.isSelected()));
            HBox.setHgrow(etiqueta, Priority.ALWAYS);

            Button botonEditar = new Button(estaExpandido ? "Cerrar" : "Editar");
            botonEditar.getStyleClass().add("boton-item-editar");
            botonEditar.setMinWidth(Region.USE_PREF_SIZE);
            botonEditar.setAccessibleText(estaExpandido ? "Cerrar edición de " + item.name() : "Editar " + item.name());
            botonEditar.setOnAction(evento -> alternarEditor.run());

            Button botonEliminar = new Button("Eliminar");
            botonEliminar.getStyleClass().addAll("boton-peligro", "boton-item-editar");
            botonEliminar.setMinWidth(Region.USE_PREF_SIZE);
            botonEliminar.setAccessibleText("Eliminar " + item.name());
            botonEliminar.setOnAction(evento -> confirmarBorrado(
                    "¿Eliminar plataforma?",
                    "Se eliminará «" + item.name() + "» del catálogo y su imagen local si no se usa en ningún otro sitio.",
                    () -> {
                        if (esJuego) {
                            artworkService.deleteGamePlatform(item.name());
                            plataformasSeleccionadas.remove(key);
                        } else {
                            artworkService.deleteWhereToSee(item.name());
                            dondeVerSeleccionados.remove(key);
                        }
                        if (plataformaEnEdicion != null && UiUtils.normalizeKey(plataformaEnEdicion).equals(key)) {
                            plataformaEnEdicion = null;
                        }
                        refrescarChipsTercero();
                        refrescarListaTercera();
                    }));

            HBox acciones = new HBox(4, botonEditar, botonEliminar);
            acciones.setAlignment(Pos.CENTER_RIGHT);
            acciones.setMinWidth(Region.USE_PREF_SIZE);

            HBox fila = new HBox(8, casilla, botonIcono, etiqueta, acciones);
            fila.setAlignment(Pos.CENTER_LEFT);

            VBox tarjetaItem = new VBox(8, fila);
            tarjetaItem.getStyleClass().add("fila-checklist-item");
            if (estaExpandido) {
                tarjetaItem.getStyleClass().add("fila-checklist-item-expandida");
                tarjetaItem.getChildren().add(construirCuerpoEditorPlataforma(item, esJuego));
            }
            listaTerceroPane.getChildren().add(tarjetaItem);
        }
    }

    // =========================================================================
    // Acciones de alta, edición inline y borrado
    // =========================================================================

    private void anadirEntradaTexto(
            TextField campo,
            Map<String, String> seleccion,
            Function<String, String> creador) {
        String raw = campo.getText();
        if (raw == null || raw.isBlank()) {
            campo.requestFocus();
            return;
        }
        String creada = creador.apply(raw.trim());
        seleccion.put(UiUtils.normalizeKey(creada), creada);
        campo.clear();
        refrescarTodo();
    }

    private void anadirNuevaPlataforma() {
        String raw = filtroTercero.getText();
        if (raw == null || raw.isBlank()) {
            filtroTercero.requestFocus();
            return;
        }
        String limpio = raw.trim();
        boolean esJuego = selectorTipo.getValue() == ArtworkType.VIDEOGAME;
        String img = obtenerMapaImagenes(esJuego).get(UiUtils.normalizeKey(limpio));
        if (esJuego) {
            GamePlatform creada = artworkService.saveGamePlatform(limpio, img);
            plataformasSeleccionadas.put(UiUtils.normalizeKey(creada.getGameplatform()), creada.getGameplatform());
        } else {
            WhereToSee creada = artworkService.saveWhereToSee(limpio, img);
            dondeVerSeleccionados.put(UiUtils.normalizeKey(creada.getWhereToSee()), creada.getWhereToSee());
        }
        filtroTercero.clear();
        refrescarChipsTercero();
        refrescarListaTercera();
    }

    private void confirmarBorrado(String titulo, String mensaje, Runnable accion) {
        if (ConfirmDialog.show(obtenerVentana(), titulo, mensaje, "Cancelar", "Eliminar", true)) {
            accion.run();
        }
    }

    private VBox construirCuerpoEditorPlataforma(PlatformBadge.Item item, boolean esJuego) {
        TextField campoNombre = new TextField(item.name());
        campoNombre.setPromptText("Nombre de la plataforma");
        campoNombre.setAccessibleText("Editar nombre de " + item.name());
        HBox.setHgrow(campoNombre, Priority.ALWAYS);

        Button botonGuardarNombre = new Button("Guardar");
        botonGuardarNombre.getStyleClass().addAll("boton-principal", "boton-item-editar");
        botonGuardarNombre.setMinWidth(Region.USE_PREF_SIZE);

        Label errorEditor = new Label();
        errorEditor.getStyleClass().add("mensaje-error");
        errorEditor.setWrapText(true);
        UiUtils.hideError(errorEditor);

        Runnable guardarNombre = () -> {
            String nuevo = campoNombre.getText() == null ? "" : campoNombre.getText().trim();
            if (nuevo.isEmpty()) {
                UiUtils.showError(errorEditor, "El nombre no puede estar vacío.", campoNombre);
                return;
            }
            try {
                String oldKey = UiUtils.normalizeKey(item.name());
                String newKey = UiUtils.normalizeKey(nuevo);
                if (esJuego) {
                    GamePlatform renombrada = artworkService.renameGamePlatform(item.name(), nuevo);
                    if (plataformasSeleccionadas.remove(oldKey) != null) {
                        plataformasSeleccionadas.put(newKey, renombrada.getGameplatform());
                    }
                    plataformaEnEdicion = renombrada.getGameplatform();
                } else {
                    WhereToSee renombrada = artworkService.renameWhereToSee(item.name(), nuevo);
                    if (dondeVerSeleccionados.remove(oldKey) != null) {
                        dondeVerSeleccionados.put(newKey, renombrada.getWhereToSee());
                    }
                    plataformaEnEdicion = renombrada.getWhereToSee();
                }
                refrescarChipsTercero();
                refrescarListaTercera();
            } catch (IllegalArgumentException ex) {
                UiUtils.showError(errorEditor, ex.getMessage(), campoNombre);
            }
        };
        campoNombre.setOnAction(evento -> guardarNombre.run());
        botonGuardarNombre.setOnAction(evento -> guardarNombre.run());

        TextField campoUrl = new TextField();
        campoUrl.setPromptText("https://ejemplo.com/logo.png");
        campoUrl.setAccessibleText("URL directa del icono");
        HBox.setHgrow(campoUrl, Priority.ALWAYS);

        Button botonUrl = new Button("URL");
        botonUrl.getStyleClass().add("boton-item-editar");
        botonUrl.setMinWidth(Region.USE_PREF_SIZE);
        botonUrl.setOnAction(evento -> {
            String limpia = campoUrl.getText() == null ? "" : campoUrl.getText().trim();
            if (!(limpia.startsWith("http://") || limpia.startsWith("https://"))) {
                UiUtils.showError(errorEditor, "Introduce una URL válida (http:// o https://).", campoUrl);
                return;
            }
            UiUtils.hideError(errorEditor);
            ejecutarTareaIcono(item.name(), "Descargando imagen de «" + item.name() + "»…",
                    "No se pudo descargar el icono desde esa URL.", "descarga-icono-plataforma", esJuego,
                    () -> coverSearchService.downloadToFolder(
                            limpia, null, item.name(), LocalImageStorage.PLATFORM_ICONS_DIR));
        });

        Button botonArchivo = new Button("Buscar en local");
        botonArchivo.getStyleClass().add("boton-item-editar");
        botonArchivo.setOnAction(evento -> {
            File file = UiUtils.chooseImageFile(obtenerVentana(), "Elegir imagen para " + item.name());
            if (file != null) {
                ejecutarTareaIcono(item.name(), "Copiando imagen de «" + item.name() + "»…",
                        "No se pudo copiar la imagen de la plataforma.", "copia-icono-plataforma", esJuego,
                        () -> LocalImageStorage.copyToManagedFolder(file, LocalImageStorage.PLATFORM_ICONS_DIR));
            }
        });

        Button botonQuitar = new Button("Quitar imagen");
        botonQuitar.getStyleClass().addAll("boton-peligro", "boton-item-editar");
        botonQuitar.setDisable(item.image() == null || item.image().isBlank());
        botonQuitar.setOnAction(evento -> guardarIconoPlataforma(item.name(), null, esJuego));

        HBox filaNombre = new HBox(6, campoNombre, botonGuardarNombre);
        filaNombre.setAlignment(Pos.CENTER_LEFT);
        HBox filaUrl = new HBox(6, campoUrl, botonUrl);
        filaUrl.setAlignment(Pos.CENTER_LEFT);
        HBox filaAccionesImg = new HBox(6, botonArchivo, botonQuitar);
        filaAccionesImg.setAlignment(Pos.CENTER_LEFT);

        VBox cuerpo = new VBox(6, filaNombre, filaUrl, filaAccionesImg, errorEditor);
        cuerpo.getStyleClass().add("editor-plataforma-desplegado");
        return cuerpo;
    }

    private void ejecutarTareaIcono(
            String nombre,
            String mensajeProgreso,
            String mensajeError,
            String nombreHilo,
            boolean esJuego,
            Callable<String> accion) {
        mostrarEstadoIcono(mensajeProgreso, false);
        Task<String> tarea = new Task<>() {
            @Override
            protected String call() throws Exception {
                return accion.call();
            }
        };
        tarea.setOnSucceeded(evento -> {
            guardarIconoPlataforma(nombre, tarea.getValue(), esJuego);
            UiUtils.hideError(estadoIconoTercero);
        });
        tarea.setOnFailed(evento -> mostrarEstadoIcono(mensajeError, true));
        UiUtils.runDaemonTask(tarea, nombreHilo);
    }

    private void guardarIconoPlataforma(String nombre, String ruta, boolean esJuego) {
        if (esJuego) {
            artworkService.saveGamePlatform(nombre, ruta);
        } else {
            artworkService.saveWhereToSee(nombre, ruta);
        }
        refrescarChipsTercero();
        refrescarListaTercera();
    }

    private void mostrarEstadoIcono(String msg, boolean esError) {
        estadoIconoTercero.setText(msg);
        estadoIconoTercero.getStyleClass().removeAll("tarjeta-fecha", "mensaje-error");
        estadoIconoTercero.getStyleClass().add(esError ? "mensaje-error" : "tarjeta-fecha");
        estadoIconoTercero.setVisible(true);
        estadoIconoTercero.setManaged(true);
    }

    // =========================================================================
    // Gestión de la imagen de portada de la obra
    // =========================================================================

    private void alSeleccionarPortadaWeb(WebCoverResult resultado, Image miniatura) {
        if (resultado == null) {
            return;
        }
        portadaWebSeleccionada = resultado;
        miniaturaWebSeleccionada = miniatura;
        archivoImagenSeleccionado = null;
        errorImagen = null;
        actualizarVistaPreviaYEstadoImagen();
    }

    private void elegirImagenLocal() {
        File seleccionado = UiUtils.chooseImageFile(obtenerVentana(), "Elegir imagen de portada");
        if (seleccionado == null) {
            return;
        }
        archivoImagenSeleccionado = seleccionado;
        portadaWebSeleccionada = null;
        miniaturaWebSeleccionada = null;
        errorImagen = null;
        actualizarVistaPreviaYEstadoImagen();
    }

    private void quitarImagen() {
        archivoImagenSeleccionado = null;
        portadaWebSeleccionada = null;
        miniaturaWebSeleccionada = null;
        rutaImagenActual = null;
        errorImagen = null;
        actualizarVistaPreviaYEstadoImagen();
    }

    private void actualizarVistaPreviaYEstadoImagen() {
        Image imagen = null;
        String textoRuta = "Sin imagen guardada";
        boolean hayImagen = false;

        if (archivoImagenSeleccionado != null) {
            hayImagen = true;
            textoRuta = archivoImagenSeleccionado.getAbsolutePath();
            imagen = UiUtils.tryLoadImage(archivoImagenSeleccionado.toURI().toString());
            if (imagen == null) {
                errorImagen = "El archivo seleccionado no es una imagen válida.";
            }
        } else if (portadaWebSeleccionada != null) {
            hayImagen = true;
            textoRuta = "Pendiente de guardar en covers/ (" + portadaWebSeleccionada.source() + ")";
            imagen = miniaturaWebSeleccionada;
        } else if (rutaImagenActual != null && !rutaImagenActual.isBlank()) {
            hayImagen = true;
            String trimmed = rutaImagenActual.trim();
            textoRuta = (trimmed.startsWith("http:") || trimmed.startsWith("https:") || trimmed.startsWith("file:"))
                    ? trimmed
                    : Path.of(trimmed).toAbsolutePath().normalize().toString();
            imagen = UiUtils.tryLoadImage(trimmed);
        }

        imagenPreviaActual = imagen;
        if (imagen != null) {
            ImageView vista = new ImageView(imagen);
            vista.setFitWidth(ANCHO_PORTADA_PREVIA);
            vista.setFitHeight(ALTO_PORTADA_PREVIA);
            vista.setPreserveRatio(true);
            vista.setSmooth(true);
            contenedorPrevia.getChildren().setAll(vista);
            botonPreviaAmpliable.setDisable(false);
            botonPreviaAmpliable.setTooltip(new Tooltip("Ver portada ampliada"));
        } else {
            Label vacia = new Label(hayImagen ? "Sin vista previa" : "Sin imagen");
            vacia.getStyleClass().add("texto-atenuado");
            contenedorPrevia.getChildren().setAll(vacia);
            botonPreviaAmpliable.setDisable(true);
            botonPreviaAmpliable.setTooltip(null);
        }

        etiquetaRutaImagen.setText(textoRuta);
        etiquetaRutaImagen.setTooltip(hayImagen ? new Tooltip(textoRuta) : null);
        botonQuitarImagen.setDisable(copiaEnCurso || !hayImagen);

        etiquetaEstadoImagen.getStyleClass().removeAll("estado-imagen-ok", "texto-atenuado", "mensaje-error");
        if (errorImagen != null && !errorImagen.isBlank()) {
            etiquetaEstadoImagen.setText(errorImagen);
            etiquetaEstadoImagen.getStyleClass().add("mensaje-error");
        } else if (hayImagen) {
            etiquetaEstadoImagen.setText("✓ Imagen insertada");
            etiquetaEstadoImagen.getStyleClass().add("estado-imagen-ok");
        } else {
            etiquetaEstadoImagen.setText("Inserte una imagen en el visor de la izquierda");
            etiquetaEstadoImagen.getStyleClass().add("texto-atenuado");
        }
    }

    // =========================================================================
    // Validación y guardado
    // =========================================================================

    private void guardar() {
        UiUtils.hideError(etiquetaError);
        String titulo = campoTitulo.getText();
        if (titulo == null || titulo.isBlank()) {
            UiUtils.showError(etiquetaError, "El título es obligatorio.", campoTitulo);
            return;
        }

        ArtworkType tipo = selectorTipo.getValue();
        Integer duracion = null;
        Integer temporadas = null;
        Integer episodios = null;
        Integer paginas = null;
        Integer capitulos = null;

        switch (tipo) {
            case FILM, VIDEOGAME -> {
                Optional<Integer> d = leerEnteroPositivo(campoDuracion,
                        "La duración debe ser un número entero positivo.");
                if (d == null) {
                    return;
                }
                duracion = d.orElse(null);
            }
            case SERIE -> {
                Optional<Integer> d = leerEnteroPositivo(campoDuracion,
                        "La duración debe ser un número entero positivo.");
                Optional<Integer> t = d == null ? null : leerEnteroPositivo(campoTemporadas,
                        "El número de temporadas debe ser un número entero positivo.");
                Optional<Integer> e = t == null ? null : leerEnteroPositivo(campoEpisodios,
                        "El número de episodios debe ser un número entero positivo.");
                if (e == null) {
                    return;
                }
                duracion = d.orElse(null);
                temporadas = t.orElse(null);
                episodios = e.orElse(null);
            }
            case BOOK -> {
                Optional<Integer> p = leerEnteroPositivo(campoPaginas,
                        "El número de páginas debe ser un número entero positivo.");
                Optional<Integer> c = p == null ? null : leerEnteroPositivo(campoCapitulos,
                        "El número de capítulos debe ser un número entero positivo.");
                if (c == null) {
                    return;
                }
                paginas = p.orElse(null);
                capitulos = c.orElse(null);
            }
        }

        ArtworkDraft draft = new ArtworkDraft(
                tipo,
                titulo.trim(),
                artworkService.resolveCategories(new ArrayList<>(categoriasSeleccionadas.values())),
                artworkService.resolveFranchises(new ArrayList<>(franquiciasSeleccionadas.values())),
                duracion, temporadas, episodios, paginas, capitulos,
                tipo == ArtworkType.BOOK ? new ArrayList<>(formatosSeleccionados) : List.of(),
                (tipo == ArtworkType.FILM || tipo == ArtworkType.SERIE)
                        ? artworkService.resolveWhereToSee(new ArrayList<>(dondeVerSeleccionados.values()))
                        : List.of(),
                tipo == ArtworkType.VIDEOGAME
                        ? artworkService.resolveGamePlatforms(new ArrayList<>(plataformasSeleccionadas.values()))
                        : List.of());

        if (archivoImagenSeleccionado != null) {
            File origen = archivoImagenSeleccionado;
            guardarConImagenAsync(
                    () -> LocalImageStorage.copyToManagedFolder(origen, LocalImageStorage.COVERS_DIR),
                    "copia-portada",
                    "No se pudo copiar la imagen seleccionada.",
                    draft);
        } else if (portadaWebSeleccionada != null) {
            WebCoverResult web = portadaWebSeleccionada;
            guardarConImagenAsync(
                    () -> coverSearchService.downloadToCovers(web.fullUrl(), web.fallbackUrl(), draft.titulo()),
                    "descarga-portada",
                    "No se pudo descargar la portada de internet.",
                    draft);
        } else {
            persistirObra(draft, rutaImagenActual);
        }
    }

    private void guardarConImagenAsync(
            Callable<String> accionImagen,
            String nombreHilo,
            String mensajeError,
            ArtworkDraft draft) {
        establecerCopiaEnCurso(true);
        Task<String> tarea = new Task<>() {
            @Override
            protected String call() throws Exception {
                return accionImagen.call();
            }
        };
        tarea.setOnSucceeded(evento -> {
            establecerCopiaEnCurso(false);
            errorImagen = null;
            persistirObra(draft, tarea.getValue());
        });
        tarea.setOnFailed(evento -> {
            establecerCopiaEnCurso(false);
            errorImagen = mensajeError;
            actualizarVistaPreviaYEstadoImagen();
        });
        UiUtils.runDaemonTask(tarea, nombreHilo);
    }

    private void persistirObra(ArtworkDraft draft, String rutaImagen) {
        Integer id = obraExistente != null ? obraExistente.getArtworkId() : null;
        Float duracionFloat = draft.duracion() != null ? draft.duracion().floatValue() : null;
        Artwork obra = switch (draft.tipo()) {
            case FILM -> new Film(id, draft.titulo(), rutaImagen, draft.categorias(), draft.franquicias(),
                    duracionFloat, draft.dondeVer());
            case SERIE -> new Serie(id, draft.titulo(), rutaImagen, draft.categorias(), draft.franquicias(),
                    duracionFloat, draft.dondeVer(), draft.temporadas(), draft.episodios());
            case VIDEOGAME -> new Videogame(id, draft.titulo(), rutaImagen, draft.categorias(), draft.franquicias(),
                    duracionFloat, draft.plataformasJuego());
            case BOOK -> new Book(id, draft.titulo(), rutaImagen, draft.categorias(), draft.franquicias(),
                    draft.paginas(), draft.capitulos(), draft.formatos());
        };
        panelBusquedaWeb.cancelar();
        alGuardar.accept(artworkService.save(obra));
    }

    // =========================================================================
    // Utilidades internas
    // =========================================================================

    private List<PlatformBadge.Item> cargarPlataformas(boolean esJuego) {
        if (esJuego) {
            return artworkService.listGamePlatforms().stream()
                    .map(p -> new PlatformBadge.Item(p.getGameplatform(), p.getImage()))
                    .toList();
        }
        return artworkService.listWhereToSee().stream()
                .map(w -> new PlatformBadge.Item(w.getWhereToSee(), w.getImage()))
                .toList();
    }

    private Map<String, String> obtenerMapaImagenes(boolean esJuego) {
        Map<String, String> map = new LinkedHashMap<>();
        for (PlatformBadge.Item item : cargarPlataformas(esJuego)) {
            map.put(UiUtils.normalizeKey(item.name()), item.image());
        }
        return map;
    }

    private Optional<Integer> leerEnteroPositivo(TextField campo, String mensajeError) {
        String raw = campo.getText();
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        try {
            int valor = Integer.parseInt(raw.trim());
            if (valor <= 0) {
                UiUtils.showError(etiquetaError, mensajeError, campo);
                return null;
            }
            return Optional.of(valor);
        } catch (NumberFormatException ex) {
            UiUtils.showError(etiquetaError, mensajeError, campo);
            return null;
        }
    }

    private void establecerCopiaEnCurso(boolean enCurso) {
        copiaEnCurso = enCurso;
        botonGuardar.setDisable(enCurso);
        botonCancelar.setDisable(enCurso);
        botonVolver.setDisable(enCurso);
        botonBuscarWeb.setDisable(enCurso);
        botonElegirLocal.setDisable(enCurso);
        actualizarVistaPreviaYEstadoImagen();
    }

    private void cancelarSiPermitido() {
        if (!copiaEnCurso) {
            panelBusquedaWeb.cancelar();
            alVolver.run();
        }
    }

    private Window obtenerVentana() {
        return getScene() != null ? getScene().getWindow() : null;
    }
}
