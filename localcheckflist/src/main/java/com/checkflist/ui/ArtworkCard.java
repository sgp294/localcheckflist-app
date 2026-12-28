package com.checkflist.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import com.checkflist.model.Artwork;
import com.checkflist.model.BookFormat;
import com.checkflist.model.Category;
import com.checkflist.model.Franchise;
import com.checkflist.model.GamePlatform;
import com.checkflist.model.ReviewRecord;
import com.checkflist.model.ReviewState;
import com.checkflist.model.WhereToSee;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Clickable artwork card displaying a cover (with a bottom-left type badge on
 * the "Todo" tab), title, rating and date (in history), platforms/formats next
 * to the franchise, and full-width category chips underneath.
 */
public class ArtworkCard extends Button {

    private static final double MIN_CARD_WIDTH = 250;
    private static final double PREF_CARD_WIDTH = 332;
    private static final double CARD_HEIGHT = 158;
    private static final int MAX_VISIBLE_FRANCHISES = 2;
    private static final int MAX_VISIBLE_CATEGORIES = 3;

    /**
     * Creates a visual card for an artwork.
     *
     * @param artwork artwork to render
     * @param displayedRating rating computed by the service
     * @param latestRecord most representative record for the active mode
     * @param pendingOnly {@code true} when rendered inside the pending view
     * @param showTypeBadge {@code true} on the "Todo" tab
     * @param onOpen callback invoked when the card is activated
     */
    public ArtworkCard(
            Artwork artwork,
            Optional<Integer> displayedRating,
            Optional<ReviewRecord> latestRecord,
            boolean pendingOnly,
            boolean showTypeBadge,
            Consumer<Artwork> onOpen) {
        getStyleClass().add("artwork-card");
        if (pendingOnly && latestRecord.isPresent() && latestRecord.get().state() == ReviewState.WATCHING) {
            getStyleClass().add("card-in-progress");
        }
        setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        setAlignment(Pos.TOP_LEFT);
        setMinWidth(MIN_CARD_WIDTH);
        setPrefWidth(PREF_CARD_WIDTH);
        setMaxWidth(PREF_CARD_WIDTH);
        setMinHeight(CARD_HEIGHT);
        setPrefHeight(CARD_HEIGHT);
        setMaxHeight(CARD_HEIGHT);

        CoverView cover = new CoverView(
                artwork.getTitle(),
                artwork.getType(),
                artwork.getImage(),
                CoverView.Size.CARD);

        if (showTypeBadge) {
            cover.addCornerBadge(
                    Formats.formatArtworkType(artwork.getType()),
                    Pos.BOTTOM_LEFT,
                    Insets.EMPTY,
                    "type-chip",
                    "cover-type-chip",
                    Formats.typeChipStyleClass(artwork.getType()));
        }

        VBox details = new VBox(5);
        details.setAlignment(Pos.TOP_LEFT);
        details.setMinWidth(0);
        HBox.setHgrow(details, Priority.ALWAYS);

        Label titleLabel = new Label(artwork.getTitle());
        titleLabel.getStyleClass().add("section-subtitle");
        titleLabel.setWrapText(true);
        titleLabel.setTextOverrun(OverrunStyle.ELLIPSIS);
        titleLabel.setMaxHeight(42);
        titleLabel.setTooltip(new Tooltip(artwork.getTitle()));
        details.getChildren().add(titleLabel);

        String dateText = Formats.formatCardDate(latestRecord, pendingOnly);
        if (!pendingOnly) {
            Node ratingNode;
            if (displayedRating.isPresent()) {
                Label star = new Label("★ " + displayedRating.get());
                star.getStyleClass().add("card-rating");
                Label base = new Label("/10");
                base.getStyleClass().add("secondary-text");
                HBox ratingBox = new HBox(2, star, base);
                ratingBox.setAlignment(Pos.BASELINE_LEFT);
                ratingNode = ratingBox;
            } else {
                Label unrated = new Label("Sin valorar");
                unrated.getStyleClass().add("secondary-text");
                ratingNode = unrated;
            }

            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);

            Label dateLabel = new Label(dateText);
            dateLabel.getStyleClass().add("secondary-text");
            dateLabel.setMinWidth(Region.USE_PREF_SIZE);

            HBox ratingDateRow = new HBox(8, ratingNode, spacer, dateLabel);
            ratingDateRow.setAlignment(Pos.BASELINE_LEFT);
            details.getChildren().add(ratingDateRow);
        } else if (!dateText.isEmpty()) {
            Label dateLabel = new Label(dateText);
            dateLabel.getStyleClass().add("secondary-text");
            dateLabel.setTextOverrun(OverrunStyle.ELLIPSIS);
            details.getChildren().add(dateLabel);
        }

        List<String> badgeNames = new ArrayList<>();
        List<Node> badgeIcons = buildOriginIcons(latestRecord, badgeNames);
        String partLabel = latestRecord.map(ReviewRecord::partLabel).orElse(null);
        List<String> franchiseNames = artwork.getFranchises() == null
                ? List.of()
                : artwork.getFranchises().stream()
                        .filter(f -> f != null && f.getFranchise() != null && !f.getFranchise().isBlank())
                        .map(Franchise::getFranchise)
                        .toList();

        if (!badgeIcons.isEmpty() || partLabel != null || !franchiseNames.isEmpty()) {
            HBox metaRow = new HBox(6);
            metaRow.setAlignment(Pos.CENTER_LEFT);
            metaRow.getStyleClass().add("platform-franchise-row");

            if (!badgeIcons.isEmpty()) {
                HBox iconsBox = new HBox(4);
                iconsBox.setAlignment(Pos.CENTER_LEFT);
                iconsBox.setMinWidth(Region.USE_PREF_SIZE);
                iconsBox.getChildren().setAll(badgeIcons);
                metaRow.getChildren().add(iconsBox);
            }

            if (partLabel != null) {
                Label partChip = new Label(partLabel);
                partChip.getStyleClass().addAll("part-tag-chip", "card-franchise-chip");
                partChip.setTextOverrun(OverrunStyle.ELLIPSIS);
                partChip.setMinWidth(0);
                partChip.setMaxWidth(110);
                partChip.setTooltip(new Tooltip(partLabel));
                metaRow.getChildren().add(partChip);
            }

            if (!franchiseNames.isEmpty()) {
                HBox franchisesBox = new HBox(4);
                franchisesBox.setAlignment(Pos.CENTER_LEFT);
                franchisesBox.setMinWidth(0);

                int visible = Math.min(franchiseNames.size(), MAX_VISIBLE_FRANCHISES);
                for (int i = 0; i < visible; i++) {
                    String name = franchiseNames.get(i);
                    Label chip = new Label(name);
                    chip.getStyleClass().addAll("franchise-chip", "card-franchise-chip");
                    chip.setTextOverrun(OverrunStyle.ELLIPSIS);
                    chip.setMinWidth(0);
                    chip.setTooltip(new Tooltip(name));
                    franchisesBox.getChildren().add(chip);
                }
                if (franchiseNames.size() > MAX_VISIBLE_FRANCHISES) {
                    Label extra = new Label("+" + (franchiseNames.size() - MAX_VISIBLE_FRANCHISES));
                    extra.getStyleClass().add("extra-platforms-counter");
                    extra.setMinWidth(Region.USE_PREF_SIZE);
                    franchisesBox.getChildren().add(extra);
                }
                metaRow.getChildren().add(franchisesBox);
            }

            details.getChildren().add(metaRow);
        }

        HBox topRow = new HBox(12, cover, details);
        topRow.setAlignment(Pos.TOP_LEFT);
        topRow.setMaxWidth(Double.MAX_VALUE);
        VBox.setVgrow(topRow, Priority.ALWAYS);

        VBox content = new VBox(8, topRow);
        content.setMaxWidth(Double.MAX_VALUE);
        content.setPrefHeight(Double.MAX_VALUE);

        List<String> categoryNames = artwork.getCategories() == null
                ? List.of()
                : artwork.getCategories().stream()
                        .filter(c -> c != null && c.getCategory() != null && !c.getCategory().isBlank())
                        .map(Category::getCategory)
                        .toList();
        if (!categoryNames.isEmpty()) {
            HBox categoriesRow = new HBox(5);
            categoriesRow.setAlignment(Pos.CENTER_LEFT);
            categoriesRow.setMaxWidth(Double.MAX_VALUE);
            categoriesRow.getStyleClass().add("card-categories-row");

            int visible = Math.min(categoryNames.size(), MAX_VISIBLE_CATEGORIES);
            for (int i = 0; i < visible; i++) {
                Label chip = new Label(categoryNames.get(i));
                chip.getStyleClass().add("category-chip");
                chip.setMinWidth(0);
                chip.setTextOverrun(OverrunStyle.ELLIPSIS);
                categoriesRow.getChildren().add(chip);
            }
            if (categoryNames.size() > MAX_VISIBLE_CATEGORIES) {
                Label extra = new Label("+" + (categoryNames.size() - MAX_VISIBLE_CATEGORIES));
                extra.getStyleClass().add("extra-platforms-counter");
                extra.setMinWidth(Region.USE_PREF_SIZE);
                categoriesRow.getChildren().add(extra);
            }
            content.getChildren().add(categoriesRow);
        }

        setGraphic(content);

        setAccessibleText(buildAccessibleText(
                artwork, displayedRating, pendingOnly, dateText, badgeNames, partLabel, franchiseNames, categoryNames));
        if (onOpen != null) {
            setOnAction(event -> onOpen.accept(artwork));
        }
    }

    private List<Node> buildOriginIcons(Optional<ReviewRecord> recordOpt, List<String> namesOut) {
        List<Node> nodes = new ArrayList<>();
        if (recordOpt.isEmpty()) {
            return nodes;
        }
        ReviewRecord record = recordOpt.get();
        WhereToSee where = record.whereToSee();
        if (where != null && where.getWhereToSee() != null && !where.getWhereToSee().isBlank()) {
            namesOut.add(where.getWhereToSee());
            nodes.add(PlatformBadge.createIcon(where.getWhereToSee(), where.getImage(), 20));
            return nodes;
        }
        GamePlatform platform = record.gamePlatform();
        if (platform != null && platform.getGameplatform() != null && !platform.getGameplatform().isBlank()) {
            namesOut.add(platform.getGameplatform());
            nodes.add(PlatformBadge.createIcon(platform.getGameplatform(), platform.getImage(), 20));
            return nodes;
        }
        BookFormat format = record.bookFormat();
        if (format != null) {
            namesOut.add(Formats.formatBookFormat(format));
            nodes.add(PlatformBadge.createBookFormatIcon(format, 20));
        }
        return nodes;
    }

    private String buildAccessibleText(
            Artwork artwork,
            Optional<Integer> displayedRating,
            boolean pendingOnly,
            String dateText,
            List<String> badgeNames,
            String partLabel,
            List<String> franchiseNames,
            List<String> categoryNames) {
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
        if (!dateText.isEmpty()) {
            sb.append(", ").append(dateText);
        }
        if (!badgeNames.isEmpty()) {
            String label = switch (artwork.getType()) {
                case VIDEOGAME -> "jugado en ";
                case BOOK -> "formato ";
                default -> "visto en ";
            };
            sb.append(", ").append(label).append(String.join(", ", badgeNames));
        }
        if (partLabel != null && !partLabel.isBlank()) {
            sb.append(", ").append(partLabel);
        }
        if (!franchiseNames.isEmpty()) {
            sb.append(", franquicia ").append(String.join(", ", franchiseNames));
        }
        if (!categoryNames.isEmpty()) {
            sb.append(", categorías ").append(String.join(", ", categoryNames));
        }
        return sb.toString();
    }
}
