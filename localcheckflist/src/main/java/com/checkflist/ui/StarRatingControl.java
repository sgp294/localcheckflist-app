package com.checkflist.ui;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;

/**
 * Interactive 5-star rating control fillable by halves, where each half star
 * equals 1 point (1–10 scale, or unrated).
 */
public class StarRatingControl extends HBox {

    private static final int NUM_STARS = 5;
    private static final double STAR_BOX_SIZE = 26.0;
    private static final String STAR_SVG =
            "M 12 1.5 L 15.09 7.76 L 22 8.77 L 17 13.64 L 18.18 20.52 "
            + "L 12 17.27 L 5.82 20.52 L 7 13.64 L 2 8.77 L 8.91 7.76 Z";

    private final HBox starsRow = new HBox(4);
    private final StackPane[] fillContainers = new StackPane[NUM_STARS];
    private final Rectangle[] fillClips = new Rectangle[NUM_STARS];
    private final Label readoutLabel = new Label();
    private final Button clearButton = new Button("Quitar");

    private Integer rating;
    private Integer previewRating;
    private boolean readOnly;
    private Runnable onChange;

    /** Creates a rating control with no initial score. */
    public StarRatingControl() {
        super(12);
        setAlignment(Pos.CENTER_LEFT);

        starsRow.getStyleClass().add("star-selector");
        starsRow.setAlignment(Pos.CENTER_LEFT);
        starsRow.setFocusTraversable(true);

        for (int i = 0; i < NUM_STARS; i++) {
            final int index = i;
            StackPane slot = createStarSlot(index);
            starsRow.getChildren().add(slot);
        }

        starsRow.setOnMouseExited(event -> {
            if (readOnly) {
                return;
            }
            previewRating = null;
            updateView();
        });
        starsRow.setOnKeyPressed(this::handleKeyPressed);

        readoutLabel.setMinWidth(72);

        clearButton.getStyleClass().add("clear-rating-button");
        clearButton.setAccessibleText("Quitar valoración");
        clearButton.setOnAction(event -> {
            setRating(null);
            notifyChange();
        });

        getChildren().addAll(starsRow, readoutLabel, clearButton);
        updateView();
    }

    private StackPane createStarSlot(int index) {
        SVGPath emptyStar = new SVGPath();
        emptyStar.setContent(STAR_SVG);
        emptyStar.getStyleClass().add("star-empty");

        SVGPath filledStar = new SVGPath();
        filledStar.setContent(STAR_SVG);
        filledStar.getStyleClass().add("star-filled");

        // Wrap the filled star in a fixed 26×26 box so a 50% clip cuts cleanly down the center axis.
        Rectangle clip = new Rectangle(0, 0, STAR_BOX_SIZE, STAR_BOX_SIZE);
        StackPane filledLayer = new StackPane(filledStar);
        filledLayer.setAlignment(Pos.CENTER);
        filledLayer.setMinSize(STAR_BOX_SIZE, STAR_BOX_SIZE);
        filledLayer.setPrefSize(STAR_BOX_SIZE, STAR_BOX_SIZE);
        filledLayer.setMaxSize(STAR_BOX_SIZE, STAR_BOX_SIZE);
        filledLayer.setClip(clip);
        filledLayer.setMouseTransparent(true);

        fillContainers[index] = filledLayer;
        fillClips[index] = clip;

        StackPane slot = new StackPane(emptyStar, filledLayer);
        slot.getStyleClass().add("star-slot");
        slot.setAlignment(Pos.CENTER);
        slot.setMinSize(STAR_BOX_SIZE, STAR_BOX_SIZE);
        slot.setPrefSize(STAR_BOX_SIZE, STAR_BOX_SIZE);
        slot.setMaxSize(STAR_BOX_SIZE, STAR_BOX_SIZE);

        slot.setOnMouseMoved((MouseEvent event) -> {
            if (readOnly) {
                return;
            }
            previewRating = computeScore(index, event.getX(), slot.getWidth());
            updateView();
        });

        slot.setOnMouseClicked((MouseEvent event) -> {
            if (readOnly) {
                return;
            }
            starsRow.requestFocus();
            int selected = computeScore(index, event.getX(), slot.getWidth());
            if (rating != null && rating == selected) {
                rating = null;
            } else {
                rating = selected;
            }
            previewRating = null;
            updateView();
            notifyChange();
        });

        return slot;
    }

    private int computeScore(int starIndex, double x, double width) {
        double half = width > 0 ? width / 2.0 : STAR_BOX_SIZE / 2.0;
        return x < half ? starIndex * 2 + 1 : starIndex * 2 + 2;
    }

    private void handleKeyPressed(KeyEvent event) {
        if (readOnly) {
            return;
        }
        KeyCode code = event.getCode();
        switch (code) {
            case RIGHT, UP -> {
                event.consume();
                int next = rating == null ? 1 : Math.min(10, rating + 1);
                setValueFromKeyboard(next);
            }
            case LEFT, DOWN -> {
                event.consume();
                Integer next = (rating == null || rating <= 1) ? null : rating - 1;
                setValueFromKeyboard(next);
            }
            case BACK_SPACE, DELETE, DIGIT0, NUMPAD0 -> {
                event.consume();
                setValueFromKeyboard(null);
            }
            case DIGIT1, NUMPAD1 -> applyDigitKey(event, 1);
            case DIGIT2, NUMPAD2 -> applyDigitKey(event, 2);
            case DIGIT3, NUMPAD3 -> applyDigitKey(event, 3);
            case DIGIT4, NUMPAD4 -> applyDigitKey(event, 4);
            case DIGIT5, NUMPAD5 -> applyDigitKey(event, 5);
            case DIGIT6, NUMPAD6 -> applyDigitKey(event, 6);
            case DIGIT7, NUMPAD7 -> applyDigitKey(event, 7);
            case DIGIT8, NUMPAD8 -> applyDigitKey(event, 8);
            case DIGIT9, NUMPAD9 -> applyDigitKey(event, 9);
            default -> {
            }
        }
    }

    private void applyDigitKey(KeyEvent event, int value) {
        event.consume();
        setValueFromKeyboard(value);
    }

    private void setValueFromKeyboard(Integer next) {
        rating = next;
        previewRating = null;
        updateView();
        notifyChange();
    }

    private void updateView() {
        Integer displayed = previewRating != null ? previewRating : rating;
        int points = displayed == null ? 0 : displayed;

        for (int i = 0; i < NUM_STARS; i++) {
            int remaining = points - i * 2;
            if (remaining >= 2) {
                fillContainers[i].setVisible(true);
                fillClips[i].setWidth(STAR_BOX_SIZE);
            } else if (remaining == 1) {
                fillContainers[i].setVisible(true);
                fillClips[i].setWidth(STAR_BOX_SIZE / 2.0);
            } else {
                fillContainers[i].setVisible(false);
                fillClips[i].setWidth(0);
            }
        }

        if (displayed == null) {
            readoutLabel.setText("Sin valorar");
            readoutLabel.getStyleClass().remove("card-rating");
            if (!readoutLabel.getStyleClass().contains("muted-text")) {
                readoutLabel.getStyleClass().add("muted-text");
            }
        } else {
            readoutLabel.setText(displayed + "/10");
            readoutLabel.getStyleClass().remove("muted-text");
            if (!readoutLabel.getStyleClass().contains("card-rating")) {
                readoutLabel.getStyleClass().add("card-rating");
            }
        }

        boolean hasRating = rating != null && !readOnly;
        clearButton.setVisible(hasRating);
        clearButton.setManaged(hasRating);

        starsRow.setAccessibleText(rating == null
                ? "Valoración: sin valorar"
                : "Valoración: " + rating + " de 10");
    }

    /** Enables or disables read-only mode while keeping the stars visible. */
    public void setReadOnly(boolean readOnly) {
        this.readOnly = readOnly;
        this.previewRating = null;
        starsRow.setFocusTraversable(!readOnly);
        updateView();
    }

    /** Returns the selected rating (1..10), or {@code null} if unrated. */
    public Integer getRating() {
        return rating;
    }

    /**
     * Sets the current rating ({@code null} or an integer between 1 and 10).
     *
     * @param rating new rating value
     */
    public void setRating(Integer rating) {
        if (rating != null && (rating < 1 || rating > 10)) {
            throw new IllegalArgumentException("Rating must be between 1 and 10.");
        }
        this.rating = rating;
        this.previewRating = null;
        updateView();
    }

    /** Returns the focusable control for pairing with {@code Label.setLabelFor}. */
    public Node getFocusControl() {
        return starsRow;
    }

    /** Registers an optional callback invoked when the confirmed rating changes. */
    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    private void notifyChange() {
        if (onChange != null) {
            onChange.run();
        }
    }
}
