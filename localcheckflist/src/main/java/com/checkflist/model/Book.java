package com.checkflist.model;

import java.util.List;

/** Represents a book and its basic bibliographic data. */
public class Book extends Artwork {
    private Integer numPages;
    private Integer numChapters;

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
     */
    public Book(
            Integer artworkId,
            String title,
            String image,
            List<Category> categories,
            List<Franchise> franchises,
            Integer numPages,
            Integer numChapters) {
        super(artworkId, title, image, categories, franchises);
        this.numPages = numPages;
        this.numChapters = numChapters;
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
}
