package com.checklist.model;

import java.util.List;

public class Serie extends AudioVisual{

    private Integer numSeason;
    private Integer numEpisodes;

    public Serie(Integer artworkId, String title, String image, List<Category> categories, List<Franchise> franchises,
            Float duration, List<WhereToSee> whereToSee, Integer numSeason, Integer numEpisodes) {
        super(artworkId, title, image, categories, franchises, duration, whereToSee);
        
        this.numSeason = numSeason;
        this.numEpisodes = numEpisodes;
    }

    @Override
    public ArtworkType getType() {
        return ArtworkType.SERIE;
    }

    public Integer getNumSeason() {
        return numSeason;
    }

    public void setNumSeason(Integer numSeason) {
        this.numSeason = numSeason;
    }

    public Integer getNumEpisodes() {
        return numEpisodes;
    }

    public void setNumEpisodes(Integer numEpisodes) {
        this.numEpisodes = numEpisodes;
    }
}
