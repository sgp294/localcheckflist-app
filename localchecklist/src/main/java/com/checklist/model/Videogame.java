package com.checklist.model;

import java.util.List;

public class Videogame extends Artwork {
    float duration;
    
    List<GamePlatform> platform;

    public Videogame(Integer artworkId, String title, String image, List<Category> categories,
            List<Franchise> franchises, float duration, List<GamePlatform> platform) {
        super(artworkId, title, image, categories, franchises);
        this.duration = duration;
        this.platform = platform;
    }

    @Override
    public ArtworkType getType() {
        return ArtworkType.VIDEOGAME;
    }

    public float getDuration() {
        return duration;
    }

    public void setDuration(float duration) {
        this.duration = duration;
    }

    public List<GamePlatform> getPlatform() {
        return platform;
    }

    public void setPlatform(List<GamePlatform> platform) {
        this.platform = platform;
    }
}
