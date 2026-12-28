package com.checkflist;

import java.nio.file.Path;

import com.checkflist.db.Database;
import com.checkflist.service.ArtworkService;
import com.checkflist.service.PersistenceException;
import com.checkflist.service.ReviewService;
import com.checkflist.ui.AppPreferences;
import com.checkflist.ui.ConfirmDialog;
import com.checkflist.ui.MainController;
import com.checkflist.ui.MainView;
import com.checkflist.ui.ThemeManager;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

/**
 * Entry point for the LocalCheckflist desktop application.
 */
public class App extends Application {

    private static final double INITIAL_WIDTH = 1100;
    private static final double INITIAL_HEIGHT = 760;
    private static final double MIN_WIDTH = 820;
    private static final double MIN_HEIGHT = 560;

    @Override
    public void start(Stage stage) {
        ArtworkService artworkService;
        try {
            Path customDataDir = AppPreferences.getCustomDataDir();
            if (customDataDir != null) {
                Database.setDataDir(customDataDir);
            }
            Database.init();
            artworkService = new ArtworkService();
        } catch (IllegalStateException | PersistenceException ex) {
            ConfirmDialog.showError(
                    stage,
                    "Error de base de datos",
                    "No se pudo inicializar la base de datos SQLite en:\n"
                            + Database.getDatabaseFile()
                            + "\n\nComprueba los permisos de escritura e inténtalo de nuevo.");
            return;
        }
        ReviewService reviewService = new ReviewService();

        MainView mainView = new MainView();
        MainController controller = new MainController(mainView, artworkService, reviewService);

        Scene scene = new Scene(mainView, INITIAL_WIDTH, INITIAL_HEIGHT);
        ThemeManager.apply(scene, stage);
        controller.installShortcuts(scene);

        stage.setOnCloseRequest(event -> {
            if (!mainView.canCloseSubViews()) {
                event.consume();
            }
        });
        stage.setTitle("LocalCheckflist");
        stage.setMinWidth(MIN_WIDTH);
        stage.setMinHeight(MIN_HEIGHT);
        stage.setScene(scene);
        stage.show();
    }

    public static void main(String[] args) {
        launch();
    }
}
