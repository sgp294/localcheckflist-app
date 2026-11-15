package com.checkflist.model;

import java.util.List;

/**
 * Represents a piece of consumable media with its common data and relationships
 * to categories and franchises.
 */
public abstract class Artwork {
    private Integer artworkId;          // null until the artwork is saved
    private String title;
    private String image;
    private List<Category> categories;
    private List<Franchise> franchises;

    /**
     * Returns the concrete type of this artwork.
     *
     * @return the artwork type
     */
    public abstract ArtworkType getType();

    /**
     * Creates an artwork with its common data.
     *
     * @param artworkId the artwork ID, or {@code null} if it has not been saved yet
     * @param title the artwork title
     * @param image the image path or reference
     * @param categories the associated categories
     * @param franchises the associated franchises
     */
    public Artwork(Integer artworkId, String title, String image, List<Category> categories, List<Franchise> franchises) {
        this.artworkId = artworkId;
        this.title = title;
        this.image = image;
        this.categories = categories;
        this.franchises = franchises;
    }

    /** @return the artwork ID, or {@code null} if it has not been saved yet */
    public Integer getArtworkId() {
        return artworkId;
    }

    /** @param artworkId the new artwork ID */
    public void setArtworkId(Integer artworkId) {
        this.artworkId = artworkId;
    }

    /** @return the artwork title */
    public String getTitle() {
        return title;
    }

    /** @param title the new artwork title */
    public void setTitle(String title) {
        this.title = title;
    }

    /** @return the image path or reference */
    public String getImage() {
        return image;
    }

    /** @param image the new image path or reference */
    public void setImage(String image) {
        this.image = image;
    }

    /** @return the categories associated with the artwork */
    public List<Category> getCategories() {
        return categories;
    }

    /** @param categories the new categories associated with the artwork */
    public void setCategories(List<Category> categories) {
        this.categories = categories;
    }

    /** @return the franchises associated with the artwork */
    public List<Franchise> getFranchises() {
        return franchises;
    }

    /** @param franchises the new franchises associated with the artwork */
    public void setFranchises(List<Franchise> franchises) {
        this.franchises = franchises;
    }
}
