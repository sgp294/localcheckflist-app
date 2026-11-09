package com.checklist.model;

import java.util.List;

public class Serie extends AudioVisual{

    int numSeason;
    int numEpisodes;

    public Serie(Integer artworkId, String title, String image, List<Category> categories, List<Franchise> franchises,
            Float duration, List<WhereToSee> whereToSee, int numSeason, int numEpisodes) {
        super(artworkId, title, image, categories, franchises, duration, whereToSee);
        
        this.numSeason = numSeason;
        this.numEpisodes = numEpisodes;
    }

    @Override
    public ArtworkType getType() {
        // TODO Auto-generated method stub
        throw new UnsupportedOperationException("Unimplemented method 'getType'");
    }
}
