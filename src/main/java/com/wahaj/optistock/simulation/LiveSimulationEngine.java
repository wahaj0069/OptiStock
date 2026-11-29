
package com.wahaj.optistock.simulation;

import com.wahaj.optistock.model.Stock;
import com.wahaj.optistock.service.DemandAnalyticsService;
import com.wahaj.optistock.service.InventoryService;
import com.wahaj.optistock.service.NetworkService;
import com.wahaj.optistock.service.StockService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public class LiveSimulationEngine {

    public enum Scenario {
        NORMAL,
        DEMAND_SPIKE,
        SUPPLY_DISRUPTION
    }

    public record Settings(int days, int dailyDemand, long seed, Scenario scenario) {
        public Settings {
            if (days < 1 || days > 60 || dailyDemand < 1 || dailyDemand > 1000
                    || scenario == null) {
                throw new IllegalArgumentException(
                        "Days must be 1–60, daily demand 1–1000, and a scenario must be selected");
            }
        }
    }

    public record DayResult(int day, LocalDate date, long requested,
                            long sold, long missed, long transferred,
                            int lowStockRecords) {
    }

    public record StockLevel(String locationId, String productCode,
                             Stock.LocationType type, int quantity, int minimum) {
    }

    public record DemandObservation(String storeId, String productCode,
                                    LocalDate date, int units) {
    }

    public record Event(int day, String message) {
    }

    public record Summary(int daysCompleted, int totalDays, long requested,
                          long sold, long missed, long transferred,
                          int lowStockRecords, int storeStockRecords,
                          int warehouseStockRecords, boolean complete) {
    }

    private record StockKey(String locationId, String productCode,
                            Stock.LocationType type) {
    }

    private static class VirtualStock {
        private int quantity;
        private final int minimum;

        VirtualStock(int quantity, int minimum) {
            this.quantity = quantity;
            this.minimum = minimum;
        }
    }

    private final InventoryService inventory;
    private final NetworkService network;
    private final StockService stockService;
    private final Map<StockKey, VirtualStock> virtualStocks = new HashMap<>();
    private final List<StockKey> storeKeys = new ArrayList<>();
    private final List<StockKey> warehouseKeys = new ArrayList<>();
    private final List<DayResult> dailyResults = new ArrayList<>();
    private final List<DemandObservation> demandHistory = new ArrayList<>();
    private final List<Event> events = new ArrayList<>();

    private Settings settings;
    private Random random;
    private LocalDate firstDate;
    private int completedDays;
    private long requestedTotal;
    private long soldTotal;
    private long missedTotal;
    private long transferredTotal;
    private boolean historySaved;

    public LiveSimulationEngine(InventoryService inventory,
                                NetworkService network, StockService stockService) {
        if (inventory == null || network == null || stockService == null) {
            throw new IllegalArgumentException("Inventory, network and stock services are required");
        }
        this.inventory = inventory;
        this.network = network;
        this.stockService = stockService;
    }

    public synchronized void start(Settings newSettings) {
        if (newSettings == null) {
            throw new IllegalArgumentException("Simulation settings are required");
        }

        Map<StockKey, VirtualStock> initial = new HashMap<>();
        List<StockKey> stores = new ArrayList<>();
        List<StockKey> centres = new ArrayList<>();

        for (Stock stock : stockService.getAllRecords()) {
            if (inventory.findProduct(stock.getProductCode()) == null) {
                continue;
            }

            boolean active = stock.getLocationType() == Stock.LocationType.STORE
                    ? network.findStore(stock.getLocationId()) != null
                    : network.findCentre(stock.getLocationId()) != null;

            if (!active) {
                continue;
            }

            StockKey key = new StockKey(stock.getLocationId(), stock.getProductCode(),
                    stock.getLocationType());
            initial.put(key, new VirtualStock(stock.getQuantity(), stock.getMinimumStock()));

            if (key.type() == Stock.LocationType.STORE) {
                stores.add(key);
            } else {
                centres.add(key);
            }
        }

        if (stores.isEmpty()) {
            throw new IllegalStateException(
                    "Create at least one retail-store stock record before starting a simulation");
        }

        Comparator<StockKey> order = Comparator.comparing(StockKey::productCode)
                .thenComparing(StockKey::locationId);
        stores.sort(order);
        centres.sort(order);

        virtualStocks.clear();
        virtualStocks.putAll(initial);
        storeKeys.clear();
        storeKeys.addAll(stores);
        warehouseKeys.clear();
        warehouseKeys.addAll(centres);
        dailyResults.clear();
        demandHistory.clear();
        events.clear();

        settings = newSettings;
        random = new Random(newSettings.seed());
        firstDate = LocalDate.now().minusDays(newSettings.days() - 1L);
        completedDays = 0;
        requestedTotal = 0;
        soldTotal = 0;
        missedTotal = 0;
        transferredTotal = 0;
        historySaved = false;
        addEvent(0, "Simulation started: " + newSettings.scenario()
                + ", " + stores.size() + " store-product records and "
                + centres.size() + " warehouse-product records");
    }

    public synchronized DayResult advanceDay() {
        requireStarted();
        if (isComplete()) {
            throw new IllegalStateException("Simulation is complete. Start a new run to continue");
        }

        int day = completedDays + 1;
        LocalDate date = firstDate.plusDays(completedDays);
        long requested = 0;
        long sold = 0;
        long missed = 0;
        long transferred = 0;

        for (StockKey key : storeKeys) {
            VirtualStock stock = virtualStocks.get(key);
            int demand = generateDemand();
            int purchased = Math.min(demand, stock.quantity);
            int shortage = demand - purchased;
            stock.quantity -= purchased;
            requested += demand;
            sold += purchased;
            missed += shortage;
            demandHistory.add(new DemandObservation(
                    key.locationId(), key.productCode(), date, demand));

            if (shortage > 0) {
                addEvent(day, key.locationId() + " could not fulfil " + shortage
                        + " units of " + key.productCode());
            }
        }

        if (supplyAvailable(day)) {
            List<StockKey> urgent = new ArrayList<>(storeKeys);
            urgent.sort(Comparator
                    .comparingInt((StockKey key) -> shortageToTarget(key)).reversed()
                    .thenComparing(StockKey::productCode)
                    .thenComparing(StockKey::locationId));

            for (StockKey storeKey : urgent) {
                int needed = shortageToTarget(storeKey);
                if (needed == 0) {
                    continue;
                }

                List<StockKey> sources = new ArrayList<>();
                for (StockKey warehouseKey : warehouseKeys) {
                    if (warehouseKey.productCode().equals(storeKey.productCode())
                            && virtualStocks.get(warehouseKey).quantity > 0) {
                        sources.add(warehouseKey);
                    }
                }
                sources.sort(Comparator
                        .comparingInt((StockKey key) -> virtualStocks.get(key).quantity)
                        .reversed()
                        .thenComparing(StockKey::locationId));

                for (StockKey centreKey : sources) {
                    if (needed == 0) {
                        break;
                    }
                    VirtualStock centre = virtualStocks.get(centreKey);
                    int amount = Math.min(needed, centre.quantity);
                    centre.quantity -= amount;
                    virtualStocks.get(storeKey).quantity += amount;
                    transferred += amount;
                    needed -= amount;
                    addEvent(day, "Moved " + amount + " " + storeKey.productCode()
                            + " from " + centreKey.locationId() + " to "
                            + storeKey.locationId());
                }
            }
        } else {
            addEvent(day, "Warehouse transfers delayed by supply disruption");
        }

        completedDays++;
        requestedTotal += requested;
        soldTotal += sold;
        missedTotal += missed;
        transferredTotal += transferred;

        DayResult result = new DayResult(day, date, requested, sold, missed,
                transferred, countLowStock());
        dailyResults.add(result);
        return result;
    }

    public synchronized List<DayResult> runRemaining() {
        requireStarted();
        List<DayResult> results = new ArrayList<>();
        while (!isComplete()) {
            results.add(advanceDay());
        }
        return List.copyOf(results);
    }

    public synchronized Summary getSummary() {
        requireStarted();
        return new Summary(completedDays, settings.days(), requestedTotal,
                soldTotal, missedTotal, transferredTotal, countLowStock(),
                storeKeys.size(), warehouseKeys.size(), isComplete());
    }

    public synchronized List<DayResult> getDailyResults() {
        return List.copyOf(dailyResults);
    }

    public synchronized List<DemandObservation> getDemandHistory() {
        return List.copyOf(demandHistory);
    }

    public synchronized List<Event> getEvents() {
        return List.copyOf(events);
    }

    public synchronized List<StockLevel> getStockLevels() {
        requireStarted();
        List<StockLevel> result = new ArrayList<>();
        List<StockKey> keys = new ArrayList<>(virtualStocks.keySet());
        keys.sort(Comparator.comparing((StockKey key) -> key.type().name())
                .thenComparing(StockKey::locationId)
                .thenComparing(StockKey::productCode));

        for (StockKey key : keys) {
            VirtualStock stock = virtualStocks.get(key);
            result.add(new StockLevel(key.locationId(), key.productCode(),
                    key.type(), stock.quantity, stock.minimum));
        }
        return List.copyOf(result);
    }

    public synchronized int saveSimulatedDemand(DemandAnalyticsService analytics) {
        requireStarted();
        if (analytics == null) {
            throw new IllegalArgumentException("Demand analytics service is required");
        }
        if (!isComplete()) {
            throw new IllegalStateException("Finish the simulation before saving demand history");
        }
        if (historySaved) {
            throw new IllegalStateException("This run's demand history has already been saved");
        }

        Set<String> existing = new HashSet<>();
        for (DemandAnalyticsService.DemandEntry entry
                : analytics.getHistory(DemandAnalyticsService.Source.SIMULATED)) {
            existing.add(historyKey(entry.storeId(), entry.productCode(), entry.date()));
        }
        for (DemandObservation entry : demandHistory) {
            if (existing.contains(historyKey(entry.storeId(), entry.productCode(), entry.date()))) {
                throw new IllegalStateException(
                        "Simulated history already exists for these dates and locations. "
                        + "Clear simulated history in Demand Analytics before saving a new run");
            }
        }

        int saved = 0;
        try {
            for (DemandObservation entry : demandHistory) {
                analytics.recordDemand(entry.storeId(), entry.productCode(),
                        entry.date(), entry.units(), DemandAnalyticsService.Source.SIMULATED);
                saved++;
            }
        } catch (RuntimeException e) {
            throw new IllegalStateException(
                    "Saved " + saved + " observations before an error. "
                    + "Clear simulated history before retrying this run", e);
        }
        historySaved = true;
        return saved;
    }

    public synchronized boolean isStarted() {
        return settings != null;
    }

    public synchronized boolean isComplete() {
        return settings != null && completedDays >= settings.days();
    }

    private int generateDemand() {
        int variation = 50 + random.nextInt(101);
        int demand = Math.max(1, settings.dailyDemand() * variation / 100);
        if (settings.scenario() == Scenario.DEMAND_SPIKE
                && completedDays >= settings.days() / 3
                && completedDays < (settings.days() * 2) / 3) {
            demand *= 3;
        }
        return demand;
    }

    private boolean supplyAvailable(int day) {
        return settings.scenario() != Scenario.SUPPLY_DISRUPTION || day % 3 == 0;
    }

    private int shortageToTarget(StockKey key) {
        VirtualStock record = virtualStocks.get(key);
        if (record.quantity > record.minimum) {
            return 0;
        }
        long target = (long) record.minimum + 2L * settings.dailyDemand();
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0, target - record.quantity));
    }

    private int countLowStock() {
        int count = 0;
        for (StockKey key : storeKeys) {
            VirtualStock stock = virtualStocks.get(key);
            if (stock.quantity < stock.minimum) {
                count++;
            }
        }
        return count;
    }

    private String historyKey(String storeId, String productCode, LocalDate date) {
        return storeId + "|" + productCode + "|" + date;
    }

    private void addEvent(int day, String message) {
        events.add(new Event(day, message));
        if (events.size() > 500) {
            events.remove(0);
        }
    }

    private void requireStarted() {
        if (!isStarted()) {
            throw new IllegalStateException("Start a simulation before requesting results");
        }
    }
}
