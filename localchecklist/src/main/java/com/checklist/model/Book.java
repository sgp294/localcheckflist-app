package com.checklist.model;

import java.util.List;

public class Book extends Artwork {
    private int numPages;
    private int numChapters;
    private List<BookFormat> formats;

    public Book(Integer artworkId, String title, String image, List<Category> categories, List<Franchise> franchises, int numPages, int numChapters, List<BookFormat> formats) {
        super(artworkId, title, image, categories, franchises);
        this.numPages = numPages;
        this.numChapters = numChapters;
        this.formats = formats;
    }

    @Override
    public ArtworkType getType() {
        return ArtworkType.BOOK;
    }

    public int getNumPages() {
        return numPages;
    }

    public void setNumPages(int numPages) {
        this.numPages = numPages;
    }

    public int getNumChapters() {
        return numChapters;
    }

    public void setNumChapters(int numChapters) {
        this.numChapters = numChapters;
    }

    public List<BookFormat> getFormats() {
        return formats;
    }

    public void setFormats(List<BookFormat> formats) {
        this.formats = formats;
    }
}
