package com.checkflist.ui;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

import com.checkflist.model.ArtworkType;
import com.checkflist.service.CoverSearchService;
import com.checkflist.service.WebCoverResult;

import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;

/**
 * Panel embedded in the artwork form's left column to search for covers on the
 * web (or paste a direct URL) and preview thumbnails asynchronously without
 * opening a modal dialog.
 */
public class CoverSearchPane extends VBox {

    private static final double THUMBNAIL_WIDTH = 98;
    private static final double THUMBNAIL_HEIGHT = 142;
    private static final int THUMBNAIL_THREADS = 4;
    private static final String DIRECT_URL_SOURCE = "URL directa";

    private final CoverSearchService searchService;
    private final BiConsumer<WebCoverResult, Image> onSelect;

    private final TextField searchField = new TextField();
    private final Button searchButton = new Button("Buscar");
    private final Label statusLabel = new Label();
    private final FlowPane resultsGrid = new FlowPane(8, 8);

    private ArtworkType artworkType = ArtworkType.FILM;
    private Task<List<WebCoverResult>> currentTask;
    private ExecutorService thumbnailExecutor;
    private int searchGeneration;
    private String lastQuery = "";
    private Button selectedCard;

    /**
     * Creates the embedded cover search pane, initially hidden.
     *
     * @param searchService public cover search service
     * @param onSelect callback invoked when a thumbnail is chosen
     */
    public CoverSearchPane(
            CoverSearchService searchService,
            BiConsumer<WebCoverResult, Image> onSelect) {
        super(8);
        this.searchService = Objects.requireNonNull(searchService, "Cover search service is required");
        this.onSelect = Objects.requireNonNull(onSelect, "Selection callback is required");

        getStyleClass().addAll("form-panel", "embedded-web-search-pane");
        setVisible(false);
        setManaged(false);
        setMinHeight(0);

        buildLayout();
    }

    private void buildLayout() {
        Label title = new Label("Buscar en internet");
        title.getStyleClass().add("section-subtitle");
        title.setMinWidth(0);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button closeButton = new Button("Cerrar");
        closeButton.getStyleClass().add("item-edit-button");
        closeButton.setMinWidth(Region.USE_PREF_SIZE);
        closeButton.setAccessibleText("Cerrar búsqueda de portadas");
        closeButton.setOnAction(event -> close());

        HBox header = new HBox(8, title, spacer, closeButton);
        header.setAlignment(Pos.CENTER_LEFT);

        searchField.setPromptText("Título o URL de imagen");
        searchField.setAccessibleText("Buscar portada por título o URL");
        searchField.setOnAction(event -> executeSearch());
        HBox.setHgrow(searchField, Priority.ALWAYS);

        searchButton.getStyleClass().add("primary-button");
        searchButton.setMinWidth(Region.USE_PREF_SIZE);
        searchButton.setOnAction(event -> executeSearch());

        HBox searchRow = new HBox(6, searchField, searchButton);
        searchRow.setAlignment(Pos.CENTER_LEFT);

        statusLabel.setWrapText(true);
        statusLabel.getStyleClass().add("muted-text");

        resultsGrid.setAlignment(Pos.TOP_CENTER);
        resultsGrid.getStyleClass().add("embedded-covers-grid");

        ScrollPane scroll = new ScrollPane(resultsGrid);
        scroll.setFitToWidth(true);
        scroll.setFocusTraversable(false);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.getStyleClass().add("scroll-area");
        scroll.setMinHeight(120);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        getChildren().addAll(header, searchRow, statusLabel, scroll);
    }

    /** Opens the pane and automatically runs a search when initial text is provided. */
    public void open(ArtworkType type, String initialQuery) {
        this.artworkType = type == null ? ArtworkType.FILM : type;
        String text = initialQuery == null ? "" : initialQuery.trim();
        searchField.setText(text);

        setVisible(true);
        setManaged(true);

        if (!text.isEmpty()) {
            executeSearch();
        } else {
            cancel();
            clearResults();
            showStatus("Escribe un título o pega una URL de imagen.", false);
            searchField.requestFocus();
        }
    }

    /** Updates the artwork type used in future searches without closing the pane. */
    public void setArtworkType(ArtworkType type) {
        this.artworkType = type == null ? ArtworkType.FILM : type;
    }

    /** Closes the pane and stops any active network requests or thumbnail downloads. */
    public void close() {
        cancel();
        setVisible(false);
        setManaged(false);
    }

    /** Indicates whether the embedded search pane is currently visible. */
    public boolean isOpen() {
        return isVisible();
    }

    /** Cancels ongoing search tasks and thumbnail downloads. */
    public void cancel() {
        searchGeneration++;
        if (currentTask != null) {
            currentTask.cancel(true);
            currentTask = null;
        }
        if (thumbnailExecutor != null) {
            thumbnailExecutor.shutdownNow();
            thumbnailExecutor = null;
        }
        searchButton.setDisable(false);
    }

    private void executeSearch() {
        String query = searchField.getText();
        if (query == null || query.isBlank()) {
            showStatus("Escribe un título o pega una URL de imagen.", true);
            searchField.requestFocus();
            return;
        }

        lastQuery = query.trim();
        cancel();
        clearResults();
        int generation = ++searchGeneration;

        showStatus("Buscando portadas…", false);
        searchButton.setDisable(true);

        Task<List<WebCoverResult>> task = new Task<>() {
            @Override
            protected List<WebCoverResult> call() throws Exception {
                return searchService.search(lastQuery, artworkType);
            }
        };
        currentTask = task;

        task.setOnSucceeded(event -> {
            if (currentTask != task || generation != searchGeneration) {
                return;
            }
            searchButton.setDisable(false);
            List<WebCoverResult> results = task.getValue();
            if (results == null || results.isEmpty()) {
                showNoResultsMessage();
                return;
            }
            showResults(results, generation);
            updateResultsStatus();
        });

        task.setOnFailed(event -> {
            if (currentTask != task || generation != searchGeneration) {
                return;
            }
            searchButton.setDisable(false);
            showStatus("No se pudo conectar. Revisa tu conexión o pega una URL directa.", true);
        });

        Thread thread = new Thread(task, "cover-search-pane");
        thread.setDaemon(true);
        thread.start();
    }

    private void showResults(List<WebCoverResult> results, int generation) {
        ExecutorService executor = createThumbnailExecutor();
        thumbnailExecutor = executor;
        for (WebCoverResult result : results) {
            Button card = createResultCard(result, executor, generation);
            resultsGrid.getChildren().add(card);
        }
    }

    private Button createResultCard(WebCoverResult result, ExecutorService executor, int generation) {
        StackPane imageContainer = new StackPane();
        imageContainer.setMinSize(THUMBNAIL_WIDTH, THUMBNAIL_HEIGHT);
        imageContainer.setPrefSize(THUMBNAIL_WIDTH, THUMBNAIL_HEIGHT);
        imageContainer.setMaxSize(THUMBNAIL_WIDTH, THUMBNAIL_HEIGHT);
        imageContainer.getStyleClass().add("artwork-cover");

        Rectangle clip = new Rectangle(THUMBNAIL_WIDTH, THUMBNAIL_HEIGHT);
        clip.setArcWidth(8);
        clip.setArcHeight(8);
        imageContainer.setClip(clip);

        Label placeholder = new Label("Cargando…");
        placeholder.getStyleClass().add("muted-text");
        imageContainer.getChildren().add(placeholder);

        Label title = new Label(result.title());
        title.getStyleClass().add("cover-card-title");
        title.setWrapText(true);
        title.setTextOverrun(OverrunStyle.ELLIPSIS);
        title.setMaxHeight(32);
        title.setMaxWidth(THUMBNAIL_WIDTH);

        Label source = new Label(result.source());
        source.getStyleClass().add("secondary-text");
        source.setTextOverrun(OverrunStyle.ELLIPSIS);
        source.setMaxWidth(THUMBNAIL_WIDTH);

        VBox content = new VBox(4, imageContainer, title, source);
        content.setAlignment(Pos.TOP_LEFT);

        Button card = new Button();
        card.setGraphic(content);
        card.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        card.getStyleClass().add("web-cover-card");
        card.setAccessibleText(result.title() + ", fuente " + result.source());

        Image[] loadedImage = new Image[1];
        card.setOnAction(event -> {
            selectCard(card);
            onSelect.accept(result, loadedImage[0]);
        });

        loadThumbnailAsync(card, imageContainer, placeholder, result, executor, generation, loadedImage);
        return card;
    }

    private void loadThumbnailAsync(
            Button card,
            StackPane container,
            Label placeholder,
            WebCoverResult result,
            ExecutorService executor,
            int generation,
            Image[] loadedImage) {
        boolean isDirectUrl = DIRECT_URL_SOURCE.equals(result.source());
        String thumbUrl = result.thumbnailUrl();
        String fallbackUrl = result.fallbackUrl();
        if ((thumbUrl == null || thumbUrl.isBlank()) && (fallbackUrl == null || fallbackUrl.isBlank())) {
            handleFailedThumbnail(card, placeholder, isDirectUrl);
            return;
        }

        executor.submit(() -> {
            if (Thread.currentThread().isInterrupted()) {
                return;
            }
            byte[] bytes = null;
            try {
                bytes = searchService.fetchImageBytes(thumbUrl, fallbackUrl);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception ex) {
                bytes = null;
            }

            if (Thread.currentThread().isInterrupted()) {
                return;
            }
            byte[] finalBytes = bytes;
            Platform.runLater(() -> {
                if (generation != searchGeneration) {
                    return;
                }
                if (finalBytes == null || finalBytes.length == 0) {
                    handleFailedThumbnail(card, placeholder, isDirectUrl);
                    return;
                }
                Image image = new Image(
                        new ByteArrayInputStream(finalBytes),
                        THUMBNAIL_WIDTH * 2,
                        THUMBNAIL_HEIGHT * 2,
                        true,
                        true);
                if (image.isError() || image.getWidth() <= 0) {
                    handleFailedThumbnail(card, placeholder, isDirectUrl);
                    return;
                }
                loadedImage[0] = image;
                ImageView view = new ImageView(image);
                view.setFitWidth(THUMBNAIL_WIDTH);
                view.setFitHeight(THUMBNAIL_HEIGHT);
                view.setPreserveRatio(true);
                view.setSmooth(true);
                container.getChildren().setAll(view);
            });
        });
    }

    private void handleFailedThumbnail(Button card, Label placeholder, boolean isDirectUrl) {
        if (isDirectUrl) {
            placeholder.setText("Sin vista previa");
            return;
        }
        resultsGrid.getChildren().remove(card);
        if (selectedCard == card) {
            selectedCard = null;
        }
        updateResultsStatus();
    }

    private void updateResultsStatus() {
        int total = resultsGrid.getChildren().size();
        if (total == 0) {
            showNoResultsMessage();
        } else if (total == 1) {
            showStatus("1 resultado. Pulsa la portada para seleccionarla.", false);
        } else {
            showStatus(total + " resultados. Pulsa una portada para seleccionarla.", false);
        }
    }

    private void showNoResultsMessage() {
        showStatus("No se encontraron portadas para «" + lastQuery + "». Prueba otro título o una URL.", false);
    }

    private void selectCard(Button card) {
        if (selectedCard != null) {
            selectedCard.getStyleClass().remove("web-cover-card-selected");
        }
        selectedCard = card;
        if (!card.getStyleClass().contains("web-cover-card-selected")) {
            card.getStyleClass().add("web-cover-card-selected");
        }
    }

    private void clearResults() {
        resultsGrid.getChildren().clear();
        selectedCard = null;
    }

    private void showStatus(String message, boolean isError) {
        statusLabel.setText(message);
        statusLabel.getStyleClass().removeAll("muted-text", "error-message");
        statusLabel.getStyleClass().add(isError ? "error-message" : "muted-text");
    }

    private ExecutorService createThumbnailExecutor() {
        AtomicInteger counter = new AtomicInteger(1);
        return Executors.newFixedThreadPool(THUMBNAIL_THREADS, runnable -> {
            Thread thread = new Thread(runnable, "cover-thumbnail-pane-" + counter.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        });
    }
}
