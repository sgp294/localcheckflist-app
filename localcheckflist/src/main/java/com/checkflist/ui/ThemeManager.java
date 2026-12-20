package com.checkflist.ui;

import java.net.URL;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.prefs.Preferences;

import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;

/**
 * Gestiona la carga centralizada de {@code estilos.css} y la selección de tema
 * (automático según el sistema, claro u oscuro) en todas las ventanas y
 * diálogos modales abiertos.
 */
public final class ThemeManager {

    /** Modo de apariencia elegido por la persona usuaria. */
    public enum ThemeMode {
        SYSTEM,
        LIGHT,
        DARK
    }

    private static final String RUTA_ESTILOS = "/ui/estilos.css";
    private static final String CLASE_OSCURO = "tema-oscuro";
    private static final String CLAVE_PREFERENCIA = "tema_modo";

    private static final Set<Scene> ESCENAS_ACTIVAS = new LinkedHashSet<>();
    private static ThemeMode modoActual = cargarPreferencia();
    private static boolean listenerSistemaRegistrado;

    private static final ChangeListener<ColorScheme> LISTENER_SISTEMA = (obs, anterior, nuevo) -> {
        if (modoActual == ThemeMode.SYSTEM) {
            aplicarATodas();
        }
    };

    private ThemeManager() {
    }

    /** Devuelve el modo de tema actualmente activo. */
    public static ThemeMode getMode() {
        return modoActual;
    }

    /**
     * Cambia el modo de tema, lo persiste en las preferencias del usuario y lo
     * aplica al instante a todas las ventanas y diálogos abiertos.
     *
     * @param mode nuevo modo de tema
     */
    public static void setMode(ThemeMode mode) {
        modoActual = mode == null ? ThemeMode.SYSTEM : mode;
        guardarPreferencia(modoActual);
        aplicarATodas();
    }

    /**
     * Aplica la hoja de estilos y mantiene sincronizado el tema en la escena
     * indicada. Si se proporciona la ventana, la elimina del registro al
     * ocultarse para evitar fugas de memoria.
     *
     * @param scene escena a la que se aplican los estilos
     * @param stage ventana propietaria de la escena (puede ser {@code null})
     */
    public static void apply(Scene scene, Stage stage) {
        asegurarListenerSistema();

        URL urlEstilos = ThemeManager.class.getResource(RUTA_ESTILOS);
        if (urlEstilos == null) {
            throw new IllegalStateException("No se encuentra la hoja de estilos: " + RUTA_ESTILOS);
        }
        String hoja = urlEstilos.toExternalForm();
        if (!scene.getStylesheets().contains(hoja)) {
            scene.getStylesheets().add(hoja);
        }

        ESCENAS_ACTIVAS.add(scene);
        aplicarAEscena(scene);

        if (stage != null) {
            stage.addEventHandler(WindowEvent.WINDOW_HIDDEN, evento -> ESCENAS_ACTIVAS.remove(scene));
        }
    }

    private static void asegurarListenerSistema() {
        if (!listenerSistemaRegistrado) {
            Platform.getPreferences().colorSchemeProperty().addListener(LISTENER_SISTEMA);
            listenerSistemaRegistrado = true;
        }
    }

    private static void aplicarATodas() {
        for (Scene scene : ESCENAS_ACTIVAS) {
            aplicarAEscena(scene);
        }
    }

    private static void aplicarAEscena(Scene scene) {
        Parent root = scene.getRoot();
        if (root == null) {
            return;
        }
        boolean oscuro = switch (modoActual) {
            case DARK -> true;
            case LIGHT -> false;
            case SYSTEM -> Platform.getPreferences().getColorScheme() == ColorScheme.DARK;
        };
        if (oscuro) {
            if (!root.getStyleClass().contains(CLASE_OSCURO)) {
                root.getStyleClass().add(CLASE_OSCURO);
            }
        } else {
            root.getStyleClass().remove(CLASE_OSCURO);
        }
    }

    private static ThemeMode cargarPreferencia() {
        try {
            Preferences prefs = Preferences.userNodeForPackage(ThemeManager.class);
            String guardado = prefs.get(CLAVE_PREFERENCIA, ThemeMode.SYSTEM.name());
            return ThemeMode.valueOf(guardado);
        } catch (RuntimeException ex) {
            return ThemeMode.SYSTEM;
        }
    }

    private static void guardarPreferencia(ThemeMode mode) {
        try {
            Preferences prefs = Preferences.userNodeForPackage(ThemeManager.class);
            prefs.put(CLAVE_PREFERENCIA, mode.name());
        } catch (RuntimeException ignored) {
            // Si el entorno no permite persistir preferencias, el cambio sigue activo en memoria.
        }
    }
}
