package com.checklist.model;

import java.util.List;

public class WhereToSee {
    private int whereToSeeId;
    private String whereToSee;
    private List<AudioVisual> associatedArtworks;

    public WhereToSee(int whereToSeeId, String whereToSee) {
        this(whereToSeeId, whereToSee, null);
    }

    public WhereToSee(int whereToSeeId, String whereToSee, List<AudioVisual> associatedArtworks) {
        this.whereToSeeId = whereToSeeId;
        this.whereToSee = whereToSee;
        this.associatedArtworks = associatedArtworks;
    }

    public int getWhereToSeeId() {
        return whereToSeeId;
    }

    public String getWhereToSee() {
        return whereToSee;
    }

    public void setWhereToSee(String whereToSee) {
        this.whereToSee = whereToSee;
    }

    public List<AudioVisual> getAssociatedArtworks() {
        return associatedArtworks;
    }

    public void setAssociatedArtworks(List<AudioVisual> associatedArtworks) {
        this.associatedArtworks = associatedArtworks;
    }
}
