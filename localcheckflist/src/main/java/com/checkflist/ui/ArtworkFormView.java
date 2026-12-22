package com.checkflist.ui;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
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
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;

/**
 * Vista integrada en la ventana principal para dar de alta o editar una obra,
 * con selectores de categorías/franquicias, campos dinámicos según el tipo y
 * copia asíncrona de la imagen de portada a {@code covers/}.
 */
public class ArtworkFormView extends BorderPane {

    private static final double ANCHO_MAXIMO_CONTENIDO = 720;
    private static final Path CARPETA_PORTADAS = Path.of("covers");

    private final ArtworkService artworkService;
    private final CoverSearchService coverSearchService = new CoverSearchService();
    private final Artwork obraExistente;
    private final Consumer<Artwork> alGuardar;
    private final Runnable alVolver;

    private final TypeSelector selectorTipo = new TypeSelector();
    private final TextField campoTitulo = new TextField();
    private final Button botonBuscarWeb = new Button("Buscar en internet…");
    private final Button botonElegirImagen = new Button("Elegir archivo…");
    private final Button botonQuitarImagen = new Button("Quitar imagen");
    private final Label etiquetaArchivo = new Label("Sin imagen");
    private final TagSelector selectorCategorias;
    private final TagSelector selectorFranquicias;
    private final PlatformSelector selectorDondeVer;
    private final PlatformSelector selectorPlataformasJuego;
    private final PlatformManagerPane panelPlataformas;
    private final VBox bloqueEspecifico = new VBox(12);

    private final TextField campoDuracion = new TextField();
    private final TextField campoTemporadas = new TextField();
    private final TextField campoEpisodios = new TextField();
    private final TextField campoPaginas = new TextField();
    private final TextField campoCapitulos = new TextField();
    private final CheckBox casillaPapel = new CheckBox("Papel");
    private final CheckBox casillaDigital = new CheckBox("Digital");
    private final CheckBox casillaAudiolibro = new CheckBox("Audiolibro");

    private final Label etiquetaError = new Label();
    private final Button botonVolver = new Button("← Volver");
    private final Button botonCancelar = new Button("Cancelar");
    private final Button botonGuardar = new Button("Guardar obra");

    private File archivoImagenSeleccionado;
    private WebCoverResult portadaWebSeleccionada;
    private String rutaImagenActual;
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

        this.selectorCategorias = new TagSelector(
                artworkService.listCategories(null),
                "Elige una categoría o escribe una nueva",
                "Categorías",
                null);
        this.selectorFranquicias = new TagSelector(
                artworkService.listFranchises(null),
                "Elige una franquicia o escribe una nueva",
                "Franquicias",
                null);
        this.panelPlataformas = new PlatformManagerPane(coverSearchService);
        this.selectorDondeVer = new PlatformSelector(
                this::cargarDondeVer,
                this::abrirGestorDondeVer,
                "Elige una plataforma o escribe una nueva",
                "Dónde ver");
        this.selectorPlataformasJuego = new PlatformSelector(
                this::cargarPlataformasJuego,
                this::abrirGestorPlataformasJuego,
                "Elige una consola o escribe una nueva",
                "Jugado en");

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

    /** Indica si actualmente hay una copia de imagen de portada o icono en curso. */
    public boolean estaCopiando() {
        return copiaEnCurso || panelPlataformas.estaOcupado();
    }

    /** Indica si el panel lateral gestor de plataformas está abierto. */
    public boolean estaGestorPlataformasAbierto() {
        return panelPlataformas.estaAbierto();
    }

    /** Cierra el panel lateral gestor de plataformas si no está ocupado. */
    public void cerrarGestorPlataformas() {
        panelPlataformas.cerrar();
    }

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

    private void abrirGestorDondeVer() {
        panelPlataformas.open(
                "Dónde ver",
                "Filtrar o añadir plataforma",
                this::cargarDondeVer,
                artworkService::saveWhereToSee,
                artworkService::deleteWhereToSee,
                selectorDondeVer::reloadOptions,
                selectorDondeVer::removeSelectedByName);
    }

    private void abrirGestorPlataformasJuego() {
        panelPlataformas.open(
                "Plataformas de juego",
                "Filtrar o añadir consola",
                this::cargarPlataformasJuego,
                artworkService::saveGamePlatform,
                artworkService::deleteGamePlatform,
                selectorPlataformasJuego::reloadOptions,
                selectorPlataformasJuego::removeSelectedByName);
    }

    private void construirEstructura(ArtworkType defaultType, boolean editando) {
        botonVolver.setAccessibleText("Volver a la vista anterior");
        botonVolver.setOnAction(evento -> {
            if (!copiaEnCurso) {
                alVolver.run();
            }
        });

        HBox barraNavegacion = new HBox(botonVolver);
        barraNavegacion.setAlignment(Pos.CENTER_LEFT);

        Label encabezado = new Label(editando ? "Editar obra" : "Nueva obra");
        encabezado.getStyleClass().add("titulo-modal");

        selectorTipo.setType(defaultType);
        selectorTipo.setDisable(editando);
        selectorTipo.setOnChange(() -> {
            ocultarError();
            ArtworkType nuevoTipo = selectorTipo.getType();
            actualizarBloqueEspecifico(nuevoTipo);
            if (panelPlataformas.estaAbierto()) {
                if (nuevoTipo == ArtworkType.BOOK) {
                    panelPlataformas.cerrar();
                } else if (nuevoTipo == ArtworkType.VIDEOGAME) {
                    abrirGestorPlataformasJuego();
                } else {
                    abrirGestorDondeVer();
                }
            }
        });

        campoTitulo.setPromptText("Título de la obra");
        campoDuracion.setPromptText("Ej.: 125");
        campoTemporadas.setPromptText("Ej.: 2");
        campoEpisodios.setPromptText("Ej.: 24");
        campoPaginas.setPromptText("Ej.: 450");
        campoCapitulos.setPromptText("Ej.: 32");

        etiquetaArchivo.getStyleClass().add("etiqueta-archivo");
        etiquetaArchivo.setTextOverrun(OverrunStyle.ELLIPSIS);
        HBox.setHgrow(etiquetaArchivo, Priority.ALWAYS);
        botonBuscarWeb.setAccessibleText("Buscar imagen de portada en internet");
        botonBuscarWeb.setOnAction(evento -> buscarImagenEnWeb());
        botonElegirImagen.setAccessibleText("Elegir archivo de imagen de portada");
        botonElegirImagen.setOnAction(evento -> elegirImagen());
        botonQuitarImagen.setAccessibleText("Quitar la imagen de portada actual");
        botonQuitarImagen.setOnAction(evento -> quitarImagen());
        botonQuitarImagen.setDisable(true);
        HBox filaBotonesImagen = new HBox(8, botonBuscarWeb, botonElegirImagen, botonQuitarImagen);
        filaBotonesImagen.setAlignment(Pos.CENTER_LEFT);
        VBox filaImagen = new VBox(6, filaBotonesImagen, etiquetaArchivo);

        VBox panelFormulario = new VBox(12,
                crearGrupoCampo("Tipo", selectorTipo, selectorTipo.getFocusControl()),
                crearGrupoCampo("Título", campoTitulo, campoTitulo),
                crearGrupoCampo("Imagen (opcional)", filaImagen, botonBuscarWeb),
                crearGrupoCampo("Categorías", selectorCategorias, selectorCategorias.getFocusControl()),
                crearGrupoCampo("Franquicias", selectorFranquicias, selectorFranquicias.getFocusControl()),
                bloqueEspecifico);
        panelFormulario.getStyleClass().add("formulario-panel");

        if (editando) {
            cargarDatosExistentes();
        }
        actualizarBloqueEspecifico(selectorTipo.getType());

        etiquetaError.getStyleClass().add("mensaje-error");
        etiquetaError.setWrapText(true);
        ocultarError();

        VBox cuerpo = new VBox(16, barraNavegacion, encabezado, panelFormulario, etiquetaError);
        cuerpo.setMaxWidth(ANCHO_MAXIMO_CONTENIDO);
        cuerpo.getStyleClass().add("ficha-cuerpo");
        HBox.setHgrow(cuerpo, Priority.ALWAYS);

        HBox envoltura = new HBox(cuerpo);
        envoltura.setAlignment(Pos.TOP_CENTER);
        envoltura.getStyleClass().add("ficha-envoltura");

        ScrollPane scroll = new ScrollPane(envoltura);
        scroll.setFitToWidth(true);
        scroll.setFocusTraversable(false);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.getStyleClass().add("zona-desplazamiento");

        setCenter(scroll);
        setRight(panelPlataformas);
        setBottom(construirPie());
    }

    private HBox construirPie() {
        botonCancelar.setOnAction(evento -> {
            if (!copiaEnCurso) {
                alVolver.run();
            }
        });

        botonGuardar.getStyleClass().add("boton-principal");
        botonGuardar.setOnAction(evento -> guardar());

        HBox contenidoPie = new HBox(10, botonCancelar, botonGuardar);
        contenidoPie.setAlignment(Pos.CENTER_RIGHT);
        contenidoPie.setMaxWidth(ANCHO_MAXIMO_CONTENIDO);
        HBox.setHgrow(contenidoPie, Priority.ALWAYS);

        HBox pie = new HBox(contenidoPie);
        pie.setAlignment(Pos.CENTER);
        pie.getStyleClass().add("ficha-pie");
        return pie;
    }

    private void cargarDatosExistentes() {
        campoTitulo.setText(obraExistente.getTitle());
        rutaImagenActual = obraExistente.getImage();
        if (rutaImagenActual != null && !rutaImagenActual.isBlank()) {
            etiquetaArchivo.setText(Path.of(rutaImagenActual).getFileName().toString());
            botonQuitarImagen.setDisable(false);
        } else {
            etiquetaArchivo.setText("Sin imagen");
            botonQuitarImagen.setDisable(true);
        }

        if (obraExistente.getCategories() != null && !obraExistente.getCategories().isEmpty()) {
            selectorCategorias.setSelectedValues(obraExistente.getCategories().stream()
                    .map(Category::getCategory)
                    .toList());
        }
        if (obraExistente.getFranchises() != null && !obraExistente.getFranchises().isEmpty()) {
            selectorFranquicias.setSelectedValues(obraExistente.getFranchises().stream()
                    .map(Franchise::getFranchise)
                    .toList());
        }

        switch (obraExistente) {
            case Film film -> {
                if (film.getDuration() != null && film.getDuration() > 0) {
                    campoDuracion.setText(String.valueOf(Math.round(film.getDuration())));
                }
                if (film.getWhereToSee() != null && !film.getWhereToSee().isEmpty()) {
                    selectorDondeVer.setSelectedNames(film.getWhereToSee().stream()
                            .map(WhereToSee::getWhereToSee)
                            .toList());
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
                if (serie.getWhereToSee() != null && !serie.getWhereToSee().isEmpty()) {
                    selectorDondeVer.setSelectedNames(serie.getWhereToSee().stream()
                            .map(WhereToSee::getWhereToSee)
                            .toList());
                }
            }
            case Videogame game -> {
                if (game.getDuration() != null && game.getDuration() > 0) {
                    campoDuracion.setText(String.valueOf(Math.round(game.getDuration())));
                }
                if (game.getPlatform() != null && !game.getPlatform().isEmpty()) {
                    selectorPlataformasJuego.setSelectedNames(game.getPlatform().stream()
                            .map(GamePlatform::getGameplatform)
                            .toList());
                }
            }
            case Book book -> {
                if (book.getNumPages() != null) {
                    campoPaginas.setText(String.valueOf(book.getNumPages()));
                }
                if (book.getNumChapters() != null) {
                    campoCapitulos.setText(String.valueOf(book.getNumChapters()));
                }
                List<BookFormat> formatos = book.getFormats();
                if (formatos != null) {
                    casillaPapel.setSelected(formatos.contains(BookFormat.PAPER));
                    casillaDigital.setSelected(formatos.contains(BookFormat.DIGITAL));
                    casillaAudiolibro.setSelected(formatos.contains(BookFormat.AUDIOBOOK));
                }
            }
            default -> {
            }
        }
    }

    private void actualizarBloqueEspecifico(ArtworkType tipo) {
        bloqueEspecifico.getChildren().clear();
        if (tipo == null) {
            return;
        }
        switch (tipo) {
            case FILM -> bloqueEspecifico.getChildren().addAll(
                    crearGrupoCampo("Duración (minutos)", campoDuracion, campoDuracion),
                    crearGrupoCampo("Dónde ver (opcional)", selectorDondeVer, selectorDondeVer.getFocusControl()));
            case VIDEOGAME -> bloqueEspecifico.getChildren().addAll(
                    crearGrupoCampo("Duración (minutos)", campoDuracion, campoDuracion),
                    crearGrupoCampo("Jugado en (opcional)", selectorPlataformasJuego,
                            selectorPlataformasJuego.getFocusControl()));
            case SERIE -> {
                VBox grupoTemporadas = crearGrupoCampo("Temporadas", campoTemporadas, campoTemporadas);
                VBox grupoEpisodios = crearGrupoCampo("Episodios", campoEpisodios, campoEpisodios);
                HBox.setHgrow(grupoTemporadas, Priority.ALWAYS);
                HBox.setHgrow(grupoEpisodios, Priority.ALWAYS);
                HBox filaSerie = new HBox(12, grupoTemporadas, grupoEpisodios);

                bloqueEspecifico.getChildren().addAll(
                        crearGrupoCampo("Duración (minutos)", campoDuracion, campoDuracion),
                        filaSerie,
                        crearGrupoCampo("Dónde ver (opcional)", selectorDondeVer, selectorDondeVer.getFocusControl()));
            }
            case BOOK -> {
                VBox grupoPaginas = crearGrupoCampo("Páginas", campoPaginas, campoPaginas);
                VBox grupoCapitulos = crearGrupoCampo("Capítulos", campoCapitulos, campoCapitulos);
                HBox.setHgrow(grupoPaginas, Priority.ALWAYS);
                HBox.setHgrow(grupoCapitulos, Priority.ALWAYS);
                HBox filaLibro = new HBox(12, grupoPaginas, grupoCapitulos);

                HBox filaFormatos = new HBox(16, casillaPapel, casillaDigital, casillaAudiolibro);
                filaFormatos.setAlignment(Pos.CENTER_LEFT);
                Label etiquetaFormatos = new Label("Formatos");
                etiquetaFormatos.getStyleClass().add("etiqueta-campo");
                etiquetaFormatos.setLabelFor(casillaPapel);

                bloqueEspecifico.getChildren().addAll(
                        filaLibro,
                        new VBox(6, etiquetaFormatos, filaFormatos));
            }
        }
    }

    private VBox crearGrupoCampo(String textoEtiqueta, Node contenido, Node nodoDestinoEtiqueta) {
        Label etiqueta = new Label(textoEtiqueta);
        etiqueta.getStyleClass().add("etiqueta-campo");
        etiqueta.setLabelFor(nodoDestinoEtiqueta);
        return new VBox(5, etiqueta, contenido);
    }

    private void buscarImagenEnWeb() {
        CoverSearchDialog dialog = new CoverSearchDialog(
                obtenerVentana(),
                coverSearchService,
                selectorTipo.getType(),
                campoTitulo.getText());
        Optional<WebCoverResult> elegida = dialog.showAndReturn();
        if (elegida.isPresent()) {
            portadaWebSeleccionada = elegida.get();
            archivoImagenSeleccionado = null;
            etiquetaArchivo.setText("Web: " + portadaWebSeleccionada.title());
            actualizarEstadoBotonQuitar();
            ocultarError();
        }
    }

    private void elegirImagen() {
        FileChooser selector = new FileChooser();
        selector.setTitle("Elegir imagen de portada");
        selector.getExtensionFilters().add(
                new FileChooser.ExtensionFilter(
                        "Imágenes (*.png, *.jpg, *.jpeg, *.gif, *.webp)",
                        "*.png", "*.jpg", "*.jpeg", "*.gif", "*.webp"));
        File seleccionado = selector.showOpenDialog(obtenerVentana());
        if (seleccionado != null) {
            archivoImagenSeleccionado = seleccionado;
            portadaWebSeleccionada = null;
            etiquetaArchivo.setText(seleccionado.getName());
            actualizarEstadoBotonQuitar();
            ocultarError();
        }
    }

    private void quitarImagen() {
        archivoImagenSeleccionado = null;
        portadaWebSeleccionada = null;
        rutaImagenActual = null;
        etiquetaArchivo.setText("Sin imagen");
        actualizarEstadoBotonQuitar();
        ocultarError();
    }

    private void actualizarEstadoBotonQuitar() {
        boolean hayImagen = archivoImagenSeleccionado != null
                || portadaWebSeleccionada != null
                || (rutaImagenActual != null && !rutaImagenActual.isBlank());
        botonQuitarImagen.setDisable(copiaEnCurso || !hayImagen);
    }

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
        List<BookFormat> formatos = List.of();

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
                formatos = leerFormatosSeleccionados();
            }
        }

        selectorCategorias.commitPendingInput();
        selectorFranquicias.commitPendingInput();
        List<WhereToSee> dondeVer = List.of();
        List<GamePlatform> plataformasJuego = List.of();
        if (tipo == ArtworkType.FILM || tipo == ArtworkType.SERIE) {
            selectorDondeVer.commitPendingInput();
            dondeVer = artworkService.resolveWhereToSee(selectorDondeVer.getSelectedNames());
        } else if (tipo == ArtworkType.VIDEOGAME) {
            selectorPlataformasJuego.commitPendingInput();
            plataformasJuego = artworkService.resolveGamePlatforms(selectorPlataformasJuego.getSelectedNames());
        }
        List<Category> categorias = artworkService.resolveCategories(selectorCategorias.getSelectedValues());
        List<Franchise> franquicias = artworkService.resolveFranchises(selectorFranquicias.getSelectedValues());
        String tituloLimpio = titulo.trim();

        Integer duracionFinal = duracion;
        Integer temporadasFinal = temporadas;
        Integer episodiosFinal = episodios;
        Integer paginasFinal = paginas;
        Integer capitulosFinal = capitulos;
        List<BookFormat> formatosFinal = formatos;
        List<WhereToSee> dondeVerFinal = dondeVer;
        List<GamePlatform> plataformasJuegoFinal = plataformasJuego;

        if (archivoImagenSeleccionado != null) {
            copiarImagenYGuardar(
                    archivoImagenSeleccionado,
                    tipo,
                    tituloLimpio,
                    categorias,
                    franquicias,
                    duracionFinal,
                    temporadasFinal,
                    episodiosFinal,
                    paginasFinal,
                    capitulosFinal,
                    formatosFinal,
                    dondeVerFinal,
                    plataformasJuegoFinal);
        } else if (portadaWebSeleccionada != null) {
            descargarImagenYGuardar(
                    portadaWebSeleccionada,
                    tipo,
                    tituloLimpio,
                    categorias,
                    franquicias,
                    duracionFinal,
                    temporadasFinal,
                    episodiosFinal,
                    paginasFinal,
                    capitulosFinal,
                    formatosFinal,
                    dondeVerFinal,
                    plataformasJuegoFinal);
        } else {
            persistirObra(
                    tipo,
                    tituloLimpio,
                    rutaImagenActual,
                    categorias,
                    franquicias,
                    duracionFinal,
                    temporadasFinal,
                    episodiosFinal,
                    paginasFinal,
                    capitulosFinal,
                    formatosFinal,
                    dondeVerFinal,
                    plataformasJuegoFinal);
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
                String nombreDestino = construirNombreDestino(origen.getName());
                Path destino = CARPETA_PORTADAS.resolve(nombreDestino);
                Files.copy(origen.toPath(), destino, StandardCopyOption.REPLACE_EXISTING);
                return destino.toString();
            }
        };

        tareaCopia.setOnSucceeded(evento -> {
            establecerCopiaEnCurso(false);
            persistirObra(
                    tipo,
                    titulo,
                    tareaCopia.getValue(),
                    categorias,
                    franquicias,
                    duracion,
                    temporadas,
                    episodios,
                    paginas,
                    capitulos,
                    formatos,
                    dondeVer,
                    plataformasJuego);
        });

        tareaCopia.setOnFailed(evento -> {
            establecerCopiaEnCurso(false);
            mostrarError("No se pudo copiar la imagen seleccionada.", botonElegirImagen);
        });

        Thread hilo = new Thread(tareaCopia, "copia-portada");
        hilo.setDaemon(true);
        hilo.start();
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
            persistirObra(
                    tipo,
                    titulo,
                    tareaDescarga.getValue(),
                    categorias,
                    franquicias,
                    duracion,
                    temporadas,
                    episodios,
                    paginas,
                    capitulos,
                    formatos,
                    dondeVer,
                    plataformasJuego);
        });

        tareaDescarga.setOnFailed(evento -> {
            establecerCopiaEnCurso(false);
            mostrarError("No se pudo descargar la portada de internet. Intenta con otra o elige un archivo local.",
                    botonBuscarWeb);
        });

        Thread hilo = new Thread(tareaDescarga, "descarga-portada");
        hilo.setDaemon(true);
        hilo.start();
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

        Artwork guardada = artworkService.save(obra);
        alGuardar.accept(guardada);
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

    private List<BookFormat> leerFormatosSeleccionados() {
        List<BookFormat> formatos = new ArrayList<>();
        if (casillaPapel.isSelected()) {
            formatos.add(BookFormat.PAPER);
        }
        if (casillaDigital.isSelected()) {
            formatos.add(BookFormat.DIGITAL);
        }
        if (casillaAudiolibro.isSelected()) {
            formatos.add(BookFormat.AUDIOBOOK);
        }
        return formatos;
    }

    private String construirNombreDestino(String nombreOriginal) {
        int punto = nombreOriginal.lastIndexOf('.');
        String base = punto > 0 ? nombreOriginal.substring(0, punto) : nombreOriginal;
        String extension = punto >= 0 ? nombreOriginal.substring(punto).toLowerCase(Locale.ROOT) : "";
        String baseSaneada = base.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (baseSaneada.isBlank()) {
            baseSaneada = "portada";
        }
        String prefijo = UUID.randomUUID().toString().substring(0, 8);
        return prefijo + "-" + baseSaneada + extension;
    }

    private void establecerCopiaEnCurso(boolean enCurso) {
        copiaEnCurso = enCurso;
        botonGuardar.setDisable(enCurso);
        botonCancelar.setDisable(enCurso);
        botonVolver.setDisable(enCurso);
        botonBuscarWeb.setDisable(enCurso);
        botonElegirImagen.setDisable(enCurso);
        actualizarEstadoBotonQuitar();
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
}
