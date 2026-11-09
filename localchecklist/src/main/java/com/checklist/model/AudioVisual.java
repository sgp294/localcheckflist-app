package com.checklist.model;

import java.util.List;

public abstract class AudioVisual extends Artwork {
    private Float duration;
    private List<WhereToSee> whereToSee;

    public AudioVisual(Integer artworkId, String title, String image, List<Category> categories, List<Franchise> franchises, Float duration, List<WhereToSee> whereToSee) {
        super(artworkId, title, image, categories, franchises);
        this.duration = duration;
        this.whereToSee = whereToSee;
    }

    public Float getDuration() {
        return duration;
    }

    public void setDuration(Float duration) {
        this.duration = duration;
    }

    public List<WhereToSee> getWhereToSee() {
        return whereToSee;
    }

    public void setWhereToSee(List<WhereToSee> whereToSee) {
        this.whereToSee = whereToSee;
    }
}
