package com.checkflist.model;

/** A franchise to which one or more artworks can belong. */
public class Franchise {
    private int franchiseId;
    private String franchise;

    /**
     * Creates a franchise.
     *
     * @param franchiseId the franchise ID
     * @param franchise the franchise name
     */
    public Franchise(int franchiseId, String franchise) {
        this.franchiseId = franchiseId;
        this.franchise = franchise;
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
}
