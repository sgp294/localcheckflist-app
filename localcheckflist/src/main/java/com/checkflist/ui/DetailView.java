package com.checkflist.ui;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiConsumer;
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
 * Vista integrada de detalle de una obra que se muestra en el área principal
 * inferior. Si la obra está pendiente o en curso, abre su último registro
 * integrado y editable directamente en la ficha, e impide añadir otro hasta
 * completarlo o borrarlo.
 */
public class DetailView extends StackPane {

    private static final double ANCHO_MAXIMO_CONTENIDO = 820;
    private static final Duration DURACION_VISOR = Duration.millis(140);

    private final ArtworkService artworkService;
    private final ReviewService reviewService;
    private final int artworkId;
    private final Runnable alVolver;
    private final Consumer<Artwork> alEditarObraCallback;
    private final Consumer<Artwork> alAnadirRegistroCallback;
    private final BiConsumer<Artwork, ReviewRecord> alEditarRegistroCallback;

    private final BorderPane contenidoPrincipal = new BorderPane();
    private final VBox contenedorCabecera = new VBox();
    private final VBox contenedorRegistroActivo = new VBox();
    private final Label tituloListaRegistros = new Label("Registros");
    private final VBox listaRegistros = new VBox(10);
    private final Button botonAnadirRegistro = new Button("Añadir registro");
    private final Label avisoPendiente = new Label();

    private final StackPane capaVisorPortada = new StackPane();
    private final Label tituloVisor = new Label();
    private final Button botonCerrarVisor = new Button("Cerrar");
    private final ImageView imagenAmpliada = new ImageView();
    private FadeTransition animacionVisor;
    private Node origenFocoVisor;

    private Artwork obraActual;

    /**
     * Crea la vista integrada de ficha para la obra indicada.
     *
     * @param artworkService servicio de obras
     * @param reviewService servicio de registros
     * @param artworkId identificador de la obra
     * @param alVolver acción para regresar a la lista anterior
     */
    public DetailView(
            ArtworkService artworkService,
            ReviewService reviewService,
            int artworkId,
            Runnable alVolver,
            Consumer<Artwork> alEditarObra,
            Consumer<Artwork> alAnadirRegistro,
            BiConsumer<Artwork, ReviewRecord> alEditarRegistro) {
        this.artworkService = Objects.requireNonNull(artworkService, "El servicio de obras es obligatorio");
        this.reviewService = Objects.requireNonNull(reviewService, "El servicio de registros es obligatorio");
        this.artworkId = artworkId;
        this.alVolver = Objects.requireNonNull(alVolver, "La acción de volver es obligatoria");
        this.alEditarObraCallback = Objects.requireNonNull(alEditarObra, "La acción de editar obra es obligatoria");
        this.alAnadirRegistroCallback = Objects.requireNonNull(alAnadirRegistro, "La acción de añadir registro es obligatoria");
        this.alEditarRegistroCallback = Objects.requireNonNull(alEditarRegistro, "La acción de editar registro es obligatoria");

        construirEstructura();
        refrescar();
    }

    private void construirEstructura() {
        Button botonVolver = new Button("← Volver");
        botonVolver.setAccessibleText("Volver a la lista de obras");
        botonVolver.setOnAction(evento -> alVolver.run());

        HBox barraNavegacion = new HBox(botonVolver);
        barraNavegacion.setAlignment(Pos.CENTER_LEFT);

        tituloListaRegistros.getStyleClass().add("subtitulo-seccion");

        avisoPendiente.getStyleClass().add("texto-atenuado");
        avisoPendiente.setWrapText(true);

        VBox cuerpo = new VBox(16,
                barraNavegacion,
                contenedorCabecera,
                contenedorRegistroActivo,
                new VBox(10, tituloListaRegistros, listaRegistros));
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

        contenidoPrincipal.setCenter(scroll);
        contenidoPrincipal.setBottom(construirPie());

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

    private HBox construirPie() {
        Button botonBorrarObra = new Button("Borrar obra");
        botonBorrarObra.getStyleClass().add("boton-peligro");
        botonBorrarObra.setAccessibleText("Borrar esta obra y todos sus registros");
        botonBorrarObra.setOnAction(evento -> alBorrarObra());

        Region espaciador = new Region();
        HBox.setHgrow(espaciador, Priority.ALWAYS);

        Button botonEditarObra = new Button("Editar obra");
        botonEditarObra.setAccessibleText("Editar datos de la obra");
        botonEditarObra.setOnAction(evento -> alEditarObra());

        botonAnadirRegistro.getStyleClass().add("boton-principal");
        botonAnadirRegistro.setAccessibleText("Añadir un nuevo registro a esta obra");
        botonAnadirRegistro.setOnAction(evento -> alAnadirRegistro());

        HBox contenidoPie = new HBox(8, botonBorrarObra, espaciador, botonEditarObra, botonAnadirRegistro);
        contenidoPie.setAlignment(Pos.CENTER_LEFT);
        contenidoPie.setMaxWidth(ANCHO_MAXIMO_CONTENIDO);
        HBox.setHgrow(contenidoPie, Priority.ALWAYS);

        HBox pie = new HBox(contenidoPie);
        pie.setAlignment(Pos.CENTER);
        pie.getStyleClass().add("ficha-pie");
        return pie;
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

        Optional<ReviewRecord> registroActivo = reviewService.getActivePendingRecord(artworkId);

        actualizarCabecera();
        actualizarRegistroActivo(registroActivo);
        actualizarListaRegistros(registroActivo);
    }

    private void actualizarCabecera() {
        CoverView portada = new CoverView(
                obraActual.getTitle(),
                obraActual.getType(),
                obraActual.getImage(),
                CoverView.Size.DETAIL);

        Label titulo = new Label(obraActual.getTitle());
        titulo.getStyleClass().add("titulo-modal");
        titulo.setWrapText(true);

        int veces = reviewService.countTimes(artworkId);
        Label resumenTipo = new Label(
                Formats.formatArtworkType(obraActual.getType()) + " · " + Formats.formatTimes(veces));
        resumenTipo.getStyleClass().add("texto-atenuado");

        VBox columnaDatos = new VBox(6, titulo, resumenTipo);
        columnaDatos.setAlignment(Pos.TOP_LEFT);
        HBox.setHgrow(columnaDatos, Priority.ALWAYS);

        String detalles = Formats.formatArtworkDetails(obraActual);
        if (!detalles.isEmpty()) {
            Label lineaDetalles = new Label(detalles);
            lineaDetalles.getStyleClass().add("texto-atenuado");
            lineaDetalles.setWrapText(true);
            columnaDatos.getChildren().add(lineaDetalles);
        }

        FlowPane etiquetas = new FlowPane(6, 6);
        etiquetas.setAlignment(Pos.CENTER_LEFT);
        if (obraActual.getCategories() != null) {
            for (Category categoria : obraActual.getCategories()) {
                Label chip = new Label(categoria.getCategory());
                chip.getStyleClass().add("chip-categoria");
                etiquetas.getChildren().add(chip);
            }
        }
        if (obraActual.getFranchises() != null) {
            for (Franchise franquicia : obraActual.getFranchises()) {
                Label chip = new Label(franquicia.getFranchise());
                chip.getStyleClass().add("chip-franquicia");
                etiquetas.getChildren().add(chip);
            }
        }
        if (!etiquetas.getChildren().isEmpty()) {
            columnaDatos.getChildren().add(etiquetas);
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

        HBox cabecera = new HBox(16, nodoPortada, columnaDatos);
        cabecera.setAlignment(Pos.TOP_LEFT);
        cabecera.getStyleClass().add("ficha-cabecera");

        contenedorCabecera.getChildren().setAll(cabecera);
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

    private void actualizarRegistroActivo(Optional<ReviewRecord> registroActivoOpt) {
        if (registroActivoOpt.isEmpty()) {
            contenedorRegistroActivo.getChildren().clear();
            contenedorRegistroActivo.setVisible(false);
            contenedorRegistroActivo.setManaged(false);
            botonAnadirRegistro.setDisable(false);
            botonAnadirRegistro.setTooltip(null);
            return;
        }

        ReviewRecord activo = registroActivoOpt.get();
        botonAnadirRegistro.setDisable(true);
        botonAnadirRegistro.setTooltip(
                new Tooltip("Completa o borra el registro actual antes de añadir otro."));

        String tituloTexto = activo.state() == ReviewState.WATCHING
                ? "Registro en curso"
                : "Registro pendiente";
        Label tituloPanel = new Label(tituloTexto);
        tituloPanel.getStyleClass().add("subtitulo-seccion");

        avisoPendiente.setText("Edita este registro aquí. No puedes añadir otro mientras siga pendiente o en curso.");

        StateSelector selectorEstado = new StateSelector();
        selectorEstado.setState(activo.state());

        PartialDateField campoInicio = new PartialDateField();
        campoInicio.setDateValue(activo.beginDate());

        PartialDateField campoFin = new PartialDateField();
        campoFin.setDateValue(activo.endDate());

        StarRatingControl selectorValoracion = new StarRatingControl();
        selectorValoracion.setRating(activo.rating());

        TextArea areaResena = new TextArea(activo.review());
        areaResena.setPrefRowCount(3);
        areaResena.setWrapText(true);
        areaResena.setPromptText("Escribe tu reseña o notas personales (opcional)");

        Label errorPanel = new Label();
        errorPanel.getStyleClass().add("mensaje-error");
        errorPanel.setWrapText(true);
        errorPanel.setVisible(false);
        errorPanel.setManaged(false);

        selectorEstado.setOnChange(() -> {
            ocultarError(errorPanel);
            String hoy = LocalDate.now().toString();
            if (selectorEstado.getState() == ReviewState.WATCHING && campoInicio.getDateValue().isEmpty()) {
                campoInicio.setDateValue(hoy);
            } else if (selectorEstado.getState() == ReviewState.DONE && campoFin.getDateValue().isEmpty()) {
                campoFin.setDateValue(hoy);
            }
        });
        campoInicio.setOnChange(() -> ocultarError(errorPanel));
        campoFin.setOnChange(() -> ocultarError(errorPanel));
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
            reviewService.delete(activo.id());
            refrescar();
        });

        Region espaciador = new Region();
        HBox.setHgrow(espaciador, Priority.ALWAYS);

        Button botonGuardar = new Button("Guardar cambios");
        botonGuardar.getStyleClass().add("boton-principal");
        botonGuardar.setOnAction(evento -> {
            ocultarError(errorPanel);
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
                    activo.id(),
                    selectorEstado.getState(),
                    campoInicio.getDateValue(),
                    campoFin.getDateValue(),
                    selectorValoracion.getRating(),
                    areaResena.getText() == null ? "" : areaResena.getText().trim());
            refrescar();
        });

        HBox filaBotones = new HBox(8, botonBorrar, espaciador, botonGuardar);
        filaBotones.setAlignment(Pos.CENTER_LEFT);

        VBox panel = new VBox(12,
                new VBox(2, tituloPanel, avisoPendiente),
                crearGrupoCampo("Estado", selectorEstado, selectorEstado.getFocusControl()),
                rejillaFechas,
                crearGrupoCampo("Valoración", selectorValoracion, selectorValoracion.getFocusControl()),
                crearGrupoCampo("Reseña privada", areaResena, areaResena),
                errorPanel,
                filaBotones);
        panel.getStyleClass().add("formulario-panel");

        contenedorRegistroActivo.getChildren().setAll(panel);
        contenedorRegistroActivo.setVisible(true);
        contenedorRegistroActivo.setManaged(true);
    }

    private void actualizarListaRegistros(Optional<ReviewRecord> registroActivoOpt) {
        List<ReviewRecord> registros = reviewService.listByArtwork(artworkId);
        if (registroActivoOpt.isPresent()) {
            int activoId = registroActivoOpt.get().id();
            registros = registros.stream()
                    .filter(r -> r.id() != activoId)
                    .toList();
            tituloListaRegistros.setText("Registros anteriores");
        } else {
            tituloListaRegistros.setText("Registros");
        }

        if (registros.isEmpty()) {
            Label vacio = new Label(registroActivoOpt.isPresent()
                    ? "Sin registros anteriores."
                    : "Sin registros todavía.");
            vacio.getStyleClass().add("texto-atenuado");
            listaRegistros.getChildren().setAll(vacio);
            return;
        }

        listaRegistros.getChildren().clear();
        for (ReviewRecord registro : registros) {
            listaRegistros.getChildren().add(crearCajaRegistro(registro));
        }
    }

    private VBox crearCajaRegistro(ReviewRecord registro) {
        Label estado = new Label(Formats.formatReviewState(registro.state()));
        estado.getStyleClass().add("registro-estado");

        Region espaciador = new Region();
        HBox.setHgrow(espaciador, Priority.ALWAYS);

        Label fechas = new Label(Formats.formatRecordDateRange(registro));
        fechas.getStyleClass().add("texto-atenuado");

        HBox filaSuperior = new HBox(8, estado, espaciador, fechas);
        filaSuperior.setAlignment(Pos.CENTER_LEFT);

        VBox caja = new VBox(6, filaSuperior);
        caja.getStyleClass().add("caja-registro");

        if (registro.rating() != null) {
            Label valoracion = new Label("★ " + registro.rating() + "/10");
            valoracion.getStyleClass().add("tarjeta-valoracion");
            caja.getChildren().add(valoracion);
        } else {
            Label sinValoracion = new Label("Sin valoración");
            sinValoracion.getStyleClass().add("texto-atenuado");
            caja.getChildren().add(sinValoracion);
        }

        if (!registro.review().isBlank()) {
            Label resena = new Label(registro.review());
            resena.getStyleClass().add("registro-resena");
            resena.setWrapText(true);
            caja.getChildren().add(resena);
        }

        String contextoRegistro = Formats.formatReviewState(registro.state())
                + ", " + Formats.formatRecordDateRange(registro);

        Button botonEditar = new Button("Editar");
        botonEditar.setAccessibleText("Editar registro: " + contextoRegistro);
        botonEditar.setOnAction(evento -> alEditarRegistro(registro));

        Button botonBorrar = new Button("Borrar");
        botonBorrar.getStyleClass().add("boton-peligro");
        botonBorrar.setAccessibleText("Borrar registro: " + contextoRegistro);
        botonBorrar.setOnAction(evento -> {
            reviewService.delete(registro.id());
            refrescar();
        });

        HBox acciones = new HBox(8, botonEditar, botonBorrar);
        acciones.setAlignment(Pos.CENTER_RIGHT);
        caja.getChildren().add(acciones);

        return caja;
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

    private void alEditarRegistro(ReviewRecord registro) {
        alEditarRegistroCallback.accept(obraActual, registro);
    }

    private Window obtenerVentana() {
        return getScene() != null ? getScene().getWindow() : null;
    }
}
