
package com.wahaj.optistock.algorithm;

import com.wahaj.optistock.model.Product;
import com.wahaj.optistock.model.Stock;
import com.wahaj.optistock.model.ReplenishmentRequest;
import com.wahaj.optistock.service.ReplenishmentService.RequestInfo;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class SearchRankingAlgorithm {

    public record ProductDemand(String productCode, String productName,
                                long outstandingUnits, int openRequests,
                                int highestPriority) {
    }

    public record StoreNeed(String storeId, long outstandingUnits,
                            int openRequests, int highestPriority) {
    }

    private static class DemandTotals {
        long units;
        int requests;
        int highestPriority;

        void add(RequestInfo request) {
            units += request.remaining();
            requests++;
            highestPriority = Math.max(highestPriority, request.priority());
        }
    }

    public List<Product> sortProductsByCode(List<Product> products) {
        List<Product> sorted = new ArrayList<>(products);

        mergeSort(sorted, Comparator.comparing(
                Product::getProductCode, String.CASE_INSENSITIVE_ORDER));

        return sorted;
    }

    public List<Product> sortProductsByName(List<Product> products) {
        List<Product> sorted = new ArrayList<>(products);

        mergeSort(sorted, Comparator.comparing(
                Product::getName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Product::getProductCode));

        return sorted;
    }

    public Product linearFindByCode(List<Product> products, String productCode) {
        if (productCode == null || productCode.isBlank()) {
            return null;
        }

        String code = productCode.trim();

        for (Product product : products) {
            if (product.getProductCode().equalsIgnoreCase(code)) {
                return product;
            }
        }

        return null;
    }

    public Product binaryFindByCode(List<Product> sortedProducts, String productCode) {
        if (productCode == null || productCode.isBlank()) {
            return null;
        }

        String code = productCode.trim();
        int low = 0;
        int high = sortedProducts.size() - 1;

        while (low <= high) {
            int middle = low + (high - low) / 2;
            Product current = sortedProducts.get(middle);
            int comparison = current.getProductCode().compareToIgnoreCase(code);

            if (comparison == 0) {
                return current;
            }

            if (comparison < 0) {
                low = middle + 1;
            } else {
                high = middle - 1;
            }
        }

        return null;
    }

    public List<Product> searchProducts(List<Product> products, String query) {
        if (query == null || query.isBlank()) {
            return sortProductsByCode(products);
        }

        String search = query.trim().toLowerCase(Locale.ROOT);
        List<Product> matches = new ArrayList<>();

        for (Product product : products) {
            if (product.getProductCode().toLowerCase(Locale.ROOT).contains(search)
                    || product.getName().toLowerCase(Locale.ROOT).contains(search)
                    || product.getCategory().toLowerCase(Locale.ROOT).contains(search)
                    || product.getSupplier().toLowerCase(Locale.ROOT).contains(search)) {

                matches.add(product);
            }
        }

        return sortProductsByCode(matches);
    }

    public List<Stock> stockBelowThreshold(List<Stock> stocks, int threshold) {
        if (threshold < 0) {
            throw new IllegalArgumentException("Threshold cannot be negative");
        }

        List<Stock> matches = new ArrayList<>();

        for (Stock stock : stocks) {
            if (stock.getQuantity() < threshold) {
                matches.add(stock);
            }
        }

        mergeSort(matches, Comparator.comparing(Stock::getProductCode)
                .thenComparing(Stock::getLocationId));

        return matches;
    }

    public List<Stock> centresHoldingProduct(List<Stock> stocks, String productCode) {
        List<Stock> matches = new ArrayList<>();

        if (productCode == null || productCode.isBlank()) {
            return matches;
        }

        for (Stock stock : stocks) {
            if (stock.getLocationType() == Stock.LocationType.DISTRIBUTION_CENTRE
                    && stock.getQuantity() > 0
                    && stock.getProductCode().equalsIgnoreCase(productCode.trim())) {

                matches.add(stock);
            }
        }

        mergeSort(matches, Comparator.comparing(Stock::getLocationId));
        return matches;
    }

    public List<ProductDemand> rankProductsByDemand(List<Product> products,
                                                    List<RequestInfo> requests) {

        Map<String, String> productNames = new HashMap<>();
        Map<String, DemandTotals> totals = new HashMap<>();

        for (Product product : products) {
            productNames.put(product.getProductCode(), product.getName());
        }

        for (RequestInfo request : requests) {
            if (!isOpen(request) || request.remaining() <= 0) {
                continue;
            }

            totals.computeIfAbsent(request.productCode(),
                    key -> new DemandTotals()).add(request);
        }

        List<ProductDemand> results = new ArrayList<>();

        for (Map.Entry<String, DemandTotals> entry : totals.entrySet()) {
            DemandTotals total = entry.getValue();
            String code = entry.getKey();

            results.add(new ProductDemand(
                    code,
                    productNames.getOrDefault(code, "Unknown product"),
                    total.units,
                    total.requests,
                    total.highestPriority
            ));
        }

        mergeSort(results, Comparator.comparingLong(
                ProductDemand::outstandingUnits).reversed()
                .thenComparing(Comparator.comparingInt(
                        ProductDemand::highestPriority).reversed())
                .thenComparing(ProductDemand::productCode));

        return results;
    }

    public List<StoreNeed> rankStoresByNeed(List<RequestInfo> requests) {
        Map<String, DemandTotals> totals = new HashMap<>();

        for (RequestInfo request : requests) {
            if (!isOpen(request) || request.remaining() <= 0) {
                continue;
            }

            totals.computeIfAbsent(request.storeId(),
                    key -> new DemandTotals()).add(request);
        }

        List<StoreNeed> results = new ArrayList<>();

        for (Map.Entry<String, DemandTotals> entry : totals.entrySet()) {
            DemandTotals total = entry.getValue();

            results.add(new StoreNeed(
                    entry.getKey(),
                    total.units,
                    total.requests,
                    total.highestPriority
            ));
        }

        mergeSort(results, Comparator.comparingLong(
                StoreNeed::outstandingUnits).reversed()
                .thenComparing(Comparator.comparingInt(
                        StoreNeed::highestPriority).reversed())
                .thenComparing(StoreNeed::storeId));

        return results;
    }

    private boolean isOpen(RequestInfo request) {
        return request.status() == ReplenishmentRequest.Status.PENDING
                || request.status()
                == ReplenishmentRequest.Status.PARTIALLY_FULFILLED;
    }

    private <T> void mergeSort(List<T> items, Comparator<? super T> order) {
        List<T> buffer = new ArrayList<>(items);
        mergeSort(items, buffer, 0, items.size(), order);
    }

    private <T> void mergeSort(List<T> items, List<T> buffer,
                               int start, int end, Comparator<? super T> order) {

        if (end - start < 2) {
            return;
        }

        int middle = start + (end - start) / 2;

        mergeSort(items, buffer, start, middle, order);
        mergeSort(items, buffer, middle, end, order);

        int left = start;
        int right = middle;

        for (int i = start; i < end; i++) {
            if (left == middle) {
                buffer.set(i, items.get(right++));

            } else if (right == end) {
                buffer.set(i, items.get(left++));

            } else if (order.compare(items.get(left), items.get(right)) <= 0) {
                buffer.set(i, items.get(left++));

            } else {
                buffer.set(i, items.get(right++));
            }
        }

        for (int i = start; i < end; i++) {
            items.set(i, buffer.get(i));
        }
    }
}
