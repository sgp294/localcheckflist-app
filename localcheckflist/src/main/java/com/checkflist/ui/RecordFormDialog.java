package com.checkflist.ui;

import java.net.URL;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

import com.checkflist.model.Artwork;
import com.checkflist.model.ReviewState;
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
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.StringConverter;

/**
 * Formulario modal para crear o editar un registro de consumo con estado,
 * fechas de precisión variable, valoración opcional y reseña privada.
 */
public class RecordFormDialog extends Stage {

    private static final String RUTA_ESTILOS = "/ui/estilos.css";

    private final ReviewService reviewService;
    private final Artwork artwork;
    private final ReviewRecord registroExistente;

    private final ComboBox<ReviewState> desplegableEstado = new ComboBox<>();
    private final PartialDateField campoInicio = new PartialDateField();
    private final PartialDateField campoFin = new PartialDateField();
    private final ComboBox<Integer> desplegableValoracion = new ComboBox<>();
    private final TextArea areaResena = new TextArea();
    private final Label etiquetaError = new Label();

    private ReviewRecord registroGuardado;

    private RecordFormDialog(
            Window owner,
            ReviewService reviewService,
            Artwork artwork,
            ReviewRecord registroExistente) {
        this.reviewService = Objects.requireNonNull(reviewService, "El servicio de registros es obligatorio");
        this.artwork = Objects.requireNonNull(artwork, "La obra es obligatoria");
        this.registroExistente = registroExistente;

        initModality(Modality.APPLICATION_MODAL);
        if (owner != null) {
            initOwner(owner);
        }
        setResizable(false);

        boolean editando = registroExistente != null;
        String tituloModal = (editando ? "Editar registro · " : "Nuevo registro · ") + artwork.getTitle();
        setTitle(tituloModal);

        VBox raiz = construirContenido(tituloModal, editando);
        Scene scene = new Scene(raiz);
        cargarEstilos(scene, owner, raiz);
        setScene(scene);

        setMinWidth(540);
        raiz.setPrefWidth(580);

        scene.addEventFilter(KeyEvent.KEY_PRESSED, evento -> {
            if (evento.getCode() == KeyCode.ESCAPE) {
                evento.consume();
                close();
            }
        });
    }

    /**
     * Crea el formulario para añadir un registro nuevo a la obra indicada.
     */
    public static RecordFormDialog forCreate(
            Window owner,
            ReviewService reviewService,
            Artwork artwork) {
        return new RecordFormDialog(owner, reviewService, artwork, null);
    }

    /**
     * Crea el formulario para editar un registro existente.
     */
    public static RecordFormDialog forEdit(
            Window owner,
            ReviewService reviewService,
            Artwork artwork,
            ReviewRecord existing) {
        Objects.requireNonNull(existing, "El registro a editar es obligatorio");
        return new RecordFormDialog(owner, reviewService, artwork, existing);
    }

    /**
     * Muestra el diálogo de forma modal y devuelve el registro guardado si el
     * usuario confirmó el formulario.
     */
    public Optional<ReviewRecord> showAndReturn() {
        showAndWait();
        return Optional.ofNullable(registroGuardado);
    }

    private VBox construirContenido(String tituloModal, boolean editando) {
        Label encabezado = new Label(tituloModal);
        encabezado.getStyleClass().add("titulo-modal");
        encabezado.setWrapText(true);

        configurarDesplegableEstado();
        configurarDesplegableValoracion();

        campoInicio.setOnChange(this::ocultarError);
        campoFin.setOnChange(this::ocultarError);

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

        if (editando) {
            desplegableEstado.setValue(registroExistente.state());
            campoInicio.setDateValue(registroExistente.beginDate());
            campoFin.setDateValue(registroExistente.endDate());
            desplegableValoracion.setValue(registroExistente.rating());
            areaResena.setText(registroExistente.review());
        } else {
            desplegableEstado.setValue(ReviewState.DONE);
            campoInicio.setDateValue("");
            campoFin.setDateValue(LocalDate.now().toString());
            desplegableValoracion.setValue(null);
            areaResena.clear();
        }

        VBox panelFormulario = new VBox(12,
                crearGrupoCampo("Estado", desplegableEstado, desplegableEstado),
                rejillaFechas,
                crearGrupoCampo("Valoración", desplegableValoracion, desplegableValoracion),
                crearGrupoCampo("Reseña privada", areaResena, areaResena));
        panelFormulario.getStyleClass().add("formulario-panel");

        etiquetaError.getStyleClass().add("mensaje-error");
        etiquetaError.setWrapText(true);
        ocultarError();

        Button botonCancelar = new Button("Cancelar");
        botonCancelar.setCancelButton(true);
        botonCancelar.setOnAction(evento -> close());

        Button botonGuardar = new Button("Guardar registro");
        botonGuardar.getStyleClass().add("boton-principal");
        botonGuardar.setDefaultButton(true);
        botonGuardar.setOnAction(evento -> guardar());

        HBox filaAcciones = new HBox(10, botonCancelar, botonGuardar);
        filaAcciones.setAlignment(Pos.CENTER_RIGHT);
        filaAcciones.getStyleClass().add("modal-acciones");

        VBox raiz = new VBox(14, encabezado, panelFormulario, etiquetaError, filaAcciones);
        raiz.getStyleClass().add("modal-contenedor");
        return raiz;
    }

    private void configurarDesplegableEstado() {
        desplegableEstado.getItems().setAll(
                ReviewState.PENDING,
                ReviewState.WATCHING,
                ReviewState.DONE);
        desplegableEstado.setMaxWidth(Double.MAX_VALUE);
        desplegableEstado.setConverter(new StringConverter<>() {
            @Override
            public String toString(ReviewState state) {
                return Formats.formatReviewState(state);
            }

            @Override
            public ReviewState fromString(String string) {
                return null;
            }
        });
        desplegableEstado.setCellFactory(listView -> new ListCell<>() {
            @Override
            protected void updateItem(ReviewState item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : Formats.formatReviewState(item));
            }
        });
    }

    private void configurarDesplegableValoracion() {
        desplegableValoracion.getItems().add(null);
        for (int nota = 1; nota <= 10; nota++) {
            desplegableValoracion.getItems().add(nota);
        }
        desplegableValoracion.setMaxWidth(Double.MAX_VALUE);
        desplegableValoracion.setConverter(new StringConverter<>() {
            @Override
            public String toString(Integer rating) {
                return rating == null ? "Sin valorar" : String.valueOf(rating);
            }

            @Override
            public Integer fromString(String string) {
                return null;
            }
        });
        desplegableValoracion.setCellFactory(listView -> crearCeldaValoracion());
        desplegableValoracion.setButtonCell(crearCeldaValoracion());
    }

    private ListCell<Integer> crearCeldaValoracion() {
        return new ListCell<>() {
            @Override
            protected void updateItem(Integer item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setText(null);
                } else {
                    setText(item == null ? "Sin valorar" : String.valueOf(item));
                }
            }
        };
    }

    private VBox crearGrupoCampo(String textoEtiqueta, Node contenido, Node nodoDestinoEtiqueta) {
        Label etiqueta = new Label(textoEtiqueta);
        etiqueta.getStyleClass().add("etiqueta-campo");
        etiqueta.setLabelFor(nodoDestinoEtiqueta);
        return new VBox(5, etiqueta, contenido);
    }

    private void guardar() {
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

        ReviewState estado = desplegableEstado.getValue();
        String inicio = campoInicio.getDateValue();
        String fin = campoFin.getDateValue();
        Integer valoracion = desplegableValoracion.getValue();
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
            // En la fase 6 se intercalará RepeatDialog antes de crear cuando haya valoraciones o reseñas previas.
            registroGuardado = reviewService.create(
                    artwork.getArtworkId(),
                    estado,
                    inicio,
                    fin,
                    valoracion,
                    resena,
                    RepeatAction.ADD);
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

    private void cargarEstilos(Scene scene, Window owner, VBox raiz) {
        URL urlEstilos = RecordFormDialog.class.getResource(RUTA_ESTILOS);
        if (urlEstilos != null) {
            scene.getStylesheets().add(urlEstilos.toExternalForm());
        }
        if (owner != null
                && owner.getScene() != null
                && owner.getScene().getRoot().getStyleClass().contains("tema-oscuro")) {
            raiz.getStyleClass().add("tema-oscuro");
        }
    }
}
