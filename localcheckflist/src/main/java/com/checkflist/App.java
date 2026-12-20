package com.checkflist;

import java.net.URL;

import com.checkflist.db.Database;
import com.checkflist.service.ArtworkService;
import com.checkflist.service.InMemoryStore;
import com.checkflist.service.ReviewService;
import com.checkflist.ui.MainController;
import com.checkflist.ui.MainView;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

/**
 * Punto de entrada de la aplicación de escritorio LocalCheckflist.
 */
public class App extends Application {

    private static final double ANCHO_INICIAL = 1100;
    private static final double ALTO_INICIAL = 760;
    private static final double ANCHO_MINIMO = 820;
    private static final double ALTO_MINIMO = 560;
    private static final String RUTA_ESTILOS = "/ui/estilos.css";

    @Override
    public void start(Stage stage) {
        Database.init();

        InMemoryStore store = InMemoryStore.withSampleData();
        ArtworkService artworkService = new ArtworkService(store);
        ReviewService reviewService = new ReviewService(store);

        MainView mainView = new MainView();
        new MainController(mainView, artworkService, reviewService);

        Scene scene = new Scene(mainView, ANCHO_INICIAL, ALTO_INICIAL);
        URL urlEstilos = App.class.getResource(RUTA_ESTILOS);
        if (urlEstilos == null) {
            throw new IllegalStateException("No se encuentra la hoja de estilos: " + RUTA_ESTILOS);
        }
        scene.getStylesheets().add(urlEstilos.toExternalForm());

        stage.setTitle("LocalCheckflist");
        stage.setMinWidth(ANCHO_MINIMO);
        stage.setMinHeight(ALTO_MINIMO);
        stage.setScene(scene);
        stage.show();
    }

    public static void main(String[] args) {
        launch();
    }
}
