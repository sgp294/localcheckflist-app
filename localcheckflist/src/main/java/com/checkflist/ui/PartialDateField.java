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
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Variable-precision date selector: full day ({@code YYYY-MM-DD}), month only
 * ({@code YYYY-MM}), year only ({@code YYYY}), or unknown ({@code ""}).
 */
public class PartialDateField extends VBox {

    /** Supported precisions for a consumption date. */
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

    private final ComboBox<Precision> precisionCombo = new ComboBox<>();
    private final HBox valueContainer = new HBox(8);

    private final DatePicker dayPicker = new DatePicker();
    private final ComboBox<Integer> monthCombo = new ComboBox<>();
    private final TextField yearField = new TextField();

    private Runnable onChange;
    private boolean updating;

    /** Creates a partial date field initialized to "Sin fecha". */
    public PartialDateField() {
        super(6);

        configurePrecisionCombo();
        configureControls();

        valueContainer.setAlignment(Pos.CENTER_LEFT);
        getChildren().addAll(precisionCombo, valueContainer);

        setDateValue("");
    }

    private void configurePrecisionCombo() {
        precisionCombo.getItems().setAll(Precision.values());
        precisionCombo.setMaxWidth(Double.MAX_VALUE);
        precisionCombo.setAccessibleText("Precisión de la fecha");
        UiUtils.configureComboBox(precisionCombo, precision -> precision == null ? "" : precision.getLabel());
        precisionCombo.valueProperty().addListener((obs, previous, next) -> {
            if (!updating) {
                updateControlsForPrecision(next, true);
                notifyChange();
            }
        });
    }

    private void configureControls() {
        dayPicker.setMaxWidth(Double.MAX_VALUE);
        dayPicker.setPromptText("Elige un día");
        dayPicker.setAccessibleText("Día");
        dayPicker.valueProperty().addListener((obs, previous, next) -> notifyChange());
        HBox.setHgrow(dayPicker, Priority.ALWAYS);

        for (int month = 1; month <= 12; month++) {
            monthCombo.getItems().add(month);
        }
        monthCombo.setPrefWidth(140);
        monthCombo.setMaxWidth(Double.MAX_VALUE);
        monthCombo.setAccessibleText("Mes");
        UiUtils.configureComboBox(monthCombo, month -> (month != null && month >= 1 && month <= 12) ? MONTH_NAMES[month - 1] : "");
        monthCombo.valueProperty().addListener((obs, previous, next) -> notifyChange());
        HBox.setHgrow(monthCombo, Priority.ALWAYS);

        yearField.setPromptText("Año");
        yearField.setAccessibleText("Año");
        yearField.textProperty().addListener((obs, previous, next) -> notifyChange());
    }

    private void updateControlsForPrecision(Precision precision, boolean preloadIfEmpty) {
        valueContainer.getChildren().clear();
        if (precision == null || precision == Precision.UNKNOWN) {
            valueContainer.setVisible(false);
            valueContainer.setManaged(false);
            return;
        }
        valueContainer.setVisible(true);
        valueContainer.setManaged(true);
        LocalDate today = LocalDate.now();
        switch (precision) {
            case FULL_DAY -> {
                if (preloadIfEmpty && dayPicker.getValue() == null) {
                    dayPicker.setValue(today);
                }
                valueContainer.getChildren().add(dayPicker);
            }
            case MONTH_ONLY -> {
                if (preloadIfEmpty) {
                    if (monthCombo.getValue() == null) {
                        monthCombo.setValue(today.getMonthValue());
                    }
                    if (yearField.getText() == null || yearField.getText().isBlank()) {
                        yearField.setText(String.valueOf(today.getYear()));
                    }
                }
                yearField.setPrefWidth(84);
                yearField.setMaxWidth(96);
                HBox.setHgrow(yearField, Priority.NEVER);
                yearField.setPromptText("Año");
                yearField.setAccessibleText("Año");
                valueContainer.getChildren().addAll(monthCombo, yearField);
            }
            case YEAR_ONLY -> {
                if (preloadIfEmpty && (yearField.getText() == null || yearField.getText().isBlank())) {
                    yearField.setText(String.valueOf(today.getYear()));
                }
                yearField.setPrefWidth(Control.USE_COMPUTED_SIZE);
                yearField.setMaxWidth(Double.MAX_VALUE);
                HBox.setHgrow(yearField, Priority.ALWAYS);
                yearField.setPromptText("Ej.: 2024");
                valueContainer.getChildren().add(yearField);
            }
            case UNKNOWN -> {
            }
        }
    }

    /**
     * Loads a date formatted as {@code YYYY-MM-DD}, {@code YYYY-MM},
     * {@code YYYY}, or an empty string.
     */
    public void setDateValue(String raw) {
        updating = true;
        try {
            if (raw == null || raw.isBlank()) {
                dayPicker.setValue(null);
                monthCombo.setValue(null);
                yearField.clear();
                precisionCombo.setValue(Precision.UNKNOWN);
                updateControlsForPrecision(Precision.UNKNOWN, false);
                return;
            }

            String value = raw.trim();
            Matcher full = FULL_DATE.matcher(value);
            if (full.matches()) {
                try {
                    LocalDate date = LocalDate.parse(value);
                    dayPicker.setValue(date);
                    monthCombo.setValue(date.getMonthValue());
                    yearField.setText(String.valueOf(date.getYear()));
                    precisionCombo.setValue(Precision.FULL_DAY);
                    updateControlsForPrecision(Precision.FULL_DAY, false);
                    return;
                } catch (DateTimeParseException ignored) {
                    // If the text does not represent a valid calendar date, treat it as unknown.
                }
            }

            Matcher ym = YEAR_MONTH.matcher(value);
            if (ym.matches()) {
                int year = Integer.parseInt(ym.group(1));
                int month = Integer.parseInt(ym.group(2));
                if (month >= 1 && month <= 12) {
                    dayPicker.setValue(null);
                    monthCombo.setValue(month);
                    yearField.setText(String.valueOf(year));
                    precisionCombo.setValue(Precision.MONTH_ONLY);
                    updateControlsForPrecision(Precision.MONTH_ONLY, false);
                    return;
                }
            }

            Matcher y = YEAR_ONLY.matcher(value);
            if (y.matches()) {
                dayPicker.setValue(null);
                monthCombo.setValue(null);
                yearField.setText(y.group(1));
                precisionCombo.setValue(Precision.YEAR_ONLY);
                updateControlsForPrecision(Precision.YEAR_ONLY, false);
                return;
            }

            dayPicker.setValue(null);
            monthCombo.setValue(null);
            yearField.clear();
            precisionCombo.setValue(Precision.UNKNOWN);
            updateControlsForPrecision(Precision.UNKNOWN, false);
        } finally {
            updating = false;
        }
    }

    /**
     * Returns the entered date as normalized text ({@code YYYY-MM-DD},
     * {@code YYYY-MM}, {@code YYYY}, or {@code ""}).
     */
    public String getDateValue() {
        Precision precision = precisionCombo.getValue();
        if (precision == null || precision == Precision.UNKNOWN) {
            return "";
        }
        return switch (precision) {
            case FULL_DAY -> dayPicker.getValue() != null ? dayPicker.getValue().toString() : "";
            case MONTH_ONLY -> {
                Integer year = parseYear();
                Integer month = monthCombo.getValue();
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

    /** Returns the full date if the current precision is {@link Precision#FULL_DAY}. */
    public Optional<LocalDate> getFullDate() {
        if (precisionCombo.getValue() == Precision.FULL_DAY && dayPicker.getValue() != null) {
            return Optional.of(dayPicker.getValue());
        }
        return Optional.empty();
    }

    /**
     * Validates the input for the active precision and returns a user-facing
     * Spanish error message when invalid.
     */
    public Optional<String> validate(String fieldName) {
        Precision precision = precisionCombo.getValue();
        if (precision == null || precision == Precision.UNKNOWN) {
            return Optional.empty();
        }
        return switch (precision) {
            case FULL_DAY -> dayPicker.getValue() == null
                    ? Optional.of("Indica un día válido en " + fieldName + ".")
                    : Optional.empty();
            case MONTH_ONLY -> {
                if (monthCombo.getValue() == null) {
                    yield Optional.of("Selecciona un mes en " + fieldName + ".");
                }
                yield parseYear() == null
                        ? Optional.of("Indica un año válido de 4 cifras en " + fieldName + ".")
                        : Optional.empty();
            }
            case YEAR_ONLY -> parseYear() == null
                    ? Optional.of("Indica un año válido de 4 cifras en " + fieldName + ".")
                    : Optional.empty();
            case UNKNOWN -> Optional.empty();
        };
    }

    /** Returns the primary control for pairing with {@code Label.setLabelFor}. */
    public Control getFocusControl() {
        return precisionCombo;
    }

    /** Registers an optional callback invoked when precision or value changes. */
    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    private Integer parseYear() {
        String raw = yearField.getText();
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

    private void notifyChange() {
        if (!updating && onChange != null) {
            onChange.run();
        }
    }
}
