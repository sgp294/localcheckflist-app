package com.checkflist.ui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

import com.checkflist.service.CoverSearchService;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Selector múltiple de plataformas (0 a N) con filtrado en tiempo real,
 * apertura automática al pulsar, chips con icono y acceso al gestor de iconos.
 */
public class PlatformSelector extends VBox {

    private final Supplier<List<PlatformIconDialog.Entry>> optionsLoader;
    private final BiConsumer<String, String> iconSaver;
    private final CoverSearchService coverSearchService;
    private final String dialogTitle;
    private final String dialogPrompt;

    private final List<String> opcionesExistentes = new ArrayList<>();
    private final Map<String, String> canonicasPorClave = new LinkedHashMap<>();
    private final Map<String, String> imagenesPorClave = new LinkedHashMap<>();
    private final Map<String, String> seleccionadasPorClave = new LinkedHashMap<>();

    private final ObservableList<String> baseDisponibles = FXCollections.observableArrayList();
    private final FilteredList<String> opcionesFiltradas = new FilteredList<>(baseDisponibles, s -> true);

    private final ComboBox<String> desplegable = new ComboBox<>(opcionesFiltradas);
    private final Button botonAnadir = new Button("Añadir");
    private final Button botonIconos = new Button("Iconos…");
    private final FlowPane listaChips = new FlowPane(6, 6);

    private boolean actualizando;

    /**
     * Crea el selector de plataformas.
     *
     * @param optionsLoader proveedor de plataformas existentes con su imagen
     * @param iconSaver función para guardar o quitar el icono de una plataforma
     * @param coverSearchService servicio para descargar logotipos desde URL
     * @param dialogTitle título del diálogo de gestión de iconos
     * @param prompt placeholder del campo de entrada
     * @param textoAccesible etiqueta accesible del control
     */
    public PlatformSelector(
            Supplier<List<PlatformIconDialog.Entry>> optionsLoader,
            BiConsumer<String, String> iconSaver,
            CoverSearchService coverSearchService,
            String dialogTitle,
            String prompt,
            String textoAccesible) {
        super(8);
        this.optionsLoader = Objects.requireNonNull(optionsLoader, "El proveedor de plataformas es obligatorio");
        this.iconSaver = Objects.requireNonNull(iconSaver, "La función de guardado es obligatoria");
        this.coverSearchService = Objects.requireNonNull(coverSearchService, "El servicio de descarga es obligatorio");
        this.dialogTitle = dialogTitle;
        this.dialogPrompt = prompt;

        desplegable.setEditable(true);
        desplegable.setPromptText(prompt);
        desplegable.setAccessibleText(textoAccesible);
        desplegable.setMaxWidth(Double.MAX_VALUE);
        desplegable.setCellFactory(listView -> crearCeldaConIcono());
        HBox.setHgrow(desplegable, Priority.ALWAYS);

        botonAnadir.setMinWidth(Region.USE_PREF_SIZE);
        botonAnadir.setAccessibleText("Añadir a " + textoAccesible.toLowerCase(Locale.forLanguageTag("es")));

        botonIconos.setMinWidth(Region.USE_PREF_SIZE);
        botonIconos.setAccessibleText("Gestionar iconos de " + textoAccesible.toLowerCase(Locale.forLanguageTag("es")));
        botonIconos.setOnAction(evento -> abrirGestorIconos());

        HBox filaEntrada = new HBox(8, desplegable, botonAnadir, botonIconos);
        filaEntrada.setAlignment(Pos.CENTER_LEFT);

        listaChips.getStyleClass().add("lista-chips-seleccionados");
        listaChips.setVisible(false);
        listaChips.setManaged(false);

        getChildren().addAll(filaEntrada, listaChips);

        enlazarEventos();
        reloadOptions();
    }

    /** Vuelve a cargar las opciones y sus iconos desde el servicio. */
    public void reloadOptions() {
        opcionesExistentes.clear();
        canonicasPorClave.clear();
        imagenesPorClave.clear();

        List<PlatformIconDialog.Entry> entradas = optionsLoader.get();
        if (entradas != null) {
            for (PlatformIconDialog.Entry entry : entradas) {
                if (entry == null || entry.name() == null) {
                    continue;
                }
                String limpio = entry.name().trim();
                if (limpio.isEmpty()) {
                    continue;
                }
                String clave = normalizarClave(limpio);
                imagenesPorClave.put(clave, entry.image());
                if (!canonicasPorClave.containsKey(clave)) {
                    canonicasPorClave.put(clave, limpio);
                    opcionesExistentes.add(limpio);
                }
            }
        }
        refrescarChips();
        refrescarDesplegable();
    }

    /** Reemplaza los nombres de plataformas seleccionados actualmente. */
    public void setSelectedNames(List<String> nombres) {
        seleccionadasPorClave.clear();
        if (nombres != null) {
            for (String nombre : nombres) {
                agregarIndividual(nombre);
            }
        }
        refrescarChips();
        refrescarDesplegable();
    }

    /** Incorpora texto pendiente escrito en el editor sin pulsar «Añadir». */
    public void commitPendingInput() {
        String texto = desplegable.getEditor().getText();
        if (texto != null && !texto.isBlank()) {
            anadirTexto(texto);
            limpiarEditor();
        }
    }

    /** Devuelve los nombres seleccionados en orden de inserción. */
    public List<String> getSelectedNames() {
        return new ArrayList<>(seleccionadasPorClave.values());
    }

    /** Devuelve el control principal para asociar con {@code Label.setLabelFor}. */
    public Control getFocusControl() {
        return desplegable;
    }

    private void abrirGestorIconos() {
        PlatformIconDialog dialog = new PlatformIconDialog(
                getScene() != null ? getScene().getWindow() : null,
                dialogTitle,
                dialogPrompt,
                optionsLoader,
                iconSaver,
                coverSearchService);
        dialog.showAndWait();
        reloadOptions();
    }

    private ListCell<String> crearCeldaConIcono() {
        return new ListCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                String clave = normalizarClave(item);
                HBox contenido = new HBox(8,
                        PlatformBadge.createIcon(item, imagenesPorClave.get(clave), 18),
                        new Label(item));
                contenido.setAlignment(Pos.CENTER_LEFT);
                setText(null);
                setGraphic(contenido);
            }
        };
    }

    private void enlazarEventos() {
        TextField editor = desplegable.getEditor();

        editor.addEventFilter(MouseEvent.MOUSE_PRESSED, evento -> {
            aplicarFiltro(editor.getText());
            if (!desplegable.isShowing() && !opcionesFiltradas.isEmpty()) {
                Platform.runLater(() -> {
                    if (!desplegable.isShowing() && !opcionesFiltradas.isEmpty()) {
                        desplegable.show();
                    }
                });
            }
        });

        editor.textProperty().addListener((obs, anterior, nuevo) -> {
            if (actualizando) {
                return;
            }
            String texto = nuevo == null ? "" : nuevo;
            int cursor = editor.getCaretPosition();
            actualizando = true;
            try {
                aplicarFiltro(texto);
                if (!texto.equals(editor.getText())) {
                    editor.setText(texto);
                }
                int pos = Math.min(cursor, editor.getLength());
                editor.positionCaret(pos);
            } finally {
                actualizando = false;
            }

            if (editor.isFocused()) {
                if (!opcionesFiltradas.isEmpty()) {
                    if (!desplegable.isShowing()) {
                        desplegable.show();
                    }
                } else if (desplegable.isShowing()) {
                    desplegable.hide();
                }
            }
        });

        desplegable.setOnAction(evento -> {
            if (actualizando) {
                return;
            }
            Object seleccionado = desplegable.getValue();
            if (seleccionado == null) {
                return;
            }
            String texto = seleccionado.toString().trim();
            if (texto.isEmpty()) {
                return;
            }
            String clave = normalizarClave(texto);
            if (canonicasPorClave.containsKey(clave)) {
                Platform.runLater(() -> {
                    anadirTexto(texto);
                    limpiarEditor();
                });
            }
        });

        editor.addEventFilter(KeyEvent.KEY_PRESSED, evento -> {
            if (evento.getCode() == KeyCode.ENTER && !desplegable.isShowing()) {
                String texto = editor.getText();
                if (texto != null && !texto.isBlank()) {
                    evento.consume();
                    anadirTexto(texto);
                    limpiarEditor();
                }
            }
        });

        botonAnadir.setOnAction(evento -> {
            String texto = editor.getText();
            if (texto != null && !texto.isBlank()) {
                anadirTexto(texto);
                limpiarEditor();
                desplegable.requestFocus();
            }
        });
    }

    private void aplicarFiltro(String texto) {
        String filtro = normalizarClave(texto);
        if (filtro.isEmpty()) {
            opcionesFiltradas.setPredicate(opcion -> true);
        } else {
            opcionesFiltradas.setPredicate(opcion -> normalizarClave(opcion).contains(filtro));
        }
    }

    private void anadirTexto(String raw) {
        if (raw == null || raw.isBlank()) {
            return;
        }
        boolean cambio = false;
        for (String parte : raw.split(",")) {
            if (agregarIndividual(parte)) {
                cambio = true;
            }
        }
        if (cambio) {
            refrescarChips();
            refrescarDesplegable();
        }
    }

    private boolean agregarIndividual(String raw) {
        if (raw == null) {
            return false;
        }
        String limpia = raw.trim();
        if (limpia.isEmpty()) {
            return false;
        }
        String clave = normalizarClave(limpia);
        if (seleccionadasPorClave.containsKey(clave)) {
            return false;
        }
        String canonica = canonicasPorClave.getOrDefault(clave, limpia);
        seleccionadasPorClave.put(clave, canonica);
        return true;
    }

    private void quitarPorClave(String clave) {
        if (seleccionadasPorClave.remove(clave) != null) {
            refrescarChips();
            refrescarDesplegable();
        }
    }

    private void limpiarEditor() {
        actualizando = true;
        try {
            desplegable.getSelectionModel().clearSelection();
            desplegable.setValue(null);
            desplegable.getEditor().clear();
            opcionesFiltradas.setPredicate(opcion -> true);
        } finally {
            actualizando = false;
        }
    }

    private void refrescarDesplegable() {
        actualizando = true;
        try {
            String textoActual = desplegable.getEditor().getText();
            List<String> disponibles = new ArrayList<>();
            for (String opcion : opcionesExistentes) {
                if (!seleccionadasPorClave.containsKey(normalizarClave(opcion))) {
                    disponibles.add(opcion);
                }
            }
            baseDisponibles.setAll(disponibles);
            aplicarFiltro(textoActual);
            if (textoActual != null && !textoActual.equals(desplegable.getEditor().getText())) {
                desplegable.getEditor().setText(textoActual);
            }
        } finally {
            actualizando = false;
        }
    }

    private void refrescarChips() {
        List<Button> chips = new ArrayList<>(seleccionadasPorClave.size());
        for (Map.Entry<String, String> entrada : seleccionadasPorClave.entrySet()) {
            String clave = entrada.getKey();
            String valor = entrada.getValue();

            Label nombre = new Label(valor);
            Label cerrar = new Label("×");
            HBox contenido = new HBox(6,
                    PlatformBadge.createIcon(valor, imagenesPorClave.get(clave), 18),
                    nombre,
                    cerrar);
            contenido.setAlignment(Pos.CENTER_LEFT);

            Button chip = new Button();
            chip.setGraphic(contenido);
            chip.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            chip.getStyleClass().addAll("chip-seleccionado", "chip-plataforma-seleccionado");
            chip.setAccessibleText("Quitar " + valor);
            chip.setOnAction(evento -> quitarPorClave(clave));
            chips.add(chip);
        }

        listaChips.getChildren().setAll(chips);
        boolean hayChips = !chips.isEmpty();
        listaChips.setVisible(hayChips);
        listaChips.setManaged(hayChips);
    }

    private static String normalizarClave(String texto) {
        return texto == null ? "" : texto.trim().toLowerCase(Locale.ROOT);
    }
}
