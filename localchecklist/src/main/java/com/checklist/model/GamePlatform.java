package com.checklist.model;

import java.util.List;

public class GamePlatform {
    private int gamePlatformId;
    private String gameplatform;

    private List<Videogame> associatedVideoGames;

    public GamePlatform(int gamePlatformId, String gameplatform) {
        this(gamePlatformId, gameplatform, null);
    }

    public GamePlatform(int gamePlatformId, String gameplatform, List<Videogame> associatedVideoGames) {
        this.gamePlatformId = gamePlatformId;
        this.gameplatform = gameplatform;
        this.associatedVideoGames = associatedVideoGames;
    }

    public int getGamePlatformId() {
        return gamePlatformId;
    }

    public String getGameplatform() {
        return gameplatform;
    }

    public void setGameplatform(String gameplatform) {
        this.gameplatform = gameplatform;
    }

    public List<Videogame> getAssociatedVideoGames() {
        return associatedVideoGames;
    }

    public void setAssociatedVideoGames(List<Videogame> associatedVideoGames) {
        this.associatedVideoGames = associatedVideoGames;
    }
}
