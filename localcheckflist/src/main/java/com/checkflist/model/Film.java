package com.checkflist.model;

import java.util.List;

/** Represents a film. */
public class Film extends AudioVisual {

    /**
     * Creates a film with its general and audiovisual data.
     *
     * @param artworkId the film ID, or {@code null} if it has not been saved yet
     * @param title the film title
     * @param image the image path or reference
     * @param categories the associated categories
     * @param franchises the associated franchises
     * @param duration the film duration
     * @param whereToSee places or services where it can be watched
     */
    public Film(Integer artworkId, String title, String image, List<Category> categories, List<Franchise> franchises, Float duration, List<WhereToSee> whereToSee) {
        super(artworkId, title, image, categories, franchises, duration, whereToSee);
    }

    /** {@inheritDoc} */
    @Override
    public ArtworkType getType() {
        return ArtworkType.FILM;
    }
    
}