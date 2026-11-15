package com.checkflist.model;

import java.util.List;

/** Represents a book and its basic bibliographic data. */
public class Book extends Artwork {
    private Integer numPages;
    private Integer numChapters;
    private List<BookFormat> formats;

    /**
     * Creates a book with its general and bibliographic data.
     *
     * @param artworkId the book ID, or {@code null} if it has not been saved yet
     * @param title the book title
     * @param image the image path or reference
     * @param categories the associated categories
     * @param franchises the associated franchises
     * @param numPages the number of pages
     * @param numChapters the number of chapters
     * @param formats the available formats
     */
    public Book(Integer artworkId, String title, String image, List<Category> categories, List<Franchise> franchises, Integer numPages, Integer numChapters, List<BookFormat> formats) {
        super(artworkId, title, image, categories, franchises);
        this.numPages = numPages;
        this.numChapters = numChapters;
        this.formats = formats;
    }

    /** {@inheritDoc} */
    @Override
    public ArtworkType getType() {
        return ArtworkType.BOOK;
    }

    /** @return the number of pages */
    public Integer getNumPages() {
        return numPages;
    }

    /** @param numPages the new number of pages */
    public void setNumPages(Integer numPages) {
        this.numPages = numPages;
    }

    /** @return the number of chapters */
    public Integer getNumChapters() {
        return numChapters;
    }

    /** @param numChapters the new number of chapters */
    public void setNumChapters(Integer numChapters) {
        this.numChapters = numChapters;
    }

    /** @return the available formats */
    public List<BookFormat> getFormats() {
        return formats;
    }

    /** @param formats the new available formats */
    public void setFormats(List<BookFormat> formats) {
        this.formats = formats;
    }
}
