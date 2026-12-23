package com.checkflist.ui;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.function.Function;

import com.checkflist.service.LocalImageStorage;

import javafx.concurrent.Task;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import javafx.util.StringConverter;

/**
 * Shared utilities across views in {@code com.checkflist.ui}.
 */
public final class UiUtils {

    private UiUtils() {
    }

    /**
     * Loads a local or remote image if it exists and is valid; returns
     * {@code null} when the path is blank or loading fails.
     */
    public static Image tryLoadImage(String imagePath) {
        if (imagePath == null || imagePath.isBlank()) {
            return null;
        }
        String trimmed = imagePath.trim();
        String uri;
        if (trimmed.startsWith("file:") || trimmed.startsWith("http:") || trimmed.startsWith("https:")) {
            uri = trimmed;
        } else {
            Path path = LocalImageStorage.resolveLocalPath(trimmed);
            if (path == null || !Files.isRegularFile(path)) {
                return null;
            }
            uri = path.toUri().toString();
        }
        try {
            Image image = new Image(uri, false);
            return image.isError() || image.getWidth() <= 0 || image.getHeight() <= 0 ? null : image;
        } catch (IllegalArgumentException ex) {
            return null;
        }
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
}
