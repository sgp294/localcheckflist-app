package com.checkflist.model;

/** A platform on which one or more video games can be played. */
public class GamePlatform {
    private int gamePlatformId;
    private String gameplatform;
    private String image;

    /**
     * Creates a platform without an image.
     *
     * @param gamePlatformId the platform ID
     * @param gameplatform the platform name
     */
    public GamePlatform(int gamePlatformId, String gameplatform) {
        this(gamePlatformId, gameplatform, null);
    }

    /**
     * Creates a platform with an optional image path.
     *
     * @param gamePlatformId the platform ID
     * @param gameplatform the platform name
     * @param image the optional image path or URL
     */
    public GamePlatform(int gamePlatformId, String gameplatform, String image) {
        this.gamePlatformId = gamePlatformId;
        this.gameplatform = gameplatform;
        this.image = image;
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
}
