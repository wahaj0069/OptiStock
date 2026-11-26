
package com.wahaj.optistock.service;

import com.wahaj.optistock.util.SessionData;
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
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

public class StockService {

    private final InventoryService inventory;
    private final NetworkService network;
    private final Map<StockKey, Stock> records = new HashMap<>();
    private final Path saveFile = SessionData.file("stock.properties");

    private record StockKey(String product, String location, Stock.LocationType type) {
    }

    public StockService(InventoryService inventory, NetworkService network) {
        if (inventory == null || network == null) {
            throw new IllegalArgumentException("Inventory and network services are required");
        }

        this.inventory = inventory;
        this.network = network;
        loadRecords();
    }

    public synchronized boolean addRecord(Stock stock) {
        if (stock == null || !validLocation(stock)
                || inventory.findProduct(stock.getProductCode()) == null) {
            return false;
        }

        StockKey key = keyOf(stock);

        if (records.containsKey(key)) {
            return false;
        }

        Stock saved = copy(stock);

        Map<StockKey, Stock> updated = new HashMap<>(records);
        updated.put(key, saved);

        saveRecords(updated);
        records.put(key, saved);

        return true;
    }

    public synchronized Stock findStock(String productCode, String locationId,
                                        Stock.LocationType type) {
        if (productCode == null || locationId == null || type == null) {
            return null;
        }

        Stock found = records.get(new StockKey(productCode, locationId, type));

        return found == null ? null : copy(found);
    }

    public synchronized List<Stock> getAllRecords() {
        List<Stock> result = new ArrayList<>();

        for (Stock stock : records.values()) {
            result.add(copy(stock));
        }

        return result;
    }

    public synchronized int getRecordCount() {
        return records.size();
    }

    public synchronized List<Stock> findLowStock() {
        List<Stock> result = new ArrayList<>();

        for (Stock stock : records.values()) {
            if (stock.isLowStock()) {
                result.add(copy(stock));
            }
        }

        return result;
    }

    public synchronized List<Stock> findDistributionStock(String productCode) {
        List<Stock> result = new ArrayList<>();

        for (Stock stock : records.values()) {
            if (stock.getProductCode().equals(productCode)
                    && stock.getLocationType() == Stock.LocationType.DISTRIBUTION_CENTRE
                    && stock.getQuantity() > 0) {
                result.add(copy(stock));
            }
        }

        return result;
    }

    public synchronized boolean receive(Stock selected, int amount) {
        if (selected == null || amount <= 0) {
            return false;
        }

        StockKey key = keyOf(selected);
        Stock current = records.get(key);

        if (current == null) {
            return false;
        }

        Stock updatedStock = copy(current);
        updatedStock.addStock(amount);

        updateRecord(key, updatedStock);
        return true;
    }

    public synchronized boolean dispatch(Stock selected, int amount) {
        if (selected == null || amount <= 0) {
            return false;
        }

        StockKey key = keyOf(selected);
        Stock current = records.get(key);

        if (current == null) {
            return false;
        }

        Stock updatedStock = copy(current);

        if (!updatedStock.removeStock(amount)) {
            return false;
        }

        updateRecord(key, updatedStock);
        return true;
    }

    public synchronized boolean setMinimum(Stock selected, int minimum) {
        if (selected == null || minimum < 0) {
            return false;
        }

        StockKey key = keyOf(selected);
        Stock current = records.get(key);

        if (current == null) {
            return false;
        }

        Stock updatedStock = copy(current);
        updatedStock.setMinimumStock(minimum);

        updateRecord(key, updatedStock);
        return true;
    }

    public synchronized boolean removeRecord(Stock selected) {
        if (selected == null) {
            return false;
        }

        StockKey key = keyOf(selected);

        if (!records.containsKey(key)) {
            return false;
        }

        Map<StockKey, Stock> updated = new HashMap<>(records);
        updated.remove(key);

        saveRecords(updated);
        records.remove(key);

        return true;
    }

    synchronized void transferToStore(String productCode, String centreId,
                                      String storeId, int amount,
                                      int warehouseBefore, int storeBefore) {
        StockKey from = new StockKey(productCode, centreId, Stock.LocationType.DISTRIBUTION_CENTRE);
        StockKey to = new StockKey(productCode, storeId, Stock.LocationType.STORE);
        Stock warehouse = records.get(from);
        Stock destination = records.get(to);
        int current = destination == null ? -1 : destination.getQuantity();
        if (amount <= 0 || warehouse == null || warehouse.getQuantity() != warehouseBefore
                || current != storeBefore || amount > warehouseBefore
                || inventory.findProduct(productCode) == null || network.findStore(storeId) == null
                || network.findCentre(centreId) == null) {
            throw new IllegalStateException("Transfer records have changed or stock is unavailable");
        }
        Stock remaining = copy(warehouse);
        remaining.removeStock(amount);
        Stock received = destination == null
                ? new Stock(productCode, storeId, Stock.LocationType.STORE, 0, 0)
                : copy(destination);
        received.addStock(amount);
        Map<StockKey, Stock> updated = new HashMap<>(records);
        updated.put(from, remaining);
        updated.put(to, received);
        saveRecords(updated);
        records.put(from, remaining);
        records.put(to, received);
    }

    private void updateRecord(StockKey key, Stock replacement) {
        Map<StockKey, Stock> updated = new HashMap<>(records);
        updated.put(key, replacement);

        saveRecords(updated);
        records.put(key, replacement);
    }

    private boolean validLocation(Stock stock) {
        return switch (stock.getLocationType()) {
            case STORE -> network.findStore(stock.getLocationId()) != null;
            case DISTRIBUTION_CENTRE -> network.findCentre(stock.getLocationId()) != null;
        };
    }

    private StockKey keyOf(Stock stock) {
        return new StockKey(
                stock.getProductCode(),
                stock.getLocationId(),
                stock.getLocationType()
        );
    }

    private Stock copy(Stock stock) {
        return new Stock(
                stock.getProductCode(),
                stock.getLocationId(),
                stock.getLocationType(),
                stock.getQuantity(),
                stock.getMinimumStock()
        );
    }

    private void loadRecords() {
        if (!Files.exists(saveFile)) {
            return;
        }

        Properties data = new Properties();

        try (Reader reader = Files.newBufferedReader(
                saveFile, StandardCharsets.UTF_8)) {

            data.load(reader);

            int count = Integer.parseInt(data.getProperty("record.count"));

            if (count < 0) {
                throw new IllegalArgumentException("Invalid record count");
            }

            for (int i = 0; i < count; i++) {
                String prefix = "record." + i + ".";

                String product = data.getProperty(prefix + "product");
                String location = data.getProperty(prefix + "location");

                Stock.LocationType type = Stock.LocationType.valueOf(
                        data.getProperty(prefix + "type"));

                int quantity = Integer.parseInt(
                        data.getProperty(prefix + "quantity"));

                int minimum = Integer.parseInt(
                        data.getProperty(prefix + "minimum"));

                Stock stock = new Stock(
                        product, location, type, quantity, minimum
                );

                StockKey key = keyOf(stock);

                if (records.putIfAbsent(key, stock) != null) {
                    throw new IllegalArgumentException("Duplicate saved stock record");
                }
            }

        } catch (IOException | IllegalArgumentException e) {
            throw new IllegalStateException(
                    "Could not load stock data: " + saveFile, e
            );
        }
    }

    private void saveRecords(Map<StockKey, Stock> updated) {
        Properties data = new Properties();
        List<Stock> ordered = new ArrayList<>(updated.values());

        ordered.sort(
                Comparator.comparing((Stock s) -> s.getLocationType().name())
                        .thenComparing(Stock::getLocationId)
                        .thenComparing(Stock::getProductCode)
        );

        data.setProperty("record.count", String.valueOf(ordered.size()));

        for (int i = 0; i < ordered.size(); i++) {
            Stock stock = ordered.get(i);
            String prefix = "record." + i + ".";

            data.setProperty(prefix + "product", stock.getProductCode());
            data.setProperty(prefix + "location", stock.getLocationId());
            data.setProperty(prefix + "type", stock.getLocationType().name());
            data.setProperty(prefix + "quantity",
                    String.valueOf(stock.getQuantity()));
            data.setProperty(prefix + "minimum",
                    String.valueOf(stock.getMinimumStock()));
        }

        Path temporary = null;

        try {
            Files.createDirectories(saveFile.getParent());

            temporary = Files.createTempFile(
                    saveFile.getParent(), "stock-", ".tmp"
            );

            try (Writer writer = Files.newBufferedWriter(
                    temporary, StandardCharsets.UTF_8)) {

                data.store(writer, "OptiStock stock levels");
            }

            try {
                Files.move(
                        temporary,
                        saveFile,
                        StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING
                );

            } catch (AtomicMoveNotSupportedException e) {
                Files.move(
                        temporary,
                        saveFile,
                        StandardCopyOption.REPLACE_EXISTING
                );
            }

        } catch (IOException e) {
            throw new IllegalStateException(
                    "Could not save stock data: " + saveFile, e
            );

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
