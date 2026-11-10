package com.checklist.model;

import java.util.List;

public class Book extends Artwork {
    private Integer numPages;
    private Integer numChapters;
    private List<BookFormat> formats;

    public Book(Integer artworkId, String title, String image, List<Category> categories, List<Franchise> franchises, Integer numPages, Integer numChapters, List<BookFormat> formats) {
        super(artworkId, title, image, categories, franchises);
        this.numPages = numPages;
        this.numChapters = numChapters;
        this.formats = formats;
    }

    @Override
    public ArtworkType getType() {
        return ArtworkType.BOOK;
    }

    public Integer getNumPages() {
        return numPages;
    }

    public void setNumPages(Integer numPages) {
        this.numPages = numPages;
    }

    public Integer getNumChapters() {
        return numChapters;
    }

    public void setNumChapters(Integer numChapters) {
        this.numChapters = numChapters;
    }

    public List<BookFormat> getFormats() {
        return formats;
    }

    public void setFormats(List<BookFormat> formats) {
        this.formats = formats;
    }
}
