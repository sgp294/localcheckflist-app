package com.checkflist.model;

import java.util.List;

/** Represents a video game and its estimated playtime (in hours). */
public class Videogame extends Artwork {
    private Float duration;

    /**
     * Creates a video game with its general and specific data.
     *
     * @param artworkId the video game ID, or {@code null} if it has not been saved yet
     * @param title the video game title
     * @param image the image path or reference
     * @param categories the associated categories
     * @param franchises the associated franchises
     * @param duration the estimated playtime (in hours)
     */
    public Videogame(
            Integer artworkId,
            String title,
            String image,
            List<Category> categories,
            List<Franchise> franchises,
            Float duration) {
        super(artworkId, title, image, categories, franchises);
        this.duration = duration;
    }

    /** {@inheritDoc} */
    @Override
    public ArtworkType getType() {
        return ArtworkType.VIDEOGAME;
    }

    /** @return the estimated playtime in hours */
    public Float getDuration() {
        return duration;
    }

    /** @param duration the new estimated playtime in hours */
    public void setDuration(Float duration) {
        this.duration = duration;
    }
}
