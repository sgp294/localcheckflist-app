package com.checkflist.ui;

import java.net.URL;

import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;

/**
 * Gestiona la carga centralizada de {@code estilos.css} y la sincronización
 * automática con el esquema de color claro u oscuro del sistema operativo
 * mediante {@link Platform#getPreferences()}.
 */
public final class ThemeManager {

    private static final String RUTA_ESTILOS = "/ui/estilos.css";
    private static final String CLASE_OSCURO = "tema-oscuro";

    private ThemeManager() {
    }

    /**
     * Aplica la hoja de estilos y mantiene sincronizado el tema claro/oscuro en
     * la escena indicada. Si se proporciona la ventana, desregistra el listener
     * al ocultarse para evitar fugas de memoria.
     *
     * @param scene escena a la que se aplican los estilos
     * @param stage ventana propietaria de la escena (puede ser {@code null})
     */
    public static void apply(Scene scene, Stage stage) {
        URL urlEstilos = ThemeManager.class.getResource(RUTA_ESTILOS);
        if (urlEstilos == null) {
            throw new IllegalStateException("No se encuentra la hoja de estilos: " + RUTA_ESTILOS);
        }
        String hoja = urlEstilos.toExternalForm();
        if (!scene.getStylesheets().contains(hoja)) {
            scene.getStylesheets().add(hoja);
        }

        Parent root = scene.getRoot();
        aplicarEsquema(root, Platform.getPreferences().getColorScheme());

        ChangeListener<ColorScheme> listener = (obs, anterior, nuevo) -> aplicarEsquema(root, nuevo);
        Platform.getPreferences().colorSchemeProperty().addListener(listener);

        if (stage != null) {
            stage.addEventHandler(WindowEvent.WINDOW_HIDDEN, evento ->
                    Platform.getPreferences().colorSchemeProperty().removeListener(listener));
        }
    }

    private static void aplicarEsquema(Parent root, ColorScheme scheme) {
        if (root == null) {
            return;
        }
        boolean oscuro = scheme == ColorScheme.DARK;
        if (oscuro) {
            if (!root.getStyleClass().contains(CLASE_OSCURO)) {
                root.getStyleClass().add(CLASE_OSCURO);
            }
        } else {
            root.getStyleClass().remove(CLASE_OSCURO);
        }
    }
}
