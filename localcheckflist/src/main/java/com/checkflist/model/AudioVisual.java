package com.checkflist.model;

import java.util.List;

/**
 * Base class for audiovisual works, which have a duration.
 */
public abstract class AudioVisual extends Artwork {
    private Float duration;

    /**
     * Creates an audiovisual work with its common and audiovisual data.
     *
     * @param artworkId the artwork ID, or {@code null} if it has not been saved yet
     * @param title the artwork title
     * @param image the image path or reference
     * @param categories the associated categories
     * @param franchises the associated franchises
     * @param duration the duration of the work (in minutes)
     */
    public AudioVisual(
            Integer artworkId,
            String title,
            String image,
            List<Category> categories,
            List<Franchise> franchises,
            Float duration) {
        super(artworkId, title, image, categories, franchises);
        this.duration = duration;
    }

    /** @return the duration of the work */
    public Float getDuration() {
        return duration;
    }

    /** @param duration the new duration of the work */
    public void setDuration(Float duration) {
        this.duration = duration;
    }
}
