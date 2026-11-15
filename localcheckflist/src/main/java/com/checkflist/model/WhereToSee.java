package com.checkflist.model;

import java.util.List;

/** A place or service where audiovisual works can be watched. */
public class WhereToSee {
    private int whereToSeeId;
    private String whereToSee;
    private List<AudioVisual> associatedArtworks;

    /**
     * Creates a place or service without loading its associated works.
     *
     * @param whereToSeeId the place or service ID
     * @param whereToSee the place or service name
     */
    public WhereToSee(int whereToSeeId, String whereToSee) {
        this(whereToSeeId, whereToSee, null);
    }

    /**
     * Creates a place or service and specifies its associated works.
     *
     * @param whereToSeeId the place or service ID
     * @param whereToSee the place or service name
     * @param associatedArtworks the associated audiovisual works, or {@code null} if they have not been loaded
     */
    public WhereToSee(int whereToSeeId, String whereToSee, List<AudioVisual> associatedArtworks) {
        this.whereToSeeId = whereToSeeId;
        this.whereToSee = whereToSee;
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

    /** @return the associated audiovisual works, or {@code null} if they have not been loaded */
    public List<AudioVisual> getAssociatedArtworks() {
        return associatedArtworks;
    }

    /** @param associatedArtworks the new list of associated audiovisual works */
    public void setAssociatedArtworks(List<AudioVisual> associatedArtworks) {
        this.associatedArtworks = associatedArtworks;
    }
}
