package com.checkflist.ui;

import java.util.Optional;
import java.util.function.Consumer;

import com.checkflist.model.Artwork;
import com.checkflist.model.ReviewState;
import com.checkflist.service.ReviewRecord;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Tarjeta clicable de obra que muestra portada, título, valoración (en
 * historial), fecha, primera franquicia, hasta dos categorías y etiqueta de tipo
 * cuando se visualiza la pestaña {@code Todo}.
 */
public class ArtworkCard extends Button {

    private static final double MIN_CARD_WIDTH = 250;
    private static final double PREF_CARD_WIDTH = 332;
    private static final int MAX_VISIBLE_CATEGORIES = 2;

    /**
     * Crea una tarjeta visual para una obra.
     *
     * @param artwork obra a representar
     * @param displayedRating valoración calculada por el servicio
     * @param latestRecord registro más representativo para el modo activo
     * @param pendingOnly {@code true} si se muestra en la vista de pendientes
     * @param showTypeBadge {@code true} en la pestaña {@code Todo}
     * @param onOpen acción al pulsar la tarjeta
     */
    public ArtworkCard(
            Artwork artwork,
            Optional<Integer> displayedRating,
            Optional<ReviewRecord> latestRecord,
            boolean pendingOnly,
            boolean showTypeBadge,
            Consumer<Artwork> onOpen) {
        getStyleClass().add("tarjeta-obra");
        if (pendingOnly && latestRecord.isPresent() && latestRecord.get().state() == ReviewState.WATCHING) {
            getStyleClass().add("tarjeta-en-curso");
        }
        setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        setAlignment(Pos.TOP_LEFT);
        setMinWidth(MIN_CARD_WIDTH);
        setPrefWidth(PREF_CARD_WIDTH);
        setMaxWidth(PREF_CARD_WIDTH);

        CoverView cover = new CoverView(
                artwork.getTitle(),
                artwork.getType(),
                artwork.getImage(),
                CoverView.Size.CARD);

        VBox details = new VBox(4);
        details.setAlignment(Pos.TOP_LEFT);
        details.setMinWidth(0);
        HBox.setHgrow(details, Priority.ALWAYS);

        Label titleLabel = new Label(artwork.getTitle());
        titleLabel.getStyleClass().add("titulo-tarjeta");
        titleLabel.setWrapText(true);
        titleLabel.setTextOverrun(OverrunStyle.ELLIPSIS);
        titleLabel.setMaxHeight(42);
        details.getChildren().add(titleLabel);

        if (!pendingOnly) {
            if (displayedRating.isPresent()) {
                Label star = new Label("★ " + displayedRating.get());
                star.getStyleClass().add("tarjeta-valoracion");
                Label base = new Label("/10");
                base.getStyleClass().add("tarjeta-valoracion-base");
                HBox ratingRow = new HBox(2, star, base);
                ratingRow.setAlignment(Pos.BASELINE_LEFT);
                details.getChildren().add(ratingRow);
            } else {
                Label unrated = new Label("Sin valorar");
                unrated.getStyleClass().add("tarjeta-sin-valorar");
                details.getChildren().add(unrated);
            }
        }

        String dateText = Formats.formatCardDate(latestRecord, pendingOnly);
        Label dateLabel = new Label(dateText);
        dateLabel.getStyleClass().add("tarjeta-fecha");
        dateLabel.setTextOverrun(OverrunStyle.ELLIPSIS);
        details.getChildren().add(dateLabel);

        if (artwork.getFranchises() != null && !artwork.getFranchises().isEmpty()) {
            Label franchiseLabel = new Label(artwork.getFranchises().get(0).getFranchise());
            franchiseLabel.getStyleClass().add("tarjeta-franquicia");
            franchiseLabel.setTextOverrun(OverrunStyle.ELLIPSIS);
            details.getChildren().add(franchiseLabel);
        }

        FlowPane chips = new FlowPane(4, 4);
        chips.setAlignment(Pos.CENTER_LEFT);
        if (showTypeBadge) {
            Label typeChip = new Label(Formats.formatArtworkType(artwork.getType()));
            typeChip.getStyleClass().addAll("chip-tipo", Formats.typeChipStyleClass(artwork.getType()));
            chips.getChildren().add(typeChip);
        }
        if (artwork.getCategories() != null) {
            artwork.getCategories().stream()
                    .limit(MAX_VISIBLE_CATEGORIES)
                    .forEach(category -> {
                        Label chip = new Label(category.getCategory());
                        chip.getStyleClass().add("chip-categoria");
                        chips.getChildren().add(chip);
                    });
        }
        if (!chips.getChildren().isEmpty()) {
            details.getChildren().add(chips);
        }

        HBox content = new HBox(12, cover, details);
        content.setAlignment(Pos.TOP_LEFT);
        content.setMaxWidth(Double.MAX_VALUE);
        setGraphic(content);

        setAccessibleText(buildAccessibleText(artwork, displayedRating, pendingOnly, dateText));
        if (onOpen != null) {
            setOnAction(event -> onOpen.accept(artwork));
        }
    }

    private String buildAccessibleText(
            Artwork artwork,
            Optional<Integer> displayedRating,
            boolean pendingOnly,
            String dateText) {
        StringBuilder sb = new StringBuilder();
        sb.append(artwork.getTitle())
                .append(", ")
                .append(Formats.formatArtworkType(artwork.getType()));
        if (!pendingOnly) {
            sb.append(", ");
            if (displayedRating.isPresent()) {
                sb.append("valoración ").append(displayedRating.get()).append(" de 10");
            } else {
                sb.append("sin valorar");
            }
        }
        sb.append(", ").append(dateText);
        return sb.toString();
    }
}
