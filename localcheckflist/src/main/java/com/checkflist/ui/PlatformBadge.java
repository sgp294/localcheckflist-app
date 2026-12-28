package com.checkflist.ui;

import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

import com.checkflist.model.BookFormat;

import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;

/**
 * Visual component representing a streaming service, game console, or book
 * format using a logo image (when available) or a styled badge from
 * {@code styles.css}.
 */
public final class PlatformBadge {

    /** Generic platform entry with name and optional image path/URL. */
    public record Item(String name, String image) {
    }

    private record BrandSpec(String cssClass, String label, Predicate<String> matcher) {
    }

    private static final int NUM_GENERIC_COLORS = 4;
    private static final String SVG_PAPER =
            "M 1 2.5 Q 3.5 1.5 6 3 Q 8.5 1.5 11 2.5 L 11 10 Q 8.5 9 6 10.5 Q 3.5 9 1 10 Z M 6 3 L 6 10.5";
    private static final String SVG_DIGITAL =
            "M 2.5 1 L 9.5 1 L 9.5 11 L 2.5 11 Z M 4.2 3.2 L 7.8 3.2 M 4.2 5.2 L 7.8 5.2 M 4.2 7.2 L 6.6 7.2 M 5.8 9.4 L 6.2 9.4";
    private static final String SVG_AUDIOBOOK =
            "M 2 7 C 2 2.5 10 2.5 10 7 M 1.5 6.5 L 3.3 6.5 L 3.3 10.2 L 1.5 10.2 Z M 8.7 6.5 L 10.5 6.5 L 10.5 10.2 L 8.7 10.2 Z";

    private static final List<BrandSpec> BRAND_SPECS = List.of(
            new BrandSpec("platform-netflix", "N", k -> k.contains("netflix")),
            new BrandSpec("platform-prime", "PV", k -> k.contains("prime")),
            new BrandSpec("platform-disney", "D+", k -> k.contains("disney")),
            new BrandSpec("platform-max", "MAX", k -> k.contains("hbo") || k.equals("max") || k.contains(" max")),
            new BrandSpec("platform-appletv", "tv+", k -> k.contains("apple tv") || k.contains("appletv")),
            new BrandSpec("platform-filmin", "F", k -> k.contains("filmin")),
            new BrandSpec("platform-crunchyroll", "CR", k -> k.contains("crunchyroll")),
            new BrandSpec("platform-movistar", "M+", k -> k.contains("movistar")),
            new BrandSpec("platform-steam", "SD", k -> k.contains("steam deck")),
            new BrandSpec("platform-steam", "ST", k -> k.contains("steam")),
            new BrandSpec("platform-playstation", "PS5", k -> k.contains("playstation 5") || k.equals("ps5")),
            new BrandSpec("platform-playstation", "PS4", k -> k.contains("playstation 4") || k.equals("ps4")),
            new BrandSpec("platform-playstation", "PS", k -> k.contains("playstation") || k.equals("ps3")),
            new BrandSpec("platform-switch", "SW", k -> k.contains("switch")),
            new BrandSpec("platform-switch", null, k -> k.contains("nintendo")),
            new BrandSpec("platform-xbox", "XB", k -> k.contains("xbox")),
            new BrandSpec("platform-epic", "EG", k -> k.contains("epic")),
            new BrandSpec("platform-gog", "GOG", k -> k.contains("gog")),
            new BrandSpec("platform-pc", "PC", k -> k.equals("pc")),
            new BrandSpec("platform-pc", null, k -> k.contains("windows")));

    private PlatformBadge() {
    }

    /** Creates a rounded square icon of {@code size × size} with a tooltip. */
    public static StackPane createIcon(String name, String imagePath, double size) {
        String safeName = (name == null || name.isBlank()) ? "Plataforma" : name.trim();
        StackPane icon = createIconBase(size);
        Image image = UiUtils.tryLoadScaledImage(imagePath, 48, 48, false);
        if (image != null) {
            icon.getStyleClass().add("platform-icon-image");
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
                    : "platform-generic-" + Math.floorMod(key.hashCode(), NUM_GENERIC_COLORS));
            String text = (spec != null && spec.label() != null) ? spec.label() : fallbackInitials(safeName);
            Label badgeText = new Label(text);
            badgeText.getStyleClass().add("platform-icon-text");
            badgeText.getStyleClass().add(size <= 22 ? "platform-icon-small" : "platform-icon-medium");
            icon.getChildren().add(badgeText);
        }
        Tooltip.install(icon, new Tooltip(safeName));
        return icon;
    }

    /** Creates a rounded square icon for a book format. */
    public static StackPane createBookFormatIcon(BookFormat format, double size) {
        String label = Formats.formatBookFormat(format);
        StackPane icon = createIconBase(size);
        icon.getStyleClass().add(switch (format) {
            case PAPER -> "format-paper";
            case DIGITAL -> "format-digital";
            case AUDIOBOOK -> "format-audiobook";
        });
        SVGPath svg = new SVGPath();
        svg.setContent(switch (format) {
            case PAPER -> SVG_PAPER;
            case DIGITAL -> SVG_DIGITAL;
            case AUDIOBOOK -> SVG_AUDIOBOOK;
        });
        svg.getStyleClass().add("format-svg-icon");
        double scale = (size * 0.62) / 12.0;
        svg.setScaleX(scale);
        svg.setScaleY(scale);
        icon.getChildren().add(new Group(svg));
        Tooltip.install(icon, new Tooltip(label));
        return icon;
    }

    /** Creates a compact pill with icon + name for detail views. */
    public static HBox createPill(String name, String imagePath) {
        String safeName = (name == null || name.isBlank()) ? "Plataforma" : name.trim();
        return createPillBase(createIcon(safeName, imagePath, 20), safeName, null);
    }

    /** Creates a compact pill with SVG icon + name for a book format. */
    public static HBox createBookFormatPill(BookFormat format) {
        return createPillBase(createBookFormatIcon(format, 20), Formats.formatBookFormat(format), null);
    }

    /** Creates an extra-compact pill with 16px icon + name for artwork cards. */
    public static HBox createCompactPill(String name, String imagePath) {
        String safeName = (name == null || name.isBlank()) ? "Plataforma" : name.trim();
        return createPillBase(createIcon(safeName, imagePath, 16), safeName, "card-platform-chip");
    }

    /** Creates an extra-compact pill with 16px SVG icon + name for a book format on cards. */
    public static HBox createCompactBookFormatPill(BookFormat format) {
        return createPillBase(
                createBookFormatIcon(format, 16),
                Formats.formatBookFormat(format),
                "card-platform-chip");
    }

    private static StackPane createIconBase(double size) {
        StackPane icon = new StackPane();
        icon.setAlignment(Pos.CENTER);
        icon.setMinSize(size, size);
        icon.setPrefSize(size, size);
        icon.setMaxSize(size, size);
        icon.getStyleClass().add("platform-icon");

        double arc = size >= 26 ? 10 : 8;
        Rectangle clip = new Rectangle(size, size);
        clip.setArcWidth(arc);
        clip.setArcHeight(arc);
        icon.setClip(clip);
        return icon;
    }

    private static HBox createPillBase(StackPane icon, String text, String extraClass) {
        Label label = new Label(text);
        label.getStyleClass().add("platform-chip-text");
        label.setTextOverrun(OverrunStyle.ELLIPSIS);
        label.setMinWidth(0);
        HBox pill = new HBox(extraClass != null ? 5 : 7, icon, label);
        pill.setAlignment(Pos.CENTER_LEFT);
        pill.getStyleClass().add("platform-chip");
        if (extraClass != null) {
            pill.getStyleClass().add(extraClass);
        }
        Tooltip.install(pill, new Tooltip(text));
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
