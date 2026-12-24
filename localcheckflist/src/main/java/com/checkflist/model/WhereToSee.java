package com.checkflist.model;

/** A place or service where audiovisual works can be watched. */
public class WhereToSee {
    private int whereToSeeId;
    private String whereToSee;
    private String image;

    /**
     * Creates a place or service without an image.
     *
     * @param whereToSeeId the place or service ID
     * @param whereToSee the place or service name
     */
    public WhereToSee(int whereToSeeId, String whereToSee) {
        this(whereToSeeId, whereToSee, null);
    }

    /**
     * Creates a place or service with an optional image path.
     *
     * @param whereToSeeId the place or service ID
     * @param whereToSee the place or service name
     * @param image the optional image path or URL
     */
    public WhereToSee(int whereToSeeId, String whereToSee, String image) {
        this.whereToSeeId = whereToSeeId;
        this.whereToSee = whereToSee;
        this.image = image;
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
}
