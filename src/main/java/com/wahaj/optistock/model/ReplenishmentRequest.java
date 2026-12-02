
package com.wahaj.optistock.model;

import java.time.LocalDateTime;

public class ReplenishmentRequest {

    public enum Status {
        PENDING,
        PARTIALLY_FULFILLED,
        FULFILLED,
        CANCELLED
    }

    private final String requestId;
    private final String storeId;
    private final String productCode;
    private final int quantityRequested;
    private final int currentStock;
    private final int expectedDemand;
    private final LocalDateTime createdAt;
    private final LocalDateTime deadline;

    private int priority;
    private int quantityAllocated;
    private Status status;

    public ReplenishmentRequest(String requestId, String storeId,
            String productCode, int quantityRequested, int currentStock,
            int expectedDemand, int priority, LocalDateTime deadline) {

        if (requestId == null || requestId.isBlank()
                || storeId == null || storeId.isBlank()
                || productCode == null || productCode.isBlank()) {
            throw new IllegalArgumentException("Invalid request details");
        }

        if (quantityRequested <= 0 || currentStock < 0 || expectedDemand < 0) {
            throw new IllegalArgumentException("Invalid stock quantity");
        }

        if (priority < 1 || priority > 5) {
            throw new IllegalArgumentException("Priority must be between 1 and 5");
        }

        if (deadline == null) {
            throw new IllegalArgumentException("Delivery deadline is required");
        }

        this.requestId = requestId;
        this.storeId = storeId;
        this.productCode = productCode;
        this.quantityRequested = quantityRequested;
        this.currentStock = currentStock;
        this.expectedDemand = expectedDemand;
        this.priority = priority;
        this.deadline = deadline;

        this.createdAt = LocalDateTime.now();
        this.quantityAllocated = 0;
        this.status = Status.PENDING;
    }

    public String getRequestId() {
        return requestId;
    }

    public String getStoreId() {
        return storeId;
    }

    public String getProductCode() {
        return productCode;
    }

    public int getQuantityRequested() {
        return quantityRequested;
    }

    public int getCurrentStock() {
        return currentStock;
    }

    public int getExpectedDemand() {
        return expectedDemand;
    }

    public int getPriority() {
        return priority;
    }

    public int getQuantityAllocated() {
        return quantityAllocated;
    }

    public int getRemainingQuantity() {
        return quantityRequested - quantityAllocated;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getDeadline() {
        return deadline;
    }

    public Status getStatus() {
        return status;
    }

    public void setPriority(int priority) {
        if (priority < 1 || priority > 5) {
            throw new IllegalArgumentException("Priority must be between 1 and 5");
        }

        if (status == Status.CANCELLED || status == Status.FULFILLED) {
            throw new IllegalStateException("Request is already closed");
        }

        this.priority = priority;
    }

    public void allocateStock(int amount) {
        if (status == Status.CANCELLED || status == Status.FULFILLED) {
            throw new IllegalStateException("Request is already closed");
        }

        if (amount <= 0 || amount > getRemainingQuantity()) {
            throw new IllegalArgumentException("Invalid allocation quantity");
        }

        quantityAllocated += amount;

        if (quantityAllocated == quantityRequested) {
            status = Status.FULFILLED;
        } else {
            status = Status.PARTIALLY_FULFILLED;
        }
    }

    public void cancelRequest() {
        if (status == Status.FULFILLED) {
            throw new IllegalStateException("Request is already fulfilled");
        }

        status = Status.CANCELLED;
    }

    @Override
    public String toString() {
        return requestId + " - " + productCode + " - " + status;
    }
}
