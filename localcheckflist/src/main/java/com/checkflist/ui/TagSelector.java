package com.checkflist.ui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Selector reutilizable que permite elegir valores existentes desde un
 * desplegable editable o escribir nuevos valores, mostrándolos como etiquetas
 * eliminables.
 */
public class TagSelector extends VBox {

    private final List<String> opcionesExistentes = new ArrayList<>();
    private final Map<String, String> canonicasPorClave = new LinkedHashMap<>();
    private final Map<String, String> seleccionadasPorClave = new LinkedHashMap<>();

    private final ComboBox<String> desplegable = new ComboBox<>();
    private final Button botonAnadir = new Button("Añadir");
    private final FlowPane listaChips = new FlowPane(6, 6);
    private final Runnable alCambiarTamanio;

    private boolean actualizando;

    /**
     * Crea un selector de etiquetas con opciones existentes y entrada libre.
     *
     * @param opcionesExistentes lista inicial de valores existentes
     * @param prompt texto de ayuda cuando el editor está vacío
     * @param textoAccesible descripción accesible para el desplegable
     * @param alCambiarTamanio callback opcional al añadir o quitar etiquetas
     */
    public TagSelector(
            List<String> opcionesExistentes,
            String prompt,
            String textoAccesible,
            Runnable alCambiarTamanio) {
        super(8);
        this.alCambiarTamanio = alCambiarTamanio;

        if (opcionesExistentes != null) {
            for (String opcion : opcionesExistentes) {
                if (opcion == null) {
                    continue;
                }
                String limpia = opcion.trim();
                if (limpia.isEmpty()) {
                    continue;
                }
                String clave = normalizarClave(limpia);
                if (!canonicasPorClave.containsKey(clave)) {
                    canonicasPorClave.put(clave, limpia);
                    this.opcionesExistentes.add(limpia);
                }
            }
        }

        desplegable.setEditable(true);
        desplegable.setPromptText(prompt);
        desplegable.setAccessibleText(textoAccesible);
        desplegable.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(desplegable, Priority.ALWAYS);

        botonAnadir.setMinWidth(Region.USE_PREF_SIZE);
        botonAnadir.setAccessibleText("Añadir a " + textoAccesible.toLowerCase(Locale.forLanguageTag("es")));

        HBox filaEntrada = new HBox(8, desplegable, botonAnadir);
        filaEntrada.setAlignment(Pos.CENTER_LEFT);

        listaChips.getStyleClass().add("lista-chips-seleccionados");
        listaChips.setVisible(false);
        listaChips.setManaged(false);

        getChildren().addAll(filaEntrada, listaChips);

        enlazarEventos();
        refrescarDesplegable();
    }

    private void enlazarEventos() {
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
            // Solo auto-añadir en onAction cuando coincide con una opción existente elegida del menú.
            if (canonicasPorClave.containsKey(clave)) {
                Platform.runLater(() -> {
                    anadirTexto(texto);
                    limpiarEditor();
                });
            }
        });

        desplegable.getEditor().addEventFilter(KeyEvent.KEY_PRESSED, evento -> {
            if (evento.getCode() == KeyCode.ENTER && !desplegable.isShowing()) {
                String texto = desplegable.getEditor().getText();
                if (texto != null && !texto.isBlank()) {
                    evento.consume();
                    anadirTexto(texto);
                    limpiarEditor();
                }
            }
        });

        botonAnadir.setOnAction(evento -> {
            String texto = desplegable.getEditor().getText();
            if (texto != null && !texto.isBlank()) {
                anadirTexto(texto);
                limpiarEditor();
                desplegable.requestFocus();
            }
        });
    }

    /** Reemplaza los valores seleccionados actualmente. */
    public void setSelectedValues(List<String> valores) {
        seleccionadasPorClave.clear();
        if (valores != null) {
            for (String valor : valores) {
                agregarIndividual(valor);
            }
        }
        refrescarChips();
        refrescarDesplegable();
    }

    /**
     * Incorpora cualquier texto pendiente escrito en el editor sin pulsar
     * «Añadir», para no perderlo al guardar el formulario directamente.
     */
    public void commitPendingInput() {
        String texto = desplegable.getEditor().getText();
        if (texto != null && !texto.isBlank()) {
            anadirTexto(texto);
            limpiarEditor();
        }
    }

    /** Devuelve una copia de los valores seleccionados en orden de inserción. */
    public List<String> getSelectedValues() {
        return new ArrayList<>(seleccionadasPorClave.values());
    }

    /** Devuelve el control principal para asociar con {@code Label.setLabelFor}. */
    public Control getFocusControl() {
        return desplegable;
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
        } finally {
            actualizando = false;
        }
    }

    private void refrescarDesplegable() {
        actualizando = true;
        try {
            List<String> disponibles = new ArrayList<>();
            for (String opcion : opcionesExistentes) {
                if (!seleccionadasPorClave.containsKey(normalizarClave(opcion))) {
                    disponibles.add(opcion);
                }
            }
            String textoActual = desplegable.getEditor().getText();
            desplegable.getItems().setAll(disponibles);
            desplegable.getEditor().setText(textoActual);
        } finally {
            actualizando = false;
        }
    }

    private void refrescarChips() {
        List<Button> chips = new ArrayList<>(seleccionadasPorClave.size());
        for (Map.Entry<String, String> entrada : seleccionadasPorClave.entrySet()) {
            String clave = entrada.getKey();
            String valor = entrada.getValue();

            Button chip = new Button(valor + "  ×");
            chip.getStyleClass().add("chip-seleccionado");
            chip.setAccessibleText("Quitar " + valor);
            chip.setOnAction(evento -> quitarPorClave(clave));
            chips.add(chip);
        }

        listaChips.getChildren().setAll(chips);
        boolean hayChips = !chips.isEmpty();
        listaChips.setVisible(hayChips);
        listaChips.setManaged(hayChips);

        if (alCambiarTamanio != null) {
            alCambiarTamanio.run();
        }
    }

    private static String normalizarClave(String texto) {
        return texto == null ? "" : texto.trim().toLowerCase(Locale.ROOT);
    }
}
