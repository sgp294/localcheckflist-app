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
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/**
 * Vista integrada de detalle de una obra que se muestra en el área principal
 * inferior (donde aparecen las listas), con botón para volver a la vista
 * anterior, acciones rápidas de estado, registros, edición y borrado.
 */
public class DetailView extends BorderPane {

    private static final double ANCHO_MAXIMO_CONTENIDO = 820;

    private final ArtworkService artworkService;
    private final ReviewService reviewService;
    private final int artworkId;
    private final Runnable alVolver;

    private final VBox contenedorCabecera = new VBox();
    private final FlowPane filaEstado = new FlowPane(8, 8);
    private final VBox listaRegistros = new VBox(10);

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
            Runnable alVolver) {
        this.artworkService = Objects.requireNonNull(artworkService, "El servicio de obras es obligatorio");
        this.reviewService = Objects.requireNonNull(reviewService, "El servicio de registros es obligatorio");
        this.artworkId = artworkId;
        this.alVolver = Objects.requireNonNull(alVolver, "La acción de volver es obligatoria");

        construirEstructura();
        refrescar();
    }

    private void construirEstructura() {
        Button botonVolver = new Button("← Volver");
        botonVolver.setAccessibleText("Volver a la lista de obras");
        botonVolver.setOnAction(evento -> alVolver.run());

        HBox barraNavegacion = new HBox(botonVolver);
        barraNavegacion.setAlignment(Pos.CENTER_LEFT);

        Label tituloRegistros = new Label("Registros");
        tituloRegistros.getStyleClass().add("subtitulo-seccion");

        VBox cuerpo = new VBox(16,
                barraNavegacion,
                contenedorCabecera,
                filaEstado,
                new VBox(10, tituloRegistros, listaRegistros));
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
        setBottom(construirPie());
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
        Optional<Artwork> optObra = artworkService.findById(artworkId);
        if (optObra.isEmpty()) {
            alVolver.run();
            return;
        }
        obraActual = optObra.get();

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
        Optional<Artwork> editada = ArtworkFormDialog
                .forEdit(obtenerVentana(), artworkService, obraActual)
                .showAndReturn();
        if (editada.isPresent()) {
            refrescar();
        }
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
        Optional<ReviewRecord> creado = RecordFormDialog
                .forCreate(obtenerVentana(), reviewService, obraActual)
                .showAndReturn();
        if (creado.isPresent()) {
            refrescar();
        }
    }

    private void alEditarRegistro(ReviewRecord registro) {
        Optional<ReviewRecord> editado = RecordFormDialog
                .forEdit(obtenerVentana(), reviewService, obraActual, registro)
                .showAndReturn();
        if (editado.isPresent()) {
            refrescar();
        }
    }

    private Window obtenerVentana() {
        return getScene() != null ? getScene().getWindow() : null;
    }
}
