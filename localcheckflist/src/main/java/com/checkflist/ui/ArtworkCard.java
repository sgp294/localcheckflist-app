package com.checkflist.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import com.checkflist.model.Artwork;
import com.checkflist.model.AudioVisual;
import com.checkflist.model.Book;
import com.checkflist.model.BookFormat;
import com.checkflist.model.GamePlatform;
import com.checkflist.model.ReviewState;
import com.checkflist.model.Videogame;
import com.checkflist.model.WhereToSee;
import com.checkflist.service.ReviewRecord;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Tarjeta clicable de obra que muestra portada (con etiqueta de tipo abajo a la
 * izquierda en la pestaña {@code Todo}), título, valoración y fecha (en
 * historial), plataformas/formatos a la izquierda de la franquicia y categorías
 * ocupando todo el ancho debajo.
 */
public class ArtworkCard extends Button {

    private static final double MIN_CARD_WIDTH = 250;
    private static final double PREF_CARD_WIDTH = 332;
    private static final int MAX_VISIBLE_CATEGORIES = 4;
    private static final int MAX_VISIBLE_ICONS = 4;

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

        StackPane coverContainer = new StackPane(cover);
        coverContainer.setMinSize(CoverView.Size.CARD.width, CoverView.Size.CARD.height);
        coverContainer.setPrefSize(CoverView.Size.CARD.width, CoverView.Size.CARD.height);
        coverContainer.setMaxSize(CoverView.Size.CARD.width, CoverView.Size.CARD.height);

        if (showTypeBadge) {
            Label typeChip = new Label(Formats.formatArtworkType(artwork.getType()));
            typeChip.getStyleClass().addAll(
                    "chip-tipo",
                    "chip-tipo-portada",
                    Formats.typeChipStyleClass(artwork.getType()));
            StackPane.setAlignment(typeChip, Pos.BOTTOM_LEFT);
            StackPane.setMargin(typeChip, new Insets(0, 0, 4, 4));
            coverContainer.getChildren().add(typeChip);
        }

        VBox details = new VBox(5);
        details.setAlignment(Pos.TOP_LEFT);
        details.setMinWidth(0);
        HBox.setHgrow(details, Priority.ALWAYS);

        Label titleLabel = new Label(artwork.getTitle());
        titleLabel.getStyleClass().add("titulo-tarjeta");
        titleLabel.setWrapText(true);
        titleLabel.setTextOverrun(OverrunStyle.ELLIPSIS);
        titleLabel.setMaxHeight(42);
        details.getChildren().add(titleLabel);

        String dateText = Formats.formatCardDate(latestRecord, pendingOnly);
        if (!pendingOnly) {
            Node ratingNode;
            if (displayedRating.isPresent()) {
                Label star = new Label("★ " + displayedRating.get());
                star.getStyleClass().add("tarjeta-valoracion");
                Label base = new Label("/10");
                base.getStyleClass().add("tarjeta-valoracion-base");
                HBox ratingBox = new HBox(2, star, base);
                ratingBox.setAlignment(Pos.BASELINE_LEFT);
                ratingNode = ratingBox;
            } else {
                Label unrated = new Label("Sin valorar");
                unrated.getStyleClass().add("tarjeta-sin-valorar");
                ratingNode = unrated;
            }

            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);

            Label dateLabel = new Label(dateText);
            dateLabel.getStyleClass().add("tarjeta-fecha");
            dateLabel.setMinWidth(Region.USE_PREF_SIZE);

            HBox ratingDateRow = new HBox(8, ratingNode, spacer, dateLabel);
            ratingDateRow.setAlignment(Pos.BASELINE_LEFT);
            ratingDateRow.getStyleClass().add("fila-valoracion-fecha");
            details.getChildren().add(ratingDateRow);
        } else if (!dateText.isEmpty()) {
            Label dateLabel = new Label(dateText);
            dateLabel.getStyleClass().add("tarjeta-fecha");
            dateLabel.setTextOverrun(OverrunStyle.ELLIPSIS);
            details.getChildren().add(dateLabel);
        }

        List<String> badgeNames = new ArrayList<>();
        List<Node> badgeIcons = buildOriginIcons(artwork, badgeNames);
        String franchiseName = (artwork.getFranchises() != null && !artwork.getFranchises().isEmpty())
                ? artwork.getFranchises().get(0).getFranchise()
                : "";

        if (!badgeIcons.isEmpty() || !franchiseName.isEmpty()) {
            HBox metaRow = new HBox(6);
            metaRow.setAlignment(Pos.CENTER_LEFT);
            metaRow.getStyleClass().add("fila-plataforma-franquicia");

            if (!badgeIcons.isEmpty()) {
                HBox iconsBox = new HBox(4);
                iconsBox.setAlignment(Pos.CENTER_LEFT);
                iconsBox.setMinWidth(Region.USE_PREF_SIZE);
                iconsBox.getChildren().setAll(badgeIcons);
                metaRow.getChildren().add(iconsBox);
            }

            if (!franchiseName.isEmpty()) {
                Label franchiseLabel = new Label(franchiseName);
                franchiseLabel.getStyleClass().add("tarjeta-franquicia");
                franchiseLabel.setTextOverrun(OverrunStyle.ELLIPSIS);
                franchiseLabel.setMinWidth(0);
                HBox.setHgrow(franchiseLabel, Priority.ALWAYS);
                metaRow.getChildren().add(franchiseLabel);
            }

            details.getChildren().add(metaRow);
        }

        HBox topRow = new HBox(12, coverContainer, details);
        topRow.setAlignment(Pos.TOP_LEFT);
        topRow.setMaxWidth(Double.MAX_VALUE);

        VBox content = new VBox(8, topRow);
        content.setMaxWidth(Double.MAX_VALUE);

        if (artwork.getCategories() != null && !artwork.getCategories().isEmpty()) {
            FlowPane categoriesRow = new FlowPane(5, 5);
            categoriesRow.setAlignment(Pos.CENTER_LEFT);
            categoriesRow.setMaxWidth(Double.MAX_VALUE);
            categoriesRow.getStyleClass().add("fila-categorias-tarjeta");
            artwork.getCategories().stream()
                    .limit(MAX_VISIBLE_CATEGORIES)
                    .forEach(category -> {
                        Label chip = new Label(category.getCategory());
                        chip.getStyleClass().add("chip-categoria");
                        categoriesRow.getChildren().add(chip);
                    });
            content.getChildren().add(categoriesRow);
        }

        setGraphic(content);

        setAccessibleText(buildAccessibleText(artwork, displayedRating, pendingOnly, dateText, badgeNames));
        if (onOpen != null) {
            setOnAction(event -> onOpen.accept(artwork));
        }
    }

    private List<Node> buildOriginIcons(Artwork artwork, List<String> namesOut) {
        List<Node> nodes = new ArrayList<>();
        if (artwork instanceof AudioVisual audioVisual && audioVisual.getWhereToSee() != null) {
            List<WhereToSee> services = audioVisual.getWhereToSee().stream()
                    .filter(w -> w != null && w.getWhereToSee() != null && !w.getWhereToSee().isBlank())
                    .toList();
            for (WhereToSee service : services) {
                namesOut.add(service.getWhereToSee());
            }
            int visible = Math.min(services.size(), MAX_VISIBLE_ICONS);
            for (int i = 0; i < visible; i++) {
                WhereToSee s = services.get(i);
                nodes.add(PlatformBadge.createIcon(s.getWhereToSee(), s.getImage(), 20));
            }
            if (services.size() > MAX_VISIBLE_ICONS) {
                Label extra = new Label("+" + (services.size() - MAX_VISIBLE_ICONS));
                extra.getStyleClass().add("contador-plataformas-extra");
                nodes.add(extra);
            }
        } else if (artwork instanceof Videogame videogame && videogame.getPlatform() != null) {
            List<GamePlatform> platforms = videogame.getPlatform().stream()
                    .filter(p -> p != null && p.getGameplatform() != null && !p.getGameplatform().isBlank())
                    .toList();
            for (GamePlatform platform : platforms) {
                namesOut.add(platform.getGameplatform());
            }
            int visible = Math.min(platforms.size(), MAX_VISIBLE_ICONS);
            for (int i = 0; i < visible; i++) {
                GamePlatform p = platforms.get(i);
                nodes.add(PlatformBadge.createIcon(p.getGameplatform(), p.getImage(), 20));
            }
            if (platforms.size() > MAX_VISIBLE_ICONS) {
                Label extra = new Label("+" + (platforms.size() - MAX_VISIBLE_ICONS));
                extra.getStyleClass().add("contador-plataformas-extra");
                nodes.add(extra);
            }
        } else if (artwork instanceof Book book && book.getFormats() != null) {
            List<BookFormat> formats = book.getFormats().stream()
                    .filter(f -> f != null)
                    .toList();
            for (BookFormat format : formats) {
                namesOut.add(Formats.formatBookFormat(format));
            }
            int visible = Math.min(formats.size(), MAX_VISIBLE_ICONS);
            for (int i = 0; i < visible; i++) {
                nodes.add(PlatformBadge.createBookFormatIcon(formats.get(i), 20));
            }
            if (formats.size() > MAX_VISIBLE_ICONS) {
                Label extra = new Label("+" + (formats.size() - MAX_VISIBLE_ICONS));
                extra.getStyleClass().add("contador-plataformas-extra");
                nodes.add(extra);
            }
        }
        return nodes;
    }

    private String buildAccessibleText(
            Artwork artwork,
            Optional<Integer> displayedRating,
            boolean pendingOnly,
            String dateText,
            List<String> badgeNames) {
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
                default -> "disponible en ";
            };
            sb.append(", ").append(label).append(String.join(", ", badgeNames));
        }
        return sb.toString();
    }
}
