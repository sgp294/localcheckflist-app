package com.checkflist.model;

import java.util.List;

/** Represents an audiovisual series with its seasons and episodes. */
public class Serie extends AudioVisual{

    private Integer numSeason;
    private Integer numEpisodes;

    /**
     * Creates a series with its general, audiovisual, and episode data.
     *
     * @param artworkId the series ID, or {@code null} if it has not been saved yet
     * @param title the series title
     * @param image the image path or reference
     * @param categories the associated categories
     * @param franchises the associated franchises
     * @param duration the series duration
     * @param whereToSee places or services where it can be watched
     * @param numSeason the number of seasons
     * @param numEpisodes the number of episodes
     */
    public Serie(Integer artworkId, String title, String image, List<Category> categories, List<Franchise> franchises,
            Float duration, List<WhereToSee> whereToSee, Integer numSeason, Integer numEpisodes) {
        super(artworkId, title, image, categories, franchises, duration, whereToSee);
        
        this.numSeason = numSeason;
        this.numEpisodes = numEpisodes;
    }

    /** {@inheritDoc} */
    @Override
    public ArtworkType getType() {
        return ArtworkType.SERIE;
    }

    /** @return the number of seasons */
    public Integer getNumSeason() {
        return numSeason;
    }

    /** @param numSeason the new number of seasons */
    public void setNumSeason(Integer numSeason) {
        this.numSeason = numSeason;
    }

    /** @return the number of episodes */
    public Integer getNumEpisodes() {
        return numEpisodes;
    }

    /** @param numEpisodes the new number of episodes */
    public void setNumEpisodes(Integer numEpisodes) {
        this.numEpisodes = numEpisodes;
    }
}
