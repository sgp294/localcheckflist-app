package com.checkflist.model;

import java.util.List;

/** Represents a video game, its estimated playtime, and its platforms. */
public class Videogame extends Artwork {
    Float duration;
    
    List<GamePlatform> platform;

    /**
     * Creates a video game with its general and specific data.
     *
     * @param artworkId the video game ID, or {@code null} if it has not been saved yet
     * @param title the video game title
     * @param image the image path or reference
     * @param categories the associated categories
     * @param franchises the associated franchises
     * @param duration the estimated playtime
     * @param platform the platforms on which it is available
     */
    public Videogame(Integer artworkId, String title, String image, List<Category> categories,
            List<Franchise> franchises, Float duration, List<GamePlatform> platform) {
        super(artworkId, title, image, categories, franchises);
        this.duration = duration;
        this.platform = platform;
    }

    /** {@inheritDoc} */
    @Override
    public ArtworkType getType() {
        return ArtworkType.VIDEOGAME;
    }

    /** @return the estimated playtime */
    public Float getDuration() {
        return duration;
    }

    /** @param duration the new estimated playtime */
    public void setDuration(Float duration) {
        this.duration = duration;
    }

    /** @return the platforms on which the game is available */
    public List<GamePlatform> getPlatform() {
        return platform;
    }

    /** @param platform the new available platforms */
    public void setPlatform(List<GamePlatform> platform) {
        this.platform = platform;
    }
}
