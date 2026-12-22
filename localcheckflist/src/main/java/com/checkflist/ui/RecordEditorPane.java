package com.checkflist.ui;

import java.time.LocalDate;
import java.util.Optional;

import com.checkflist.model.ReviewState;
import com.checkflist.service.ReviewRecord;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Conjunto reutilizable de campos de edición para un registro de consumo
 * (estado, fechas parciales sincronizadas, valoración por estrellas, reseña y
 * mensaje de error).
 */
public class RecordEditorPane extends VBox {

    /** Valores validados listos para crear o actualizar un registro. */
    public record Values(
            ReviewState state,
            String beginDate,
            String endDate,
            Integer rating,
            String review) {
    }

    private final SegmentedSelector<ReviewState> stateSelector = SegmentedSelector.forReviewState(ReviewState.DONE);
    private final PartialDateField beginDateField = new PartialDateField();
    private final PartialDateField endDateField = new PartialDateField();
    private final StarRatingControl ratingControl = new StarRatingControl();
    private final TextArea reviewArea = new TextArea();
    private final Label errorLabel = new Label();

    /** Construye el bloque de campos con sincronización bidireccional estado ↔ fechas. */
    public RecordEditorPane() {
        super(10);
        stateSelector.setFullWidth(true);

        ratingControl.setAlignment(Pos.CENTER);
        ratingControl.setMaxWidth(Double.MAX_VALUE);

        reviewArea.setPrefRowCount(3);
        reviewArea.setMinHeight(72);
        reviewArea.setWrapText(true);
        reviewArea.setPromptText("Escribe tu reseña o notas personales (opcional)");
        VBox.setVgrow(reviewArea, Priority.ALWAYS);

        VBox reviewGroup = UiUtils.createFieldGroup("Reseña privada", reviewArea);
        VBox.setVgrow(reviewGroup, Priority.ALWAYS);

        errorLabel.getStyleClass().add("mensaje-error");
        errorLabel.setWrapText(true);
        hideError();

        GridPane dateGrid = new GridPane();
        dateGrid.setHgap(16);
        ColumnConstraints col1 = new ColumnConstraints();
        col1.setPercentWidth(50);
        col1.setHgrow(Priority.ALWAYS);
        ColumnConstraints col2 = new ColumnConstraints();
        col2.setPercentWidth(50);
        col2.setHgrow(Priority.ALWAYS);
        dateGrid.getColumnConstraints().addAll(col1, col2);
        dateGrid.add(UiUtils.createFieldGroup("Fecha de inicio", beginDateField, beginDateField.getFocusControl()), 0, 0);
        dateGrid.add(UiUtils.createFieldGroup("Fecha de fin", endDateField, endDateField.getFocusControl()), 1, 0);

        stateSelector.setOnChange(newState -> {
            hideError();
            String today = LocalDate.now().toString();
            if (newState == ReviewState.PENDING || newState == ReviewState.WATCHING) {
                endDateField.setDateValue("");
                if (newState == ReviewState.WATCHING && beginDateField.getDateValue().isEmpty()) {
                    beginDateField.setDateValue(today);
                }
            } else if (endDateField.getDateValue().isEmpty()) {
                endDateField.setDateValue(today);
            }
        });
        beginDateField.setOnChange(() -> {
            hideError();
            if (!beginDateField.getDateValue().isEmpty() && endDateField.getDateValue().isEmpty()) {
                stateSelector.setValue(ReviewState.WATCHING);
            }
        });
        endDateField.setOnChange(() -> {
            hideError();
            if (!endDateField.getDateValue().isEmpty()) {
                stateSelector.setValue(ReviewState.DONE);
            }
        });
        ratingControl.setOnChange(this::hideError);

        getChildren().addAll(
                UiUtils.createFieldGroup("Estado", stateSelector, stateSelector.getFocusControl()),
                dateGrid,
                UiUtils.createFieldGroup("Valoración", ratingControl, ratingControl.getFocusControl()),
                reviewGroup,
                errorLabel);
        VBox.setVgrow(this, Priority.ALWAYS);
    }

    /** Carga los datos de un registro existente en los controles. */
    public void loadRecord(ReviewRecord record) {
        stateSelector.setValue(record.state());
        beginDateField.setDateValue(record.beginDate());
        endDateField.setDateValue(record.endDate());
        ratingControl.setRating(record.rating());
        reviewArea.setText(record.review());
        hideError();
    }

    /** Inicializa los controles para crear un registro nuevo con el estado indicado. */
    public void initForNew(ReviewState defaultState) {
        ReviewState effective = defaultState == null ? ReviewState.DONE : defaultState;
        String today = LocalDate.now().toString();
        stateSelector.setValue(effective);
        switch (effective) {
            case PENDING -> {
                beginDateField.setDateValue("");
                endDateField.setDateValue("");
            }
            case WATCHING -> {
                beginDateField.setDateValue(today);
                endDateField.setDateValue("");
            }
            case DONE -> {
                beginDateField.setDateValue("");
                endDateField.setDateValue(today);
            }
        }
        ratingControl.setRating(null);
        reviewArea.clear();
        hideError();
    }

    /** Activa o desactiva el modo de solo lectura manteniendo el scroll de la reseña. */
    public void setReadOnly(boolean readOnly) {
        stateSelector.setDisable(readOnly);
        beginDateField.setDisable(readOnly);
        endDateField.setDisable(readOnly);
        ratingControl.setReadOnly(readOnly);
        reviewArea.setEditable(!readOnly);
        reviewArea.setFocusTraversable(!readOnly);
    }

    /** Ajusta la altura mínima del área de reseña. */
    public void setMinReviewHeight(double minHeight) {
        reviewArea.setMinHeight(minHeight);
    }

    /**
     * Valida las fechas y devuelve los valores recogidos, o {@link Optional#empty()}
     * tras mostrar el error correspondiente si alguna fecha no es válida.
     */
    public Optional<Values> validateAndCollect() {
        hideError();
        Optional<String> beginError = beginDateField.validate("la fecha de inicio");
        if (beginError.isPresent()) {
            showError(beginError.get(), beginDateField.getFocusControl());
            return Optional.empty();
        }
        Optional<String> endError = endDateField.validate("la fecha de fin");
        if (endError.isPresent()) {
            showError(endError.get(), endDateField.getFocusControl());
            return Optional.empty();
        }
        Optional<LocalDate> fullBegin = beginDateField.getFullDate();
        Optional<LocalDate> fullEnd = endDateField.getFullDate();
        if (fullBegin.isPresent() && fullEnd.isPresent() && fullEnd.get().isBefore(fullBegin.get())) {
            showError("La fecha de fin no puede ser anterior a la de inicio.", endDateField.getFocusControl());
            return Optional.empty();
        }
        String review = reviewArea.getText() == null ? "" : reviewArea.getText().trim();
        return Optional.of(new Values(
                stateSelector.getValue(),
                beginDateField.getDateValue(),
                endDateField.getDateValue(),
                ratingControl.getRating(),
                review));
    }

    /** Muestra un mensaje de error en el bloque del editor. */
    public void showError(String message, Node focusTarget) {
        UiUtils.showError(errorLabel, message, focusTarget);
    }

    /** Oculta el mensaje de error del editor. */
    public void hideError() {
        UiUtils.hideError(errorLabel);
    }

    /** Devuelve el primer botón del selector de estado para enfocar en errores. */
    public Node getStateFocusControl() {
        return stateSelector.getFocusControl();
    }
}
