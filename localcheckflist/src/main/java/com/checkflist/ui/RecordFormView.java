package com.checkflist.ui;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

import com.checkflist.model.Artwork;
import com.checkflist.model.ReviewState;
import com.checkflist.service.ArtworkService;
import com.checkflist.service.RepeatAction;
import com.checkflist.service.ReviewRecord;
import com.checkflist.service.ReviewService;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.util.StringConverter;

/**
 * Vista integrada en la ventana principal para crear o editar un registro de
 * consumo. Cuando se abre desde el catálogo permite elegir una obra existente o
 * abrir la vista integrada de nueva obra sin perder lo escrito.
 */
public class RecordFormView extends BorderPane {

    private static final double ANCHO_MAXIMO_CONTENIDO = 720;

    private final ArtworkService artworkService;
    private final ReviewService reviewService;
    private final ReviewState defaultState;
    private final boolean modoCatalogo;
    private final ReviewRecord registroExistente;
    private final Runnable alSolicitarNuevaObra;
    private final Consumer<ReviewRecord> alGuardar;
    private final Runnable alVolver;

    private Artwork obraSeleccionada;
    private ComboBox<Artwork> desplegableObra;
    private final StateSelector selectorEstado = new StateSelector();
    private final PartialDateField campoInicio = new PartialDateField();
    private final PartialDateField campoFin = new PartialDateField();
    private final StarRatingControl selectorValoracion = new StarRatingControl();
    private final TextArea areaResena = new TextArea();
    private final Label etiquetaError = new Label();
    private final Button botonGuardar = new Button("Guardar registro");

    private boolean actualizandoObras;

    private RecordFormView(
            ArtworkService artworkService,
            ReviewService reviewService,
            Artwork artwork,
            ReviewState defaultState,
            boolean modoCatalogo,
            ReviewRecord registroExistente,
            Runnable alSolicitarNuevaObra,
            Consumer<ReviewRecord> alGuardar,
            Runnable alVolver) {
        this.artworkService = artworkService;
        this.reviewService = Objects.requireNonNull(reviewService, "El servicio de registros es obligatorio");
        this.obraSeleccionada = artwork;
        this.defaultState = defaultState == null ? ReviewState.DONE : defaultState;
        this.modoCatalogo = modoCatalogo;
        this.registroExistente = registroExistente;
        this.alSolicitarNuevaObra = alSolicitarNuevaObra;
        this.alGuardar = Objects.requireNonNull(alGuardar, "El callback de guardado es obligatorio");
        this.alVolver = Objects.requireNonNull(alVolver, "El callback de volver es obligatorio");

        construirEstructura();
    }

    /** Abre la vista desde el catálogo permitiendo elegir obra o crear una nueva. */
    public static RecordFormView forCreateFromCatalog(
            ArtworkService artworkService,
            ReviewService reviewService,
            ReviewState defaultState,
            Runnable alSolicitarNuevaObra,
            Consumer<ReviewRecord> alGuardar,
            Runnable alVolver) {
        Objects.requireNonNull(artworkService, "El servicio de obras es obligatorio");
        return new RecordFormView(
                artworkService,
                reviewService,
                null,
                defaultState,
                true,
                null,
                alSolicitarNuevaObra,
                alGuardar,
                alVolver);
    }

    /** Crea la vista para añadir un registro nuevo a una obra concreta. */
    public static RecordFormView forCreate(
            ReviewService reviewService,
            Artwork artwork,
            Consumer<ReviewRecord> alGuardar,
            Runnable alVolver) {
        Objects.requireNonNull(artwork, "La obra es obligatoria");
        return new RecordFormView(
                null,
                reviewService,
                artwork,
                ReviewState.DONE,
                false,
                null,
                null,
                alGuardar,
                alVolver);
    }

    /** Crea la vista para editar un registro existente. */
    public static RecordFormView forEdit(
            ReviewService reviewService,
            Artwork artwork,
            ReviewRecord existing,
            Consumer<ReviewRecord> alGuardar,
            Runnable alVolver) {
        Objects.requireNonNull(artwork, "La obra es obligatoria");
        Objects.requireNonNull(existing, "El registro a editar es obligatorio");
        return new RecordFormView(
                null,
                reviewService,
                artwork,
                existing.state(),
                false,
                existing,
                null,
                alGuardar,
                alVolver);
    }

    /** Recarga el desplegable de obras y selecciona la obra recién creada. */
    public void seleccionarObraCreada(Artwork obra) {
        if (!modoCatalogo || obra == null || desplegableObra == null) {
            return;
        }
        cargarObrasEnDesplegable(obra.getArtworkId());
    }

    private void construirEstructura() {
        Button botonVolver = new Button("← Volver");
        botonVolver.setAccessibleText("Volver a la vista anterior");
        botonVolver.setOnAction(evento -> alVolver.run());

        HBox barraNavegacion = new HBox(botonVolver);
        barraNavegacion.setAlignment(Pos.CENTER_LEFT);

        Label encabezado = new Label(construirTitulo());
        encabezado.getStyleClass().add("titulo-modal");
        encabezado.setWrapText(true);

        VBox panelFormulario = new VBox(12);
        panelFormulario.getStyleClass().add("formulario-panel");

        if (modoCatalogo) {
            panelFormulario.getChildren().add(construirSelectorObra());
        }

        selectorEstado.setOnChange(() -> {
            ocultarErrorSiNoBloqueado();
            if (registroExistente == null) {
                ajustarFechasPorDefectoSiVacias(selectorEstado.getState());
            }
        });
        campoInicio.setOnChange(this::ocultarErrorSiNoBloqueado);
        campoFin.setOnChange(this::ocultarErrorSiNoBloqueado);
        selectorValoracion.setOnChange(this::ocultarErrorSiNoBloqueado);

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

        areaResena.setPrefRowCount(4);
        areaResena.setWrapText(true);
        areaResena.setPromptText("Escribe tu reseña o notas personales (opcional)");

        if (registroExistente != null) {
            selectorEstado.setState(registroExistente.state());
            campoInicio.setDateValue(registroExistente.beginDate());
            campoFin.setDateValue(registroExistente.endDate());
            selectorValoracion.setRating(registroExistente.rating());
            areaResena.setText(registroExistente.review());
        } else {
            selectorEstado.setState(defaultState);
            inicializarFechasParaNuevo(defaultState);
            selectorValoracion.setRating(null);
            areaResena.clear();
        }

        panelFormulario.getChildren().addAll(
                crearGrupoCampo("Estado", selectorEstado, selectorEstado.getFocusControl()),
                rejillaFechas,
                crearGrupoCampo("Valoración", selectorValoracion, selectorValoracion.getFocusControl()),
                crearGrupoCampo("Reseña privada", areaResena, areaResena));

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
        setBottom(construirPie());
        validarBloqueoPendiente();
    }

    private HBox construirPie() {
        Button botonCancelar = new Button("Cancelar");
        botonCancelar.setOnAction(evento -> alVolver.run());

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

    private String construirTitulo() {
        if (modoCatalogo) {
            return "Nuevo registro";
        }
        boolean editando = registroExistente != null;
        return (editando ? "Editar registro · " : "Nuevo registro · ") + obraSeleccionada.getTitle();
    }

    private VBox construirSelectorObra() {
        desplegableObra = new ComboBox<>();
        desplegableObra.setMaxWidth(Double.MAX_VALUE);
        desplegableObra.setPromptText("Elige una obra existente");
        desplegableObra.setAccessibleText("Obra");
        desplegableObra.setConverter(new StringConverter<>() {
            @Override
            public String toString(Artwork artwork) {
                return formatearObra(artwork);
            }

            @Override
            public Artwork fromString(String string) {
                return null;
            }
        });
        desplegableObra.setCellFactory(listView -> new ListCell<>() {
            @Override
            protected void updateItem(Artwork item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : formatearObra(item));
            }
        });
        HBox.setHgrow(desplegableObra, Priority.ALWAYS);

        Button botonNuevaObra = new Button("Nueva obra…");
        botonNuevaObra.setMinWidth(Region.USE_PREF_SIZE);
        botonNuevaObra.setAccessibleText("Crear una nueva obra");
        botonNuevaObra.setOnAction(evento -> {
            if (alSolicitarNuevaObra != null) {
                alSolicitarNuevaObra.run();
            }
        });

        desplegableObra.valueProperty().addListener((obs, anterior, nueva) -> {
            if (!actualizandoObras) {
                obraSeleccionada = nueva;
                validarBloqueoPendiente();
            }
        });

        cargarObrasEnDesplegable(null);

        HBox filaObra = new HBox(8, desplegableObra, botonNuevaObra);
        filaObra.setAlignment(Pos.CENTER_LEFT);
        return crearGrupoCampo("Obra", filaObra, desplegableObra);
    }

    private void cargarObrasEnDesplegable(Integer idASeleccionar) {
        actualizandoObras = true;
        try {
            List<Artwork> obras = artworkService.listAll();
            desplegableObra.getItems().setAll(obras);

            Artwork seleccion = null;
            if (idASeleccionar != null) {
                for (Artwork obra : obras) {
                    if (idASeleccionar.equals(obra.getArtworkId())) {
                        seleccion = obra;
                        break;
                    }
                }
            }
            if (seleccion == null && !obras.isEmpty()) {
                for (Artwork obra : obras) {
                    if (!reviewService.isCurrentlyPending(obra.getArtworkId())) {
                        seleccion = obra;
                        break;
                    }
                }
                if (seleccion == null) {
                    seleccion = obras.get(0);
                }
            }
            desplegableObra.setValue(seleccion);
            obraSeleccionada = seleccion;
        } finally {
            actualizandoObras = false;
        }
        validarBloqueoPendiente();
    }

    private String formatearObra(Artwork artwork) {
        if (artwork == null) {
            return "";
        }
        return artwork.getTitle() + " (" + Formats.formatArtworkType(artwork.getType()) + ")";
    }

    private void inicializarFechasParaNuevo(ReviewState estado) {
        String hoy = LocalDate.now().toString();
        switch (estado) {
            case PENDING -> {
                campoInicio.setDateValue("");
                campoFin.setDateValue("");
            }
            case WATCHING -> {
                campoInicio.setDateValue(hoy);
                campoFin.setDateValue("");
            }
            case DONE -> {
                campoInicio.setDateValue("");
                campoFin.setDateValue(hoy);
            }
        }
    }

    private void ajustarFechasPorDefectoSiVacias(ReviewState nuevoEstado) {
        String hoy = LocalDate.now().toString();
        if (nuevoEstado == ReviewState.WATCHING && campoInicio.getDateValue().isEmpty()) {
            campoInicio.setDateValue(hoy);
        } else if (nuevoEstado == ReviewState.DONE && campoFin.getDateValue().isEmpty()) {
            campoFin.setDateValue(hoy);
        }
    }

    private boolean estaBloqueadoPorPendiente() {
        return registroExistente == null
                && obraSeleccionada != null
                && reviewService.isCurrentlyPending(obraSeleccionada.getArtworkId());
    }

    private void validarBloqueoPendiente() {
        if (registroExistente != null) {
            botonGuardar.setDisable(false);
            return;
        }
        if (obraSeleccionada == null) {
            botonGuardar.setDisable(true);
            ocultarError();
            return;
        }
        if (estaBloqueadoPorPendiente()) {
            botonGuardar.setDisable(true);
            mostrarError(
                    "Esta obra ya tiene un registro pendiente o en curso. Edítalo desde su ficha antes de añadir otro.",
                    null);
        } else {
            botonGuardar.setDisable(false);
            ocultarError();
        }
    }

    private void ocultarErrorSiNoBloqueado() {
        if (!estaBloqueadoPorPendiente()) {
            ocultarError();
        }
    }

    private VBox crearGrupoCampo(String textoEtiqueta, Node contenido, Node nodoDestinoEtiqueta) {
        Label etiqueta = new Label(textoEtiqueta);
        etiqueta.getStyleClass().add("etiqueta-campo");
        etiqueta.setLabelFor(nodoDestinoEtiqueta);
        return new VBox(5, etiqueta, contenido);
    }

    private void guardar() {
        if (obraSeleccionada == null) {
            mostrarError("Elige o crea una obra antes de guardar el registro.", desplegableObra);
            return;
        }
        if (estaBloqueadoPorPendiente()) {
            mostrarError(
                    "Esta obra ya tiene un registro pendiente o en curso. Edítalo desde su ficha antes de añadir otro.",
                    null);
            return;
        }

        ocultarError();

        Optional<String> errorInicio = campoInicio.validate("la fecha de inicio");
        if (errorInicio.isPresent()) {
            mostrarError(errorInicio.get(), campoInicio.getFocusControl());
            return;
        }
        Optional<String> errorFin = campoFin.validate("la fecha de fin");
        if (errorFin.isPresent()) {
            mostrarError(errorFin.get(), campoFin.getFocusControl());
            return;
        }

        Optional<LocalDate> inicioCompleto = campoInicio.getFullDate();
        Optional<LocalDate> finCompleta = campoFin.getFullDate();
        if (inicioCompleto.isPresent()
                && finCompleta.isPresent()
                && finCompleta.get().isBefore(inicioCompleto.get())) {
            mostrarError("La fecha de fin no puede ser anterior a la de inicio.", campoFin.getFocusControl());
            return;
        }

        ReviewState estado = selectorEstado.getState();
        String inicio = campoInicio.getDateValue();
        String fin = campoFin.getDateValue();
        Integer valoracion = selectorValoracion.getRating();
        String resena = areaResena.getText() == null ? "" : areaResena.getText().trim();

        ReviewRecord guardado;
        if (registroExistente != null) {
            guardado = reviewService.update(
                    registroExistente.id(),
                    estado,
                    inicio,
                    fin,
                    valoracion,
                    resena);
        } else {
            RepeatAction accion = RepeatAction.ADD;
            if (reviewService.hasRatingOrReview(obraSeleccionada.getArtworkId())) {
                Optional<RepeatAction> eleccion = RepeatDialog.show(obtenerVentana());
                if (eleccion.isEmpty()) {
                    return;
                }
                accion = eleccion.get();
            }
            guardado = reviewService.create(
                    obraSeleccionada.getArtworkId(),
                    estado,
                    inicio,
                    fin,
                    valoracion,
                    resena,
                    accion);
        }

        alGuardar.accept(guardado);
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
