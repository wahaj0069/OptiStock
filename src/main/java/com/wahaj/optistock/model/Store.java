package com.wahaj.optistock.model;

public class Store {

    private final String storeId;
    private String name;
    private String location;

    public Store(String storeId, String name, String location) {
        this.storeId = storeId;
        this.name = name;
        this.location = location;
    }

    public String getStoreId() {
        return storeId;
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
        return storeId + " - " + name;
    }
}
