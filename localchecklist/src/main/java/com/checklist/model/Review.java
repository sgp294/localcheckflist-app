package com.checklist.model;

import java.util.Date;

public class Review {
    private int reviewId;
    private Integer rating;
    private String review;
    private ReviewState state;
    private Date beginDate;
    private Date endDate;

    private Artwork associatedArtwork;

    public Review(int reviewId, Integer rating, String review, ReviewState state, Date beginDate, Date endDate, Artwork associatedArtwork) {
        this.reviewId = reviewId;
        this.rating = rating;
        this.review = review;
        this.state = state;
        this.beginDate = beginDate;
        this.endDate = endDate;
        this.associatedArtwork = associatedArtwork;
    }

    public int getReviewId() {
        return reviewId;
    }

    public Integer getRating() {
        return rating;
    }

    public void setRating(Integer rating) {
        this.rating = rating;
    }

    public String getReview() {
        return review;
    }

    public void setReview(String review) {
        this.review = review;
    }

    public ReviewState getState() {
        return state;
    }

    public void setState(ReviewState state) {
        this.state = state;
    }

    public Date getBeginDate() {
        return beginDate;
    }

    public void setBeginDate(Date beginDate) {
        this.beginDate = beginDate;
    }

    public Date getEndDate() {
        return endDate;
    }

    public void setEndDate(Date endDate) {
        this.endDate = endDate;
    }

    public Artwork getAssociatedArtwork() {
        return associatedArtwork;
    }

    public void setAssociatedArtwork(Artwork associatedArtwork) {
        this.associatedArtwork = associatedArtwork;
    }

}
