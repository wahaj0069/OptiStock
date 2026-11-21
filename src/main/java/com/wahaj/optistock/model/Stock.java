
package com.wahaj.optistock.model;

public class Stock {

    public enum LocationType {
        STORE,
        DISTRIBUTION_CENTRE
    }

    private final String productCode;
    private final String locationId;
    private final LocationType locationType;
    private int quantity;
    private int minimumStock;

    public Stock(String productCode, String locationId,
                 LocationType locationType, int quantity, int minimumStock) {

        if (productCode == null || productCode.isBlank()
                || locationId == null || locationId.isBlank()
                || locationType == null) {
            throw new IllegalArgumentException("Invalid stock details");
        }

        if (quantity < 0 || minimumStock < 0) {
            throw new IllegalArgumentException("Stock cannot be negative");
        }

        this.productCode = productCode;
        this.locationId = locationId;
        this.locationType = locationType;
        this.quantity = quantity;
        this.minimumStock = minimumStock;
    }

    public String getProductCode() {
        return productCode;
    }

    public String getLocationId() {
        return locationId;
    }

    public LocationType getLocationType() {
        return locationType;
    }

    public int getQuantity() {
        return quantity;
    }

    public int getMinimumStock() {
        return minimumStock;
    }

    public void setMinimumStock(int minimumStock) {
        if (minimumStock < 0) {
            throw new IllegalArgumentException("Minimum stock cannot be negative");
        }

        this.minimumStock = minimumStock;
    }

    public void addStock(int amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("Amount must be positive");
        }

        quantity = Math.addExact(quantity, amount);
    }

    public boolean removeStock(int amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("Amount must be positive");
        }

        if (amount > quantity) {
            return false;
        }

        quantity -= amount;
        return true;
    }

    public boolean isLowStock() {
        return quantity < minimumStock;
    }

    @Override
    public String toString() {
        return productCode + " - " + locationId + " - " + quantity + " units";
    }
}
