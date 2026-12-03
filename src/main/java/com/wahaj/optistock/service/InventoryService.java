
package com.wahaj.optistock.service;

import com.wahaj.optistock.util.SessionData;
import com.wahaj.optistock.model.Product;
import com.wahaj.optistock.model.Stock;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

public class InventoryService {

    private final Map<String, Product> products = new HashMap<>();
    private final Map<String, Stock> stockRecords = new HashMap<>();

    private final Path productFile = SessionData.file("products.properties");

    public InventoryService() {
        loadProducts();
    }

    public boolean addProduct(Product product) {
        if (product == null || !valid(product.getProductCode())
                || !valid(product.getName())
                || !valid(product.getCategory())
                || !valid(product.getSupplier())) {
            return false;
        }

        if (products.containsKey(product.getProductCode())) {
            return false;
        }

        Map<String, Product> updated = new HashMap<>(products);
        updated.put(product.getProductCode(), product);

        saveProducts(updated);
        products.put(product.getProductCode(), product);

        return true;
    }

    private boolean valid(String value) {
        return value != null && !value.isBlank();
    }

    public Product findProduct(String productCode) {
        return products.get(productCode);
    }

    public boolean removeProduct(String productCode) {
        if (!products.containsKey(productCode)) {
            return false;
        }

        Map<String, Product> updated = new HashMap<>(products);
        updated.remove(productCode);

        saveProducts(updated);

        products.remove(productCode);
        stockRecords.values().removeIf(
                stock -> stock.getProductCode().equals(productCode)
        );

        return true;
    }

    public List<Product> getAllProducts() {
        return new ArrayList<>(products.values());
    }

    public int getProductCount() {
        return products.size();
    }

    private String stockKey(String productCode, String locationId,
                            Stock.LocationType locationType) {
        return locationType + ":" + locationId + ":" + productCode;
    }

    public boolean addStockRecord(Stock stock) {
        if (stock == null || !products.containsKey(stock.getProductCode())) {
            return false;
        }

        String key = stockKey(
                stock.getProductCode(),
                stock.getLocationId(),
                stock.getLocationType()
        );

        if (stockRecords.containsKey(key)) {
            return false;
        }

        stockRecords.put(key, stock);
        return true;
    }

    public Stock findStock(String productCode, String locationId,
                           Stock.LocationType locationType) {

        if (productCode == null || locationId == null
                || locationType == null) {
            return null;
        }

        return stockRecords.get(
                stockKey(productCode, locationId, locationType)
        );
    }

    public boolean receiveStock(String productCode, String locationId,
                                Stock.LocationType locationType, int amount) {

        Stock stock = findStock(productCode, locationId, locationType);

        if (stock == null || amount <= 0) {
            return false;
        }

        stock.addStock(amount);
        return true;
    }

    public boolean deductStock(String productCode, String locationId,
                               Stock.LocationType locationType, int amount) {

        Stock stock = findStock(productCode, locationId, locationType);

        if (stock == null || amount <= 0) {
            return false;
        }

        return stock.removeStock(amount);
    }

    public List<Stock> findLowStock() {
        List<Stock> lowStock = new ArrayList<>();

        for (Stock stock : stockRecords.values()) {
            if (stock.isLowStock()) {
                lowStock.add(stock);
            }
        }

        return lowStock;
    }

    public List<Stock> findDistributionStock(String productCode) {
        List<Stock> available = new ArrayList<>();

        for (Stock stock : stockRecords.values()) {
            if (stock.getProductCode().equals(productCode)
                    && stock.getLocationType()
                    == Stock.LocationType.DISTRIBUTION_CENTRE
                    && stock.getQuantity() > 0) {
                available.add(stock);
            }
        }

        return available;
    }

    private void loadProducts() {
        if (!Files.exists(productFile)) {
            return;
        }

        Properties saved = new Properties();

        try (Reader reader = Files.newBufferedReader(
                productFile, StandardCharsets.UTF_8)) {

            saved.load(reader);

            for (String key : saved.stringPropertyNames()) {
                if (!key.startsWith("product.")
                        || !key.endsWith(".name")) {
                    continue;
                }

                String code = key.substring(8, key.length() - 5);
                String name = saved.getProperty(key);

                String category = saved.getProperty(
                        "product." + code + ".category");

                String supplier = saved.getProperty(
                        "product." + code + ".supplier");

                if (valid(code) && valid(name)
                        && valid(category) && valid(supplier)) {

                    products.put(code, new Product(
                            code, name, category, supplier));
                }
            }

        } catch (IOException e) {
            throw new IllegalStateException(
                    "Unable to load product data: " + productFile, e);
        }
    }

    private void saveProducts(Map<String, Product> updated) {
        Properties saved = new Properties();

        for (Product product : updated.values()) {
            String key = "product." + product.getProductCode();

            saved.setProperty(
                    key + ".name", product.getName());

            saved.setProperty(
                    key + ".category", product.getCategory());

            saved.setProperty(
                    key + ".supplier", product.getSupplier());
        }

        Path temporary = null;

        try {
            Files.createDirectories(productFile.getParent());

            temporary = Files.createTempFile(
                    productFile.getParent(), "products-", ".tmp");

            try (Writer writer = Files.newBufferedWriter(
                    temporary, StandardCharsets.UTF_8)) {

                saved.store(writer, "OptiStock product catalogue");
            }

            try {
                Files.move(
                        temporary,
                        productFile,
                        StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING
                );

            } catch (AtomicMoveNotSupportedException e) {
                Files.move(
                        temporary,
                        productFile,
                        StandardCopyOption.REPLACE_EXISTING
                );
            }

        } catch (IOException e) {
            throw new IllegalStateException(
                    "Unable to save product data: " + productFile, e);

        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                }
            }
        }
    }
}
