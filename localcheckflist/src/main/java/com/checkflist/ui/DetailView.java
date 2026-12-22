package com.checkflist.ui;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

import com.checkflist.model.Artwork;
import com.checkflist.model.AudioVisual;
import com.checkflist.model.Book;
import com.checkflist.model.Category;
import com.checkflist.model.Franchise;
import com.checkflist.model.ReviewState;
import com.checkflist.model.Videogame;
import com.checkflist.service.ArtworkService;
import com.checkflist.service.ReviewRecord;
import com.checkflist.service.ReviewService;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/**
 * Vista integrada maestro-detalle de una obra: lista desplazable de registros
 * a la izquierda (con «Añadir registro» encima) y ficha de obra + editor del
 * registro seleccionado a la derecha.
 */
public class DetailView extends StackPane {

    private static final double ANCHO_COLUMNA_REGISTROS = 270;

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
    private final CoverLightbox visorPortada = new CoverLightbox();

    private Artwork obraActual;
    private Integer registroSeleccionadoId;
    private boolean editandoRegistroCompletado;

    /** Crea la vista integrada maestro-detalle para la obra indicada. */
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

        botonAnadirRegistro.getStyleClass().add("boton-principal");
        botonAnadirRegistro.setMaxWidth(Double.MAX_VALUE);
        botonAnadirRegistro.setAccessibleText("Añadir un nuevo registro a esta obra");
        botonAnadirRegistro.setOnAction(evento -> alAnadirRegistro());

        tituloListaRegistros.getStyleClass().add("subtitulo-seccion");

        ScrollPane scrollRegistros = UiUtils.createVerticalScroll(listaRegistros, false);
        VBox.setVgrow(scrollRegistros, Priority.ALWAYS);

        VBox columnaIzquierda = new VBox(10, botonAnadirRegistro, tituloListaRegistros, scrollRegistros, botonVolver);
        columnaIzquierda.setMinWidth(ANCHO_COLUMNA_REGISTROS);
        columnaIzquierda.setPrefWidth(ANCHO_COLUMNA_REGISTROS);
        columnaIzquierda.setMaxWidth(ANCHO_COLUMNA_REGISTROS);
        columnaIzquierda.setMinHeight(0);

        VBox.setVgrow(contenedorRegistroSeleccionado, Priority.ALWAYS);
        contenedorCabecera.setMinHeight(Region.USE_PREF_SIZE);

        VBox columnaDerecha = new VBox(12, contenedorCabecera, contenedorRegistroSeleccionado);
        columnaDerecha.setMinWidth(0);

        ScrollPane scrollDerecha = UiUtils.createVerticalScroll(columnaDerecha, true);
        scrollDerecha.setMinWidth(0);
        HBox.setHgrow(scrollDerecha, Priority.ALWAYS);

        HBox maestroDetalle = new HBox(16, columnaIzquierda, scrollDerecha);
        maestroDetalle.getStyleClass().add("ficha-maestro-detalle");
        maestroDetalle.setMinHeight(0);

        contenidoPrincipal.setCenter(maestroDetalle);
        getChildren().setAll(contenidoPrincipal, visorPortada);
    }

    /** Vuelve a consultar los servicios y actualiza toda la ficha. */
    public void refrescar() {
        visorPortada.close();
        Optional<Artwork> optObra = artworkService.findById(artworkId);
        if (optObra.isEmpty()) {
            alVolver.run();
            return;
        }
        obraActual = optObra.get();

        List<ReviewRecord> registros = reviewService.listByArtwork(artworkId);
        Optional<ReviewRecord> registroActivo = reviewService.getActivePendingRecord(artworkId);

        botonAnadirRegistro.setDisable(registroActivo.isPresent());
        botonAnadirRegistro.setTooltip(registroActivo.isPresent()
                ? new Tooltip("Completa o borra el registro actual antes de añadir otro.")
                : null);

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

        int veces = reviewService.countTimes(artworkId);
        portada.addCornerBadge(
                Formats.formatTimes(veces),
                Pos.BOTTOM_RIGHT,
                Insets.EMPTY,
                "chip-tipo",
                "chip-veces-portada");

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
                    visorPortada.open(portada.getLoadedImage(), obraActual.getTitle(), this, botonPortada));
            nodoPortada = botonPortada;
        }

        Label titulo = new Label(obraActual.getTitle());
        titulo.getStyleClass().add("titulo-modal");
        titulo.setWrapText(true);

        StringBuilder resumen = new StringBuilder()
                .append(Formats.formatArtworkType(obraActual.getType()));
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

        crearBloqueOrigen(obraActual).ifPresent(columnaDatos.getChildren()::add);

        Button botonEditarObra = new Button("Editar obra");
        botonEditarObra.setMaxWidth(Double.MAX_VALUE);
        botonEditarObra.setAccessibleText("Editar datos de la obra");
        botonEditarObra.setOnAction(evento -> alEditarObraCallback.accept(obraActual));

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
        cabecera.getStyleClass().add("formulario-panel");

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

    private Optional<VBox> crearBloqueOrigen(Artwork obra) {
        if (obra instanceof AudioVisual audioVisual && audioVisual.getWhereToSee() != null) {
            List<Node> pills = audioVisual.getWhereToSee().stream()
                    .filter(s -> s != null && s.getWhereToSee() != null && !s.getWhereToSee().isBlank())
                    .<Node>map(s -> PlatformBadge.createPill(s.getWhereToSee(), s.getImage()))
                    .toList();
            return pills.isEmpty() ? Optional.empty() : Optional.of(crearBloqueInsignias("Dónde ver", pills));
        }
        if (obra instanceof Videogame videogame && videogame.getPlatform() != null) {
            List<Node> pills = videogame.getPlatform().stream()
                    .filter(p -> p != null && p.getGameplatform() != null && !p.getGameplatform().isBlank())
                    .<Node>map(p -> PlatformBadge.createPill(p.getGameplatform(), p.getImage()))
                    .toList();
            return pills.isEmpty() ? Optional.empty() : Optional.of(crearBloqueInsignias("Jugado en", pills));
        }
        if (obra instanceof Book book && book.getFormats() != null) {
            List<Node> pills = book.getFormats().stream()
                    .filter(Objects::nonNull)
                    .<Node>map(PlatformBadge::createBookFormatPill)
                    .toList();
            return pills.isEmpty() ? Optional.empty() : Optional.of(crearBloqueInsignias("Formatos", pills));
        }
        return Optional.empty();
    }

    private VBox crearBloqueInsignias(String etiqueta, List<? extends Node> insignias) {
        Label label = new Label(etiqueta);
        label.getStyleClass().add("texto-secundario");
        FlowPane fila = new FlowPane(6, 6);
        fila.setAlignment(Pos.CENTER_LEFT);
        fila.getChildren().setAll(insignias);
        return new VBox(4, label, fila);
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
        valoracion.getStyleClass().add(registro.rating() != null ? "tarjeta-valoracion" : "texto-secundario");
        valoracion.setMinWidth(Region.USE_PREF_SIZE);

        HBox filaSuperior = new HBox(6, estado, espaciador, valoracion);
        filaSuperior.setAlignment(Pos.CENTER_LEFT);

        Label fechas = new Label(Formats.formatRecordDateRange(registro));
        fechas.getStyleClass().add("texto-secundario");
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
        item.getStyleClass().add("item-lista-lateral");
        if (registroSeleccionadoId != null && registro.id() == registroSeleccionadoId) {
            item.getStyleClass().add("item-lista-lateral-seleccionado");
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
        Label tituloPanel = new Label(switch (registro.state()) {
            case WATCHING -> "Registro en curso";
            case PENDING -> "Registro pendiente";
            case DONE -> "Registro terminado";
        });
        tituloPanel.getStyleClass().add("subtitulo-seccion");

        RecordEditorPane editor = new RecordEditorPane();
        editor.loadRecord(registro);
        editor.setReadOnly(bloqueado);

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
                Optional<RecordEditorPane.Values> valoresOpt = editor.validateAndCollect();
                if (valoresOpt.isEmpty()) {
                    return;
                }
                RecordEditorPane.Values valores = valoresOpt.get();
                boolean pasaAPendiente = valores.state() == ReviewState.PENDING
                        || valores.state() == ReviewState.WATCHING;
                if (pasaAPendiente
                        && registroActivoOpt.isPresent()
                        && registroActivoOpt.get().id() != registro.id()) {
                    editor.showError(
                            "Ya existe otro registro pendiente o en curso en esta obra. Complétalo o bórralo antes.",
                            editor.getStateFocusControl());
                    return;
                }
                reviewService.update(
                        registro.id(),
                        valores.state(),
                        valores.beginDate(),
                        valores.endDate(),
                        valores.rating(),
                        valores.review());
                registroSeleccionadoId = registro.id();
                editandoRegistroCompletado = false;
                refrescar();
            });
            filaBotones.getChildren().add(botonGuardar);
        }

        VBox panel = new VBox(10, tituloPanel, editor, filaBotones);
        panel.getStyleClass().add("formulario-panel");
        VBox.setVgrow(panel, Priority.ALWAYS);
        contenedorRegistroSeleccionado.getChildren().setAll(panel);
    }

    /** Indica si el visor ampliado de la portada está abierto. */
    public boolean estaVisorPortadaAbierto() {
        return visorPortada.isOpen();
    }

    /** Cierra el visor ampliado de la portada y restaura el foco. */
    public void cerrarVisorPortada() {
        visorPortada.close();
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
