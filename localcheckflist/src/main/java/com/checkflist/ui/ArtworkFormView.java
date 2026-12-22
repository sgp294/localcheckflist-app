package com.checkflist.ui;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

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
import com.checkflist.service.WebCoverResult;

import javafx.concurrent.Task;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * Vista integrada de 3 columnas verticales para dar de alta o editar una obra:
 * <ol>
 *   <li>Izquierda: vista previa de la portada, ruta guardada, acciones y
 *       buscador web integrado.</li>
 *   <li>Centro: formulario principal de datos y chips de elementos elegidos.</li>
 *   <li>Derecha: panel de 3 pestañas con selección mediante casillas, filtrado,
 *       alta y borrado con confirmación.</li>
 * </ol>
 */
public class ArtworkFormView extends HBox {

    private static final double ANCHO_PORTADA_PREVIA = 140;
    private static final double ALTO_PORTADA_PREVIA = 202;
    private static final Path CARPETA_PORTADAS = Path.of("covers");
    private static final Path CARPETA_ICONOS = Path.of("covers", "platforms");

    private final ArtworkService artworkService;
    private final CoverSearchService coverSearchService = new CoverSearchService();
    private final Artwork obraExistente;
    private final Consumer<Artwork> alGuardar;
    private final Runnable alVolver;

    // Columna 1: vista previa + botones + búsqueda web integrada
    private final StackPane contenedorPrevia = new StackPane();
    private final Label etiquetaRutaImagen = new Label("Sin imagen guardada");
    private final Button botonBuscarWeb = new Button("Buscar en internet");
    private final Button botonElegirLocal = new Button("Buscar en local");
    private final Button botonQuitarImagen = new Button("Quitar");
    private final CoverSearchPane panelBusquedaWeb;
    private final Button botonVolver = new Button("← Volver");

    // Columna 2: formulario central
    private final TypeSelector selectorTipo = new TypeSelector();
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

    private final Button botonAnadirCategoria = new Button("Añadir");
    private final TextField filtroCategorias = new TextField();
    private final VBox listaCategoriasPane = new VBox(6);

    private final Button botonAnadirFranquicia = new Button("Añadir");
    private final TextField filtroFranquicias = new TextField();
    private final VBox listaFranquiciasPane = new VBox(6);

    private final Button botonAnadirTercero = new Button("Añadir");
    private final TextField filtroTercero = new TextField();
    private final VBox listaTerceroPane = new VBox(6);
    private final Label estadoIconoTercero = new Label();

    // Estado seleccionado (sincronizado bidireccionalmente entre formulario y pestañas)
    private final Map<String, String> categoriasSeleccionadas = new LinkedHashMap<>();
    private final Map<String, String> franquiciasSeleccionadas = new LinkedHashMap<>();
    private final Map<String, String> dondeVerSeleccionados = new LinkedHashMap<>();
    private final Map<String, String> plataformasSeleccionadas = new LinkedHashMap<>();
    private final Set<BookFormat> formatosSeleccionados = EnumSet.noneOf(BookFormat.class);

    private File archivoImagenSeleccionado;
    private WebCoverResult portadaWebSeleccionada;
    private Image miniaturaWebSeleccionada;
    private String rutaImagenActual;
    private String errorImagen;
    private boolean copiaEnCurso;

    private ArtworkFormView(
            ArtworkService artworkService,
            ArtworkType defaultType,
            Artwork obraExistente,
            Consumer<Artwork> alGuardar,
            Runnable alVolver) {
        super(12);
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
        ArtworkType inicial = defaultType != null ? defaultType : ArtworkType.FILM;
        return new ArtworkFormView(artworkService, inicial, null, alGuardar, alVolver);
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

    /** Indica si actualmente hay una copia o descarga de imagen en curso. */
    public boolean estaCopiando() {
        return copiaEnCurso;
    }

    /** Indica si el panel integrado de búsqueda web está visible. */
    public boolean estaBusquedaWebAbierta() {
        return panelBusquedaWeb.estaAbierto();
    }

    /** Cierra el panel integrado de búsqueda web. */
    public void cerrarBusquedaWeb() {
        panelBusquedaWeb.cerrar();
    }

    private void construirEstructura(ArtworkType defaultType, boolean editando) {
        VBox columnaIzquierda = construirColumnaIzquierda();
        ScrollPane columnaCentro = construirColumnaCentro(defaultType, editando);
        VBox columnaDerecha = construirColumnaDerecha();

        if (editando) {
            cargarDatosExistentes();
        }
        actualizarVistaPorTipo(selectorTipo.getType());
        actualizarVistaPreviaYEstadoImagen();
        refrescarTodo();

        getChildren().setAll(columnaIzquierda, columnaCentro, columnaDerecha);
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

        HBox marcoPrevia = new HBox(contenedorPrevia);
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
                panelBusquedaWeb.abrir(selectorTipo.getType(), campoTitulo.getText());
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
        botonVolver.setOnAction(evento -> {
            if (!copiaEnCurso) {
                panelBusquedaWeb.cancelar();
                alVolver.run();
            }
        });

        VBox columna = new VBox(10, tarjetaImagen, panelBusquedaWeb, botonVolver);
        columna.setMinWidth(230);
        columna.setPrefWidth(285);
        columna.setMaxWidth(310);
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
        selectorTipo.setType(defaultType);
        selectorTipo.setDisable(editando);
        selectorTipo.setOnChange(() -> {
            ocultarError();
            ArtworkType nuevoTipo = selectorTipo.getType();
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
                "Categorías", chipsCategorias, () -> abrirPestana(tabCategorias, filtroCategorias));
        VBox seccionFranquicias = construirBloqueSeleccion(
                "Franquicias", chipsFranquicias, () -> abrirPestana(tabFranquicias, filtroFranquicias));
        VBox seccionTercero = construirBloqueSeleccion(
                etiquetaBloqueTercero, chipsTercero, () -> abrirPestana(tabTercero,
                        selectorTipo.getType() == ArtworkType.BOOK ? null : filtroTercero));

        etiquetaError.getStyleClass().add("mensaje-error");
        etiquetaError.setWrapText(true);
        ocultarError();

        botonCancelar.setOnAction(evento -> {
            if (!copiaEnCurso) {
                panelBusquedaWeb.cancelar();
                alVolver.run();
            }
        });

        botonGuardar.getStyleClass().add("boton-principal");
        botonGuardar.setOnAction(evento -> guardar());

        HBox filaAcciones = new HBox(10, botonCancelar, botonGuardar);
        filaAcciones.setAlignment(Pos.CENTER_RIGHT);

        VBox panelFormulario = new VBox(12,
                crearGrupoCampo("Tipo", selectorTipo, selectorTipo.getFocusControl()),
                crearGrupoCampo("Título", campoTitulo, campoTitulo),
                crearGrupoCampo("Imagen (opcional)", etiquetaEstadoImagen, botonBuscarWeb),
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

        ScrollPane scroll = new ScrollPane(contenido);
        scroll.setFitToWidth(true);
        scroll.setFitToHeight(true);
        scroll.setFocusTraversable(false);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.getStyleClass().add("zona-desplazamiento");
        scroll.setMinWidth(290);
        HBox.setHgrow(scroll, Priority.ALWAYS);
        return scroll;
    }

    private VBox construirBloqueSeleccion(String texto, FlowPane chips, Runnable accionAnadir) {
        Label etiqueta = new Label(texto);
        etiqueta.getStyleClass().add("etiqueta-campo");
        return construirBloqueSeleccion(etiqueta, chips, accionAnadir);
    }

    private VBox construirBloqueSeleccion(Label etiqueta, FlowPane chips, Runnable accionAnadir) {
        etiqueta.getStyleClass().add("etiqueta-campo");

        Region espaciador = new Region();
        HBox.setHgrow(espaciador, Priority.ALWAYS);

        Button botonAnadir = new Button("Añadir");
        botonAnadir.getStyleClass().add("boton-anadir-seccion");
        botonAnadir.setMinWidth(Region.USE_PREF_SIZE);
        botonAnadir.setOnAction(evento -> accionAnadir.run());

        HBox cabecera = new HBox(8, etiqueta, espaciador, botonAnadir);
        cabecera.setAlignment(Pos.CENTER_LEFT);

        chips.setAlignment(Pos.CENTER_LEFT);
        return new VBox(6, cabecera, chips);
    }

    // =========================================================================
    // Columna 3: Panel de 3 pestañas (Categorías, Franquicias, Dónde ver/Plataformas/Formatos)
    // =========================================================================

    private VBox construirColumnaDerecha() {
        tabCategorias.setClosable(false);
        tabCategorias.setContent(construirContenidoTabTexto(
                botonAnadirCategoria,
                filtroCategorias,
                "Filtrar o nueva categoría",
                listaCategoriasPane,
                this::anadirNuevaCategoria));

        tabFranquicias.setClosable(false);
        tabFranquicias.setContent(construirContenidoTabTexto(
                botonAnadirFranquicia,
                filtroFranquicias,
                "Filtrar o nueva franquicia",
                listaFranquiciasPane,
                this::anadirNuevaFranquicia));

        tabTercero.setClosable(false);
        tabTercero.setContent(construirContenidoTabTercero());

        pestanasLateral.getStyleClass().add("pestanas-panel-lateral");
        pestanasLateral.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        pestanasLateral.getTabs().setAll(tabCategorias, tabFranquicias, tabTercero);
        VBox.setVgrow(pestanasLateral, Priority.ALWAYS);

        VBox columna = new VBox(pestanasLateral);
        columna.getStyleClass().add("panel-derecho-obra");
        columna.setMinWidth(235);
        columna.setPrefWidth(295);
        columna.setMaxWidth(320);
        columna.setMinHeight(0);
        return columna;
    }

    private VBox construirContenidoTabTexto(
            Button botonAnadir,
            TextField campoFiltro,
            String prompt,
            VBox listaPane,
            Runnable accionAnadir) {
        botonAnadir.getStyleClass().add("boton-principal");
        botonAnadir.setMaxWidth(Double.MAX_VALUE);
        botonAnadir.setOnAction(evento -> accionAnadir.run());

        campoFiltro.setPromptText(prompt);
        campoFiltro.setAccessibleText(prompt);
        campoFiltro.textProperty().addListener((obs, anterior, nuevo) -> refrescarListasLaterales());
        campoFiltro.setOnAction(evento -> accionAnadir.run());

        ScrollPane scroll = crearScrollLista(listaPane);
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
        estadoIconoTercero.setVisible(false);
        estadoIconoTercero.setManaged(false);

        ScrollPane scroll = crearScrollLista(listaTerceroPane);
        VBox contenido = new VBox(8, botonAnadirTercero, filtroTercero, estadoIconoTercero, scroll);
        contenido.getStyleClass().add("contenido-tab-lateral");
        contenido.setMinHeight(0);
        return contenido;
    }

    private ScrollPane crearScrollLista(VBox lista) {
        ScrollPane scroll = new ScrollPane(lista);
        scroll.setFitToWidth(true);
        scroll.setFocusTraversable(false);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.getStyleClass().add("zona-desplazamiento");
        scroll.setMinHeight(0);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        return scroll;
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

        if (obraExistente.getCategories() != null) {
            for (Category c : obraExistente.getCategories()) {
                if (c != null && c.getCategory() != null && !c.getCategory().isBlank()) {
                    categoriasSeleccionadas.put(normalizar(c.getCategory()), c.getCategory().trim());
                }
            }
        }
        if (obraExistente.getFranchises() != null) {
            for (Franchise f : obraExistente.getFranchises()) {
                if (f != null && f.getFranchise() != null && !f.getFranchise().isBlank()) {
                    franquiciasSeleccionadas.put(normalizar(f.getFranchise()), f.getFranchise().trim());
                }
            }
        }

        switch (obraExistente) {
            case Film film -> {
                if (film.getDuration() != null && film.getDuration() > 0) {
                    campoDuracion.setText(String.valueOf(Math.round(film.getDuration())));
                }
                if (film.getWhereToSee() != null) {
                    for (WhereToSee w : film.getWhereToSee()) {
                        if (w != null && w.getWhereToSee() != null && !w.getWhereToSee().isBlank()) {
                            dondeVerSeleccionados.put(normalizar(w.getWhereToSee()), w.getWhereToSee().trim());
                        }
                    }
                }
            }
            case Serie serie -> {
                if (serie.getDuration() != null && serie.getDuration() > 0) {
                    campoDuracion.setText(String.valueOf(Math.round(serie.getDuration())));
                }
                if (serie.getNumSeason() != null) {
                    campoTemporadas.setText(String.valueOf(serie.getNumSeason()));
                }
                if (serie.getNumEpisodes() != null) {
                    campoEpisodios.setText(String.valueOf(serie.getNumEpisodes()));
                }
                if (serie.getWhereToSee() != null) {
                    for (WhereToSee w : serie.getWhereToSee()) {
                        if (w != null && w.getWhereToSee() != null && !w.getWhereToSee().isBlank()) {
                            dondeVerSeleccionados.put(normalizar(w.getWhereToSee()), w.getWhereToSee().trim());
                        }
                    }
                }
            }
            case Videogame game -> {
                if (game.getDuration() != null && game.getDuration() > 0) {
                    campoDuracion.setText(String.valueOf(Math.round(game.getDuration())));
                }
                if (game.getPlatform() != null) {
                    for (GamePlatform p : game.getPlatform()) {
                        if (p != null && p.getGameplatform() != null && !p.getGameplatform().isBlank()) {
                            plataformasSeleccionadas.put(normalizar(p.getGameplatform()), p.getGameplatform().trim());
                        }
                    }
                }
            }
            case Book book -> {
                if (book.getNumPages() != null) {
                    campoPaginas.setText(String.valueOf(book.getNumPages()));
                }
                if (book.getNumChapters() != null) {
                    campoCapitulos.setText(String.valueOf(book.getNumChapters()));
                }
                if (book.getFormats() != null) {
                    formatosSeleccionados.addAll(book.getFormats());
                }
            }
            default -> {
            }
        }
    }

    private void actualizarVistaPorTipo(ArtworkType tipo) {
        bloqueEspecifico.getChildren().clear();
        boolean esLibro = tipo == ArtworkType.BOOK;

        switch (tipo) {
            case FILM -> {
                bloqueEspecifico.getChildren().add(
                        crearGrupoCampo("Duración (minutos)", campoDuracion, campoDuracion));
                etiquetaBloqueTercero.setText("Dónde ver");
                tabTercero.setText("Dónde ver");
                filtroTercero.setPromptText("Filtrar o añadir servicio");
            }
            case SERIE -> {
                VBox grupoTemp = crearGrupoCampo("Temporadas", campoTemporadas, campoTemporadas);
                VBox grupoEp = crearGrupoCampo("Episodios", campoEpisodios, campoEpisodios);
                HBox.setHgrow(grupoTemp, Priority.ALWAYS);
                HBox.setHgrow(grupoEp, Priority.ALWAYS);
                bloqueEspecifico.getChildren().addAll(
                        crearGrupoCampo("Duración (minutos)", campoDuracion, campoDuracion),
                        new HBox(12, grupoTemp, grupoEp));
                etiquetaBloqueTercero.setText("Dónde ver");
                tabTercero.setText("Dónde ver");
                filtroTercero.setPromptText("Filtrar o añadir servicio");
            }
            case VIDEOGAME -> {
                bloqueEspecifico.getChildren().add(
                        crearGrupoCampo("Duración (minutos)", campoDuracion, campoDuracion));
                etiquetaBloqueTercero.setText("Jugado en");
                tabTercero.setText("Plataformas");
                filtroTercero.setPromptText("Filtrar o añadir consola");
            }
            case BOOK -> {
                VBox grupoPag = crearGrupoCampo("Páginas", campoPaginas, campoPaginas);
                VBox grupoCap = crearGrupoCampo("Capítulos", campoCapitulos, campoCapitulos);
                HBox.setHgrow(grupoPag, Priority.ALWAYS);
                HBox.setHgrow(grupoCap, Priority.ALWAYS);
                bloqueEspecifico.getChildren().add(new HBox(12, grupoPag, grupoCap));
                etiquetaBloqueTercero.setText("Formatos");
                tabTercero.setText("Formatos");
            }
        }

        // En formato de libro no se muestran ni el botón Añadir ni el campo de búsqueda.
        botonAnadirTercero.setVisible(!esLibro);
        botonAnadirTercero.setManaged(!esLibro);
        filtroTercero.setVisible(!esLibro);
        filtroTercero.setManaged(!esLibro);
    }

    // =========================================================================
    // Sincronización de listas laterales y chips del formulario
    // =========================================================================

    private void refrescarTodo() {
        refrescarChips();
        refrescarListasLaterales();
    }

    private void refrescarChips() {
        refrescarChipsTexto(chipsCategorias, categoriasSeleccionadas, this::quitarCategoriaSeleccionada);
        refrescarChipsTexto(chipsFranquicias, franquiciasSeleccionadas, this::quitarFranquiciaSeleccionada);
        refrescarChipsTercero();
    }

    private void refrescarChipsTexto(FlowPane contenedor, Map<String, String> seleccion, Consumer<String> alQuitar) {
        contenedor.getChildren().clear();
        if (seleccion.isEmpty()) {
            Label vacio = new Label("Ninguna seleccionada");
            vacio.getStyleClass().add("tarjeta-fecha");
            contenedor.getChildren().add(vacio);
            return;
        }
        for (Map.Entry<String, String> entry : seleccion.entrySet()) {
            String key = entry.getKey();
            String nombre = entry.getValue();
            Button chip = new Button(nombre + "  ×");
            chip.getStyleClass().add("chip-seleccionado");
            chip.setAccessibleText("Quitar " + nombre);
            chip.setOnAction(evento -> alQuitar.accept(key));
            contenedor.getChildren().add(chip);
        }
    }

    private void refrescarChipsTercero() {
        chipsTercero.getChildren().clear();
        ArtworkType tipo = selectorTipo.getType();
        if (tipo == ArtworkType.BOOK) {
            if (formatosSeleccionados.isEmpty()) {
                Label vacio = new Label("Ninguno seleccionado");
                vacio.getStyleClass().add("tarjeta-fecha");
                chipsTercero.getChildren().add(vacio);
                return;
            }
            for (BookFormat format : BookFormat.values()) {
                if (!formatosSeleccionados.contains(format)) {
                    continue;
                }
                HBox contenido = new HBox(6,
                        PlatformBadge.createBookFormatIcon(format, 18),
                        new Label(Formats.formatBookFormat(format)),
                        new Label("×"));
                contenido.setAlignment(Pos.CENTER_LEFT);
                Button chip = new Button();
                chip.setGraphic(contenido);
                chip.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
                chip.getStyleClass().addAll("chip-seleccionado", "chip-plataforma-seleccionado");
                chip.setAccessibleText("Quitar " + Formats.formatBookFormat(format));
                chip.setOnAction(evento -> {
                    formatosSeleccionados.remove(format);
                    refrescarChipsTercero();
                    refrescarListaTercera();
                });
                chipsTercero.getChildren().add(chip);
            }
            return;
        }

        boolean esJuego = tipo == ArtworkType.VIDEOGAME;
        Map<String, String> seleccion = esJuego ? plataformasSeleccionadas : dondeVerSeleccionados;
        if (seleccion.isEmpty()) {
            Label vacio = new Label("Ninguna seleccionada");
            vacio.getStyleClass().add("tarjeta-fecha");
            chipsTercero.getChildren().add(vacio);
            return;
        }
        Map<String, String> imagenes = obtenerMapaImagenes(esJuego);
        for (Map.Entry<String, String> entry : seleccion.entrySet()) {
            String key = entry.getKey();
            String nombre = entry.getValue();
            HBox contenido = new HBox(6,
                    PlatformBadge.createIcon(nombre, imagenes.get(key), 18),
                    new Label(nombre),
                    new Label("×"));
            contenido.setAlignment(Pos.CENTER_LEFT);
            Button chip = new Button();
            chip.setGraphic(contenido);
            chip.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            chip.getStyleClass().addAll("chip-seleccionado", "chip-plataforma-seleccionado");
            chip.setAccessibleText("Quitar " + nombre);
            chip.setOnAction(evento -> {
                seleccion.remove(key);
                refrescarChipsTercero();
                refrescarListaTercera();
            });
            chipsTercero.getChildren().add(chip);
        }
    }

    private void refrescarListasLaterales() {
        refrescarListaTexto(
                listaCategoriasPane,
                artworkService.listAllCategories(),
                filtroCategorias.getText(),
                categoriasSeleccionadas,
                "categoría",
                this::confirmarYEliminarCategoria);
        refrescarListaTexto(
                listaFranquiciasPane,
                artworkService.listAllFranchises(),
                filtroFranquicias.getText(),
                franquiciasSeleccionadas,
                "franquicia",
                this::confirmarYEliminarFranquicia);
        refrescarListaTercera();
    }

    private void refrescarListaTexto(
            VBox destino,
            List<String> todas,
            String textoFiltro,
            Map<String, String> seleccion,
            String nombreTipo,
            Consumer<String> alEliminar) {
        String filtro = normalizar(textoFiltro);
        List<String> filtradas = todas.stream()
                .filter(n -> filtro.isEmpty() || normalizar(n).contains(filtro))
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
            String key = normalizar(nombre);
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
        ArtworkType tipo = selectorTipo.getType();
        if (tipo == ArtworkType.BOOK) {
            for (BookFormat format : BookFormat.values()) {
                CheckBox casilla = new CheckBox();
                casilla.setSelected(formatosSeleccionados.contains(format));
                String nombreFormato = Formats.formatBookFormat(format);
                casilla.setAccessibleText("Seleccionar formato " + nombreFormato);
                casilla.selectedProperty().addListener((obs, anterior, marcado) -> {
                    if (Boolean.TRUE.equals(marcado)) {
                        formatosSeleccionados.add(format);
                    } else {
                        formatosSeleccionados.remove(format);
                    }
                    refrescarChipsTercero();
                });

                StackPane icono = PlatformBadge.createBookFormatIcon(format, 22);
                Label etiqueta = new Label(nombreFormato);
                etiqueta.setMaxWidth(Double.MAX_VALUE);
                etiqueta.setOnMouseClicked(evento -> casilla.setSelected(!casilla.isSelected()));
                HBox.setHgrow(etiqueta, Priority.ALWAYS);

                HBox fila = new HBox(8, casilla, icono, etiqueta);
                fila.setAlignment(Pos.CENTER_LEFT);
                fila.getStyleClass().add("fila-checklist-item");
                listaTerceroPane.getChildren().add(fila);
            }
            return;
        }

        boolean esJuego = tipo == ArtworkType.VIDEOGAME;
        String filtro = normalizar(filtroTercero.getText());
        Map<String, String> seleccion = esJuego ? plataformasSeleccionadas : dondeVerSeleccionados;
        List<PlatformBadge.Item> items = esJuego ? cargarPlataformasJuego() : cargarDondeVer();
        List<PlatformBadge.Item> filtrados = items.stream()
                .filter(i -> filtro.isEmpty() || normalizar(i.name()).contains(filtro))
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
            String key = normalizar(item.name());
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

            Button botonIcono = new Button();
            botonIcono.setGraphic(PlatformBadge.createIcon(item.name(), item.image(), 22));
            botonIcono.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            botonIcono.getStyleClass().add("boton-icono-plataforma");
            botonIcono.setTooltip(new Tooltip("Cambiar imagen de " + item.name()));
            botonIcono.setAccessibleText("Cambiar imagen de " + item.name());
            botonIcono.setOnAction(evento -> abrirDialogoIconoPlataforma(item, esJuego));

            Label etiqueta = new Label(item.name());
            etiqueta.setTextOverrun(OverrunStyle.ELLIPSIS);
            etiqueta.setMinWidth(0);
            etiqueta.setMaxWidth(Double.MAX_VALUE);
            etiqueta.setOnMouseClicked(evento -> casilla.setSelected(!casilla.isSelected()));
            HBox.setHgrow(etiqueta, Priority.ALWAYS);

            Button botonEliminar = new Button("Eliminar");
            botonEliminar.getStyleClass().addAll("boton-peligro", "boton-item-editar");
            botonEliminar.setMinWidth(Region.USE_PREF_SIZE);
            botonEliminar.setAccessibleText("Eliminar " + item.name());
            botonEliminar.setOnAction(evento -> confirmarYEliminarPlataforma(item.name(), esJuego));

            HBox fila = new HBox(8, casilla, botonIcono, etiqueta, botonEliminar);
            fila.setAlignment(Pos.CENTER_LEFT);
            fila.getStyleClass().add("fila-checklist-item");
            listaTerceroPane.getChildren().add(fila);
        }
    }

    // =========================================================================
    // Acciones de alta y borrado con confirmación
    // =========================================================================

    private void anadirNuevaCategoria() {
        String raw = filtroCategorias.getText();
        if (raw == null || raw.isBlank()) {
            filtroCategorias.requestFocus();
            return;
        }
        Category creada = artworkService.addCategory(raw.trim());
        categoriasSeleccionadas.put(normalizar(creada.getCategory()), creada.getCategory());
        filtroCategorias.clear();
        refrescarTodo();
    }

    private void anadirNuevaFranquicia() {
        String raw = filtroFranquicias.getText();
        if (raw == null || raw.isBlank()) {
            filtroFranquicias.requestFocus();
            return;
        }
        Franchise creada = artworkService.addFranchise(raw.trim());
        franquiciasSeleccionadas.put(normalizar(creada.getFranchise()), creada.getFranchise());
        filtroFranquicias.clear();
        refrescarTodo();
    }

    private void anadirNuevaPlataforma() {
        String raw = filtroTercero.getText();
        if (raw == null || raw.isBlank()) {
            filtroTercero.requestFocus();
            return;
        }
        String limpio = raw.trim();
        if (selectorTipo.getType() == ArtworkType.VIDEOGAME) {
            GamePlatform creada = artworkService.saveGamePlatform(limpio, findPlatformImage(limpio, true));
            plataformasSeleccionadas.put(normalizar(creada.getGameplatform()), creada.getGameplatform());
        } else {
            WhereToSee creada = artworkService.saveWhereToSee(limpio, findPlatformImage(limpio, false));
            dondeVerSeleccionados.put(normalizar(creada.getWhereToSee()), creada.getWhereToSee());
        }
        filtroTercero.clear();
        refrescarChipsTercero();
        refrescarListaTercera();
    }

    private void quitarCategoriaSeleccionada(String key) {
        categoriasSeleccionadas.remove(key);
        refrescarChips();
        refrescarListasLaterales();
    }

    private void quitarFranquiciaSeleccionada(String key) {
        franquiciasSeleccionadas.remove(key);
        refrescarChips();
        refrescarListasLaterales();
    }

    private void confirmarYEliminarCategoria(String nombre) {
        boolean confirmar = ConfirmDialog.show(
                obtenerVentana(),
                "¿Eliminar categoría?",
                "Se eliminará «" + nombre + "» del catálogo y se quitará de todas las obras que la tengan.",
                "Cancelar",
                "Eliminar",
                true);
        if (confirmar) {
            artworkService.deleteCategory(nombre);
            categoriasSeleccionadas.remove(normalizar(nombre));
            refrescarTodo();
        }
    }

    private void confirmarYEliminarFranquicia(String nombre) {
        boolean confirmar = ConfirmDialog.show(
                obtenerVentana(),
                "¿Eliminar franquicia?",
                "Se eliminará «" + nombre + "» del catálogo y se quitará de todas las obras que la tengan.",
                "Cancelar",
                "Eliminar",
                true);
        if (confirmar) {
            artworkService.deleteFranchise(nombre);
            franquiciasSeleccionadas.remove(normalizar(nombre));
            refrescarTodo();
        }
    }

    private void confirmarYEliminarPlataforma(String nombre, boolean esJuego) {
        boolean confirmar = ConfirmDialog.show(
                obtenerVentana(),
                "¿Eliminar plataforma?",
                "Se eliminará «" + nombre + "» del catálogo y su imagen local si no se usa en ningún otro sitio.",
                "Cancelar",
                "Eliminar",
                true);
        if (confirmar) {
            if (esJuego) {
                artworkService.deleteGamePlatform(nombre);
                plataformasSeleccionadas.remove(normalizar(nombre));
            } else {
                artworkService.deleteWhereToSee(nombre);
                dondeVerSeleccionados.remove(normalizar(nombre));
            }
            refrescarChipsTercero();
            refrescarListaTercera();
        }
    }

    private void abrirDialogoIconoPlataforma(PlatformBadge.Item item, boolean esJuego) {
        Stage dialogo = new Stage();
        dialogo.initModality(Modality.APPLICATION_MODAL);
        Window owner = obtenerVentana();
        if (owner != null) {
            dialogo.initOwner(owner);
        }
        dialogo.setTitle("Imagen de " + item.name());
        dialogo.setResizable(false);

        Label titulo = new Label("Icono de " + item.name());
        titulo.getStyleClass().add("subtitulo-seccion");

        TextField campoUrl = new TextField();
        campoUrl.setPromptText("https://ejemplo.com/logo.png");
        campoUrl.setAccessibleText("URL directa del icono");

        Label error = new Label();
        error.getStyleClass().add("mensaje-error");
        error.setWrapText(true);
        error.setVisible(false);
        error.setManaged(false);

        Button botonArchivo = new Button("Buscar en local");
        Button botonUrl = new Button("Descargar URL");
        botonUrl.getStyleClass().add("boton-principal");
        Button botonQuitar = new Button("Quitar imagen");
        botonQuitar.getStyleClass().add("boton-peligro");
        botonQuitar.setDisable(item.image() == null || item.image().isBlank());
        Button botonCerrar = new Button("Cerrar");
        botonCerrar.setCancelButton(true);
        botonCerrar.setOnAction(evento -> dialogo.close());

        botonArchivo.setOnAction(evento -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Elegir imagen para " + item.name());
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                    "Imágenes (*.png, *.jpg, *.jpeg, *.gif, *.webp)",
                    "*.png", "*.jpg", "*.jpeg", "*.gif", "*.webp"));
            File file = chooser.showOpenDialog(dialogo);
            if (file == null) {
                return;
            }
            dialogo.close();
            copiarIconoPlataforma(item.name(), file, esJuego);
        });

        botonUrl.setOnAction(evento -> {
            String raw = campoUrl.getText();
            String limpia = raw == null ? "" : raw.trim();
            if (!(limpia.startsWith("http://") || limpia.startsWith("https://"))) {
                error.setText("Introduce una URL válida que empiece por http:// o https://.");
                error.setVisible(true);
                error.setManaged(true);
                campoUrl.requestFocus();
                return;
            }
            dialogo.close();
            descargarIconoPlataforma(item.name(), limpia, esJuego);
        });

        botonQuitar.setOnAction(evento -> {
            guardarIconoPlataforma(item.name(), null, esJuego);
            dialogo.close();
        });

        HBox filaBotones = new HBox(8, botonArchivo, botonQuitar, botonCerrar);
        filaBotones.setAlignment(Pos.CENTER_RIGHT);

        HBox filaUrl = new HBox(8, campoUrl, botonUrl);
        HBox.setHgrow(campoUrl, Priority.ALWAYS);

        VBox contenedor = new VBox(12, titulo, filaUrl, error, filaBotones);
        contenedor.getStyleClass().add("modal-contenedor");

        Scene scene = new Scene(contenedor, 440, 175);
        ThemeManager.apply(scene, dialogo);
        dialogo.setScene(scene);
        dialogo.showAndWait();
    }

    private void copiarIconoPlataforma(String nombre, File origen, boolean esJuego) {
        mostrarEstadoIcono("Copiando imagen de «" + nombre + "»…", false);
        Task<String> tarea = new Task<>() {
            @Override
            protected String call() throws IOException {
                Files.createDirectories(CARPETA_ICONOS);
                Path destino = CARPETA_ICONOS.resolve(construirNombreDestino(origen.getName()));
                Files.copy(origen.toPath(), destino, StandardCopyOption.REPLACE_EXISTING);
                return destino.toString();
            }
        };
        tarea.setOnSucceeded(evento -> {
            guardarIconoPlataforma(nombre, tarea.getValue(), esJuego);
            ocultarEstadoIcono();
        });
        tarea.setOnFailed(evento -> mostrarEstadoIcono("No se pudo copiar la imagen de la plataforma.", true));
        lanzarHilo(tarea, "copia-icono-plataforma");
    }

    private void descargarIconoPlataforma(String nombre, String url, boolean esJuego) {
        mostrarEstadoIcono("Descargando imagen de «" + nombre + "»…", false);
        Task<String> tarea = new Task<>() {
            @Override
            protected String call() throws Exception {
                return coverSearchService.downloadToFolder(url, null, nombre, CARPETA_ICONOS);
            }
        };
        tarea.setOnSucceeded(evento -> {
            guardarIconoPlataforma(nombre, tarea.getValue(), esJuego);
            ocultarEstadoIcono();
        });
        tarea.setOnFailed(evento -> mostrarEstadoIcono("No se pudo descargar el icono desde esa URL.", true));
        lanzarHilo(tarea, "descarga-icono-plataforma");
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

    private void ocultarEstadoIcono() {
        estadoIconoTercero.setText("");
        estadoIconoTercero.setVisible(false);
        estadoIconoTercero.setManaged(false);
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
        FileChooser selector = new FileChooser();
        selector.setTitle("Elegir imagen de portada");
        selector.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                "Imágenes (*.png, *.jpg, *.jpeg, *.gif, *.webp)",
                "*.png", "*.jpg", "*.jpeg", "*.gif", "*.webp"));
        File seleccionado = selector.showOpenDialog(obtenerVentana());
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
            try {
                Image cargada = new Image(archivoImagenSeleccionado.toURI().toString(), false);
                if (!cargada.isError() && cargada.getWidth() > 0) {
                    imagen = cargada;
                } else {
                    errorImagen = "El archivo seleccionado no es una imagen válida.";
                }
            } catch (IllegalArgumentException ex) {
                errorImagen = "No se pudo leer el archivo seleccionado.";
            }
        } else if (portadaWebSeleccionada != null) {
            hayImagen = true;
            textoRuta = "Pendiente de guardar en covers/ (" + portadaWebSeleccionada.source() + ")";
            imagen = miniaturaWebSeleccionada;
        } else if (rutaImagenActual != null && !rutaImagenActual.isBlank()) {
            hayImagen = true;
            textoRuta = rutaImagenActual;
            try {
                String trimmed = rutaImagenActual.trim();
                String uri;
                if (trimmed.startsWith("http:") || trimmed.startsWith("https:") || trimmed.startsWith("file:")) {
                    uri = trimmed;
                } else {
                    Path path = Path.of(trimmed);
                    textoRuta = path.toAbsolutePath().normalize().toString();
                    uri = Files.isRegularFile(path) ? path.toUri().toString() : null;
                }
                if (uri != null) {
                    Image cargada = new Image(uri, false);
                    if (!cargada.isError() && cargada.getWidth() > 0) {
                        imagen = cargada;
                    }
                }
            } catch (RuntimeException ex) {
                errorImagen = "No se pudo cargar la imagen guardada.";
            }
        }

        if (imagen != null) {
            ImageView vista = new ImageView(imagen);
            vista.setFitWidth(ANCHO_PORTADA_PREVIA);
            vista.setFitHeight(ALTO_PORTADA_PREVIA);
            vista.setPreserveRatio(true);
            vista.setSmooth(true);
            contenedorPrevia.getChildren().setAll(vista);
        } else {
            Label vacia = new Label(hayImagen ? "Sin vista previa" : "Sin imagen");
            vacia.getStyleClass().add("texto-atenuado");
            contenedorPrevia.getChildren().setAll(vacia);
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
        ocultarError();
        String titulo = campoTitulo.getText();
        if (titulo == null || titulo.isBlank()) {
            mostrarError("El título es obligatorio.", campoTitulo);
            return;
        }

        ArtworkType tipo = selectorTipo.getType();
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
                if (d == null) {
                    return;
                }
                Optional<Integer> t = leerEnteroPositivo(campoTemporadas,
                        "El número de temporadas debe ser un número entero positivo.");
                if (t == null) {
                    return;
                }
                Optional<Integer> e = leerEnteroPositivo(campoEpisodios,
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
                if (p == null) {
                    return;
                }
                Optional<Integer> c = leerEnteroPositivo(campoCapitulos,
                        "El número de capítulos debe ser un número entero positivo.");
                if (c == null) {
                    return;
                }
                paginas = p.orElse(null);
                capitulos = c.orElse(null);
            }
        }

        List<Category> categorias = artworkService.resolveCategories(new ArrayList<>(categoriasSeleccionadas.values()));
        List<Franchise> franquicias = artworkService.resolveFranchises(new ArrayList<>(franquiciasSeleccionadas.values()));
        List<WhereToSee> dondeVer = (tipo == ArtworkType.FILM || tipo == ArtworkType.SERIE)
                ? artworkService.resolveWhereToSee(new ArrayList<>(dondeVerSeleccionados.values()))
                : List.of();
        List<GamePlatform> plataformasJuego = tipo == ArtworkType.VIDEOGAME
                ? artworkService.resolveGamePlatforms(new ArrayList<>(plataformasSeleccionadas.values()))
                : List.of();
        List<BookFormat> formatos = tipo == ArtworkType.BOOK
                ? new ArrayList<>(formatosSeleccionados)
                : List.of();
        String tituloLimpio = titulo.trim();

        Integer duracionFinal = duracion;
        Integer temporadasFinal = temporadas;
        Integer episodiosFinal = episodios;
        Integer paginasFinal = paginas;
        Integer capitulosFinal = capitulos;

        if (archivoImagenSeleccionado != null) {
            copiarImagenYGuardar(archivoImagenSeleccionado, tipo, tituloLimpio, categorias, franquicias,
                    duracionFinal, temporadasFinal, episodiosFinal, paginasFinal, capitulosFinal,
                    formatos, dondeVer, plataformasJuego);
        } else if (portadaWebSeleccionada != null) {
            descargarImagenYGuardar(portadaWebSeleccionada, tipo, tituloLimpio, categorias, franquicias,
                    duracionFinal, temporadasFinal, episodiosFinal, paginasFinal, capitulosFinal,
                    formatos, dondeVer, plataformasJuego);
        } else {
            persistirObra(tipo, tituloLimpio, rutaImagenActual, categorias, franquicias,
                    duracionFinal, temporadasFinal, episodiosFinal, paginasFinal, capitulosFinal,
                    formatos, dondeVer, plataformasJuego);
        }
    }

    private void copiarImagenYGuardar(
            File origen,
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
        establecerCopiaEnCurso(true);
        Task<String> tareaCopia = new Task<>() {
            @Override
            protected String call() throws IOException {
                Files.createDirectories(CARPETA_PORTADAS);
                Path destino = CARPETA_PORTADAS.resolve(construirNombreDestino(origen.getName()));
                Files.copy(origen.toPath(), destino, StandardCopyOption.REPLACE_EXISTING);
                return destino.toString();
            }
        };
        tareaCopia.setOnSucceeded(evento -> {
            establecerCopiaEnCurso(false);
            errorImagen = null;
            persistirObra(tipo, titulo, tareaCopia.getValue(), categorias, franquicias,
                    duracion, temporadas, episodios, paginas, capitulos,
                    formatos, dondeVer, plataformasJuego);
        });
        tareaCopia.setOnFailed(evento -> {
            establecerCopiaEnCurso(false);
            errorImagen = "No se pudo copiar la imagen seleccionada.";
            actualizarVistaPreviaYEstadoImagen();
        });
        lanzarHilo(tareaCopia, "copia-portada");
    }

    private void descargarImagenYGuardar(
            WebCoverResult portadaWeb,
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
        establecerCopiaEnCurso(true);
        Task<String> tareaDescarga = new Task<>() {
            @Override
            protected String call() throws Exception {
                return coverSearchService.downloadToCovers(
                        portadaWeb.fullUrl(),
                        portadaWeb.fallbackUrl(),
                        titulo);
            }
        };
        tareaDescarga.setOnSucceeded(evento -> {
            establecerCopiaEnCurso(false);
            errorImagen = null;
            persistirObra(tipo, titulo, tareaDescarga.getValue(), categorias, franquicias,
                    duracion, temporadas, episodios, paginas, capitulos,
                    formatos, dondeVer, plataformasJuego);
        });
        tareaDescarga.setOnFailed(evento -> {
            establecerCopiaEnCurso(false);
            errorImagen = "No se pudo descargar la portada de internet.";
            actualizarVistaPreviaYEstadoImagen();
        });
        lanzarHilo(tareaDescarga, "descarga-portada");
    }

    private void persistirObra(
            ArtworkType tipo,
            String titulo,
            String rutaImagen,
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
        Integer id = obraExistente != null ? obraExistente.getArtworkId() : null;
        Float duracionFloat = duracion != null ? duracion.floatValue() : null;

        Artwork obra = switch (tipo) {
            case FILM -> new Film(id, titulo, rutaImagen, categorias, franquicias, duracionFloat, dondeVer);
            case SERIE -> new Serie(id, titulo, rutaImagen, categorias, franquicias,
                    duracionFloat, dondeVer, temporadas, episodios);
            case VIDEOGAME -> new Videogame(id, titulo, rutaImagen, categorias, franquicias,
                    duracionFloat, plataformasJuego);
            case BOOK -> new Book(id, titulo, rutaImagen, categorias, franquicias, paginas, capitulos, formatos);
        };

        panelBusquedaWeb.cancelar();
        Artwork guardada = artworkService.save(obra);
        alGuardar.accept(guardada);
    }

    // =========================================================================
    // Utilidades
    // =========================================================================

    private List<PlatformBadge.Item> cargarDondeVer() {
        return artworkService.listWhereToSee().stream()
                .map(w -> new PlatformBadge.Item(w.getWhereToSee(), w.getImage()))
                .toList();
    }

    private List<PlatformBadge.Item> cargarPlataformasJuego() {
        return artworkService.listGamePlatforms().stream()
                .map(p -> new PlatformBadge.Item(p.getGameplatform(), p.getImage()))
                .toList();
    }

    private Map<String, String> obtenerMapaImagenes(boolean esJuego) {
        Map<String, String> map = new LinkedHashMap<>();
        List<PlatformBadge.Item> items = esJuego ? cargarPlataformasJuego() : cargarDondeVer();
        for (PlatformBadge.Item item : items) {
            map.put(normalizar(item.name()), item.image());
        }
        return map;
    }

    private String findPlatformImage(String name, boolean esJuego) {
        String key = normalizar(name);
        List<PlatformBadge.Item> items = esJuego ? cargarPlataformasJuego() : cargarDondeVer();
        for (PlatformBadge.Item item : items) {
            if (item.name() != null && normalizar(item.name()).equals(key)) {
                return item.image();
            }
        }
        return null;
    }

    private VBox crearGrupoCampo(String textoEtiqueta, Node contenido, Node nodoDestinoEtiqueta) {
        Label etiqueta = new Label(textoEtiqueta);
        etiqueta.getStyleClass().add("etiqueta-campo");
        etiqueta.setLabelFor(nodoDestinoEtiqueta);
        return new VBox(5, etiqueta, contenido);
    }

    private Optional<Integer> leerEnteroPositivo(TextField campo, String mensajeError) {
        String raw = campo.getText();
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        try {
            int valor = Integer.parseInt(raw.trim());
            if (valor <= 0) {
                mostrarError(mensajeError, campo);
                return null;
            }
            return Optional.of(valor);
        } catch (NumberFormatException ex) {
            mostrarError(mensajeError, campo);
            return null;
        }
    }

    private String construirNombreDestino(String nombreOriginal) {
        int punto = nombreOriginal.lastIndexOf('.');
        String base = punto > 0 ? nombreOriginal.substring(0, punto) : nombreOriginal;
        String extension = punto >= 0 ? nombreOriginal.substring(punto).toLowerCase(Locale.ROOT) : "";
        String baseSaneada = base.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (baseSaneada.isBlank()) {
            baseSaneada = "portada";
        }
        return UUID.randomUUID().toString().substring(0, 8) + "-" + baseSaneada + extension;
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

    private void mostrarError(String mensaje, Node enfocar) {
        etiquetaError.setText(mensaje);
        etiquetaError.setVisible(true);
        etiquetaError.setManaged(true);
        if (enfocar != null) {
            enfocar.requestFocus();
        }
    }

    private void ocultarError() {
        etiquetaError.setText("");
        etiquetaError.setVisible(false);
        etiquetaError.setManaged(false);
    }

    private Window obtenerVentana() {
        return getScene() != null ? getScene().getWindow() : null;
    }

    private void lanzarHilo(Task<?> tarea, String nombre) {
        Thread hilo = new Thread(tarea, nombre);
        hilo.setDaemon(true);
        hilo.start();
    }

    private static String normalizar(String texto) {
        return texto == null ? "" : texto.trim().toLowerCase(Locale.ROOT);
    }
}
