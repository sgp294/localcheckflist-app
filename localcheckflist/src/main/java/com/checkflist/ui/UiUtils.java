package com.checkflist.ui;

import java.io.File;
import java.lang.ref.SoftReference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.IntFunction;

import com.checkflist.service.LocalImageStorage;

import javafx.animation.AnimationTimer;
import javafx.beans.value.ChangeListener;
import javafx.concurrent.Task;
import javafx.scene.Node;
import javafx.scene.control.Button;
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

    private static final int MAX_THUMB_CACHE_ENTRIES = 180;
    private static final int MAX_FULL_CACHE_ENTRIES = 16;

    private static final Object IMAGE_CACHE_LOCK = new Object();
    private static final Map<String, SoftReference<Image>> THUMB_CACHE = createLruCache(MAX_THUMB_CACHE_ENTRIES);
    private static final Map<String, SoftReference<Image>> FULL_IMAGE_CACHE = createLruCache(MAX_FULL_CACHE_ENTRIES);

    private static Map<String, SoftReference<Image>> createLruCache(int maxEntries) {
        return new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, SoftReference<Image>> eldest) {
                return size() > maxEntries;
            }
        };
    }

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
     * Loads a local or remote image scaled to the requested bounds using a
     * bounded LRU {@link SoftReference} cache.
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
        String uri = resolveImageUri(imagePath, true);
        if (uri == null) {
            return null;
        }
        int w = (int) Math.round(Math.max(0, requestedWidth));
        int h = (int) Math.round(Math.max(0, requestedHeight));
        boolean scaled = w > 0 || h > 0;
        String key = uri + "@" + w + "x" + h;
        Map<String, SoftReference<Image>> cache = scaled ? THUMB_CACHE : FULL_IMAGE_CACHE;

        Image cached;
        synchronized (IMAGE_CACHE_LOCK) {
            SoftReference<Image> ref = cache.get(key);
            cached = ref != null ? ref.get() : null;
            if (ref != null && cached == null) {
                cache.remove(key);
            } else if (cached != null && cached.isError()) {
                cache.remove(key);
                cached = null;
            }
        }
        if (cached != null && (backgroundLoading
                || (cached.getProgress() >= 1.0 && cached.getWidth() > 0 && cached.getHeight() > 0))) {
            return cached;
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
            synchronized (IMAGE_CACHE_LOCK) {
                pruneDeadReferences(cache);
                cache.put(key, new SoftReference<>(image));
            }
            return image;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /** Clears all cached decoded images (e.g., after restoring or resetting data). */
    public static void clearImageCache() {
        synchronized (IMAGE_CACHE_LOCK) {
            THUMB_CACHE.clear();
            FULL_IMAGE_CACHE.clear();
        }
    }

    /** Evicts every cached resolution entry belonging to {@code imagePath}. */
    public static void invalidateImageCache(String imagePath) {
        String uri = resolveImageUri(imagePath, false);
        if (uri == null) {
            return;
        }
        String prefix = uri + "@";
        synchronized (IMAGE_CACHE_LOCK) {
            removeByPrefixOrDead(THUMB_CACHE, prefix);
            removeByPrefixOrDead(FULL_IMAGE_CACHE, prefix);
        }
    }

    private static void pruneDeadReferences(Map<String, SoftReference<Image>> cache) {
        Iterator<Map.Entry<String, SoftReference<Image>>> it = cache.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue().get() == null) {
                it.remove();
            }
        }
    }

    private static void removeByPrefixOrDead(Map<String, SoftReference<Image>> cache, String prefix) {
        Iterator<Map.Entry<String, SoftReference<Image>>> it = cache.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, SoftReference<Image>> entry = it.next();
            if (entry.getKey().startsWith(prefix) || entry.getValue().get() == null) {
                it.remove();
            }
        }
    }

    private static String resolveImageUri(String imagePath, boolean requireExists) {
        if (imagePath == null || imagePath.isBlank()) {
            return null;
        }
        String trimmed = imagePath.trim();
        if (trimmed.startsWith("file:") || trimmed.startsWith("http:") || trimmed.startsWith("https:")) {
            return trimmed;
        }
        Path path = LocalImageStorage.resolveLocalPath(trimmed);
        if (path == null || (requireExists && !Files.isRegularFile(path))) {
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

        private record TaggedBatch(Object tag, Runnable action) {
        }

        private final int batchSize;
        private final Deque<TaggedBatch> pendingBatches = new ArrayDeque<>();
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

        /** Cancels only queued batches belonging to {@code tag}. */
        public void cancelTag(Object tag) {
            if (tag == null) {
                return;
            }
            pendingBatches.removeIf(batch -> Objects.equals(batch.tag(), tag));
            if (pendingBatches.isEmpty() && timer != null) {
                timer.stop();
                timer = null;
            }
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
            enqueue(null, target, totalCount, nodeFactory, immediateCount, prioritize, null);
        }

        /**
         * Tagged overload supporting selective cancellation via
         * {@link #cancelTag(Object)} and an optional completion callback.
         */
        public void enqueue(
                Object tag,
                Pane target,
                int totalCount,
                IntFunction<? extends Node> nodeFactory,
                int immediateCount,
                boolean prioritize,
                Runnable onComplete) {
            if (target == null || totalCount <= 0 || nodeFactory == null) {
                if (onComplete != null) {
                    onComplete.run();
                }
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
                if (onComplete != null) {
                    onComplete.run();
                }
                return;
            }

            List<TaggedBatch> chunks = new ArrayList<>();
            for (int start = syncCount; start < totalCount; start += batchSize) {
                int from = start;
                int to = Math.min(start + batchSize, totalCount);
                boolean isLast = to >= totalCount;
                chunks.add(new TaggedBatch(tag, () -> {
                    List<Node> batch = new ArrayList<>(to - from);
                    for (int i = from; i < to; i++) {
                        batch.add(nodeFactory.apply(i));
                    }
                    target.getChildren().addAll(batch);
                    if (isLast && onComplete != null) {
                        onComplete.run();
                    }
                }));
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
                    TaggedBatch batch = pendingBatches.pollFirst();
                    if (batch != null) {
                        batch.action().run();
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

    /**
     * Incrementally populates a list container page by page (either as the user
     * scrolls near the bottom or via a trailing «Mostrar más» button), backed
     * by {@link BatchLoader} so every page stays smooth across frames.
     */
    public static final class IncrementalList {

        /** Default number of items loaded per page. */
        public static final int DEFAULT_PAGE_SIZE = 36;
        private static final double AUTO_LOAD_THRESHOLD = 0.82;

        private final BatchLoader batchLoader;
        private final Pane itemsContainer;
        private final Pane footerHost;
        private final ScrollPane scrollPane;
        private final ChangeListener<Number> scrollListener;
        private final int pageSize;
        private final Button loadMoreButton = new Button();

        private int totalCount;
        private int loadedCount;
        private IntFunction<? extends Node> nodeFactory;
        private Object currentTag = new Object();
        private boolean pageLoading;

        /** Creates an incremental list appending its «Mostrar más» footer inside {@code itemsContainer}. */
        public IncrementalList(
                BatchLoader batchLoader,
                Pane itemsContainer,
                ScrollPane scrollPane,
                int pageSize) {
            this(batchLoader, itemsContainer, itemsContainer, scrollPane, pageSize);
        }

        /** Creates an incremental list with a separate {@code footerHost} (e.g. a {@link FlowPane} wrapper). */
        public IncrementalList(
                BatchLoader batchLoader,
                Pane itemsContainer,
                Pane footerHost,
                ScrollPane scrollPane,
                int pageSize) {
            this.batchLoader = Objects.requireNonNull(batchLoader, "BatchLoader is required");
            this.itemsContainer = Objects.requireNonNull(itemsContainer, "Items container is required");
            this.footerHost = Objects.requireNonNull(footerHost, "Footer host is required");
            this.scrollPane = scrollPane;
            this.pageSize = Math.max(1, pageSize);

            loadMoreButton.getStyleClass().add("load-more-button");
            loadMoreButton.setMaxWidth(Double.MAX_VALUE);
            loadMoreButton.setOnAction(event -> loadNextPage(true));

            if (scrollPane != null) {
                this.scrollListener = (obs, oldVal, newVal) -> {
                    if (newVal.doubleValue() >= AUTO_LOAD_THRESHOLD
                            && !pageLoading
                            && loadedCount < totalCount) {
                        loadNextPage(false);
                    }
                };
                scrollPane.vvalueProperty().addListener(this.scrollListener);
            } else {
                this.scrollListener = null;
            }
        }

        /** Resets the container and progressively renders the first page. */
        public void reset(int totalCount, IntFunction<? extends Node> nodeFactory) {
            cancel();
            itemsContainer.getChildren().clear();
            this.totalCount = Math.max(0, totalCount);
            this.loadedCount = 0;
            this.nodeFactory = nodeFactory;
            this.currentTag = new Object();
            this.pageLoading = false;
            if (this.totalCount > 0 && this.nodeFactory != null) {
                loadNextPage(false);
            }
        }

        /**
         * Cancels queued batches for the active dataset, releases its factory
         * reference, and removes the footer button while keeping the scroll
         * listener active for reuse via {@link #reset(int, IntFunction)}.
         */
        public void cancel() {
            batchLoader.cancelTag(currentTag);
            pageLoading = false;
            nodeFactory = null;
            totalCount = 0;
            loadedCount = 0;
            footerHost.getChildren().remove(loadMoreButton);
        }

        /** Cancels active work and detaches the scroll listener so the instance can be garbage-collected. */
        public void dispose() {
            cancel();
            if (scrollPane != null && scrollListener != null) {
                scrollPane.vvalueProperty().removeListener(scrollListener);
            }
        }

        private void loadNextPage(boolean prioritize) {
            if (pageLoading || nodeFactory == null || loadedCount >= totalCount) {
                footerHost.getChildren().remove(loadMoreButton);
                return;
            }
            pageLoading = true;
            footerHost.getChildren().remove(loadMoreButton);

            int start = loadedCount;
            int end = Math.min(totalCount, start + pageSize);
            loadedCount = end;
            int sliceSize = end - start;
            int immediate = Math.min(BatchLoader.DEFAULT_BATCH_SIZE, sliceSize);
            Object tag = currentTag;

            batchLoader.enqueue(
                    tag,
                    itemsContainer,
                    sliceSize,
                    i -> nodeFactory.apply(start + i),
                    immediate,
                    prioritize,
                    () -> {
                        if (tag != currentTag) {
                            return;
                        }
                        pageLoading = false;
                        updateFooter();
                    });
        }

        private void updateFooter() {
            int remaining = totalCount - loadedCount;
            if (remaining > 0) {
                loadMoreButton.setText("Mostrar más (" + remaining + " restantes)");
                loadMoreButton.setAccessibleText("Mostrar más elementos, quedan " + remaining);
                if (!footerHost.getChildren().contains(loadMoreButton)) {
                    footerHost.getChildren().add(loadMoreButton);
                }
            } else {
                footerHost.getChildren().remove(loadMoreButton);
            }
        }
    }
}
