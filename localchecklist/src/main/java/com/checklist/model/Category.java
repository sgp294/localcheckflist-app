package com.checklist.model;

import java.util.List;

public class Category {
    private int categoryId;
    private String category;

    private List<Artwork> associatedArtworks;

    public Category(int categoryId, String category) {
        this(categoryId, category, null);
    }

    public Category(int categoryId, String category, List<Artwork> associatedArtworks) {
        this.categoryId = categoryId;
        this.category = category;
        this.associatedArtworks = associatedArtworks;
    }

    public int getCategoryId() {
        return categoryId;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public List<Artwork> getAssociatedArtworks() {
        return associatedArtworks;
    }

    public void setAssociatedArtworks(List<Artwork> associatedArtworks) {
        this.associatedArtworks = associatedArtworks;
    }
}
