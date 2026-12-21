package com.checkflist.model;

import java.util.List;

/** A platform on which one or more video games can be played. */
public class GamePlatform {
    private int gamePlatformId;
    private String gameplatform;
    private String image;

    private List<Videogame> associatedVideoGames;

    /**
     * Creates a platform without loading its associated video games.
     *
     * @param gamePlatformId the platform ID
     * @param gameplatform the platform name
     */
    public GamePlatform(int gamePlatformId, String gameplatform) {
        this(gamePlatformId, gameplatform, null, null);
    }

    /**
     * Creates a platform with an optional image path without loading its associated video games.
     *
     * @param gamePlatformId the platform ID
     * @param gameplatform the platform name
     * @param image the optional image path or URL
     */
    public GamePlatform(int gamePlatformId, String gameplatform, String image) {
        this(gamePlatformId, gameplatform, image, null);
    }

    /**
     * Creates a platform and specifies its associated video games.
     *
     * @param gamePlatformId the platform ID
     * @param gameplatform the platform name
     * @param associatedVideoGames the associated video games, or {@code null} if they have not been loaded
     */
    public GamePlatform(int gamePlatformId, String gameplatform, List<Videogame> associatedVideoGames) {
        this(gamePlatformId, gameplatform, null, associatedVideoGames);
    }

    /**
     * Creates a platform with an optional image path and its associated video games.
     *
     * @param gamePlatformId the platform ID
     * @param gameplatform the platform name
     * @param image the optional image path or URL
     * @param associatedVideoGames the associated video games, or {@code null} if they have not been loaded
     */
    public GamePlatform(int gamePlatformId, String gameplatform, String image, List<Videogame> associatedVideoGames) {
        this.gamePlatformId = gamePlatformId;
        this.gameplatform = gameplatform;
        this.image = image;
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

    /** @return the optional image path or URL */
    public String getImage() {
        return image;
    }

    /** @param image the new image path or URL */
    public void setImage(String image) {
        this.image = image;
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
