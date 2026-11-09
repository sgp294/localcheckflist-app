package com.checklist.model;

public class Category {
    private int categoriId;
    private String category;

    public Category(int categoriId, String category) {
        this.categoriId = categoriId;
        this.category = category;
    }

    public int getCategoriId() {
        return categoriId;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }
}
