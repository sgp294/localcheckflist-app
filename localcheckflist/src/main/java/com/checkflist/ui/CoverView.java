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
 * Visual cover component displaying a center-cropped image when available, or
 * a deterministic diagonal gradient with the title's initial as fallback.
 */
public class CoverView extends StackPane {

    /** Standard cover sizes used across cards and detail views. */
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
     * Creates a cover view with the specified size.
     *
     * @param title artwork title (used for the initial and deterministic gradient)
     * @param type artwork type (determines the gradient end color)
     * @param imagePath local image path or URL, or {@code null}
     * @param size preset size ({@link Size#CARD} or {@link Size#DETAIL})
     */
    public CoverView(String title, ArtworkType type, String imagePath, Size size) {
        getStyleClass().add("artwork-cover");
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
            initial.getStyleClass().add("cover-initial");
            if (size == Size.COMPACT) {
                initial.getStyleClass().add("cover-initial-small");
            }
            getChildren().add(initial);
        }
    }

    /** Indicates whether the cover loaded a real image rather than the fallback gradient. */
    public boolean hasImage() {
        return loadedImage != null;
    }

    /** Returns the uncropped loaded image, or {@code null} if none is loaded. */
    public Image getLoadedImage() {
        return loadedImage;
    }

    /**
     * Adds an overlaid badge anchored to a corner of the cover.
     *
     * @param text badge text
     * @param position corner alignment
     * @param margin margin from the cover edge ({@link Insets#EMPTY} to pin flush)
     * @param styleClasses CSS classes applied to the badge label
     * @return the added label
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
        // Only permitted inline style exception: dynamic per-artwork gradient.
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
