package com.checkflist.ui;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javafx.geometry.Pos;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

/**
 * Selector de fecha con precisión variable: día completo ({@code YYYY-MM-DD}),
 * solo mes ({@code YYYY-MM}), solo año ({@code YYYY}) o desconocida ({@code ""}).
 */
public class PartialDateField extends VBox {

    /** Precisiones soportadas para una fecha de consumo. */
    public enum Precision {
        FULL_DAY("Día completo"),
        MONTH_ONLY("Solo mes"),
        YEAR_ONLY("Solo año"),
        UNKNOWN("Sin fecha");

        private final String label;

        Precision(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    private static final String[] MONTH_NAMES = {
        "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
        "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"
    };

    private static final Pattern FULL_DATE = Pattern.compile("^(\\d{4})-(\\d{2})-(\\d{2})$");
    private static final Pattern YEAR_MONTH = Pattern.compile("^(\\d{4})-(\\d{2})$");
    private static final Pattern YEAR_ONLY = Pattern.compile("^(\\d{4})$");

    private final ComboBox<Precision> comboPrecision = new ComboBox<>();
    private final HBox contenedorValor = new HBox(8);

    private final DatePicker selectorDia = new DatePicker();
    private final ComboBox<Integer> comboMes = new ComboBox<>();
    private final TextField campoAnio = new TextField();
    private final Label etiquetaSinFecha = new Label("Sin fecha");

    private Runnable onChange;
    private boolean actualizando;

    /** Crea un selector de fecha parcial inicializado en «Sin fecha». */
    public PartialDateField() {
        super(6);
        getStyleClass().add("campo-fecha-parcial");

        configurarComboPrecision();
        configurarControles();

        contenedorValor.setAlignment(Pos.CENTER_LEFT);
        getChildren().addAll(comboPrecision, contenedorValor);

        setDateValue("");
    }

    private void configurarComboPrecision() {
        comboPrecision.getItems().setAll(Precision.values());
        comboPrecision.setMaxWidth(Double.MAX_VALUE);
        comboPrecision.setAccessibleText("Precisión de la fecha");
        comboPrecision.setConverter(new StringConverter<>() {
            @Override
            public String toString(Precision precision) {
                return precision == null ? "" : precision.getLabel();
            }

            @Override
            public Precision fromString(String string) {
                return null;
            }
        });
        comboPrecision.setCellFactory(listView -> new ListCell<>() {
            @Override
            protected void updateItem(Precision item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getLabel());
            }
        });
        comboPrecision.valueProperty().addListener((obs, anterior, nueva) -> {
            if (!actualizando) {
                actualizarControlesPorPrecision(nueva, true);
                notificarCambio();
            }
        });
    }

    private void configurarControles() {
        selectorDia.setMaxWidth(Double.MAX_VALUE);
        selectorDia.setPromptText("Elige un día");
        selectorDia.setAccessibleText("Día");
        selectorDia.valueProperty().addListener((obs, anterior, nuevo) -> notificarCambio());
        HBox.setHgrow(selectorDia, Priority.ALWAYS);

        for (int mes = 1; mes <= 12; mes++) {
            comboMes.getItems().add(mes);
        }
        comboMes.setPrefWidth(140);
        comboMes.setMaxWidth(Double.MAX_VALUE);
        comboMes.setAccessibleText("Mes");
        comboMes.setConverter(new StringConverter<>() {
            @Override
            public String toString(Integer mes) {
                return (mes != null && mes >= 1 && mes <= 12) ? MONTH_NAMES[mes - 1] : "";
            }

            @Override
            public Integer fromString(String string) {
                return null;
            }
        });
        comboMes.setCellFactory(listView -> new ListCell<>() {
            @Override
            protected void updateItem(Integer item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : MONTH_NAMES[item - 1]);
            }
        });
        comboMes.valueProperty().addListener((obs, anterior, nuevo) -> notificarCambio());
        HBox.setHgrow(comboMes, Priority.ALWAYS);

        campoAnio.setPromptText("Año");
        campoAnio.setAccessibleText("Año");
        campoAnio.textProperty().addListener((obs, anterior, nuevo) -> notificarCambio());

        etiquetaSinFecha.getStyleClass().add("texto-atenuado");
    }

    private void actualizarControlesPorPrecision(Precision precision, boolean precargarSiVacio) {
        contenedorValor.getChildren().clear();
        if (precision == null || precision == Precision.UNKNOWN) {
            contenedorValor.setVisible(false);
            contenedorValor.setManaged(false);
            return;
        }
        contenedorValor.setVisible(true);
        contenedorValor.setManaged(true);
        LocalDate hoy = LocalDate.now();
        switch (precision) {
            case FULL_DAY -> {
                if (precargarSiVacio && selectorDia.getValue() == null) {
                    selectorDia.setValue(hoy);
                }
                contenedorValor.getChildren().add(selectorDia);
            }
            case MONTH_ONLY -> {
                if (precargarSiVacio) {
                    if (comboMes.getValue() == null) {
                        comboMes.setValue(hoy.getMonthValue());
                    }
                    if (campoAnio.getText() == null || campoAnio.getText().isBlank()) {
                        campoAnio.setText(String.valueOf(hoy.getYear()));
                    }
                }
                campoAnio.setPrefWidth(84);
                campoAnio.setMaxWidth(96);
                HBox.setHgrow(campoAnio, Priority.NEVER);
                campoAnio.setPromptText("Año");
        campoAnio.setAccessibleText("Año");
                contenedorValor.getChildren().addAll(comboMes, campoAnio);
            }
            case YEAR_ONLY -> {
                if (precargarSiVacio && (campoAnio.getText() == null || campoAnio.getText().isBlank())) {
                    campoAnio.setText(String.valueOf(hoy.getYear()));
                }
                campoAnio.setPrefWidth(Control.USE_COMPUTED_SIZE);
                campoAnio.setMaxWidth(Double.MAX_VALUE);
                HBox.setHgrow(campoAnio, Priority.ALWAYS);
                campoAnio.setPromptText("Ej.: 2024");
                contenedorValor.getChildren().add(campoAnio);
            }
            case UNKNOWN -> {
            }
        }
    }

    /**
     * Carga una fecha en formato {@code YYYY-MM-DD}, {@code YYYY-MM},
     * {@code YYYY} o cadena vacía.
     */
    public void setDateValue(String raw) {
        actualizando = true;
        try {
            if (raw == null || raw.isBlank()) {
                selectorDia.setValue(null);
                comboMes.setValue(null);
                campoAnio.clear();
                comboPrecision.setValue(Precision.UNKNOWN);
                actualizarControlesPorPrecision(Precision.UNKNOWN, false);
                return;
            }

            String valor = raw.trim();
            Matcher full = FULL_DATE.matcher(valor);
            if (full.matches()) {
                try {
                    LocalDate fecha = LocalDate.parse(valor);
                    selectorDia.setValue(fecha);
                    comboMes.setValue(fecha.getMonthValue());
                    campoAnio.setText(String.valueOf(fecha.getYear()));
                    comboPrecision.setValue(Precision.FULL_DAY);
                    actualizarControlesPorPrecision(Precision.FULL_DAY, false);
                    return;
                } catch (DateTimeParseException ignored) {
                    // Si el texto no representa una fecha real, se trata como desconocida.
                }
            }

            Matcher ym = YEAR_MONTH.matcher(valor);
            if (ym.matches()) {
                int year = Integer.parseInt(ym.group(1));
                int month = Integer.parseInt(ym.group(2));
                if (month >= 1 && month <= 12) {
                    selectorDia.setValue(null);
                    comboMes.setValue(month);
                    campoAnio.setText(String.valueOf(year));
                    comboPrecision.setValue(Precision.MONTH_ONLY);
                    actualizarControlesPorPrecision(Precision.MONTH_ONLY, false);
                    return;
                }
            }

            Matcher y = YEAR_ONLY.matcher(valor);
            if (y.matches()) {
                selectorDia.setValue(null);
                comboMes.setValue(null);
                campoAnio.setText(y.group(1));
                comboPrecision.setValue(Precision.YEAR_ONLY);
                actualizarControlesPorPrecision(Precision.YEAR_ONLY, false);
                return;
            }

            selectorDia.setValue(null);
            comboMes.setValue(null);
            campoAnio.clear();
            comboPrecision.setValue(Precision.UNKNOWN);
            actualizarControlesPorPrecision(Precision.UNKNOWN, false);
        } finally {
            actualizando = false;
        }
    }

    /**
     * Devuelve la fecha introducida como texto normalizado ({@code YYYY-MM-DD},
     * {@code YYYY-MM}, {@code YYYY} o {@code ""}).
     */
    public String getDateValue() {
        Precision precision = comboPrecision.getValue();
        if (precision == null || precision == Precision.UNKNOWN) {
            return "";
        }
        return switch (precision) {
            case FULL_DAY -> selectorDia.getValue() != null ? selectorDia.getValue().toString() : "";
            case MONTH_ONLY -> {
                Integer year = parseYear();
                Integer month = comboMes.getValue();
                if (year == null || month == null) {
                    yield "";
                }
                yield String.format("%04d-%02d", year, month);
            }
            case YEAR_ONLY -> {
                Integer year = parseYear();
                yield year == null ? "" : String.format("%04d", year);
            }
            case UNKNOWN -> "";
        };
    }

    /** Devuelve la fecha completa si la precisión actual es día completo. */
    public Optional<LocalDate> getFullDate() {
        if (comboPrecision.getValue() == Precision.FULL_DAY && selectorDia.getValue() != null) {
            return Optional.of(selectorDia.getValue());
        }
        return Optional.empty();
    }

    /**
     * Valida la entrada según la precisión activa y devuelve un mensaje de
     * error en español si no es válida.
     */
    public Optional<String> validate(String nombreCampo) {
        Precision precision = comboPrecision.getValue();
        if (precision == null || precision == Precision.UNKNOWN) {
            return Optional.empty();
        }
        return switch (precision) {
            case FULL_DAY -> selectorDia.getValue() == null
                    ? Optional.of("Indica un día válido en " + nombreCampo + ".")
                    : Optional.empty();
            case MONTH_ONLY -> {
                if (comboMes.getValue() == null) {
                    yield Optional.of("Selecciona un mes en " + nombreCampo + ".");
                }
                yield parseYear() == null
                        ? Optional.of("Indica un año válido de 4 cifras en " + nombreCampo + ".")
                        : Optional.empty();
            }
            case YEAR_ONLY -> parseYear() == null
                    ? Optional.of("Indica un año válido de 4 cifras en " + nombreCampo + ".")
                    : Optional.empty();
            case UNKNOWN -> Optional.empty();
        };
    }

    /** Devuelve el control principal para asociar con {@code Label.setLabelFor}. */
    public Control getFocusControl() {
        return comboPrecision;
    }

    /** Registra un callback opcional cuando cambian la precisión o el valor. */
    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    private Integer parseYear() {
        String raw = campoAnio.getText();
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (!trimmed.matches("^\\d{4}$")) {
            return null;
        }
        int year = Integer.parseInt(trimmed);
        return (year >= 1000 && year <= 9999) ? year : null;
    }

    private void notificarCambio() {
        if (!actualizando && onChange != null) {
            onChange.run();
        }
    }
}
