package com.checkflist.model;

import java.util.List;

/** A platform on which one or more video games can be played. */
public class GamePlatform {
    private int gamePlatformId;
    private String gameplatform;

    private List<Videogame> associatedVideoGames;

    /**
     * Creates a platform without loading its associated video games.
     *
     * @param gamePlatformId the platform ID
     * @param gameplatform the platform name
     */
    public GamePlatform(int gamePlatformId, String gameplatform) {
        this(gamePlatformId, gameplatform, null);
    }

    /**
     * Creates a platform and specifies its associated video games.
     *
     * @param gamePlatformId the platform ID
     * @param gameplatform the platform name
     * @param associatedVideoGames the associated video games, or {@code null} if they have not been loaded
     */
    public GamePlatform(int gamePlatformId, String gameplatform, List<Videogame> associatedVideoGames) {
        this.gamePlatformId = gamePlatformId;
        this.gameplatform = gameplatform;
        this.associatedVideoGames = associatedVideoGames;
    }

    /** @return the platform ID */
    public int getGamePlatformId() {
        return gamePlatformId;
    }

    /** @return the platform name */
    public String getGameplatform() {
        return gameplatform;
    }

    /** @param gameplatform the new platform name */
    public void setGameplatform(String gameplatform) {
        this.gameplatform = gameplatform;
    }

    /** @return the associated video games, or {@code null} if they have not been loaded */
    public List<Videogame> getAssociatedVideoGames() {
        return associatedVideoGames;
    }

    /** @param associatedVideoGames the new list of associated video games */
    public void setAssociatedVideoGames(List<Videogame> associatedVideoGames) {
        this.associatedVideoGames = associatedVideoGames;
    }
}
