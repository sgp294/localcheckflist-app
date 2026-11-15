package com.checkflist.model;

import java.util.Date;

/** A review and consumption status for an artwork. */
public class Review {
    private int reviewId;
    private Integer rating;
    private String review;
    private ReviewState state;
    private Date beginDate;
    private Date endDate;

    private Artwork associatedArtwork;

    /**
     * Creates a review associated with an artwork.
     *
     * @param reviewId the review ID
     * @param rating the numeric rating, if provided
     * @param review the review text
     * @param state the artwork's consumption status
     * @param beginDate the date the artwork was started
     * @param endDate the date the artwork was completed
     * @param associatedArtwork the reviewed artwork
     */
    public Review(int reviewId, Integer rating, String review, ReviewState state, Date beginDate, Date endDate, Artwork associatedArtwork) {
        this.reviewId = reviewId;
        this.rating = rating;
        this.review = review;
        this.state = state;
        this.beginDate = beginDate;
        this.endDate = endDate;
        this.associatedArtwork = associatedArtwork;
    }

    /** @return the review ID */
    public int getReviewId() {
        return reviewId;
    }

    /** @return the numeric rating, or {@code null} if none was provided */
    public Integer getRating() {
        return rating;
    }

    /** @param rating the new numeric rating */
    public void setRating(Integer rating) {
        this.rating = rating;
    }

    /** @return the review text */
    public String getReview() {
        return review;
    }

    /** @param review the new review text */
    public void setReview(String review) {
        this.review = review;
    }

    /** @return the artwork's consumption status */
    public ReviewState getState() {
        return state;
    }

    /** @param state the new artwork consumption status */
    public void setState(ReviewState state) {
        this.state = state;
    }

    /** @return the date the artwork was started */
    public Date getBeginDate() {
        return beginDate;
    }

    /** @param beginDate the new start date */
    public void setBeginDate(Date beginDate) {
        this.beginDate = beginDate;
    }

    /** @return the date the artwork was completed */
    public Date getEndDate() {
        return endDate;
    }

    /** @param endDate the new completion date */
    public void setEndDate(Date endDate) {
        this.endDate = endDate;
    }

    /** @return the artwork associated with the review */
    public Artwork getAssociatedArtwork() {
        return associatedArtwork;
    }

    /** @param associatedArtwork the new artwork associated with the review */
    public void setAssociatedArtwork(Artwork associatedArtwork) {
        this.associatedArtwork = associatedArtwork;
    }

}
