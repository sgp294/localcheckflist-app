package com.checkflist.model;

import java.util.List;

/** A category used to classify artworks. */
public class Category {
    private int categoryId;
    private String category;

    private List<Artwork> associatedArtworks;

    /**
     * Creates a category without loading its associated artworks.
     *
     * @param categoryId the category ID
     * @param category the category name
     */
    public Category(int categoryId, String category) {
        this(categoryId, category, null);
    }

    /**
     * Creates a category and specifies its associated artworks.
     *
     * @param categoryId the category ID
     * @param category the category name
     * @param associatedArtworks the associated artworks, or {@code null} if they have not been loaded
     */
    public Category(int categoryId, String category, List<Artwork> associatedArtworks) {
        this.categoryId = categoryId;
        this.category = category;
        this.associatedArtworks = associatedArtworks;
    }

    /** @return the category ID */
    public int getCategoryId() {
        return categoryId;
    }

    /** @return the category name */
    public String getCategory() {
        return category;
    }

    /** @param category the new category name */
    public void setCategory(String category) {
        this.category = category;
    }

    /** @return the associated artworks, or {@code null} if they have not been loaded */
    public List<Artwork> getAssociatedArtworks() {
        return associatedArtworks;
    }

    /** @param associatedArtworks the new list of associated artworks */
    public void setAssociatedArtworks(List<Artwork> associatedArtworks) {
        this.associatedArtworks = associatedArtworks;
    }
}
