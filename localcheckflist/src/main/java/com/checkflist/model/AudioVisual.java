package com.checkflist.model;

import java.util.List;

/**
 * Base class for audiovisual works, which have a duration and places where they
 * can be watched.
 */
public abstract class AudioVisual extends Artwork {
    private Float duration;
    private List<WhereToSee> whereToSee;

    /**
     * Creates an audiovisual work with its common and audiovisual data.
     *
     * @param artworkId the artwork ID, or {@code null} if it has not been saved yet
     * @param title the artwork title
     * @param image the image path or reference
     * @param categories the associated categories
     * @param franchises the associated franchises
     * @param duration the duration of the work
     * @param whereToSee places or services where it can be watched
     */
    public AudioVisual(Integer artworkId, String title, String image, List<Category> categories, List<Franchise> franchises, Float duration, List<WhereToSee> whereToSee) {
        super(artworkId, title, image, categories, franchises);
        this.duration = duration;
        this.whereToSee = whereToSee;
    }

    /** @return the duration of the work */
    public Float getDuration() {
        return duration;
    }

    /** @param duration the new duration of the work */
    public void setDuration(Float duration) {
        this.duration = duration;
    }

    /** @return places or services where the work can be watched */
    public List<WhereToSee> getWhereToSee() {
        return whereToSee;
    }

    /** @param whereToSee the new places or services where the work can be watched */
    public void setWhereToSee(List<WhereToSee> whereToSee) {
        this.whereToSee = whereToSee;
    }
}
