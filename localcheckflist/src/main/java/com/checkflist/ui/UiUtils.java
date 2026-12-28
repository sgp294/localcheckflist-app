package com.checkflist.ui;

import java.io.File;
import java.lang.ref.SoftReference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.IntFunction;

import com.checkflist.service.LocalImageStorage;

import javafx.animation.AnimationTimer;
import javafx.concurrent.Task;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import javafx.util.StringConverter;

/**
 * Shared utilities across views in {@code com.checkflist.ui}.
 */
public final class UiUtils {

    private static final ConcurrentHashMap<String, SoftReference<Image>> IMAGE_CACHE =
            new ConcurrentHashMap<>();

    private UiUtils() {
    }

    /**
     * Loads a local or remote image at full resolution if it exists and is valid;
     * returns {@code null} when the path is blank or loading fails.
     */
    public static Image tryLoadImage(String imagePath) {
        return tryLoadScaledImage(imagePath, 0, 0, false);
    }

    /**
     * Loads a local or remote image scaled to the requested bounds with
     * {@link SoftReference} caching.
     *
     * <p>When {@code backgroundLoading} is {@code true}, the returned image may
     * still be decoding; callers should check {@link Image#getProgress()} or
     * observe {@link Image#progressProperty()} and {@link Image#errorProperty()}.</p>
     */
    public static Image tryLoadScaledImage(
            String imagePath,
            double requestedWidth,
            double requestedHeight,
            boolean backgroundLoading) {
        String uri = resolveImageUri(imagePath);
        if (uri == null) {
            return null;
        }
        int w = (int) Math.round(Math.max(0, requestedWidth));
        int h = (int) Math.round(Math.max(0, requestedHeight));
        String key = uri + "@" + w + "x" + h;

        SoftReference<Image> ref = IMAGE_CACHE.get(key);
        Image cached = ref != null ? ref.get() : null;
        if (cached != null) {
            if (cached.isError()) {
                IMAGE_CACHE.remove(key, ref);
            } else if (backgroundLoading
                    || (cached.getProgress() >= 1.0 && cached.getWidth() > 0 && cached.getHeight() > 0)) {
                return cached;
            }
        }

        try {
            Image image = (w > 0 && h > 0)
                    ? new Image(uri, w, h, true, true, backgroundLoading)
                    : new Image(uri, backgroundLoading);
            if (!backgroundLoading) {
                if (image.isError() || image.getWidth() <= 0 || image.getHeight() <= 0) {
                    return null;
                }
            }
            IMAGE_CACHE.put(key, new SoftReference<>(image));
            return image;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /** Clears all cached decoded images (e.g., after restoring or resetting data). */
    public static void clearImageCache() {
        IMAGE_CACHE.clear();
    }

    /** Evicts every cached resolution entry belonging to {@code imagePath}. */
    public static void invalidateImageCache(String imagePath) {
        String uri = resolveImageUri(imagePath);
        if (uri == null) {
            return;
        }
        String prefix = uri + "@";
        IMAGE_CACHE.keySet().removeIf(key -> key.startsWith(prefix));
    }

    private static String resolveImageUri(String imagePath) {
        if (imagePath == null || imagePath.isBlank()) {
            return null;
        }
        String trimmed = imagePath.trim();
        if (trimmed.startsWith("file:") || trimmed.startsWith("http:") || trimmed.startsWith("https:")) {
            return trimmed;
        }
        Path path = LocalImageStorage.resolveLocalPath(trimmed);
        if (path == null || !Files.isRegularFile(path)) {
            return null;
        }
        return path.toUri().toString();
    }

    /** Creates a label + control group bound to {@code content}. */
    public static VBox createFieldGroup(String labelText, Node content) {
        return createFieldGroup(labelText, content, content);
    }

    /** Creates a label + control group bound to {@code focusTarget}. */
    public static VBox createFieldGroup(String labelText, Node content, Node focusTarget) {
        Label label = new Label(labelText);
        label.getStyleClass().add("field-label");
        label.setLabelFor(focusTarget);
        return new VBox(5, label, content);
    }

    /** Creates a standard vertical {@link ScrollPane} with no horizontal scrollbar. */
    public static ScrollPane createVerticalScroll(Node content, boolean fitToHeight) {
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setFitToHeight(fitToHeight);
        scroll.setFocusTraversable(false);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.getStyleClass().add("scroll-area");
        return scroll;
    }

    /** Displays an error message in {@code label} and optionally focuses {@code focusNode}. */
    public static void showError(Label label, String message, Node focusNode) {
        label.setText(message);
        label.setVisible(true);
        label.setManaged(true);
        if (focusNode != null) {
            focusNode.requestFocus();
        }
    }

    /** Clears and hides an error label. */
    public static void hideError(Label label) {
        label.setText("");
        label.setVisible(false);
        label.setManaged(false);
    }

    /** Configures {@code StringConverter}, {@code cellFactory}, and {@code buttonCell} on a {@link ComboBox}. */
    public static <T> void configureComboBox(ComboBox<T> combo, Function<T, String> formatter) {
        combo.setConverter(new StringConverter<>() {
            @Override
            public String toString(T value) {
                return formatter.apply(value);
            }

            @Override
            public T fromString(String string) {
                return null;
            }
        });
        combo.setCellFactory(listView -> createFormattedCell(formatter));
        combo.setButtonCell(createFormattedCell(formatter));
    }

    private static <T> ListCell<T> createFormattedCell(Function<T, String> formatter) {
        return new ListCell<>() {
            @Override
            protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : formatter.apply(item));
            }
        };
    }

    /** Opens a native file chooser filtered to standard image formats. */
    public static File chooseImageFile(Window owner, String title) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                "Imágenes (*.png, *.jpg, *.jpeg, *.gif, *.webp)",
                "*.png", "*.jpg", "*.jpeg", "*.gif", "*.webp"));
        return chooser.showOpenDialog(owner);
    }

    /** Runs a JavaFX task on a daemon thread with the given name. */
    public static void runDaemonTask(Task<?> task, String threadName) {
        Thread thread = new Thread(task, threadName);
        thread.setDaemon(true);
        thread.start();
    }

    /** Normalizes text for case-insensitive lookups and map keys. */
    public static String normalizeKey(String text) {
        return text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Populates JavaFX {@link Pane} containers progressively across animation
     * frames so large lists remain responsive while rendering.
     */
    public static final class BatchLoader {

        /** Default number of nodes created per animation frame. */
        public static final int DEFAULT_BATCH_SIZE = 24;

        private final int batchSize;
        private final Deque<Runnable> pendingBatches = new ArrayDeque<>();
        private AnimationTimer timer;

        /** Creates a batch loader with {@link #DEFAULT_BATCH_SIZE}. */
        public BatchLoader() {
            this(DEFAULT_BATCH_SIZE);
        }

        /** Creates a batch loader creating at most {@code batchSize} nodes per frame. */
        public BatchLoader(int batchSize) {
            this.batchSize = Math.max(1, batchSize);
        }

        /** Cancels all queued batches and stops the active frame timer. */
        public void cancel() {
            if (timer != null) {
                timer.stop();
                timer = null;
            }
            pendingBatches.clear();
        }

        /**
         * Creates {@code immediateCount} nodes synchronously and schedules the
         * remaining nodes in frame batches. When {@code prioritize} is
         * {@code true}, queued batches are pushed to the front.
         */
        public void enqueue(
                Pane target,
                int totalCount,
                IntFunction<? extends Node> nodeFactory,
                int immediateCount,
                boolean prioritize) {
            if (target == null || totalCount <= 0 || nodeFactory == null) {
                return;
            }
            int syncCount = Math.min(Math.max(0, immediateCount), totalCount);
            if (syncCount > 0) {
                List<Node> initial = new ArrayList<>(syncCount);
                for (int i = 0; i < syncCount; i++) {
                    initial.add(nodeFactory.apply(i));
                }
                target.getChildren().addAll(initial);
            }

            if (syncCount >= totalCount) {
                return;
            }

            List<Runnable> chunks = new ArrayList<>();
            for (int start = syncCount; start < totalCount; start += batchSize) {
                int from = start;
                int to = Math.min(start + batchSize, totalCount);
                chunks.add(() -> {
                    List<Node> batch = new ArrayList<>(to - from);
                    for (int i = from; i < to; i++) {
                        batch.add(nodeFactory.apply(i));
                    }
                    target.getChildren().addAll(batch);
                });
            }

            if (prioritize) {
                for (int i = chunks.size() - 1; i >= 0; i--) {
                    pendingBatches.addFirst(chunks.get(i));
                }
            } else {
                pendingBatches.addAll(chunks);
            }
            startTimerIfNeeded();
        }

        private void startTimerIfNeeded() {
            if (pendingBatches.isEmpty() || timer != null) {
                return;
            }
            timer = new AnimationTimer() {
                @Override
                public void handle(long now) {
                    Runnable batch = pendingBatches.pollFirst();
                    if (batch != null) {
                        batch.run();
                    }
                    if (pendingBatches.isEmpty()) {
                        stop();
                        timer = null;
                    }
                }
            };
            timer.start();
        }
    }
}
