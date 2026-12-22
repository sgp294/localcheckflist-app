package com.checkflist.ui;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

import com.checkflist.model.Artwork;
import com.checkflist.model.AudioVisual;
import com.checkflist.model.Category;
import com.checkflist.model.Franchise;
import com.checkflist.model.GamePlatform;
import com.checkflist.model.ReviewState;
import com.checkflist.model.Videogame;
import com.checkflist.model.WhereToSee;
import com.checkflist.service.ArtworkService;
import com.checkflist.service.ReviewRecord;
import com.checkflist.service.ReviewService;

import javafx.animation.FadeTransition;
import javafx.beans.binding.Bindings;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.util.Duration;

/**
 * Vista integrada maestro-detalle de una obra: lista desplazable de registros
 * a la izquierda (con «Añadir registro» encima) y ficha de obra + editor del
 * registro seleccionado a la derecha, sin barras de desplazamiento globales.
 */
public class DetailView extends StackPane {

    private static final double ANCHO_COLUMNA_REGISTROS = 270;
    private static final Duration DURACION_VISOR = Duration.millis(140);

    private final ArtworkService artworkService;
    private final ReviewService reviewService;
    private final int artworkId;
    private final Runnable alVolver;
    private final Consumer<Artwork> alEditarObraCallback;
    private final Consumer<Artwork> alAnadirRegistroCallback;

    private final BorderPane contenidoPrincipal = new BorderPane();
    private final Button botonAnadirRegistro = new Button("Añadir registro");
    private final Label tituloListaRegistros = new Label("Registros");
    private final VBox listaRegistros = new VBox(8);

    private final VBox contenedorCabecera = new VBox();
    private final VBox contenedorRegistroSeleccionado = new VBox();

    private final StackPane capaVisorPortada = new StackPane();
    private final Label tituloVisor = new Label();
    private final Button botonCerrarVisor = new Button("Cerrar");
    private final ImageView imagenAmpliada = new ImageView();
    private FadeTransition animacionVisor;
    private Node origenFocoVisor;

    private Artwork obraActual;
    private Integer registroSeleccionadoId;
    private boolean editandoRegistroCompletado;

    /**
     * Crea la vista integrada maestro-detalle para la obra indicada.
     *
     * @param artworkService servicio de obras
     * @param reviewService servicio de registros
     * @param artworkId identificador de la obra
     * @param alVolver acción para regresar a la lista anterior
     * @param alEditarObra acción para abrir el editor de la obra
     * @param alAnadirRegistro acción para abrir el alta de un nuevo registro
     */
    public DetailView(
            ArtworkService artworkService,
            ReviewService reviewService,
            int artworkId,
            Runnable alVolver,
            Consumer<Artwork> alEditarObra,
            Consumer<Artwork> alAnadirRegistro) {
        this.artworkService = Objects.requireNonNull(artworkService, "El servicio de obras es obligatorio");
        this.reviewService = Objects.requireNonNull(reviewService, "El servicio de registros es obligatorio");
        this.artworkId = artworkId;
        this.alVolver = Objects.requireNonNull(alVolver, "La acción de volver es obligatoria");
        this.alEditarObraCallback = Objects.requireNonNull(alEditarObra, "La acción de editar obra es obligatoria");
        this.alAnadirRegistroCallback = Objects.requireNonNull(alAnadirRegistro, "La acción de añadir registro es obligatoria");

        construirEstructura();
        refrescar();
    }

    private void construirEstructura() {
        Button botonVolver = new Button("← Volver");
        botonVolver.setMaxWidth(Double.MAX_VALUE);
        botonVolver.setAccessibleText("Volver a la lista de obras");
        botonVolver.setOnAction(evento -> alVolver.run());

        // Columna izquierda: «Añadir registro» + lista de registros con scroll propio + «← Volver»
        botonAnadirRegistro.getStyleClass().add("boton-principal");
        botonAnadirRegistro.setMaxWidth(Double.MAX_VALUE);
        botonAnadirRegistro.setAccessibleText("Añadir un nuevo registro a esta obra");
        botonAnadirRegistro.setOnAction(evento -> alAnadirRegistro());

        tituloListaRegistros.getStyleClass().add("subtitulo-seccion");

        ScrollPane scrollRegistros = new ScrollPane(listaRegistros);
        scrollRegistros.setFitToWidth(true);
        scrollRegistros.setFocusTraversable(false);
        scrollRegistros.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollRegistros.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scrollRegistros.getStyleClass().add("zona-desplazamiento");
        VBox.setVgrow(scrollRegistros, Priority.ALWAYS);

        VBox columnaIzquierda = new VBox(10, botonAnadirRegistro, tituloListaRegistros, scrollRegistros, botonVolver);
        columnaIzquierda.getStyleClass().add("ficha-columna-registros");
        columnaIzquierda.setMinWidth(ANCHO_COLUMNA_REGISTROS);
        columnaIzquierda.setPrefWidth(ANCHO_COLUMNA_REGISTROS);
        columnaIzquierda.setMaxWidth(ANCHO_COLUMNA_REGISTROS);
        columnaIzquierda.setMinHeight(0);

        // Columna derecha: tarjeta de la obra + panel del registro con scroll solo cuando falta altura
        VBox.setVgrow(contenedorRegistroSeleccionado, Priority.ALWAYS);
        contenedorCabecera.setMinHeight(Region.USE_PREF_SIZE);

        VBox columnaDerecha = new VBox(12, contenedorCabecera, contenedorRegistroSeleccionado);
        columnaDerecha.setMinWidth(0);

        ScrollPane scrollDerecha = new ScrollPane(columnaDerecha);
        scrollDerecha.setFitToWidth(true);
        scrollDerecha.setFitToHeight(true);
        scrollDerecha.setFocusTraversable(false);
        scrollDerecha.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollDerecha.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scrollDerecha.getStyleClass().add("zona-desplazamiento");
        scrollDerecha.setMinWidth(0);
        HBox.setHgrow(scrollDerecha, Priority.ALWAYS);

        HBox maestroDetalle = new HBox(16, columnaIzquierda, scrollDerecha);
        maestroDetalle.getStyleClass().add("ficha-maestro-detalle");
        maestroDetalle.setMinHeight(0);

        contenidoPrincipal.setCenter(maestroDetalle);

        construirVisorPortada();
        getChildren().setAll(contenidoPrincipal, capaVisorPortada);
    }

    private void construirVisorPortada() {
        tituloVisor.getStyleClass().add("subtitulo-seccion");
        tituloVisor.setTextOverrun(OverrunStyle.ELLIPSIS);
        tituloVisor.setMinWidth(0);

        Region espaciador = new Region();
        HBox.setHgrow(espaciador, Priority.ALWAYS);

        botonCerrarVisor.setAccessibleText("Cerrar vista ampliada de la portada");
        botonCerrarVisor.setMinWidth(Region.USE_PREF_SIZE);
        botonCerrarVisor.setOnAction(evento -> cerrarVisorPortada());

        HBox cabeceraVisor = new HBox(12, tituloVisor, espaciador, botonCerrarVisor);
        cabeceraVisor.setAlignment(Pos.CENTER_LEFT);

        imagenAmpliada.setPreserveRatio(true);
        imagenAmpliada.setSmooth(true);

        StackPane marcoImagen = new StackPane(imagenAmpliada);
        marcoImagen.getStyleClass().add("visor-portada-marco");
        marcoImagen.setAlignment(Pos.CENTER);

        VBox tarjetaVisor = new VBox(12, cabeceraVisor, marcoImagen);
        tarjetaVisor.getStyleClass().add("visor-portada-tarjeta");
        tarjetaVisor.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        tarjetaVisor.addEventHandler(MouseEvent.MOUSE_CLICKED, MouseEvent::consume);

        capaVisorPortada.getStyleClass().add("visor-portada-fondo");
        capaVisorPortada.setAlignment(Pos.CENTER);
        capaVisorPortada.setVisible(false);
        capaVisorPortada.setManaged(false);
        capaVisorPortada.getChildren().setAll(tarjetaVisor);
        capaVisorPortada.setOnMouseClicked(evento -> cerrarVisorPortada());
    }

    /** Vuelve a consultar los servicios y actualiza toda la ficha. */
    public void refrescar() {
        cerrarVisorPortada();
        Optional<Artwork> optObra = artworkService.findById(artworkId);
        if (optObra.isEmpty()) {
            alVolver.run();
            return;
        }
        obraActual = optObra.get();

        List<ReviewRecord> registros = reviewService.listByArtwork(artworkId);
        Optional<ReviewRecord> registroActivo = reviewService.getActivePendingRecord(artworkId);

        if (registroActivo.isPresent()) {
            botonAnadirRegistro.setDisable(true);
            botonAnadirRegistro.setTooltip(
                    new Tooltip("Completa o borra el registro actual antes de añadir otro."));
        } else {
            botonAnadirRegistro.setDisable(false);
            botonAnadirRegistro.setTooltip(null);
        }

        resolverRegistroSeleccionado(registros, registroActivo);
        actualizarCabecera();
        actualizarListaRegistros(registros);
        actualizarPanelRegistroSeleccionado(registros, registroActivo);
    }

    private void resolverRegistroSeleccionado(
            List<ReviewRecord> registros,
            Optional<ReviewRecord> registroActivo) {
        if (registros.isEmpty()) {
            registroSeleccionadoId = null;
            return;
        }
        if (registroSeleccionadoId != null
                && registros.stream().anyMatch(r -> r.id() == registroSeleccionadoId)) {
            return;
        }
        registroSeleccionadoId = registroActivo.isPresent()
                ? registroActivo.get().id()
                : registros.get(0).id();
    }

    private void actualizarCabecera() {
        CoverView portada = new CoverView(
                obraActual.getTitle(),
                obraActual.getType(),
                obraActual.getImage(),
                CoverView.Size.DETAIL);

        Node nodoPortada = portada;
        if (portada.hasImage()) {
            Button botonPortada = new Button();
            botonPortada.setGraphic(portada);
            botonPortada.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            botonPortada.getStyleClass().add("boton-portada-ampliable");
            botonPortada.setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
            botonPortada.setTooltip(new Tooltip("Ver portada ampliada"));
            botonPortada.setAccessibleText("Ver portada ampliada de " + obraActual.getTitle());
            botonPortada.setOnAction(evento ->
                    abrirVisorPortada(portada.getLoadedImage(), obraActual.getTitle(), botonPortada));
            nodoPortada = botonPortada;
        }

        Label titulo = new Label(obraActual.getTitle());
        titulo.getStyleClass().add("titulo-modal");
        titulo.setWrapText(true);

        int veces = reviewService.countTimes(artworkId);
        StringBuilder resumen = new StringBuilder();
        resumen.append(Formats.formatArtworkType(obraActual.getType()))
                .append(" · ")
                .append(Formats.formatTimes(veces));
        String detalles = Formats.formatArtworkDetails(obraActual);
        if (!detalles.isEmpty()) {
            resumen.append(" · ").append(detalles);
        }
        Label lineaResumen = new Label(resumen.toString());
        lineaResumen.getStyleClass().add("texto-atenuado");
        lineaResumen.setWrapText(true);

        VBox columnaDatos = new VBox(6, titulo, lineaResumen);
        columnaDatos.setAlignment(Pos.TOP_LEFT);
        columnaDatos.setMinWidth(0);
        HBox.setHgrow(columnaDatos, Priority.ALWAYS);

        if (obraActual.getFranchises() != null && !obraActual.getFranchises().isEmpty()) {
            FlowPane franquicias = new FlowPane(6, 6);
            franquicias.setAlignment(Pos.CENTER_LEFT);
            for (Franchise franquicia : obraActual.getFranchises()) {
                Label chip = new Label(franquicia.getFranchise());
                chip.getStyleClass().add("chip-franquicia");
                franquicias.getChildren().add(chip);
            }
            columnaDatos.getChildren().add(franquicias);
        }

        if (obraActual instanceof AudioVisual audioVisual
                && audioVisual.getWhereToSee() != null
                && !audioVisual.getWhereToSee().isEmpty()) {
            Label etiquetaDonde = new Label("Dónde ver");
            etiquetaDonde.getStyleClass().add("etiqueta-filtro");
            FlowPane filaPlataformas = new FlowPane(6, 6);
            filaPlataformas.setAlignment(Pos.CENTER_LEFT);
            for (WhereToSee servicio : audioVisual.getWhereToSee()) {
                filaPlataformas.getChildren().add(
                        PlatformBadge.createPill(servicio.getWhereToSee(), servicio.getImage()));
            }
            columnaDatos.getChildren().add(new VBox(4, etiquetaDonde, filaPlataformas));
        } else if (obraActual instanceof Videogame videogame
                && videogame.getPlatform() != null
                && !videogame.getPlatform().isEmpty()) {
            Label etiquetaPlataformas = new Label("Jugado en");
            etiquetaPlataformas.getStyleClass().add("etiqueta-filtro");
            FlowPane filaPlataformas = new FlowPane(6, 6);
            filaPlataformas.setAlignment(Pos.CENTER_LEFT);
            for (GamePlatform plataforma : videogame.getPlatform()) {
                filaPlataformas.getChildren().add(
                        PlatformBadge.createPill(plataforma.getGameplatform(), plataforma.getImage()));
            }
            columnaDatos.getChildren().add(new VBox(4, etiquetaPlataformas, filaPlataformas));
        }

        Button botonEditarObra = new Button("Editar obra");
        botonEditarObra.setMaxWidth(Double.MAX_VALUE);
        botonEditarObra.setAccessibleText("Editar datos de la obra");
        botonEditarObra.setOnAction(evento -> alEditarObra());

        Button botonBorrarObra = new Button("Borrar obra");
        botonBorrarObra.getStyleClass().add("boton-peligro");
        botonBorrarObra.setMaxWidth(Double.MAX_VALUE);
        botonBorrarObra.setAccessibleText("Borrar esta obra y todos sus registros");
        botonBorrarObra.setOnAction(evento -> alBorrarObra());

        VBox columnaAccionesObra = new VBox(8, botonEditarObra, botonBorrarObra);
        columnaAccionesObra.setAlignment(Pos.TOP_RIGHT);
        columnaAccionesObra.setMinWidth(Region.USE_PREF_SIZE);

        HBox filaSuperior = new HBox(14, nodoPortada, columnaDatos, columnaAccionesObra);
        filaSuperior.setAlignment(Pos.TOP_LEFT);

        VBox cabecera = new VBox(10, filaSuperior);
        cabecera.getStyleClass().add("ficha-cabecera");

        if (obraActual.getCategories() != null && !obraActual.getCategories().isEmpty()) {
            FlowPane filaCategorias = new FlowPane(6, 6);
            filaCategorias.setAlignment(Pos.CENTER_LEFT);
            filaCategorias.setMaxWidth(Double.MAX_VALUE);
            filaCategorias.getStyleClass().add("fila-categorias-tarjeta");
            for (Category categoria : obraActual.getCategories()) {
                Label chip = new Label(categoria.getCategory());
                chip.getStyleClass().add("chip-categoria");
                filaCategorias.getChildren().add(chip);
            }
            cabecera.getChildren().add(filaCategorias);
        }

        contenedorCabecera.getChildren().setAll(cabecera);
    }

    private void actualizarListaRegistros(List<ReviewRecord> registros) {
        tituloListaRegistros.setText("Registros (" + registros.size() + ")");
        listaRegistros.getChildren().clear();

        if (registros.isEmpty()) {
            Label vacio = new Label("Sin registros todavía.");
            vacio.getStyleClass().add("texto-atenuado");
            listaRegistros.getChildren().add(vacio);
            return;
        }

        for (ReviewRecord registro : registros) {
            listaRegistros.getChildren().add(crearItemListaRegistro(registro));
        }
    }

    private Button crearItemListaRegistro(ReviewRecord registro) {
        Label estado = new Label(Formats.formatReviewState(registro.state()));
        estado.getStyleClass().add("registro-estado");

        Region espaciador = new Region();
        HBox.setHgrow(espaciador, Priority.ALWAYS);

        Label valoracion = new Label(registro.rating() != null ? "★ " + registro.rating() + "/10" : "Sin valorar");
        valoracion.getStyleClass().add(registro.rating() != null ? "tarjeta-valoracion" : "tarjeta-sin-valorar");
        valoracion.setMinWidth(Region.USE_PREF_SIZE);

        HBox filaSuperior = new HBox(6, estado, espaciador, valoracion);
        filaSuperior.setAlignment(Pos.CENTER_LEFT);

        Label fechas = new Label(Formats.formatRecordDateRange(registro));
        fechas.getStyleClass().add("tarjeta-fecha");
        fechas.setTextOverrun(OverrunStyle.ELLIPSIS);

        VBox contenido = new VBox(4, filaSuperior, fechas);
        contenido.setMaxWidth(Double.MAX_VALUE);

        if (!registro.review().isBlank()) {
            Label avance = new Label(registro.review().replace('\n', ' '));
            avance.getStyleClass().add("texto-atenuado");
            avance.setTextOverrun(OverrunStyle.ELLIPSIS);
            contenido.getChildren().add(avance);
        }

        Button item = new Button();
        item.setGraphic(contenido);
        item.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        item.setMaxWidth(Double.MAX_VALUE);
        item.getStyleClass().add("registro-lista-item");
        if (registroSeleccionadoId != null && registro.id() == registroSeleccionadoId) {
            item.getStyleClass().add("registro-lista-item-seleccionado");
        }
        item.setAccessibleText(Formats.formatReviewState(registro.state())
                + ", " + Formats.formatRecordDateRange(registro));
        item.setOnAction(evento -> {
            if (registroSeleccionadoId == null || registroSeleccionadoId != registro.id()) {
                registroSeleccionadoId = registro.id();
                editandoRegistroCompletado = false;
                List<ReviewRecord> actuales = reviewService.listByArtwork(artworkId);
                Optional<ReviewRecord> activo = reviewService.getActivePendingRecord(artworkId);
                actualizarListaRegistros(actuales);
                actualizarPanelRegistroSeleccionado(actuales, activo);
            }
        });
        return item;
    }

    private void actualizarPanelRegistroSeleccionado(
            List<ReviewRecord> registros,
            Optional<ReviewRecord> registroActivoOpt) {
        Optional<ReviewRecord> seleccionadoOpt = registros.stream()
                .filter(r -> registroSeleccionadoId != null && r.id() == registroSeleccionadoId)
                .findFirst();

        if (seleccionadoOpt.isEmpty()) {
            Label tituloVacio = new Label("Sin registros todavía");
            tituloVacio.getStyleClass().add("subtitulo-seccion");
            Label ayuda = new Label("Pulsa «Añadir registro» a la izquierda para registrar la primera vez.");
            ayuda.getStyleClass().add("texto-atenuado");
            ayuda.setWrapText(true);

            VBox panelVacio = new VBox(8, tituloVacio, ayuda);
            panelVacio.setAlignment(Pos.CENTER);
            panelVacio.getStyleClass().addAll("formulario-panel", "ficha-panel-vacio");
            VBox.setVgrow(panelVacio, Priority.ALWAYS);

            contenedorRegistroSeleccionado.getChildren().setAll(panelVacio);
            return;
        }

        ReviewRecord registro = seleccionadoOpt.get();
        boolean bloqueado = registro.state() == ReviewState.DONE && !editandoRegistroCompletado;
        String tituloTexto = switch (registro.state()) {
            case WATCHING -> "Registro en curso";
            case PENDING -> "Registro pendiente";
            case DONE -> "Registro terminado";
        };
        Label tituloPanel = new Label(tituloTexto);
        tituloPanel.getStyleClass().add("subtitulo-seccion");

        StateSelector selectorEstado = new StateSelector();
        selectorEstado.setFullWidth(true);
        selectorEstado.setState(registro.state());
        selectorEstado.setDisable(bloqueado);

        PartialDateField campoInicio = new PartialDateField();
        campoInicio.setDateValue(registro.beginDate());
        campoInicio.setDisable(bloqueado);

        PartialDateField campoFin = new PartialDateField();
        campoFin.setDateValue(registro.endDate());
        campoFin.setDisable(bloqueado);

        StarRatingControl selectorValoracion = new StarRatingControl();
        selectorValoracion.setRating(registro.rating());
        selectorValoracion.setReadOnly(bloqueado);
        selectorValoracion.setAlignment(Pos.CENTER);
        selectorValoracion.setMaxWidth(Double.MAX_VALUE);

        TextArea areaResena = new TextArea(registro.review());
        areaResena.setPrefRowCount(3);
        areaResena.setMinHeight(72);
        areaResena.setWrapText(true);
        areaResena.setEditable(!bloqueado);
        areaResena.setFocusTraversable(!bloqueado);
        areaResena.setPromptText("Escribe tu reseña o notas personales (opcional)");
        VBox.setVgrow(areaResena, Priority.ALWAYS);

        VBox grupoResena = crearGrupoCampo("Reseña privada", areaResena, areaResena);
        VBox.setVgrow(grupoResena, Priority.ALWAYS);

        Label errorPanel = new Label();
        errorPanel.getStyleClass().add("mensaje-error");
        errorPanel.setWrapText(true);
        errorPanel.setVisible(false);
        errorPanel.setManaged(false);

        selectorEstado.setOnChange(() -> {
            ocultarError(errorPanel);
            ReviewState nuevoEstado = selectorEstado.getState();
            String hoy = LocalDate.now().toString();
            if (nuevoEstado == ReviewState.PENDING || nuevoEstado == ReviewState.WATCHING) {
                campoFin.setDateValue("");
                if (nuevoEstado == ReviewState.WATCHING && campoInicio.getDateValue().isEmpty()) {
                    campoInicio.setDateValue(hoy);
                }
            } else if (campoFin.getDateValue().isEmpty()) {
                campoFin.setDateValue(hoy);
            }
        });
        campoInicio.setOnChange(() -> {
            ocultarError(errorPanel);
            if (!campoInicio.getDateValue().isEmpty() && campoFin.getDateValue().isEmpty()) {
                selectorEstado.setState(ReviewState.WATCHING);
            }
        });
        campoFin.setOnChange(() -> {
            ocultarError(errorPanel);
            if (!campoFin.getDateValue().isEmpty()) {
                selectorEstado.setState(ReviewState.DONE);
            }
        });
        selectorValoracion.setOnChange(() -> ocultarError(errorPanel));

        GridPane rejillaFechas = new GridPane();
        rejillaFechas.setHgap(16);
        ColumnConstraints col1 = new ColumnConstraints();
        col1.setPercentWidth(50);
        col1.setHgrow(Priority.ALWAYS);
        ColumnConstraints col2 = new ColumnConstraints();
        col2.setPercentWidth(50);
        col2.setHgrow(Priority.ALWAYS);
        rejillaFechas.getColumnConstraints().addAll(col1, col2);
        rejillaFechas.add(crearGrupoCampo("Fecha de inicio", campoInicio, campoInicio.getFocusControl()), 0, 0);
        rejillaFechas.add(crearGrupoCampo("Fecha de fin", campoFin, campoFin.getFocusControl()), 1, 0);

        Button botonBorrar = new Button("Borrar registro");
        botonBorrar.getStyleClass().add("boton-peligro");
        botonBorrar.setOnAction(evento -> {
            reviewService.delete(registro.id());
            registroSeleccionadoId = null;
            editandoRegistroCompletado = false;
            refrescar();
        });

        Region espaciador = new Region();
        HBox.setHgrow(espaciador, Priority.ALWAYS);

        HBox filaBotones = new HBox(8, botonBorrar, espaciador);
        filaBotones.setAlignment(Pos.CENTER_LEFT);

        if (bloqueado) {
            Button botonEditar = new Button("Editar");
            botonEditar.getStyleClass().add("boton-principal");
            botonEditar.setOnAction(evento -> {
                editandoRegistroCompletado = true;
                actualizarPanelRegistroSeleccionado(registros, registroActivoOpt);
            });
            filaBotones.getChildren().add(botonEditar);
        } else {
            if (editandoRegistroCompletado) {
                Button botonCancelar = new Button("Cancelar");
                botonCancelar.setOnAction(evento -> {
                    editandoRegistroCompletado = false;
                    actualizarPanelRegistroSeleccionado(registros, registroActivoOpt);
                });
                filaBotones.getChildren().add(botonCancelar);
            }

            Button botonGuardar = new Button("Guardar cambios");
            botonGuardar.getStyleClass().add("boton-principal");
            botonGuardar.setOnAction(evento -> {
                ocultarError(errorPanel);
                ReviewState nuevoEstado = selectorEstado.getState();
                boolean pasaAPendiente = nuevoEstado == ReviewState.PENDING || nuevoEstado == ReviewState.WATCHING;
                if (pasaAPendiente
                        && registroActivoOpt.isPresent()
                        && registroActivoOpt.get().id() != registro.id()) {
                    mostrarError(
                            errorPanel,
                            "Ya existe otro registro pendiente o en curso en esta obra. Complétalo o bórralo antes.",
                            selectorEstado.getFocusControl());
                    return;
                }
                Optional<String> errInicio = campoInicio.validate("la fecha de inicio");
                if (errInicio.isPresent()) {
                    mostrarError(errorPanel, errInicio.get(), campoInicio.getFocusControl());
                    return;
                }
                Optional<String> errFin = campoFin.validate("la fecha de fin");
                if (errFin.isPresent()) {
                    mostrarError(errorPanel, errFin.get(), campoFin.getFocusControl());
                    return;
                }
                Optional<LocalDate> inicioFull = campoInicio.getFullDate();
                Optional<LocalDate> finFull = campoFin.getFullDate();
                if (inicioFull.isPresent() && finFull.isPresent() && finFull.get().isBefore(inicioFull.get())) {
                    mostrarError(errorPanel, "La fecha de fin no puede ser anterior a la de inicio.",
                            campoFin.getFocusControl());
                    return;
                }

                reviewService.update(
                        registro.id(),
                        nuevoEstado,
                        campoInicio.getDateValue(),
                        campoFin.getDateValue(),
                        selectorValoracion.getRating(),
                        areaResena.getText() == null ? "" : areaResena.getText().trim());
                registroSeleccionadoId = registro.id();
                editandoRegistroCompletado = false;
                refrescar();
            });
            filaBotones.getChildren().add(botonGuardar);
        }

        VBox panel = new VBox(10,
                tituloPanel,
                crearGrupoCampo("Estado", selectorEstado, selectorEstado.getFocusControl()),
                rejillaFechas,
                crearGrupoCampo("Valoración", selectorValoracion, selectorValoracion.getFocusControl()),
                grupoResena,
                errorPanel,
                filaBotones);
        panel.getStyleClass().add("formulario-panel");
        VBox.setVgrow(panel, Priority.ALWAYS);

        contenedorRegistroSeleccionado.getChildren().setAll(panel);
    }

    /** Indica si el visor ampliado de la portada está abierto. */
    public boolean estaVisorPortadaAbierto() {
        return capaVisorPortada.isVisible();
    }

    /** Cierra el visor ampliado de la portada y restaura el foco. */
    public void cerrarVisorPortada() {
        if (animacionVisor != null) {
            animacionVisor.stop();
            animacionVisor = null;
        }
        imagenAmpliada.fitWidthProperty().unbind();
        imagenAmpliada.fitHeightProperty().unbind();
        imagenAmpliada.setImage(null);
        boolean estabaVisible = capaVisorPortada.isVisible();
        capaVisorPortada.setVisible(false);
        capaVisorPortada.setManaged(false);
        if (estabaVisible && origenFocoVisor != null && origenFocoVisor.getScene() != null) {
            origenFocoVisor.requestFocus();
        }
        origenFocoVisor = null;
    }

    private void abrirVisorPortada(Image imagen, String titulo, Node origenFoco) {
        if (imagen == null) {
            return;
        }
        if (animacionVisor != null) {
            animacionVisor.stop();
            animacionVisor = null;
        }
        origenFocoVisor = origenFoco;
        tituloVisor.setText(titulo == null ? "" : titulo);
        imagenAmpliada.setImage(imagen);

        imagenAmpliada.fitWidthProperty().unbind();
        imagenAmpliada.fitHeightProperty().unbind();
        imagenAmpliada.fitWidthProperty().bind(Bindings.createDoubleBinding(
                () -> Math.min(Math.max(240, getWidth() - 120), imagen.getWidth() * 2.0),
                widthProperty()));
        imagenAmpliada.fitHeightProperty().bind(Bindings.createDoubleBinding(
                () -> Math.min(Math.max(220, getHeight() - 160), imagen.getHeight() * 2.0),
                heightProperty()));

        capaVisorPortada.setOpacity(0);
        capaVisorPortada.setVisible(true);
        capaVisorPortada.setManaged(true);

        animacionVisor = new FadeTransition(DURACION_VISOR, capaVisorPortada);
        animacionVisor.setFromValue(0);
        animacionVisor.setToValue(1);
        animacionVisor.setOnFinished(evento -> animacionVisor = null);
        animacionVisor.play();

        botonCerrarVisor.requestFocus();
    }

    private VBox crearGrupoCampo(String textoEtiqueta, Node contenido, Node nodoDestinoEtiqueta) {
        Label etiqueta = new Label(textoEtiqueta);
        etiqueta.getStyleClass().add("etiqueta-campo");
        etiqueta.setLabelFor(nodoDestinoEtiqueta);
        return new VBox(5, etiqueta, contenido);
    }

    private void mostrarError(Label etiqueta, String mensaje, Node enfocar) {
        etiqueta.setText(mensaje);
        etiqueta.setVisible(true);
        etiqueta.setManaged(true);
        if (enfocar != null) {
            enfocar.requestFocus();
        }
    }

    private void ocultarError(Label etiqueta) {
        etiqueta.setText("");
        etiqueta.setVisible(false);
        etiqueta.setManaged(false);
    }

    private void alEditarObra() {
        alEditarObraCallback.accept(obraActual);
    }

    private void alBorrarObra() {
        boolean confirmar = ConfirmDialog.show(
                obtenerVentana(),
                "¿Borrar la obra?",
                "Se borrarán también todos sus registros y sus relaciones con categorías, franquicias y formatos.",
                "Cancelar",
                "Borrar obra",
                true);
        if (confirmar) {
            artworkService.delete(artworkId);
            alVolver.run();
        }
    }

    private void alAnadirRegistro() {
        if (reviewService.isCurrentlyPending(artworkId)) {
            return;
        }
        alAnadirRegistroCallback.accept(obraActual);
    }

    private Window obtenerVentana() {
        return getScene() != null ? getScene().getWindow() : null;
    }
}
