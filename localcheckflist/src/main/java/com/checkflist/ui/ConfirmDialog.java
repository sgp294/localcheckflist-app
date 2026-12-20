package com.checkflist.ui;

import java.net.URL;

import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * Diálogo modal de confirmación reutilizable, coherente con la paleta y los
 * estilos de LocalCheckflist.
 */
public final class ConfirmDialog extends Stage {

    private static final String RUTA_ESTILOS = "/ui/estilos.css";

    private boolean confirmado;

    private ConfirmDialog(
            Window owner,
            String titulo,
            String mensaje,
            String textoCancelar,
            String textoConfirmar,
            boolean peligro) {
        initModality(Modality.APPLICATION_MODAL);
        if (owner != null) {
            initOwner(owner);
        }
        setResizable(false);
        setTitle(titulo);

        Label encabezado = new Label(titulo);
        encabezado.getStyleClass().add("titulo-modal");
        encabezado.setWrapText(true);

        Label cuerpo = new Label(mensaje);
        cuerpo.getStyleClass().add("texto-confirmacion");
        cuerpo.setWrapText(true);

        Button botonCancelar = new Button(textoCancelar);
        botonCancelar.setCancelButton(true);
        botonCancelar.setOnAction(evento -> {
            confirmado = false;
            close();
        });

        Button botonConfirmar = new Button(textoConfirmar);
        botonConfirmar.getStyleClass().add(peligro ? "boton-peligro-solido" : "boton-principal");
        botonConfirmar.setDefaultButton(true);
        botonConfirmar.setOnAction(evento -> {
            confirmado = true;
            close();
        });

        HBox acciones = new HBox(10, botonCancelar, botonConfirmar);
        acciones.setAlignment(Pos.CENTER_RIGHT);
        acciones.getStyleClass().add("modal-acciones");

        VBox raiz = new VBox(14, encabezado, cuerpo, acciones);
        raiz.getStyleClass().add("modal-contenedor");
        raiz.setPrefWidth(420);
        raiz.setMinWidth(380);

        Scene scene = new Scene(raiz);
        URL urlEstilos = ConfirmDialog.class.getResource(RUTA_ESTILOS);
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
                confirmado = false;
                close();
            }
        });

        setScene(scene);
    }

    /**
     * Muestra el diálogo de confirmación y devuelve {@code true} únicamente si
     * el usuario pulsa el botón de confirmación.
     */
    public static boolean show(
            Window owner,
            String titulo,
            String mensaje,
            String textoCancelar,
            String textoConfirmar,
            boolean peligro) {
        ConfirmDialog dialog = new ConfirmDialog(owner, titulo, mensaje, textoCancelar, textoConfirmar, peligro);
        dialog.showAndWait();
        return dialog.confirmado;
    }
}
