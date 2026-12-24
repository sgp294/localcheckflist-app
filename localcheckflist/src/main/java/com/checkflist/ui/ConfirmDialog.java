package com.checkflist.ui;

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
 * Reusable modal confirmation dialog consistent with LocalCheckflist's palette
 * and styles.
 */
public final class ConfirmDialog extends Stage {

    private boolean confirmed;

    private ConfirmDialog(
            Window owner,
            String title,
            String message,
            String cancelText,
            String confirmText,
            boolean danger) {
        initModality(Modality.APPLICATION_MODAL);
        if (owner != null) {
            initOwner(owner);
        }
        setResizable(false);
        setTitle(title);

        Label header = new Label(title);
        header.getStyleClass().add("modal-title");
        header.setWrapText(true);

        Label body = new Label(message);
        body.getStyleClass().add("confirm-text");
        body.setWrapText(true);

        Button confirmButton = new Button(confirmText);
        confirmButton.getStyleClass().add(danger ? "danger-solid-button" : "primary-button");
        confirmButton.setDefaultButton(true);
        confirmButton.setOnAction(event -> {
            confirmed = true;
            close();
        });

        HBox actions = new HBox(10);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.getStyleClass().add("modal-actions");
        if (cancelText != null) {
            Button cancelButton = new Button(cancelText);
            cancelButton.setCancelButton(true);
            cancelButton.setOnAction(event -> {
                confirmed = false;
                close();
            });
            actions.getChildren().addAll(cancelButton, confirmButton);
        } else {
            confirmButton.setCancelButton(true);
            actions.getChildren().add(confirmButton);
        }

        VBox root = new VBox(14, header, body, actions);
        root.getStyleClass().add("modal-container");
        root.setPrefWidth(420);
        root.setMinWidth(380);

        Scene scene = new Scene(root);
        ThemeManager.apply(scene, this);

        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                event.consume();
                confirmed = false;
                close();
            }
        });

        setScene(scene);
    }

    /**
     * Shows the confirmation dialog and returns {@code true} only if the user
     * activates the confirmation button.
     */
    public static boolean show(
            Window owner,
            String title,
            String message,
            String cancelText,
            String confirmText,
            boolean danger) {
        ConfirmDialog dialog = new ConfirmDialog(owner, title, message, cancelText, confirmText, danger);
        dialog.showAndWait();
        return dialog.confirmed;
    }

    /** Shows an informational modal error dialog with a single dismissal button. */
    public static void showError(Window owner, String title, String message) {
        ConfirmDialog dialog = new ConfirmDialog(owner, title, message, null, "Aceptar", false);
        dialog.showAndWait();
    }
}
