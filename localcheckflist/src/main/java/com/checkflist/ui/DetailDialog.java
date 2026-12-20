package com.checkflist.ui;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.checkflist.model.Artwork;
import com.checkflist.model.Category;
import com.checkflist.model.Franchise;
import com.checkflist.model.ReviewState;
import com.checkflist.service.ArtworkService;
import com.checkflist.service.ReviewRecord;
import com.checkflist.service.ReviewService;

import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * Ficha modal de una obra con cabecera detallada, acciones rápidas de estado,
 * listado de registros, edición y borrado de obra.
 */
public class DetailDialog extends Stage {

    private static final double ANCHO_PREFERIDO = 640;
    private static final double ALTO_PREFERIDO = 620;

    private final ArtworkService artworkService;
    private final ReviewService reviewService;
    private final int artworkId;

    private final VBox contenedorCabecera = new VBox();
    private final FlowPane filaEstado = new FlowPane(8, 8);
    private final VBox listaRegistros = new VBox(10);

    private Artwork obraActual;

    /**
     * Crea la ficha modal para la obra indicada.
     *
     * @param owner ventana propietaria
     * @param artworkService servicio de obras
     * @param reviewService servicio de registros
     * @param artworkId identificador de la obra
     */
    public DetailDialog(
            Window owner,
            ArtworkService artworkService,
            ReviewService reviewService,
            int artworkId) {
        this.artworkService = Objects.requireNonNull(artworkService, "El servicio de obras es obligatorio");
        this.reviewService = Objects.requireNonNull(reviewService, "El servicio de registros es obligatorio");
        this.artworkId = artworkId;

        initModality(Modality.APPLICATION_MODAL);
        if (owner != null) {
            initOwner(owner);
        }

        BorderPane raiz = construirEstructura();
        Scene scene = new Scene(raiz, ANCHO_PREFERIDO, ALTO_PREFERIDO);
        ThemeManager.apply(scene, this);
        setScene(scene);

        setMinWidth(540);
        setMinHeight(460);

        scene.addEventFilter(KeyEvent.KEY_PRESSED, evento -> {
            if (evento.getCode() == KeyCode.ESCAPE) {
                evento.consume();
                close();
            }
        });

        refrescar();
    }

    private BorderPane construirEstructura() {
        Label tituloRegistros = new Label("Registros");
        tituloRegistros.getStyleClass().add("subtitulo-seccion");

        VBox cuerpo = new VBox(16,
                contenedorCabecera,
                filaEstado,
                new VBox(10, tituloRegistros, listaRegistros));
        cuerpo.getStyleClass().add("ficha-cuerpo");

        ScrollPane scroll = new ScrollPane(cuerpo);
        scroll.setFitToWidth(true);
        scroll.setFocusTraversable(false);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.getStyleClass().add("zona-desplazamiento");

        BorderPane raiz = new BorderPane();
        raiz.setCenter(scroll);
        raiz.setBottom(construirPie());
        return raiz;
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

        Button botonAnadirRegistro = new Button("Añadir registro");
        botonAnadirRegistro.getStyleClass().add("boton-principal");
        botonAnadirRegistro.setDefaultButton(true);
        botonAnadirRegistro.setAccessibleText("Añadir un nuevo registro a esta obra");
        botonAnadirRegistro.setOnAction(evento -> alAnadirRegistro());

        Button botonCerrar = new Button("Cerrar");
        botonCerrar.setCancelButton(true);
        botonCerrar.setOnAction(evento -> close());

        HBox pie = new HBox(8, botonBorrarObra, espaciador, botonEditarObra, botonAnadirRegistro, botonCerrar);
        pie.setAlignment(Pos.CENTER_LEFT);
        pie.getStyleClass().add("ficha-pie");
        return pie;
    }

    /** Vuelve a consultar los servicios y actualiza toda la ficha. */
    public void refrescar() {
        Optional<Artwork> optObra = artworkService.findById(artworkId);
        if (optObra.isEmpty()) {
            close();
            return;
        }
        obraActual = optObra.get();
        setTitle(obraActual.getTitle());

        actualizarCabecera();
        actualizarBotonesEstado();
        actualizarListaRegistros();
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

        HBox cabecera = new HBox(16, portada, columnaDatos);
        cabecera.setAlignment(Pos.TOP_LEFT);
        cabecera.getStyleClass().add("ficha-cabecera");

        contenedorCabecera.getChildren().setAll(cabecera);
    }

    private void actualizarBotonesEstado() {
        filaEstado.getChildren().clear();

        if (!reviewService.hasState(artworkId, ReviewState.PENDING)) {
            Button botonPendiente = new Button("Marcar pendiente");
            botonPendiente.setOnAction(evento -> {
                reviewService.markPending(artworkId);
                refrescar();
            });
            filaEstado.getChildren().add(botonPendiente);
        }

        if (!reviewService.hasState(artworkId, ReviewState.WATCHING)) {
            Button botonEnCurso = new Button("Marcar en curso");
            botonEnCurso.setOnAction(evento -> {
                reviewService.markWatching(artworkId);
                refrescar();
            });
            filaEstado.getChildren().add(botonEnCurso);
        }

        Button botonTerminada = new Button("Marcar terminada");
        botonTerminada.getStyleClass().add("boton-principal");
        botonTerminada.setOnAction(evento -> {
            reviewService.markDone(artworkId);
            refrescar();
        });
        filaEstado.getChildren().add(botonTerminada);
    }

    private void actualizarListaRegistros() {
        List<ReviewRecord> registros = reviewService.listByArtwork(artworkId);
        if (registros.isEmpty()) {
            Label vacio = new Label("Sin registros todavía.");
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

    private void alEditarObra() {
        Optional<Artwork> editada = ArtworkFormDialog.forEdit(this, artworkService, obraActual).showAndReturn();
        if (editada.isPresent()) {
            refrescar();
        }
    }

    private void alBorrarObra() {
        boolean confirmar = ConfirmDialog.show(
                this,
                "¿Borrar la obra?",
                "Se borrarán también todos sus registros y sus relaciones con categorías, franquicias y formatos.",
                "Cancelar",
                "Borrar obra",
                true);
        if (confirmar) {
            artworkService.delete(artworkId);
            close();
        }
    }

    private void alAnadirRegistro() {
        Optional<ReviewRecord> creado = RecordFormDialog.forCreate(this, reviewService, obraActual).showAndReturn();
        if (creado.isPresent()) {
            refrescar();
        }
    }

    private void alEditarRegistro(ReviewRecord registro) {
        Optional<ReviewRecord> editado = RecordFormDialog
                .forEdit(this, reviewService, obraActual, registro)
                .showAndReturn();
        if (editado.isPresent()) {
            refrescar();
        }
    }
}
