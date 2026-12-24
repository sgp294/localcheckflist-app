package com.checkflist.model;

/** A category used to classify artworks. */
public class Category {
    private int categoryId;
    private String category;

    /**
     * Creates a category.
     *
     * @param categoryId the category ID
     * @param category the category name
     */
    public Category(int categoryId, String category) {
        this.categoryId = categoryId;
        this.category = category;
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
}
