package com.checkflist.ui;

import com.checkflist.model.ArtworkType;

import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.layout.BorderPane;

public class MainView extends BorderPane {
    public MainView() {
        TabPane windows = new TabPane();
        windows.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        windows.getTabs().addAll(
            new Tab("Todo",        new SectionView(null)),
            new Tab("Películas",   new SectionView(ArtworkType.FILM)),
            new Tab("Series",      new SectionView(ArtworkType.SERIE)),
            new Tab("Videojuegos", new SectionView(ArtworkType.VIDEOGAME)),
            new Tab("Libros",      new SectionView(ArtworkType.BOOK))
        );
        setCenter(windows);
    }
}