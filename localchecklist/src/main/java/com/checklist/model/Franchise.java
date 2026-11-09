package com.checklist.model;

public class Franchise {
    private int franchiseId;
    private String franchise;

    public Franchise(int franchiseId, String franchise) {
        this.franchiseId = franchiseId;
        this.franchise = franchise;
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
}
