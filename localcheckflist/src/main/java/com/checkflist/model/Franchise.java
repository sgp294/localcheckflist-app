package com.checkflist.model;

import java.util.List;

/** A franchise to which one or more artworks can belong. */
public class Franchise {
    private int franchiseId;
    private String franchise;
    private List<Artwork> associatedArtworks;

    /**
     * Creates a franchise without loading its associated artworks.
     *
     * @param franchiseId the franchise ID
     * @param franchise the franchise name
     */
    public Franchise(int franchiseId, String franchise) {
        this(franchiseId, franchise, null);
    }

    /**
     * Creates a franchise and specifies its associated artworks.
     *
     * @param franchiseId the franchise ID
     * @param franchise the franchise name
     * @param associatedArtworks the associated artworks, or {@code null} if they have not been loaded
     */
    public Franchise(int franchiseId, String franchise, List<Artwork> associatedArtworks) {
        this.franchiseId = franchiseId;
        this.franchise = franchise;
        this.associatedArtworks = associatedArtworks;
    }

    /** @return the franchise ID */
    public int getFranchiseId() {
        return franchiseId;
    }

    /** @return the franchise name */
    public String getFranchise() {
        return franchise;
    }

    /** @param franchise the new franchise name */
    public void setFranchise(String franchise) {
        this.franchise = franchise;
    }

    /** @return the associated artworks, or {@code null} if they have not been loaded */
    public List<Artwork> getAssociatedArtworks() {
        return associatedArtworks;
    }

    /** @param associatedArtworks the new list of associated artworks */
    public void setAssociatedArtworks(List<Artwork> associatedArtworks) {
        this.associatedArtworks = associatedArtworks;
    }
}