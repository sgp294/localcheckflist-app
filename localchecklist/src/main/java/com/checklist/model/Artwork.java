package com.checklist.model;

import java.util.List;

public abstract class Artwork {
    private Integer artworkId;          // null hasta que se guarda
    private String title;
    private String image;
    private List<Category> categories;
    private List<Franchise> franchises;

    public abstract ArtworkType getType();

    public Artwork(Integer artworkId, String title, String image, List<Category> categories, List<Franchise> franchises) {
        this.artworkId = artworkId;
        this.title = title;
        this.image = image;
        this.categories = categories;
        this.franchises = franchises;
    }

    public Integer getArtworkId() {
        return artworkId;
    }

    public void setArtworkId(Integer artworkId) {
        this.artworkId = artworkId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getImage() {
        return image;
    }

    public void setImage(String image) {
        this.image = image;
    }

    public List<Category> getCategories() {
        return categories;
    }

    public void setCategories(List<Category> categories) {
        this.categories = categories;
    }

    public List<Franchise> getFranchises() {
        return franchises;
    }

    public void setFranchises(List<Franchise> franchises) {
        this.franchises = franchises;
    }
}
