package com.checkflist.ui;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.checkflist.model.Artwork;
import com.checkflist.model.ArtworkType;
import com.checkflist.model.ReviewState;
import com.checkflist.service.ArtworkService;
import com.checkflist.service.RepeatAction;
import com.checkflist.service.ReviewRecord;
import com.checkflist.service.ReviewService;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.StringConverter;

/**
 * Formulario modal para crear o editar un registro de consumo. Cuando se abre
 * desde el catálogo principal permite elegir una obra existente o dar de alta
 * una nueva obra sin salir del flujo.
 */
public class RecordFormDialog extends Stage {

    private final ArtworkService artworkService;
    private final ReviewService reviewService;
    private final ArtworkType defaultArtworkType;
    private final ReviewState defaultState;
    private final boolean modoCatalogo;
    private final ReviewRecord registroExistente;

    private Artwork obraSeleccionada;
    private ComboBox<Artwork> desplegableObra;
    private final StateSelector selectorEstado = new StateSelector();
    private final PartialDateField campoInicio = new PartialDateField();
    private final PartialDateField campoFin = new PartialDateField();
    private final StarRatingControl selectorValoracion = new StarRatingControl();
    private final TextArea areaResena = new TextArea();
    private final Label etiquetaError = new Label();
    private final Button botonGuardar = new Button("Guardar registro");

    private ReviewRecord registroGuardado;
    private boolean actualizandoObras;

    private RecordFormDialog(
            Window owner,
            ArtworkService artworkService,
            ReviewService reviewService,
            Artwork artwork,
            ArtworkType defaultArtworkType,
            ReviewState defaultState,
            boolean modoCatalogo,
            ReviewRecord registroExistente) {
        this.artworkService = artworkService;
        this.reviewService = Objects.requireNonNull(reviewService, "El servicio de registros es obligatorio");
        this.obraSeleccionada = artwork;
        this.defaultArtworkType = defaultArtworkType;
        this.defaultState = defaultState == null ? ReviewState.DONE : defaultState;
        this.modoCatalogo = modoCatalogo;
        this.registroExistente = registroExistente;

        initModality(Modality.APPLICATION_MODAL);
        if (owner != null) {
            initOwner(owner);
        }
        setResizable(false);

        String tituloModal = construirTituloModal();
        setTitle(tituloModal);

        VBox raiz = construirContenido(tituloModal);
        Scene scene = new Scene(raiz);
        ThemeManager.apply(scene, this);
        setScene(scene);

        setMinWidth(540);
        raiz.setPrefWidth(600);

        scene.addEventFilter(KeyEvent.KEY_PRESSED, evento -> {
            if (evento.getCode() == KeyCode.ESCAPE) {
                evento.consume();
                close();
            }
        });
    }

    /**
     * Abre el formulario desde el catálogo principal permitiendo elegir una
     * obra existente o crear una nueva en el mismo flujo.
     */
    public static RecordFormDialog forCreateFromCatalog(
            Window owner,
            ArtworkService artworkService,
            ReviewService reviewService,
            ArtworkType defaultArtworkType,
            ReviewState defaultState) {
        Objects.requireNonNull(artworkService, "El servicio de obras es obligatorio");
        return new RecordFormDialog(
                owner,
                artworkService,
                reviewService,
                null,
                defaultArtworkType,
                defaultState,
                true,
                null);
    }

    /**
     * Crea el formulario para añadir un registro nuevo a una obra concreta.
     */
    public static RecordFormDialog forCreate(
            Window owner,
            ReviewService reviewService,
            Artwork artwork) {
        Objects.requireNonNull(artwork, "La obra es obligatoria");
        return new RecordFormDialog(
                owner,
                null,
                reviewService,
                artwork,
                artwork.getType(),
                ReviewState.DONE,
                false,
                null);
    }

    /**
     * Crea el formulario para editar un registro existente.
     */
    public static RecordFormDialog forEdit(
            Window owner,
            ReviewService reviewService,
            Artwork artwork,
            ReviewRecord existing) {
        Objects.requireNonNull(artwork, "La obra es obligatoria");
        Objects.requireNonNull(existing, "El registro a editar es obligatorio");
        return new RecordFormDialog(
                owner,
                null,
                reviewService,
                artwork,
                artwork.getType(),
                existing.state(),
                false,
                existing);
    }

    /**
     * Muestra el diálogo de forma modal y devuelve el registro guardado si el
     * usuario confirmó el formulario.
     */
    public Optional<ReviewRecord> showAndReturn() {
        showAndWait();
        return Optional.ofNullable(registroGuardado);
    }

    private String construirTituloModal() {
        if (modoCatalogo) {
            return "Nuevo registro";
        }
        boolean editando = registroExistente != null;
        return (editando ? "Editar registro · " : "Nuevo registro · ") + obraSeleccionada.getTitle();
    }

    private VBox construirContenido(String tituloModal) {
        Label encabezado = new Label(tituloModal);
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

        VBox grupoInicio = crearGrupoCampo("Fecha de inicio", campoInicio, campoInicio.getFocusControl());
        VBox grupoFin = crearGrupoCampo("Fecha de fin", campoFin, campoFin.getFocusControl());
        rejillaFechas.add(grupoInicio, 0, 0);
        rejillaFechas.add(grupoFin, 1, 0);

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

        Button botonCancelar = new Button("Cancelar");
        botonCancelar.setCancelButton(true);
        botonCancelar.setOnAction(evento -> close());

        botonGuardar.getStyleClass().add("boton-principal");
        botonGuardar.setDefaultButton(true);
        botonGuardar.setOnAction(evento -> guardar());

        HBox filaAcciones = new HBox(10, botonCancelar, botonGuardar);
        filaAcciones.setAlignment(Pos.CENTER_RIGHT);
        filaAcciones.getStyleClass().add("modal-acciones");

        VBox raiz = new VBox(14, encabezado, panelFormulario, etiquetaError, filaAcciones);
        raiz.getStyleClass().add("modal-contenedor");

        validarBloqueoPendiente();
        return raiz;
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
        botonNuevaObra.setOnAction(evento -> crearNuevaObraDesdeRegistro());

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

    private void crearNuevaObraDesdeRegistro() {
        Optional<Artwork> creada = ArtworkFormDialog
                .forCreate(this, artworkService, defaultArtworkType)
                .showAndReturn();
        if (creada.isPresent()) {
            cargarObrasEnDesplegable(creada.get().getArtworkId());
        }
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

        if (registroExistente != null) {
            registroGuardado = reviewService.update(
                    registroExistente.id(),
                    estado,
                    inicio,
                    fin,
                    valoracion,
                    resena);
        } else {
            RepeatAction accion = RepeatAction.ADD;
            if (reviewService.hasRatingOrReview(obraSeleccionada.getArtworkId())) {
                Optional<RepeatAction> eleccion = RepeatDialog.show(this);
                if (eleccion.isEmpty()) {
                    return;
                }
                accion = eleccion.get();
            }
            registroGuardado = reviewService.create(
                    obraSeleccionada.getArtworkId(),
                    estado,
                    inicio,
                    fin,
                    valoracion,
                    resena,
                    accion);
        }

        close();
    }

    private void mostrarError(String mensaje, Node enfocar) {
        etiquetaError.setText(mensaje);
        etiquetaError.setVisible(true);
        etiquetaError.setManaged(true);
        if (enfocar != null) {
            enfocar.requestFocus();
        }
        if (isShowing()) {
            sizeToScene();
        }
    }

    private void ocultarError() {
        etiquetaError.setText("");
        etiquetaError.setVisible(false);
        etiquetaError.setManaged(false);
    }
}
