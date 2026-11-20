package com.wahaj.optistock.model;

public class Product {

    private final String productCode;
    private String name;
    private String category;
    private String supplier;

    public Product(String productCode, String name, String category, String supplier) {
        this.productCode = productCode;
        this.name = name;
        this.category = category;
        this.supplier = supplier;
    }

    public String getProductCode() {
        return productCode;
    }

    public String getName() {
        return name;
    }

    public String getCategory() {
        return category;
    }

    public String getSupplier() {
        return supplier;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public void setSupplier(String supplier) {
        this.supplier = supplier;
    }

    @Override
    public String toString() {
        return productCode + " - " + name;
    }
}
