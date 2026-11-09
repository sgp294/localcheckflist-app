package com.checklist.model;

import java.util.List;

public class Film extends AudioVisual {

    public Film(Integer artworkId, String title, String image, List<Category> categories, List<Franchise> franchises, Float duration, List<WhereToSee> whereToSee) {
        super(artworkId, title, image, categories, franchises, duration, whereToSee);
    }

    @Override
    public ArtworkType getType() {
        return ArtworkType.FILM;
    }
    
}
