
package com.wahaj.optistock.analytics;

import com.wahaj.optistock.algorithm.SearchRankingAlgorithm;
import com.wahaj.optistock.algorithm.StockAllocationAlgorithm;
import com.wahaj.optistock.algorithm.StockAllocationAlgorithm.Plan;
import com.wahaj.optistock.algorithm.StockAllocationAlgorithm.Strategy;
import com.wahaj.optistock.model.Product;
import com.wahaj.optistock.model.ReplenishmentRequest;
import com.wahaj.optistock.model.Stock;
import com.wahaj.optistock.service.ReplenishmentService.RequestInfo;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

public class PerformanceTestingEngine {

    public record BenchmarkResult(String category, String algorithm,
                                  int inputSize, long medianNanoseconds,
                                  long minimumNanoseconds, long maximumNanoseconds,
                                  int trials, double coveragePercent,
                                  String details) {
    }

    public record BenchmarkReport(LocalDateTime generatedAt, long seed,
                                  List<BenchmarkResult> results) {
        public BenchmarkReport {
            results = List.copyOf(results);
        }
    }

    private record Timing(long median, long minimum, long maximum) {
    }

    private record AllocationData(List<RequestInfo> requests, List<Stock> stock) {
    }

    private record WarehouseKey(String productCode, String centreId) {
    }

    private static final long DEFAULT_SEED = 2511698L;
    private static final int TRIALS = 7;
    private static final int WARMUPS = 3;
    private static final int SEARCH_QUERIES = 300;

    private static final int[] SEARCH_SIZES = {100, 1000, 5000, 10000};
    private static final int[] SORT_SIZES = {100, 500, 1000, 2000};
    private static final int[] ALLOCATION_SIZES = {25, 100, 500, 1000};

    private final SearchRankingAlgorithm searchAlgorithm =
            new SearchRankingAlgorithm();

    private final StockAllocationAlgorithm allocationAlgorithm =
            new StockAllocationAlgorithm();

    private volatile long checksum;

    public BenchmarkReport runAll() {
        return runAll(DEFAULT_SEED);
    }

    public BenchmarkReport runAll(long seed) {
        List<BenchmarkResult> results = new ArrayList<>();

        results.addAll(benchmarkSearch(seed));
        results.addAll(benchmarkSorting(seed));
        results.addAll(benchmarkAllocation(seed));

        return new BenchmarkReport(LocalDateTime.now(), seed, results);
    }

    public List<BenchmarkResult> benchmarkSearch(long seed) {
        List<BenchmarkResult> results = new ArrayList<>();

        for (int size : SEARCH_SIZES) {
            List<Product> products = makeProducts(size, seed + size);
            List<Product> sorted = searchAlgorithm.sortProductsByCode(products);
            List<String> queries = makeQueries(size, seed ^ size);

            for (String method : List.of("Linear Search", "Binary Search")) {
                for (int i = 0; i < WARMUPS; i++) {
                    searchBatch(sorted, queries, method);
                }

                long[] elapsed = new long[TRIALS];

                for (int trial = 0; trial < TRIALS; trial++) {
                    long start = System.nanoTime();

                    long found = searchBatch(sorted, queries, method);

                    elapsed[trial] = System.nanoTime() - start;
                    checksum ^= found + elapsed[trial];
                }

                Timing t = analyse(elapsed, queries.size());

                results.add(new BenchmarkResult(
                        "Searching",
                        method,
                        size,
                        t.median(),
                        t.minimum(),
                        t.maximum(),
                        TRIALS,
                        Double.NaN,
                        "Nanoseconds per lookup; 300 mixed hit/miss queries; "
                        + "pre-sorting excluded"
                ));
            }
        }

        return List.copyOf(results);
    }

    public List<BenchmarkResult> benchmarkSorting(long seed) {
        List<BenchmarkResult> results = new ArrayList<>();

        for (int size : SORT_SIZES) {
            List<Product> products = makeProducts(size, seed + 31L * size);

            for (String method : List.of("Merge Sort", "Insertion Sort")) {
                for (int i = 0; i < WARMUPS; i++) {
                    sortUsing(products, method);
                }

                long[] elapsed = new long[TRIALS];

                for (int trial = 0; trial < TRIALS; trial++) {
                    long start = System.nanoTime();

                    List<Product> sorted = sortUsing(products, method);

                    elapsed[trial] = System.nanoTime() - start;

                    verifySorted(sorted, size);

                    checksum ^= sorted.get(size - 1)
                            .getProductCode().hashCode();
                }

                Timing t = analyse(elapsed, 1);

                results.add(new BenchmarkResult(
                        "Sorting",
                        method,
                        size,
                        t.median(),
                        t.minimum(),
                        t.maximum(),
                        TRIALS,
                        Double.NaN,
                        "Nanoseconds per full sort including list copy; random input"
                ));
            }
        }

        return List.copyOf(results);
    }

    public List<BenchmarkResult> benchmarkAllocation(long seed) {
        List<BenchmarkResult> results = new ArrayList<>();

        for (int size : ALLOCATION_SIZES) {
            AllocationData data = makeAllocationData(
                    size, seed + 101L * size);

            for (Strategy strategy : Strategy.values()) {
                for (int i = 0; i < WARMUPS; i++) {
                    allocationAlgorithm.calculate(
                            strategy, data.requests(), data.stock());
                }

                long[] elapsed = new long[TRIALS];
                Plan lastPlan = null;

                for (int trial = 0; trial < TRIALS; trial++) {
                    long start = System.nanoTime();

                    Plan plan = allocationAlgorithm.calculate(
                            strategy, data.requests(), data.stock());

                    elapsed[trial] = System.nanoTime() - start;

                    verifyAllocation(plan, data);

                    checksum ^= plan.allocatedUnits()
                            + plan.allocations().size();

                    lastPlan = plan;
                }

                Timing t = analyse(elapsed, 1);

                double coverage = lastPlan.requestedUnits() == 0
                        ? 0
                        : 100.0 * lastPlan.allocatedUnits()
                        / lastPlan.requestedUnits();

                results.add(new BenchmarkResult(
                        "Allocation",
                        strategyName(strategy),
                        size,
                        t.median(),
                        t.minimum(),
                        t.maximum(),
                        TRIALS,
                        coverage,
                        "Requests: " + size
                        + "; allocated: " + lastPlan.allocatedUnits()
                        + "; unmet: " + lastPlan.remainingDemand()
                        + "; full: " + lastPlan.fullyCovered()
                        + "; partial: " + lastPlan.partiallyCovered()
                        + "; unfilled: " + lastPlan.unfilled()
                ));
            }
        }

        return List.copyOf(results);
    }

    private List<Product> makeProducts(int size, long seed) {
        List<Product> products = new ArrayList<>(size);

        for (int i = 0; i < size; i++) {
            String code = String.format(Locale.ROOT, "P%06d", i);

            products.add(new Product(
                    code,
                    "Product " + i,
                    "Category " + (i % 12),
                    "Supplier " + (i % 25)
            ));
        }

        Collections.shuffle(products, new Random(seed));

        return products;
    }

    private List<String> makeQueries(int size, long seed) {
        Random random = new Random(seed);
        List<String> queries = new ArrayList<>(SEARCH_QUERIES);

        for (int i = 0; i < SEARCH_QUERIES; i++) {
            int index = (i % 2 == 0)
                    ? random.nextInt(size)
                    : size + random.nextInt(size);

            queries.add(String.format(Locale.ROOT, "P%06d", index));
        }

        return queries;
    }

    private long searchBatch(List<Product> sorted,
                             List<String> queries, String method) {

        long found = 0;

        for (String code : queries) {
            Product product = method.equals("Linear Search")
                    ? searchAlgorithm.linearFindByCode(sorted, code)
                    : searchAlgorithm.binaryFindByCode(sorted, code);

            if (product != null) {
                found++;
            }
        }

        if (found != queries.size() / 2) {
            throw new IllegalStateException(
                    "Search returned unexpected results");
        }

        return found;
    }

    private List<Product> sortUsing(List<Product> source, String method) {
        if (method.equals("Merge Sort")) {
            return searchAlgorithm.sortProductsByCode(source);
        }

        List<Product> sorted = new ArrayList<>(source);

        for (int i = 1; i < sorted.size(); i++) {
            Product current = sorted.get(i);
            int j = i - 1;

            while (j >= 0 && sorted.get(j).getProductCode()
                    .compareToIgnoreCase(current.getProductCode()) > 0) {

                sorted.set(j + 1, sorted.get(j));
                j--;
            }

            sorted.set(j + 1, current);
        }

        return sorted;
    }

    private void verifySorted(List<Product> items, int size) {
        if (items.size() != size) {
            throw new IllegalStateException(
                    "Sorting lost product records");
        }

        for (int i = 0; i < items.size(); i++) {
            String expected = String.format(
                    Locale.ROOT, "P%06d", i);

            if (!items.get(i).getProductCode().equals(expected)) {
                throw new IllegalStateException(
                        "Sorting produced an incorrect order");
            }
        }
    }

    private AllocationData makeAllocationData(int size, long seed) {
        Random random = new Random(seed);

        int productCount = Math.min(
                12, Math.max(1, size / 20));

        long[] demandByProduct = new long[productCount];
        List<RequestInfo> requests = new ArrayList<>(size);

        LocalDateTime start = LocalDateTime.now().withNano(0);

        for (int i = 0; i < size; i++) {
            int productIndex = i % productCount;

            int requested = 20 + random.nextInt(101);
            int current = random.nextInt(50);
            int expected = 15 + random.nextInt(131);
            int priority = 1 + random.nextInt(5);

            LocalDateTime deadline =
                    start.plusDays(1 + random.nextInt(15));

            String productCode = String.format(
                    Locale.ROOT, "P%03d", productIndex);

            requests.add(new RequestInfo(
                    String.format(Locale.ROOT, "REQ%06d", i),
                    String.format(Locale.ROOT, "S%05d", i),
                    productCode,
                    requested,
                    0,
                    current,
                    expected,
                    priority,
                    start.minusMinutes(i),
                    deadline,
                    ReplenishmentRequest.Status.PENDING
            ));

            demandByProduct[productIndex] += requested;
        }

        List<Stock> stock = new ArrayList<>(productCount * 3);

        for (int product = 0; product < productCount; product++) {
            long budget = demandByProduct[product] * 65 / 100;

            int first = (int) (budget / 3);
            int second = (int) (budget / 3);
            int third = (int) (budget - first - second);

            int[] quantities = {first, second, third};

            for (int centre = 0; centre < quantities.length; centre++) {
                stock.add(new Stock(
                        String.format(Locale.ROOT, "P%03d", product),
                        String.format(Locale.ROOT, "DC%02d", centre + 1),
                        Stock.LocationType.DISTRIBUTION_CENTRE,
                        quantities[centre],
                        0
                ));
            }
        }

        return new AllocationData(
                List.copyOf(requests),
                List.copyOf(stock)
        );
    }

    private void verifyAllocation(Plan plan, AllocationData data) {
        Map<String, Long> requested = new HashMap<>();
        Map<String, RequestInfo> requestDetails = new HashMap<>();
        Map<WarehouseKey, Long> available = new HashMap<>();
        Map<String, Long> allocationsByRequest = new HashMap<>();
        Map<WarehouseKey, Long> allocationsByWarehouse = new HashMap<>();

        long totalAllocated = 0;
        long totalDemand = 0;

        for (RequestInfo request : data.requests()) {
            requested.put(
                    request.requestId(),
                    (long) request.remaining());

            requestDetails.put(request.requestId(), request);
            totalDemand += request.remaining();
        }

        for (Stock stock : data.stock()) {
            available.put(
                    new WarehouseKey(
                            stock.getProductCode(),
                            stock.getLocationId()),
                    (long) stock.getQuantity()
            );
        }

        for (StockAllocationAlgorithm.Allocation allocation
                : plan.allocations()) {

            RequestInfo source = requestDetails.get(
                    allocation.requestId());

            if (allocation.quantity() <= 0
                    || source == null
                    || !source.storeId().equals(allocation.storeId())
                    || !source.productCode().equals(
                            allocation.productCode())) {

                throw new IllegalStateException(
                        "Invalid allocation details");
            }

            allocationsByRequest.merge(
                    allocation.requestId(),
                    (long) allocation.quantity(),
                    Long::sum
            );

            allocationsByWarehouse.merge(
                    new WarehouseKey(
                            allocation.productCode(),
                            allocation.centreId()),
                    (long) allocation.quantity(),
                    Long::sum
            );

            totalAllocated += allocation.quantity();
        }

        for (Map.Entry<String, Long> entry
                : allocationsByRequest.entrySet()) {

            if (entry.getValue()
                    > requested.getOrDefault(entry.getKey(), -1L)) {

                throw new IllegalStateException(
                        "Allocation exceeds a request");
            }
        }

        for (Map.Entry<WarehouseKey, Long> entry
                : allocationsByWarehouse.entrySet()) {

            if (entry.getValue()
                    > available.getOrDefault(entry.getKey(), -1L)) {

                throw new IllegalStateException(
                        "Allocation exceeds warehouse stock");
            }
        }

        if (plan.requestedUnits() != totalDemand
                || plan.allocatedUnits() != totalAllocated
                || plan.remainingDemand()
                        != totalDemand - totalAllocated
                || plan.fullyCovered() + plan.partiallyCovered()
                        + plan.unfilled() != data.requests().size()) {

            throw new IllegalStateException(
                    "Allocation totals are inconsistent");
        }
    }

    private Timing analyse(long[] elapsed, int operations) {
        long[] sorted = elapsed.clone();

        Arrays.sort(sorted);

        return new Timing(
                sorted[sorted.length / 2] / operations,
                sorted[0] / operations,
                sorted[sorted.length - 1] / operations
        );
    }

    private String strategyName(Strategy strategy) {
        return switch (strategy) {
            case PRIORITY_FIRST -> "Priority First";
            case BALANCED -> "Balanced Allocation";
            case DEMAND_AWARE -> "Demand Aware";
        };
    }
}
