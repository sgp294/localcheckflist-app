package com.checklist.model;

public class WhereToSee {
    int whereToSeeId;
    String whereToSee;

    public WhereToSee(int whereToSeeId, String whereToSee) {
        this.whereToSeeId = whereToSeeId;
        this.whereToSee = whereToSee;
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
}
