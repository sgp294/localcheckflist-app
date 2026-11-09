package com.checklist.model;

public class GamePlatform {
    private int gamePlatformId;
    private String gameplatform;

    public GamePlatform(int gamePlatformId, String gameplatform) {
        this.gamePlatformId = gamePlatformId;
        this.gameplatform = gameplatform;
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
}
