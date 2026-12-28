package com.checkflist.ui;

import javafx.animation.Interpolator;
import javafx.animation.TranslateTransition;
import javafx.geometry.Pos;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * Reusable pill toggle switch built on top of {@link ToggleButton} so it keeps
 * native keyboard support, {@code :selected} CSS state, and accessibility.
 */
public class ToggleSwitch extends ToggleButton {

    private static final double THUMB_OFFSET = 9;
    private static final Duration ANIMATION_DURATION = Duration.millis(120);

    private final Region thumb = new Region();
    private TranslateTransition transition;
    private boolean snapNextChange;

    /** Creates an unchecked toggle switch. */
    public ToggleSwitch() {
        getStyleClass().add("toggle-switch");
        setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        setMinSize(40, 22);
        setPrefSize(40, 22);
        setMaxSize(40, 22);

        Region track = new Region();
        track.getStyleClass().add("toggle-switch-track");
        track.setMinSize(40, 22);
        track.setPrefSize(40, 22);
        track.setMaxSize(40, 22);

        thumb.getStyleClass().add("toggle-switch-thumb");
        thumb.setMinSize(16, 16);
        thumb.setPrefSize(16, 16);
        thumb.setMaxSize(16, 16);
        thumb.setTranslateX(-THUMB_OFFSET);

        StackPane graphic = new StackPane(track, thumb);
        graphic.setAlignment(Pos.CENTER);
        graphic.setMouseTransparent(true);
        setGraphic(graphic);

        selectedProperty().addListener((obs, previous, selected) ->
                moveThumb(Boolean.TRUE.equals(selected), !snapNextChange && getScene() != null));
    }

    /** Updates the selected state immediately without playing the slide animation. */
    public void setSelectedInstant(boolean selected) {
        snapNextChange = true;
        try {
            if (isSelected() != selected) {
                setSelected(selected);
            } else {
                moveThumb(selected, false);
            }
        } finally {
            snapNextChange = false;
        }
    }

    private void moveThumb(boolean selected, boolean animate) {
        double targetX = selected ? THUMB_OFFSET : -THUMB_OFFSET;
        if (transition != null) {
            transition.stop();
            transition = null;
        }
        if (!animate) {
            thumb.setTranslateX(targetX);
            return;
        }
        transition = new TranslateTransition(ANIMATION_DURATION, thumb);
        transition.setToX(targetX);
        transition.setInterpolator(Interpolator.EASE_BOTH);
        transition.setOnFinished(event -> transition = null);
        transition.play();
    }

    /**
     * Builds a settings row with a title, optional subtitle, and right-aligned
     * {@link ToggleSwitch}. Clicking the text region toggles the switch.
     */
    public static HBox createSettingRow(String title, String subtitle, ToggleSwitch toggle) {
        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("toggle-row-title");
        titleLabel.setWrapText(true);
        titleLabel.setLabelFor(toggle);

        VBox textBox = new VBox(2, titleLabel);
        textBox.setAlignment(Pos.CENTER_LEFT);
        textBox.setMinWidth(0);
        if (subtitle != null && !subtitle.isBlank()) {
            Label subtitleLabel = new Label(subtitle);
            subtitleLabel.getStyleClass().add("secondary-text");
            subtitleLabel.setWrapText(true);
            textBox.getChildren().add(subtitleLabel);
        }
        HBox.setHgrow(textBox, Priority.ALWAYS);

        toggle.setAccessibleText(title);
        toggle.setMinWidth(Region.USE_PREF_SIZE);

        HBox row = new HBox(14, textBox, toggle);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("toggle-setting-row");
        row.addEventHandler(MouseEvent.MOUSE_CLICKED, event -> {
            if (!toggle.isDisabled() && event.getTarget() != toggle) {
                toggle.fire();
                toggle.requestFocus();
            }
        });
        return row;
    }
}
