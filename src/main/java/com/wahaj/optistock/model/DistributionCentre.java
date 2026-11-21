package com.wahaj.optistock.model;

public class DistributionCentre {

    private final String centreId;
    private String name;
    private String location;

    public DistributionCentre(String centreId, String name, String location) {
        this.centreId = centreId;
        this.name = name;
        this.location = location;
    }

    public String getCentreId() {
        return centreId;
    }

    public String getName() {
        return name;
    }

    public String getLocation() {
        return location;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    @Override
    public String toString() {
        return centreId + " - " + name;
    }
}
