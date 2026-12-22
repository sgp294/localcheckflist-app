package com.checkflist.ui;

import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

import com.checkflist.model.BookFormat;

import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;

/**
 * Componente visual para representar una plataforma de streaming, consola o
 * formato de libro con logotipo/imagen (si existe) o emblema estilizado desde
 * {@code estilos.css}.
 */
public final class PlatformBadge {

    /** Entrada genérica de plataforma con nombre y ruta/URL de imagen opcional. */
    public record Item(String name, String image) {
    }

    private record BrandSpec(String cssClass, String label, Predicate<String> matcher) {
    }

    private static final int NUM_GENERIC_COLORS = 4;
    private static final String SVG_PAPEL =
            "M 1 2.5 Q 3.5 1.5 6 3 Q 8.5 1.5 11 2.5 L 11 10 Q 8.5 9 6 10.5 Q 3.5 9 1 10 Z M 6 3 L 6 10.5";
    private static final String SVG_DIGITAL =
            "M 2.5 1 L 9.5 1 L 9.5 11 L 2.5 11 Z M 4.2 3.2 L 7.8 3.2 M 4.2 5.2 L 7.8 5.2 M 4.2 7.2 L 6.6 7.2 M 5.8 9.4 L 6.2 9.4";
    private static final String SVG_AUDIOLIBRO =
            "M 2 7 C 2 2.5 10 2.5 10 7 M 1.5 6.5 L 3.3 6.5 L 3.3 10.2 L 1.5 10.2 Z M 8.7 6.5 L 10.5 6.5 L 10.5 10.2 L 8.7 10.2 Z";

    private static final List<BrandSpec> BRAND_SPECS = List.of(
            new BrandSpec("plataforma-netflix", "N", k -> k.contains("netflix")),
            new BrandSpec("plataforma-prime", "PV", k -> k.contains("prime")),
            new BrandSpec("plataforma-disney", "D+", k -> k.contains("disney")),
            new BrandSpec("plataforma-max", "MAX", k -> k.contains("hbo") || k.equals("max") || k.contains(" max")),
            new BrandSpec("plataforma-appletv", "tv+", k -> k.contains("apple tv") || k.contains("appletv")),
            new BrandSpec("plataforma-filmin", "F", k -> k.contains("filmin")),
            new BrandSpec("plataforma-crunchyroll", "CR", k -> k.contains("crunchyroll")),
            new BrandSpec("plataforma-movistar", "M+", k -> k.contains("movistar")),
            new BrandSpec("plataforma-steam", "SD", k -> k.contains("steam deck")),
            new BrandSpec("plataforma-steam", "ST", k -> k.contains("steam")),
            new BrandSpec("plataforma-playstation", "PS5", k -> k.contains("playstation 5") || k.equals("ps5")),
            new BrandSpec("plataforma-playstation", "PS4", k -> k.contains("playstation 4") || k.equals("ps4")),
            new BrandSpec("plataforma-playstation", "PS", k -> k.contains("playstation") || k.equals("ps3")),
            new BrandSpec("plataforma-switch", "SW", k -> k.contains("switch")),
            new BrandSpec("plataforma-switch", null, k -> k.contains("nintendo")),
            new BrandSpec("plataforma-xbox", "XB", k -> k.contains("xbox")),
            new BrandSpec("plataforma-epic", "EG", k -> k.contains("epic")),
            new BrandSpec("plataforma-gog", "GOG", k -> k.contains("gog")),
            new BrandSpec("plataforma-pc", "PC", k -> k.equals("pc")),
            new BrandSpec("plataforma-pc", null, k -> k.contains("windows")));

    private PlatformBadge() {
    }

    /** Crea un icono cuadrado redondeado de {@code size × size} con tooltip. */
    public static StackPane createIcon(String name, String imagePath, double size) {
        String safeName = (name == null || name.isBlank()) ? "Plataforma" : name.trim();
        StackPane icon = createIconBase(size);
        Image image = UiUtils.tryLoadImage(imagePath);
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
            String key = safeName.toLowerCase(Locale.ROOT);
            BrandSpec spec = findBrand(key);
            icon.getStyleClass().add(spec != null
                    ? spec.cssClass()
                    : "plataforma-generica-" + Math.floorMod(key.hashCode(), NUM_GENERIC_COLORS));
            String text = (spec != null && spec.label() != null) ? spec.label() : fallbackInitials(safeName);
            Label badgeText = new Label(text);
            badgeText.getStyleClass().add("plataforma-icono-texto");
            badgeText.getStyleClass().add(size <= 22 ? "plataforma-icono-pequeno" : "plataforma-icono-medio");
            icon.getChildren().add(badgeText);
        }
        Tooltip.install(icon, new Tooltip(safeName));
        return icon;
    }

    /** Crea un icono cuadrado redondeado para un formato de libro. */
    public static StackPane createBookFormatIcon(BookFormat format, double size) {
        String label = Formats.formatBookFormat(format);
        StackPane icon = createIconBase(size);
        icon.getStyleClass().add(switch (format) {
            case PAPER -> "formato-papel";
            case DIGITAL -> "formato-digital";
            case AUDIOBOOK -> "formato-audiolibro";
        });
        SVGPath svg = new SVGPath();
        svg.setContent(switch (format) {
            case PAPER -> SVG_PAPEL;
            case DIGITAL -> SVG_DIGITAL;
            case AUDIOBOOK -> SVG_AUDIOLIBRO;
        });
        svg.getStyleClass().add("icono-formato-svg");
        double scale = (size * 0.62) / 12.0;
        svg.setScaleX(scale);
        svg.setScaleY(scale);
        icon.getChildren().add(new Group(svg));
        Tooltip.install(icon, new Tooltip(label));
        return icon;
    }

    /** Crea una cápsula compacta con icono + nombre para la ficha de detalle. */
    public static HBox createPill(String name, String imagePath) {
        String safeName = (name == null || name.isBlank()) ? "Plataforma" : name.trim();
        return createPillBase(createIcon(safeName, imagePath, 20), safeName);
    }

    /** Crea una cápsula compacta con icono SVG + nombre para un formato de libro. */
    public static HBox createBookFormatPill(BookFormat format) {
        return createPillBase(createBookFormatIcon(format, 20), Formats.formatBookFormat(format));
    }

    private static StackPane createIconBase(double size) {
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
        return icon;
    }

    private static HBox createPillBase(StackPane icon, String text) {
        Label label = new Label(text);
        label.getStyleClass().add("chip-plataforma-texto");
        HBox pill = new HBox(7, icon, label);
        pill.setAlignment(Pos.CENTER_LEFT);
        pill.getStyleClass().add("chip-plataforma");
        return pill;
    }

    private static BrandSpec findBrand(String key) {
        for (BrandSpec spec : BRAND_SPECS) {
            if (spec.matcher().test(key)) {
                return spec;
            }
        }
        return null;
    }

    private static String fallbackInitials(String name) {
        String[] words = name.trim().split("\\s+");
        if (words.length >= 2) {
            String first = words[0].isEmpty() ? "" : words[0].substring(0, 1);
            String second = words[1].isEmpty() ? "" : words[1].substring(0, 1);
            return (first + second).toUpperCase(Locale.ROOT);
        }
        String single = words[0];
        return single.length() <= 2
                ? single.toUpperCase(Locale.ROOT)
                : single.substring(0, 2).toUpperCase(Locale.ROOT);
    }
}
