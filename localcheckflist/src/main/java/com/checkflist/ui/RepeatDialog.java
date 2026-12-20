package com.checkflist.ui;

import java.net.URL;
import java.util.Optional;

import com.checkflist.service.RepeatAction;

import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * Diálogo modal que se muestra al añadir un registro nuevo a una obra que ya
 * tiene valoraciones o reseñas previas.
 */
public final class RepeatDialog extends Stage {

    private static final String RUTA_ESTILOS = "/ui/estilos.css";

    private RepeatAction accionElegida;

    private RepeatDialog(Window owner) {
        initModality(Modality.APPLICATION_MODAL);
        if (owner != null) {
            initOwner(owner);
        }
        setResizable(false);

        String tituloModal = "Esta obra ya tiene valoraciones o reseñas";
        setTitle(tituloModal);

        Label encabezado = new Label(tituloModal);
        encabezado.getStyleClass().add("titulo-modal");
        encabezado.setWrapText(true);

        Label subtitulo = new Label("¿Qué hacemos con el nuevo registro?");
        subtitulo.getStyleClass().add("texto-atenuado");
        subtitulo.setWrapText(true);

        ToggleGroup grupo = new ToggleGroup();

        VBox cajaAnadir = crearOpcion(
                grupo,
                RepeatAction.ADD,
                "Añadir otra",
                "El nuevo registro guarda su valoración y reseña; el anterior queda intacto.",
                true);

        VBox cajaSobrescribir = crearOpcion(
                grupo,
                RepeatAction.OVERWRITE,
                "Sobrescribir",
                "Se quitan la valoración y la reseña de los registros anteriores. Siguen contando como una vez.",
                false);

        VBox cajaNada = crearOpcion(
                grupo,
                RepeatAction.NONE,
                "No añadir nada",
                "El nuevo registro queda sin valoración ni reseña.",
                false);

        grupo.selectedToggleProperty().addListener((obs, anterior, nuevo) -> {
            actualizarResaltado(cajaAnadir, grupo);
            actualizarResaltado(cajaSobrescribir, grupo);
            actualizarResaltado(cajaNada, grupo);
        });
        actualizarResaltado(cajaAnadir, grupo);
        actualizarResaltado(cajaSobrescribir, grupo);
        actualizarResaltado(cajaNada, grupo);

        VBox opciones = new VBox(10, cajaAnadir, cajaSobrescribir, cajaNada);

        Button botonVolver = new Button("Volver");
        botonVolver.setCancelButton(true);
        botonVolver.setOnAction(evento -> {
            accionElegida = null;
            close();
        });

        Button botonContinuar = new Button("Continuar");
        botonContinuar.getStyleClass().add("boton-principal");
        botonContinuar.setDefaultButton(true);
        botonContinuar.setOnAction(evento -> confirmarSeleccion(grupo));

        HBox acciones = new HBox(10, botonVolver, botonContinuar);
        acciones.setAlignment(Pos.CENTER_RIGHT);
        acciones.getStyleClass().add("modal-acciones");

        VBox raiz = new VBox(14, new VBox(4, encabezado, subtitulo), opciones, acciones);
        raiz.getStyleClass().add("modal-contenedor");
        raiz.setPrefWidth(500);
        raiz.setMinWidth(460);

        Scene scene = new Scene(raiz);
        URL urlEstilos = RepeatDialog.class.getResource(RUTA_ESTILOS);
        if (urlEstilos != null) {
            scene.getStylesheets().add(urlEstilos.toExternalForm());
        }
        if (owner != null
                && owner.getScene() != null
                && owner.getScene().getRoot().getStyleClass().contains("tema-oscuro")) {
            raiz.getStyleClass().add("tema-oscuro");
        }

        scene.addEventFilter(KeyEvent.KEY_PRESSED, evento -> {
            if (evento.getCode() == KeyCode.ESCAPE) {
                evento.consume();
                accionElegida = null;
                close();
            }
        });

        setScene(scene);
    }

    /**
     * Muestra el diálogo de repetición y devuelve la opción confirmada, o
     * {@link Optional#empty()} si el usuario pulsó «Volver» o {@code Esc}.
     */
    public static Optional<RepeatAction> show(Window owner) {
        RepeatDialog dialog = new RepeatDialog(owner);
        dialog.showAndWait();
        return Optional.ofNullable(dialog.accionElegida);
    }

    private VBox crearOpcion(
            ToggleGroup grupo,
            RepeatAction accion,
            String titulo,
            String descripcion,
            boolean seleccionada) {
        RadioButton radio = new RadioButton(titulo);
        radio.setToggleGroup(grupo);
        radio.setUserData(accion);
        radio.setSelected(seleccionada);
        radio.getStyleClass().add("opcion-repeticion-titulo");

        Label textoDescripcion = new Label(descripcion);
        textoDescripcion.getStyleClass().add("opcion-repeticion-descripcion");
        textoDescripcion.setWrapText(true);

        VBox caja = new VBox(4, radio, textoDescripcion);
        caja.getStyleClass().add("opcion-repeticion");
        caja.setUserData(radio);
        caja.setOnMouseClicked(evento -> {
            radio.setSelected(true);
            radio.requestFocus();
        });
        return caja;
    }

    private void actualizarResaltado(VBox caja, ToggleGroup grupo) {
        RadioButton radio = (RadioButton) caja.getUserData();
        boolean activa = grupo.getSelectedToggle() == radio;
        caja.getStyleClass().remove("opcion-repeticion-seleccionada");
        if (activa) {
            caja.getStyleClass().add("opcion-repeticion-seleccionada");
        }
    }

    private void confirmarSeleccion(ToggleGroup grupo) {
        Toggle seleccionado = grupo.getSelectedToggle();
        RepeatAction accion = seleccionado != null
                ? (RepeatAction) seleccionado.getUserData()
                : RepeatAction.ADD;

        if (accion == RepeatAction.OVERWRITE) {
            boolean confirmado = ConfirmDialog.show(
                    this,
                    "¿Sobrescribir?",
                    "Se eliminará el texto de las reseñas anteriores y no se podrá recuperar.",
                    "Cancelar",
                    "Sí, sobrescribir",
                    true);
            if (!confirmado) {
                return;
            }
        }

        accionElegida = accion;
        close();
    }
}
