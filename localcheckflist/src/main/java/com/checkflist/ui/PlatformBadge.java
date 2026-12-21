package com.checkflist.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;

/**
 * Componente visual para representar una plataforma de streaming o de
 * videojuegos con su logotipo/imagen (si existe) o un emblema de color con
 * iniciales estilizado desde {@code estilos.css}.
 */
public final class PlatformBadge {

    private static final int NUM_GENERIC_COLORS = 4;

    private PlatformBadge() {
    }

    /**
     * Crea un icono cuadrado redondeado de tamaño {@code size × size} con
     * {@link Tooltip} del nombre de la plataforma.
     */
    public static StackPane createIcon(String name, String imagePath, double size) {
        String safeName = (name == null || name.isBlank()) ? "Plataforma" : name.trim();
        StackPane icon = new StackPane();
        icon.setAlignment(Pos.CENTER);
        icon.setMinSize(size, size);
        icon.setPrefSize(size, size);
        icon.setMaxSize(size, size);
        icon.getStyleClass().add("plataforma-icono");

        double arc = size >= 26 ? 10 : 8;
        Rectangle clip = new Rectangle(size, size);
        clip.setArcWidth(arc);
        clip.setArcHeight(arc);
        icon.setClip(clip);

        Image image = tryLoadImage(imagePath);
        if (image != null) {
            icon.getStyleClass().add("plataforma-icono-imagen");
            ImageView imageView = new ImageView(image);
            double inner = Math.max(12, size - 2);
            imageView.setFitWidth(inner);
            imageView.setFitHeight(inner);
            imageView.setPreserveRatio(true);
            imageView.setSmooth(true);
            icon.getChildren().add(imageView);
        } else {
            icon.getStyleClass().add(resolveBrandClass(safeName));
            Label badgeText = new Label(shortLabel(safeName));
            badgeText.getStyleClass().add("plataforma-icono-texto");
            badgeText.getStyleClass().add(size <= 22 ? "plataforma-icono-pequeno" : "plataforma-icono-medio");
            icon.getChildren().add(badgeText);
        }

        Tooltip.install(icon, new Tooltip(safeName));
        return icon;
    }

    /**
     * Crea una cápsula compacta con icono + nombre para la ficha de detalle de
     * la obra.
     */
    public static HBox createPill(String name, String imagePath) {
        String safeName = (name == null || name.isBlank()) ? "Plataforma" : name.trim();
        StackPane icon = createIcon(safeName, imagePath, 20);
        Label label = new Label(safeName);
        label.getStyleClass().add("chip-plataforma-texto");

        HBox pill = new HBox(7, icon, label);
        pill.setAlignment(Pos.CENTER_LEFT);
        pill.getStyleClass().add("chip-plataforma");
        return pill;
    }

    private static Image tryLoadImage(String imagePath) {
        if (imagePath == null || imagePath.isBlank()) {
            return null;
        }
        String trimmed = imagePath.trim();
        String uri;
        if (trimmed.startsWith("file:") || trimmed.startsWith("http:") || trimmed.startsWith("https:")) {
            uri = trimmed;
        } else {
            Path path = Path.of(trimmed);
            if (!Files.isRegularFile(path)) {
                return null;
            }
            uri = path.toUri().toString();
        }
        try {
            Image image = new Image(uri, false);
            return image.isError() || image.getWidth() <= 0 || image.getHeight() <= 0 ? null : image;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static String resolveBrandClass(String name) {
        String key = name.toLowerCase(Locale.ROOT);
        if (key.contains("netflix")) {
            return "plataforma-netflix";
        }
        if (key.contains("prime")) {
            return "plataforma-prime";
        }
        if (key.contains("disney")) {
            return "plataforma-disney";
        }
        if (key.contains("hbo") || key.equals("max") || key.contains(" max")) {
            return "plataforma-max";
        }
        if (key.contains("apple tv") || key.contains("appletv")) {
            return "plataforma-appletv";
        }
        if (key.contains("filmin")) {
            return "plataforma-filmin";
        }
        if (key.contains("crunchyroll")) {
            return "plataforma-crunchyroll";
        }
        if (key.contains("movistar")) {
            return "plataforma-movistar";
        }
        if (key.contains("steam")) {
            return "plataforma-steam";
        }
        if (key.contains("playstation") || key.equals("ps5") || key.equals("ps4") || key.equals("ps3")) {
            return "plataforma-playstation";
        }
        if (key.contains("switch") || key.contains("nintendo")) {
            return "plataforma-switch";
        }
        if (key.contains("xbox")) {
            return "plataforma-xbox";
        }
        if (key.contains("epic")) {
            return "plataforma-epic";
        }
        if (key.contains("gog")) {
            return "plataforma-gog";
        }
        if (key.equals("pc") || key.contains("windows")) {
            return "plataforma-pc";
        }
        int hash = Math.floorMod(key.hashCode(), NUM_GENERIC_COLORS);
        return "plataforma-generica-" + hash;
    }

    private static String shortLabel(String name) {
        String key = name.toLowerCase(Locale.ROOT);
        if (key.contains("netflix")) {
            return "N";
        }
        if (key.contains("prime")) {
            return "PV";
        }
        if (key.contains("disney")) {
            return "D+";
        }
        if (key.contains("hbo") || key.equals("max") || key.contains(" max")) {
            return "MAX";
        }
        if (key.contains("apple tv") || key.contains("appletv")) {
            return "tv+";
        }
        if (key.contains("filmin")) {
            return "F";
        }
        if (key.contains("crunchyroll")) {
            return "CR";
        }
        if (key.contains("movistar")) {
            return "M+";
        }
        if (key.contains("steam deck")) {
            return "SD";
        }
        if (key.contains("steam")) {
            return "ST";
        }
        if (key.contains("playstation 5") || key.equals("ps5")) {
            return "PS5";
        }
        if (key.contains("playstation 4") || key.equals("ps4")) {
            return "PS4";
        }
        if (key.contains("playstation")) {
            return "PS";
        }
        if (key.contains("switch")) {
            return "SW";
        }
        if (key.contains("xbox")) {
            return "XB";
        }
        if (key.contains("epic")) {
            return "EG";
        }
        if (key.contains("gog")) {
            return "GOG";
        }
        if (key.equals("pc")) {
            return "PC";
        }

        String[] words = name.trim().split("\\s+");
        if (words.length >= 2) {
            return (firstChar(words[0]) + firstChar(words[1])).toUpperCase(Locale.ROOT);
        }
        String single = words[0];
        return single.length() <= 2
                ? single.toUpperCase(Locale.ROOT)
                : single.substring(0, 2).toUpperCase(Locale.ROOT);
    }

    private static String firstChar(String word) {
        if (word == null || word.isEmpty()) {
            return "";
        }
        return word.substring(0, 1);
    }
}
