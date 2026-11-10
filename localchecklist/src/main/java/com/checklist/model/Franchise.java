package com.checklist.model;

import java.util.List;

public class Franchise {
    private int franchiseId;
    private String franchise;
    private List<Artwork> associatedArtworks;

    public Franchise(int franchiseId, String franchise) {
        this(franchiseId, franchise, null);
    }

    public Franchise(int franchiseId, String franchise, List<Artwork> associatedArtworks) {
        this.franchiseId = franchiseId;
        this.franchise = franchise;
        this.associatedArtworks = associatedArtworks;
    }

    public int getFranchiseId() {
        return franchiseId;
    }

    public String getFranchise() {
        return franchise;
    }

    public void setFranchise(String franchise) {
        this.franchise = franchise;
    }

    public List<Artwork> getAssociatedArtworks() {
        return associatedArtworks;
    }

    public void setAssociatedArtworks(List<Artwork> associatedArtworks) {
        this.associatedArtworks = associatedArtworks;
    }
}
