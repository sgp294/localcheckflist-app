package com.checkflist.model;

import java.util.List;

/** A place or service where audiovisual works can be watched. */
public class WhereToSee {
    private int whereToSeeId;
    private String whereToSee;
    private String image;
    private List<AudioVisual> associatedArtworks;

    /**
     * Creates a place or service without loading its associated works.
     *
     * @param whereToSeeId the place or service ID
     * @param whereToSee the place or service name
     */
    public WhereToSee(int whereToSeeId, String whereToSee) {
        this(whereToSeeId, whereToSee, null, null);
    }

    /**
     * Creates a place or service with an optional image path without loading its associated works.
     *
     * @param whereToSeeId the place or service ID
     * @param whereToSee the place or service name
     * @param image the optional image path or URL
     */
    public WhereToSee(int whereToSeeId, String whereToSee, String image) {
        this(whereToSeeId, whereToSee, image, null);
    }

    /**
     * Creates a place or service and specifies its associated works.
     *
     * @param whereToSeeId the place or service ID
     * @param whereToSee the place or service name
     * @param associatedArtworks the associated audiovisual works, or {@code null} if they have not been loaded
     */
    public WhereToSee(int whereToSeeId, String whereToSee, List<AudioVisual> associatedArtworks) {
        this(whereToSeeId, whereToSee, null, associatedArtworks);
    }

    /**
     * Creates a place or service with an optional image path and its associated works.
     *
     * @param whereToSeeId the place or service ID
     * @param whereToSee the place or service name
     * @param image the optional image path or URL
     * @param associatedArtworks the associated audiovisual works, or {@code null} if they have not been loaded
     */
    public WhereToSee(int whereToSeeId, String whereToSee, String image, List<AudioVisual> associatedArtworks) {
        this.whereToSeeId = whereToSeeId;
        this.whereToSee = whereToSee;
        this.image = image;
        this.associatedArtworks = associatedArtworks;
    }

    /** @return the place or service ID */
    public int getWhereToSeeId() {
        return whereToSeeId;
    }

    /** @return the place or service name */
    public String getWhereToSee() {
        return whereToSee;
    }

    /** @param whereToSee the new place or service name */
    public void setWhereToSee(String whereToSee) {
        this.whereToSee = whereToSee;
    }

    /** @return the optional image path or URL */
    public String getImage() {
        return image;
    }

    /** @param image the new image path or URL */
    public void setImage(String image) {
        this.image = image;
    }

    /** @return the associated audiovisual works, or {@code null} if they have not been loaded */
    public List<AudioVisual> getAssociatedArtworks() {
        return associatedArtworks;
    }

    /** @param associatedArtworks the new list of associated audiovisual works */
    public void setAssociatedArtworks(List<AudioVisual> associatedArtworks) {
        this.associatedArtworks = associatedArtworks;
    }
}
