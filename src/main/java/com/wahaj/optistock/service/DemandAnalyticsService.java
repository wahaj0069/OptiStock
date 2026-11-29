
package com.wahaj.optistock.service;

import com.wahaj.optistock.util.SessionData;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;

public class DemandAnalyticsService {

    public enum Source {
        MANUAL,
        SIMULATED
    }

    public record DemandEntry(String storeId, String productCode,
                              LocalDate date, int units, Source source) {
    }

    public record DemandForecast(String storeId, String productCode,
                                 int observedDays, long observedUnits,
                                 double dailyAverage, double weightedDailyAverage,
                                 long predictedUnits, String trend) {
    }

    private record DemandKey(String storeId, String productCode,
                             LocalDate date, Source source) {
    }

    private record LocationProduct(String storeId, String productCode) {
    }

    private final InventoryService inventory;
    private final NetworkService network;
    private final Map<DemandKey, Integer> observations = new HashMap<>();
    private final Path saveFile = SessionData.file("demand-history.properties");

    public DemandAnalyticsService(InventoryService inventory, NetworkService network) {
        if (inventory == null || network == null) {
            throw new IllegalArgumentException("Inventory and network services are required");
        }
        this.inventory = inventory;
        this.network = network;
        loadHistory();
    }

    public synchronized void recordDemand(String storeId, String productCode,
                                          LocalDate date, int units) {
        recordDemand(storeId, productCode, date, units, Source.MANUAL);
    }

    public synchronized void recordDemand(String storeId, String productCode,
                                          LocalDate date, int units, Source source) {
        if (storeId == null || productCode == null || date == null || source == null
                || storeId.isBlank() || productCode.isBlank() || units <= 0) {
            throw new IllegalArgumentException("Enter a store, product, date and positive demand quantity");
        }
        if (date.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Historical observations cannot have a future date");
        }

        String store = storeId.trim().toUpperCase(Locale.ROOT);
        String product = productCode.trim().toUpperCase(Locale.ROOT);

        if (network.findStore(store) == null) {
            throw new IllegalArgumentException("Unknown store: " + store);
        }
        if (inventory.findProduct(product) == null) {
            throw new IllegalArgumentException("Unknown product: " + product);
        }

        DemandKey key = new DemandKey(store, product, date, source);
        int existing = observations.getOrDefault(key, 0);
        if ((long) existing + units > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Demand quantity exceeds the supported range");
        }

        Map<DemandKey, Integer> updated = new HashMap<>(observations);
        updated.put(key, existing + units);
        saveHistory(updated);
        observations.put(key, existing + units);
    }

    public synchronized List<DemandEntry> getHistory(Source source) {
        requireSource(source);
        List<DemandEntry> result = new ArrayList<>();

        for (Map.Entry<DemandKey, Integer> item : observations.entrySet()) {
            DemandKey key = item.getKey();

            if (key.source() == source) {
                result.add(new DemandEntry(key.storeId(), key.productCode(),
                        key.date(), item.getValue(), source));
            }
        }

        result.sort(Comparator.comparing(DemandEntry::date).reversed()
                .thenComparing(DemandEntry::storeId)
                .thenComparing(DemandEntry::productCode));

        return result;
    }

    public synchronized int getObservationCount(Source source) {
        requireSource(source);
        int count = 0;

        for (DemandKey key : observations.keySet()) {
            if (key.source() == source) {
                count++;
            }
        }

        return count;
    }

    public synchronized long getRecentDemand(Source source, int days) {
        requireSource(source);
        requirePeriod(days);

        LocalDate start = LocalDate.now().minusDays(days - 1L);
        long sum = 0;

        for (Map.Entry<DemandKey, Integer> item : observations.entrySet()) {
            if (item.getKey().source() == source
                    && !item.getKey().date().isBefore(start)) {
                sum += item.getValue();
            }
        }

        return sum;
    }

    public synchronized List<DemandForecast> getForecasts(
            Source source, int lookbackDays, int forecastDays) {
        requireSource(source);
        requirePeriod(lookbackDays);
        requirePeriod(forecastDays);

        LocalDate start = LocalDate.now().minusDays(lookbackDays - 1L);
        Map<LocationProduct, TreeMap<LocalDate, Integer>> series = new HashMap<>();

        for (Map.Entry<DemandKey, Integer> item : observations.entrySet()) {
            DemandKey key = item.getKey();

            if (key.source() != source || key.date().isBefore(start)) {
                continue;
            }

            LocationProduct pair = new LocationProduct(
                    key.storeId(), key.productCode());

            series.computeIfAbsent(pair, unused -> new TreeMap<>())
                    .put(key.date(), item.getValue());
        }

        List<DemandForecast> results = new ArrayList<>();

        for (Map.Entry<LocationProduct, TreeMap<LocalDate, Integer>> item
                : series.entrySet()) {

            List<Integer> values = new ArrayList<>(item.getValue().values());
            int n = values.size();
            long total = 0;

            for (int value : values) {
                total += value;
            }

            double average = total / (double) n;
            int recentCount = Math.min(7, n);
            double weightedSum = 0;
            int weightTotal = 0;

            for (int i = 0; i < recentCount; i++) {
                int weight = i + 1;
                weightedSum += (double) values.get(n - recentCount + i) * weight;
                weightTotal += weight;
            }

            double weightedAverage = weightedSum / weightTotal;
            String trend = calculateTrend(values);
            long predicted = Math.round(weightedAverage * forecastDays);

            LocationProduct pair = item.getKey();

            results.add(new DemandForecast(
                    pair.storeId(),
                    pair.productCode(),
                    n,
                    total,
                    average,
                    weightedAverage,
                    predicted,
                    trend
            ));
        }

        results.sort(
                Comparator.comparingLong(DemandForecast::predictedUnits)
                        .reversed()
                        .thenComparing(DemandForecast::storeId)
                        .thenComparing(DemandForecast::productCode)
        );

        return results;
    }

    public synchronized void clearSimulatedHistory() {
        Map<DemandKey, Integer> updated = new HashMap<>(observations);
        updated.keySet().removeIf(key -> key.source() == Source.SIMULATED);

        saveHistory(updated);
        observations.clear();
        observations.putAll(updated);
    }

    private String calculateTrend(List<Integer> values) {
        if (values.size() < 4) {
            return "Insufficient history";
        }

        int half = values.size() / 2;
        double earlier = 0;
        double later = 0;

        for (int i = 0; i < half; i++) {
            earlier += values.get(i);
        }

        for (int i = half; i < values.size(); i++) {
            later += values.get(i);
        }

        earlier /= half;
        later /= values.size() - half;

        if (earlier == 0) {
            return later > 0 ? "Increasing" : "Stable";
        }

        double change = (later - earlier) / earlier;

        if (change > 0.10) {
            return "Increasing";
        }

        if (change < -0.10) {
            return "Decreasing";
        }

        return "Stable";
    }

    private void requireSource(Source source) {
        if (source == null) {
            throw new IllegalArgumentException("Select a demand data source");
        }
    }

    private void requirePeriod(int days) {
        if (days < 1 || days > 365) {
            throw new IllegalArgumentException("Enter a period from 1 to 365 days");
        }
    }

    private void loadHistory() {
        if (!Files.exists(saveFile)) {
            return;
        }

        Properties data = new Properties();
        Map<DemandKey, Integer> loaded = new HashMap<>();

        try (Reader reader = Files.newBufferedReader(
                saveFile, StandardCharsets.UTF_8)) {

            data.load(reader);

            int count = Integer.parseInt(
                    data.getProperty("demand.count"));

            if (count < 0 || count > 1000000) {
                throw new IllegalArgumentException(
                        "Invalid saved observation count");
            }

            for (int i = 0; i < count; i++) {
                String prefix = "demand." + i + ".";

                DemandKey key = new DemandKey(
                        data.getProperty(prefix + "store"),
                        data.getProperty(prefix + "product"),
                        LocalDate.parse(data.getProperty(prefix + "date")),
                        Source.valueOf(data.getProperty(prefix + "source"))
                );

                int units = Integer.parseInt(
                        data.getProperty(prefix + "units"));

                if (key.storeId() == null || key.storeId().isBlank()
                        || key.productCode() == null || key.productCode().isBlank()
                        || units <= 0
                        || loaded.putIfAbsent(key, units) != null) {

                    throw new IllegalArgumentException(
                            "Invalid saved demand record");
                }
            }

        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException(
                    "Could not load demand history: " + saveFile, e);
        }

        observations.putAll(loaded);
    }

    private void saveHistory(Map<DemandKey, Integer> updated) {
        Properties data = new Properties();

        List<Map.Entry<DemandKey, Integer>> ordered =
                new ArrayList<>(updated.entrySet());

        ordered.sort(
                Comparator.comparing(
                        (Map.Entry<DemandKey, Integer> e)
                                -> e.getKey().source().name())
                        .thenComparing(e -> e.getKey().storeId())
                        .thenComparing(e -> e.getKey().productCode())
                        .thenComparing(e -> e.getKey().date())
        );

        data.setProperty("demand.count", String.valueOf(ordered.size()));

        for (int i = 0; i < ordered.size(); i++) {
            DemandKey key = ordered.get(i).getKey();
            String prefix = "demand." + i + ".";

            data.setProperty(prefix + "store", key.storeId());
            data.setProperty(prefix + "product", key.productCode());
            data.setProperty(prefix + "date", key.date().toString());
            data.setProperty(prefix + "source", key.source().name());
            data.setProperty(prefix + "units",
                    String.valueOf(ordered.get(i).getValue()));
        }

        Path temporary = null;

        try {
            Files.createDirectories(saveFile.getParent());

            temporary = Files.createTempFile(
                    saveFile.getParent(), "demand-", ".tmp");

            try (Writer writer = Files.newBufferedWriter(
                    temporary, StandardCharsets.UTF_8)) {

                data.store(writer, "OptiStock daily demand observations");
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
                    "Could not save demand history: " + saveFile, e);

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
