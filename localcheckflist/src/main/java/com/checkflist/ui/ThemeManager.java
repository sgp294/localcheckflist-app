package com.checkflist.ui;

import java.net.URL;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.prefs.Preferences;

import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;

/**
 * Gestiona la carga centralizada de {@code estilos.css}, la selección de tema
 * (automático, claro u oscuro) y la personalización persistente de colores para
 * ambos modos en todas las ventanas y diálogos abiertos.
 */
public final class ThemeManager {

    /** Modo de apariencia elegido por la persona usuaria. */
    public enum ThemeMode {
        SYSTEM,
        LIGHT,
        DARK
    }

    /** Colores principales editables para un modo (claro u oscuro). */
    public record PaletteColors(String accent, String background, String surface, String stars) {
    }

    /** Paletas rápidas predefinidas con sus versiones de modo claro y oscuro. */
    public enum ColorPreset {
        YELLOW(
                "Amarillo",
                new PaletteColors("#e5b324", "#f1f1f3", "#ffffff", "#c79200"),
                new PaletteColors("#e5b324", "#141619", "#1d2025", "#f0be35")),
        BLUE(
                "Azul",
                new PaletteColors("#245ec7", "#e8eef7", "#ffffff", "#b9791a"),
                new PaletteColors("#5898ff", "#0d131f", "#151e2e", "#f0b44c")),
        GREEN(
                "Verde",
                new PaletteColors("#1d6b66", "#e9ede9", "#ffffff", "#b9791a"),
                new PaletteColors("#4fb5ad", "#13191c", "#1c2529", "#e3a84a")),
        PURPLE(
                "Morado",
                new PaletteColors("#7a4fa3", "#efecf5", "#ffffff", "#b9791a"),
                new PaletteColors("#a97be0", "#14121a", "#1d1a26", "#f0b44c"));

        private final String label;
        private final PaletteColors light;
        private final PaletteColors dark;

        ColorPreset(String label, PaletteColors light, PaletteColors dark) {
            this.label = label;
            this.light = light;
            this.dark = dark;
        }

        public String getLabel() {
            return label;
        }

        public PaletteColors getLight() {
            return light;
        }

        public PaletteColors getDark() {
            return dark;
        }
    }

    private static final String RUTA_ESTILOS = "/ui/estilos.css";
    private static final String RUTA_ICONO_APP = "/ui/app-icon.png";
    private static final String CLASE_OSCURO = "tema-oscuro";
    private static final String CLAVE_MODO = "tema_modo";

    private static final String CLAVE_CLARO_ACENTO = "color_claro_acento";
    private static final String CLAVE_CLARO_FONDO = "color_claro_fondo";
    private static final String CLAVE_CLARO_PANEL = "color_claro_panel";
    private static final String CLAVE_CLARO_ESTRELLAS = "color_claro_estrellas";

    private static final String CLAVE_OSCURO_ACENTO = "color_oscuro_acento";
    private static final String CLAVE_OSCURO_FONDO = "color_oscuro_fondo";
    private static final String CLAVE_OSCURO_PANEL = "color_oscuro_panel";
    private static final String CLAVE_OSCURO_ESTRELLAS = "color_oscuro_estrellas";

    private record ResolvedTheme(boolean darkSurface, Color surface, Color text, String css) {
    }

    private static final Map<Scene, Stage> ESCENAS_ACTIVAS = new LinkedHashMap<>();
    private static ThemeMode modoActual = cargarModo();
    private static PaletteColors coloresClaros = cargarPaleta(
            CLAVE_CLARO_ACENTO, CLAVE_CLARO_FONDO, CLAVE_CLARO_PANEL, CLAVE_CLARO_ESTRELLAS,
            ColorPreset.YELLOW.getLight(),
            new PaletteColors("#f5c518", "#ececef", "#ffffff", "#c99700"));
    private static PaletteColors coloresOscuros = cargarPaleta(
            CLAVE_OSCURO_ACENTO, CLAVE_OSCURO_FONDO, CLAVE_OSCURO_PANEL, CLAVE_OSCURO_ESTRELLAS,
            ColorPreset.YELLOW.getDark(),
            new PaletteColors("#f5c518", "#121214", "#1a1b1e", "#f5c518"));
    private static boolean listenerSistemaRegistrado;
    private static Image iconoApp;
    private static boolean iconoAppCargado;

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
     * Cambia el modo de tema, lo persiste y lo aplica al instante a todas las
     * ventanas y diálogos abiertos.
     */
    public static void setMode(ThemeMode mode) {
        modoActual = mode == null ? ThemeMode.SYSTEM : mode;
        guardarClave(CLAVE_MODO, modoActual.name());
        aplicarATodas();
    }

    /** Devuelve la paleta configurada para el modo claro. */
    public static PaletteColors getLightColors() {
        return coloresClaros;
    }

    /** Actualiza y persiste la paleta del modo claro, refrescando todas las escenas. */
    public static void setLightColors(PaletteColors colors) {
        coloresClaros = normalizarPaleta(colors, ColorPreset.YELLOW.getLight());
        guardarPaleta(
                CLAVE_CLARO_ACENTO, CLAVE_CLARO_FONDO, CLAVE_CLARO_PANEL, CLAVE_CLARO_ESTRELLAS,
                coloresClaros);
        aplicarATodas();
    }

    /** Devuelve la paleta configurada para el modo oscuro. */
    public static PaletteColors getDarkColors() {
        return coloresOscuros;
    }

    /** Actualiza y persiste la paleta del modo oscuro, refrescando todas las escenas. */
    public static void setDarkColors(PaletteColors colors) {
        coloresOscuros = normalizarPaleta(colors, ColorPreset.YELLOW.getDark());
        guardarPaleta(
                CLAVE_OSCURO_ACENTO, CLAVE_OSCURO_FONDO, CLAVE_OSCURO_PANEL, CLAVE_OSCURO_ESTRELLAS,
                coloresOscuros);
        aplicarATodas();
    }

    /** Aplica una de las paletas predefinidas tanto al modo claro como al oscuro. */
    public static void applyPreset(ColorPreset preset) {
        Objects.requireNonNull(preset, "La paleta es obligatoria");
        coloresClaros = preset.getLight();
        coloresOscuros = preset.getDark();
        guardarPaleta(
                CLAVE_CLARO_ACENTO, CLAVE_CLARO_FONDO, CLAVE_CLARO_PANEL, CLAVE_CLARO_ESTRELLAS,
                coloresClaros);
        guardarPaleta(
                CLAVE_OSCURO_ACENTO, CLAVE_OSCURO_FONDO, CLAVE_OSCURO_PANEL, CLAVE_OSCURO_ESTRELLAS,
                coloresOscuros);
        aplicarATodas();
    }

    /** Restablece los colores de ambos modos a la paleta inicial (IMDb). */
    public static void resetColors() {
        applyPreset(ColorPreset.YELLOW);
    }

    /** Convierte un {@link Color} de JavaFX a formato hexadecimal {@code #rrggbb}. */
    public static String toHex(Color color) {
        if (color == null) {
            return "#000000";
        }
        int r = (int) Math.round(clamp01(color.getRed()) * 255);
        int g = (int) Math.round(clamp01(color.getGreen()) * 255);
        int b = (int) Math.round(clamp01(color.getBlue()) * 255);
        return String.format(Locale.ROOT, "#%02x%02x%02x", r, g, b);
    }

    /** Parsea un color hexadecimal devolviendo {@code fallback} si no es válido. */
    public static Color parseColor(String hex, Color fallback) {
        if (hex == null || hex.isBlank()) {
            return fallback;
        }
        try {
            return Color.web(hex.trim());
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }

    /**
     * Aplica la hoja de estilos, el tema y los colores personalizados a la
     * escena indicada.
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

        ESCENAS_ACTIVAS.put(scene, stage);
        aplicarAEscena(scene, stage);

        if (stage != null) {
            aplicarIcono(stage);
            stage.addEventHandler(WindowEvent.WINDOW_SHOWN,
                    evento -> Platform.runLater(() -> aplicarAEscena(scene, stage)));
            stage.addEventHandler(WindowEvent.WINDOW_HIDDEN, evento -> ESCENAS_ACTIVAS.remove(scene));
        }
    }

    private static void aplicarIcono(Stage stage) {
        Image icono = obtenerIconoApp();
        if (icono != null && !stage.getIcons().contains(icono)) {
            stage.getIcons().add(icono);
        }
    }

    private static Image obtenerIconoApp() {
        if (!iconoAppCargado) {
            iconoAppCargado = true;
            URL urlIcono = ThemeManager.class.getResource(RUTA_ICONO_APP);
            if (urlIcono != null) {
                Image imagen = new Image(urlIcono.toExternalForm());
                if (!imagen.isError()) {
                    iconoApp = imagen;
                }
            }
        }
        return iconoApp;
    }

    private static void asegurarListenerSistema() {
        if (!listenerSistemaRegistrado) {
            Platform.getPreferences().colorSchemeProperty().addListener(LISTENER_SISTEMA);
            listenerSistemaRegistrado = true;
        }
    }

    private static void aplicarATodas() {
        for (Map.Entry<Scene, Stage> entry : ESCENAS_ACTIVAS.entrySet()) {
            aplicarAEscena(entry.getKey(), entry.getValue());
        }
    }

    private static void aplicarAEscena(Scene scene, Stage stage) {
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

        PaletteColors paleta = oscuro ? coloresOscuros : coloresClaros;
        ResolvedTheme resolved = construirVariablesCss(paleta, oscuro);
        root.setStyle(resolved.css());

        if (stage != null && stage.isShowing()) {
            WindowTitleBarTheme.apply(stage, resolved.darkSurface(), resolved.surface(), resolved.text());
        }
    }

    private static ResolvedTheme construirVariablesCss(PaletteColors paleta, boolean modoOscuro) {
        Color acento = parseColor(paleta.accent(), Color.web("#e5b324"));
        Color fondo = parseColor(paleta.background(), Color.web(modoOscuro ? "#141619" : "#f1f1f3"));
        Color panel = parseColor(paleta.surface(), Color.web(modoOscuro ? "#1d2025" : "#ffffff"));
        Color estrellas = parseColor(paleta.stars(), Color.web(modoOscuro ? "#f0be35" : "#c79200"));

        boolean panelOscuro = luminancia(panel) < 0.5;
        Color texto = panelOscuro ? Color.web("#eef0f3") : Color.web("#1a1c20");
        Color textoAtenuado = panelOscuro
                ? panel.interpolate(Color.web("#e5e8ed"), 0.56)
                : panel.interpolate(Color.web("#1a1c20"), 0.58);
        Color superficieSuave = panelOscuro
                ? panel.interpolate(Color.WHITE, 0.045)
                : panel.interpolate(Color.BLACK, 0.04);
        Color borde = panelOscuro
                ? panel.interpolate(Color.WHITE, 0.11)
                : panel.interpolate(Color.BLACK, 0.13);

        Color acentoHover = modoOscuro
                ? acento.interpolate(Color.WHITE, 0.16)
                : acento.interpolate(Color.BLACK, 0.10);
        Color acentoTexto = luminancia(acento) > 0.42
                ? Color.web("#141619")
                : Color.web("#ffffff");

        // Asegurar legibilidad del acento usado como texto/borde sobre la superficie.
        Color acentoEnlace = acento;
        if (!panelOscuro && luminancia(acento) > 0.52) {
            acentoEnlace = acento.interpolate(Color.BLACK, 0.42);
        } else if (panelOscuro && luminancia(acento) < 0.25) {
            acentoEnlace = acento.interpolate(Color.WHITE, 0.40);
        }

        String css = "-fx-fondo-color: " + toHex(fondo) + "; "
                + "-fx-superficie-color: " + toHex(panel) + "; "
                + "-fx-superficie-suave-color: " + toHex(superficieSuave) + "; "
                + "-fx-texto-color: " + toHex(texto) + "; "
                + "-fx-texto-atenuado-color: " + toHex(textoAtenuado) + "; "
                + "-fx-borde-color: " + toHex(borde) + "; "
                + "-fx-acento-color: " + toHex(acento) + "; "
                + "-fx-acento-hover-color: " + toHex(acentoHover) + "; "
                + "-fx-acento-texto-color: " + toHex(acentoTexto) + "; "
                + "-fx-acento-enlace-color: " + toHex(acentoEnlace) + "; "
                + "-fx-estrellas-color: " + toHex(estrellas) + ";";
        return new ResolvedTheme(panelOscuro, panel, texto, css);
    }

    private static double luminancia(Color color) {
        return 0.299 * color.getRed() + 0.587 * color.getGreen() + 0.114 * color.getBlue();
    }

    private static double clamp01(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }

    private static PaletteColors normalizarPaleta(PaletteColors colors, PaletteColors fallback) {
        if (colors == null) {
            return fallback;
        }
        return new PaletteColors(
                toHex(parseColor(colors.accent(), Color.web(fallback.accent()))),
                toHex(parseColor(colors.background(), Color.web(fallback.background()))),
                toHex(parseColor(colors.surface(), Color.web(fallback.surface()))),
                toHex(parseColor(colors.stars(), Color.web(fallback.stars()))));
    }

    private static ThemeMode cargarModo() {
        try {
            Preferences prefs = Preferences.userNodeForPackage(ThemeManager.class);
            return ThemeMode.valueOf(prefs.get(CLAVE_MODO, ThemeMode.SYSTEM.name()));
        } catch (RuntimeException ex) {
            return ThemeMode.SYSTEM;
        }
    }

    private static PaletteColors cargarPaleta(
            String kAcento,
            String kFondo,
            String kPanel,
            String kEstrellas,
            PaletteColors fallback,
            PaletteColors paletaAnterior) {
        try {
            Preferences prefs = Preferences.userNodeForPackage(ThemeManager.class);
            PaletteColors cargada = new PaletteColors(
                    prefs.get(kAcento, fallback.accent()),
                    prefs.get(kFondo, fallback.background()),
                    prefs.get(kPanel, fallback.surface()),
                    prefs.get(kEstrellas, fallback.stars()));
            if (cargada.equals(paletaAnterior)) {
                guardarPaleta(kAcento, kFondo, kPanel, kEstrellas, fallback);
                return fallback;
            }
            return cargada;
        } catch (RuntimeException ex) {
            return fallback;
        }
    }

    private static void guardarPaleta(
            String kAcento, String kFondo, String kPanel, String kEstrellas, PaletteColors colors) {
        guardarClave(kAcento, colors.accent());
        guardarClave(kFondo, colors.background());
        guardarClave(kPanel, colors.surface());
        guardarClave(kEstrellas, colors.stars());
    }

    private static void guardarClave(String clave, String valor) {
        try {
            Preferences.userNodeForPackage(ThemeManager.class).put(clave, valor);
        } catch (RuntimeException ignored) {
            // Si el entorno no permite persistir preferencias, el cambio sigue activo en memoria.
        }
    }
}
