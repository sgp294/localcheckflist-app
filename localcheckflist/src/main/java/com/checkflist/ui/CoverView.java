package com.checkflist.ui;

import java.util.Locale;

import com.checkflist.model.ArtworkType;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;

/**
 * Componente visual de portada con recorte centrado cuando hay imagen, o
 * degradado diagonal determinista con la inicial del título cuando falta.
 */
public class CoverView extends StackPane {

    /** Tamaños estándar de portada en tarjeta y en ficha. */
    public enum Size {
        COMPACT(46, 66),
        CARD(64, 92),
        DETAIL(90, 130);

        final double width;
        final double height;

        Size(double width, double height) {
            this.width = width;
            this.height = height;
        }
    }

    private static final String[] START_PALETTE = {
        "#2f4858", "#3d5a80", "#4a5759", "#5c4d7d",
        "#3b6978", "#6d597a", "#52796f", "#7f5539"
    };

    private final Image loadedImage;

    /**
     * Crea una vista de portada del tamaño indicado.
     *
     * @param title título de la obra (para inicial y color determinista)
     * @param type tipo de obra (define el color final del degradado)
     * @param imagePath ruta de imagen local o URL, o {@code null}
     * @param size tamaño predefinido ({@link Size#CARD} o {@link Size#DETAIL})
     */
    public CoverView(String title, ArtworkType type, String imagePath, Size size) {
        getStyleClass().add("portada-obra");
        setAlignment(Pos.CENTER);

        setMinSize(size.width, size.height);
        setPrefSize(size.width, size.height);
        setMaxSize(size.width, size.height);

        Rectangle clip = new Rectangle(size.width, size.height);
        clip.setArcWidth(12);
        clip.setArcHeight(12);
        setClip(clip);

        this.loadedImage = UiUtils.tryLoadImage(imagePath);
        if (this.loadedImage != null) {
            getChildren().add(createCroppedImageView(this.loadedImage, size));
        } else {
            applyFallbackGradient(title, type);
            Label initial = new Label(extractInitial(title));
            initial.getStyleClass().add("portada-inicial");
            if (size == Size.COMPACT) {
                initial.getStyleClass().add("portada-inicial-pequena");
            }
            getChildren().add(initial);
        }
    }

    /** Indica si la portada cargó una imagen real (y no el degradado de reserva). */
    public boolean hasImage() {
        return loadedImage != null;
    }

    /** Devuelve la imagen cargada sin recortar, o {@code null} si no hay imagen. */
    public Image getLoadedImage() {
        return loadedImage;
    }

    /**
     * Añade una insignia superpuesta sobre una esquina de la portada.
     *
     * @param text texto de la insignia
     * @param position esquina donde se alinea la insignia
     * @param margin margen respecto al borde de la portada ({@link Insets#EMPTY} para pegarla a la esquina)
     * @param styleClasses clases CSS aplicadas a la etiqueta
     * @return la etiqueta añadida
     */
    public Label addCornerBadge(String text, Pos position, Insets margin, String... styleClasses) {
        Label badge = new Label(text);
        if (styleClasses != null && styleClasses.length > 0) {
            badge.getStyleClass().addAll(styleClasses);
        }
        badge.setMouseTransparent(true);
        StackPane.setAlignment(badge, position);
        if (margin != null && !Insets.EMPTY.equals(margin)) {
            StackPane.setMargin(badge, margin);
        }
        getChildren().add(badge);
        return badge;
    }

    private ImageView createCroppedImageView(Image image, Size size) {
        ImageView view = new ImageView(image);
        view.setSmooth(true);
        view.setPreserveRatio(false);
        view.setFitWidth(size.width);
        view.setFitHeight(size.height);

        double imgW = image.getWidth();
        double imgH = image.getHeight();
        double targetRatio = size.width / size.height;
        double imgRatio = imgW / imgH;

        if (imgRatio > targetRatio) {
            double cropW = imgH * targetRatio;
            double offsetX = (imgW - cropW) / 2.0;
            view.setViewport(new Rectangle2D(offsetX, 0, cropW, imgH));
        } else {
            double cropH = imgW / targetRatio;
            double offsetY = (imgH - cropH) / 2.0;
            view.setViewport(new Rectangle2D(0, offsetY, imgW, cropH));
        }
        return view;
    }

    private void applyFallbackGradient(String title, ArtworkType type) {
        String key = title == null ? "" : title.trim().toLowerCase(Locale.ROOT);
        int index = Math.floorMod(key.hashCode(), START_PALETTE.length);
        String startHex = START_PALETTE[index];
        String endHex = Formats.typeColorHex(type);
        // Única excepción de estilo en línea permitida: degradado dinámico por obra.
        setStyle("-fx-background-color: linear-gradient(from 0% 0% to 100% 100%, "
                + startHex + ", " + endHex + ");");
    }

    private String extractInitial(String title) {
        if (title == null) {
            return "?";
        }
        String trimmed = title.trim();
        if (trimmed.isEmpty()) {
            return "?";
        }
        int codePoint = trimmed.codePointAt(0);
        return new String(Character.toChars(codePoint)).toUpperCase(Locale.forLanguageTag("es"));
    }
}
