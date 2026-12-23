package com.checkflist.ui;

import javafx.animation.FadeTransition;
import javafx.beans.binding.Bindings;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * Embedded overlay for displaying an enlarged cover with a smooth fade
 * transition, dismissible via backdrop click, the "Cerrar" button, or
 * {@code Esc}.
 */
public class CoverLightbox extends StackPane {

    private static final Duration ANIMATION_DURATION = Duration.millis(140);

    private final Label titleLabel = new Label();
    private final Button closeButton = new Button("Cerrar");
    private final ImageView enlargedImage = new ImageView();

    private FadeTransition animation;
    private Node focusOrigin;

    /** Builds the lightbox overlay, initially hidden. */
    public CoverLightbox() {
        titleLabel.getStyleClass().add("section-subtitle");
        titleLabel.setTextOverrun(OverrunStyle.ELLIPSIS);
        titleLabel.setMinWidth(0);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        closeButton.setAccessibleText("Cerrar vista ampliada de la portada");
        closeButton.setMinWidth(Region.USE_PREF_SIZE);
        closeButton.setOnAction(event -> close());

        HBox header = new HBox(12, titleLabel, spacer, closeButton);
        header.setAlignment(Pos.CENTER_LEFT);

        enlargedImage.setPreserveRatio(true);
        enlargedImage.setSmooth(true);

        StackPane frame = new StackPane(enlargedImage);
        frame.getStyleClass().add("cover-lightbox-frame");
        frame.setAlignment(Pos.CENTER);

        VBox card = new VBox(12, header, frame);
        card.getStyleClass().add("cover-lightbox-card");
        card.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        card.addEventHandler(MouseEvent.MOUSE_CLICKED, MouseEvent::consume);

        getStyleClass().add("cover-lightbox-backdrop");
        setAlignment(Pos.CENTER);
        setVisible(false);
        setManaged(false);
        getChildren().setAll(card);
        setOnMouseClicked(event -> close());
    }

    /** Indicates whether the lightbox overlay is currently visible. */
    public boolean isOpen() {
        return isVisible();
    }

    /** Opens the lightbox displaying {@code image} fitted to {@code hostBounds}. */
    public void open(Image image, String title, Region hostBounds, Node focusOrigin) {
        if (image == null) {
            return;
        }
        stopAnimation();
        this.focusOrigin = focusOrigin;
        titleLabel.setText(title == null ? "" : title);
        enlargedImage.setImage(image);

        enlargedImage.fitWidthProperty().unbind();
        enlargedImage.fitHeightProperty().unbind();
        enlargedImage.fitWidthProperty().bind(Bindings.createDoubleBinding(
                () -> Math.min(Math.max(240, hostBounds.getWidth() - 120), image.getWidth() * 2.0),
                hostBounds.widthProperty()));
        enlargedImage.fitHeightProperty().bind(Bindings.createDoubleBinding(
                () -> Math.min(Math.max(220, hostBounds.getHeight() - 160), image.getHeight() * 2.0),
                hostBounds.heightProperty()));

        setOpacity(0);
        setVisible(true);
        setManaged(true);

        animation = new FadeTransition(ANIMATION_DURATION, this);
        animation.setFromValue(0);
        animation.setToValue(1);
        animation.setOnFinished(event -> animation = null);
        animation.play();

        closeButton.requestFocus();
    }

    /** Closes the lightbox overlay, releases the image, and restores previous focus. */
    public void close() {
        stopAnimation();
        enlargedImage.fitWidthProperty().unbind();
        enlargedImage.fitHeightProperty().unbind();
        enlargedImage.setImage(null);
        boolean wasVisible = isVisible();
        setVisible(false);
        setManaged(false);
        if (wasVisible && focusOrigin != null && focusOrigin.getScene() != null) {
            focusOrigin.requestFocus();
        }
        focusOrigin = null;
    }

    private void stopAnimation() {
        if (animation != null) {
            animation.stop();
            animation = null;
        }
    }
}
