
package com.wahaj.optistock.algorithm;

import com.wahaj.optistock.model.ReplenishmentRequest;
import com.wahaj.optistock.model.Stock;
import com.wahaj.optistock.service.ReplenishmentService.RequestInfo;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public class StockAllocationAlgorithm {

    public enum Strategy {
        PRIORITY_FIRST,
        BALANCED,
        DEMAND_AWARE
    }

    public record Allocation(String requestId, String storeId,
                             String productCode, String centreId, int quantity) {
    }

    public record Plan(Strategy strategy, List<Allocation> allocations,
                       long requestedUnits, long allocatedUnits,
                       long remainingDemand, long unusedWarehouseStock,
                       int fullyCovered, int partiallyCovered, int unfilled) {

        public Plan {
            allocations = List.copyOf(allocations);
        }
    }

    private static final Comparator<RequestInfo> PRIORITY_ORDER =
            Comparator.comparingInt(RequestInfo::priority).reversed()
                    .thenComparing(RequestInfo::deadline)
                    .thenComparing(RequestInfo::createdAt)
                    .thenComparing(RequestInfo::requestId);

    public Plan calculate(Strategy strategy, List<RequestInfo> requests,
                          List<Stock> stockRecords) {

        if (strategy == null || requests == null || stockRecords == null) {
            throw new IllegalArgumentException("Allocation inputs are required");
        }

        Map<String, List<RequestInfo>> byProduct = new TreeMap<>();
        Set<String> requestIds = new HashSet<>();
        long requestedUnits = 0;

        for (RequestInfo request : requests) {
            if (request == null) {
                throw new IllegalArgumentException("Request cannot be null");
            }

            if (request.status() != ReplenishmentRequest.Status.PENDING
                    && request.status() != ReplenishmentRequest.Status.PARTIALLY_FULFILLED) {
                continue;
            }

            if (request.remaining() <= 0) {
                continue;
            }

            if (!requestIds.add(request.requestId())) {
                throw new IllegalArgumentException(
                        "Duplicate request ID: " + request.requestId());
            }

            byProduct.computeIfAbsent(
                    request.productCode(), key -> new ArrayList<>()
            ).add(request);

            requestedUnits += request.remaining();
        }

        Map<String, List<WarehouseStock>> warehouses = new HashMap<>();
        long availableUnits = 0;

        for (Stock stock : stockRecords) {
            if (stock == null) {
                throw new IllegalArgumentException("Stock record cannot be null");
            }

            if (stock.getLocationType() != Stock.LocationType.DISTRIBUTION_CENTRE
                    || stock.getQuantity() == 0) {
                continue;
            }

            warehouses.computeIfAbsent(
                    stock.getProductCode(), key -> new ArrayList<>()
            ).add(new WarehouseStock(
                    stock.getLocationId(), stock.getQuantity()));

            availableUnits += stock.getQuantity();
        }

        List<Allocation> allocations = new ArrayList<>();
        Map<String, Integer> assigned = new HashMap<>();

        for (Map.Entry<String, List<RequestInfo>> entry : byProduct.entrySet()) {
            List<RequestInfo> candidates = entry.getValue();

            List<WarehouseStock> sources =
                    warehouses.getOrDefault(entry.getKey(), List.of());

            if (sources.isEmpty()) {
                continue;
            }

            sources.sort(
                    Comparator.comparingInt(
                            (WarehouseStock s) -> s.available)
                            .reversed()
                            .thenComparing(s -> s.centreId)
            );

            if (strategy == Strategy.BALANCED) {
                Map<String, Integer> targets =
                        balancedTargets(candidates, totalAvailable(sources));

                candidates.sort(PRIORITY_ORDER);

                for (RequestInfo request : candidates) {
                    int allocated = distribute(
                            request,
                            targets.get(request.requestId()),
                            sources,
                            allocations
                    );

                    assigned.put(request.requestId(), allocated);
                }

            } else {
                if (strategy == Strategy.DEMAND_AWARE) {
                    candidates.sort(
                            Comparator.comparingDouble(
                                    (RequestInfo r) -> demandScore(r))
                                    .reversed()
                                    .thenComparing(PRIORITY_ORDER)
                    );

                } else {
                    candidates.sort(PRIORITY_ORDER);
                }

                for (RequestInfo request : candidates) {
                    int allocated = distribute(
                            request,
                            request.remaining(),
                            sources,
                            allocations
                    );

                    assigned.put(request.requestId(), allocated);
                }
            }
        }

        long allocatedUnits = 0;
        int full = 0;
        int partial = 0;
        int unfilled = 0;

        for (List<RequestInfo> group : byProduct.values()) {
            for (RequestInfo request : group) {
                int units = assigned.getOrDefault(
                        request.requestId(), 0);

                allocatedUnits += units;

                if (units == request.remaining()) {
                    full++;

                } else if (units > 0) {
                    partial++;

                } else {
                    unfilled++;
                }
            }
        }

        return new Plan(
                strategy,
                allocations,
                requestedUnits,
                allocatedUnits,
                requestedUnits - allocatedUnits,
                availableUnits - allocatedUnits,
                full,
                partial,
                unfilled
        );
    }

    private Map<String, Integer> balancedTargets(
            List<RequestInfo> requests, long available) {

        List<RequestInfo> sorted = new ArrayList<>(requests);

        sorted.sort(
                Comparator.comparingInt(RequestInfo::remaining)
                        .thenComparing(RequestInfo::requestId)
        );

        long requested = 0;

        for (RequestInfo request : sorted) {
            requested += request.remaining();
        }

        long budget = Math.min(available, requested);
        long level = 0;
        int active = sorted.size();

        for (RequestInfo request : sorted) {
            if (active == 0) {
                break;
            }

            long cost =
                    ((long) request.remaining() - level) * active;

            if (cost > budget) {
                level += budget / active;
                budget %= active;
                break;
            }

            level = request.remaining();
            budget -= cost;
            active--;
        }

        Map<String, Integer> targets = new HashMap<>();

        for (RequestInfo request : sorted) {
            targets.put(
                    request.requestId(),
                    (int) Math.min(level, request.remaining())
            );
        }

        sorted.sort(PRIORITY_ORDER);

        for (RequestInfo request : sorted) {
            if (budget == 0) {
                break;
            }

            int current = targets.get(request.requestId());

            if (current < request.remaining()) {
                targets.put(request.requestId(), current + 1);
                budget--;
            }
        }

        return targets;
    }

    private double demandScore(RequestInfo request) {
        double pressure = (request.expectedDemand() + 1.0)
                / (request.currentStock() + 1.0);

        long days = ChronoUnit.DAYS.between(
                LocalDate.now(),
                request.deadline().toLocalDate()
        );

        double urgency = days <= 1 ? 8 : days <= 3 ? 4 : 0;

        return request.priority() * 5.0
                + Math.min(20.0, pressure * 2)
                + urgency;
    }

    private long totalAvailable(List<WarehouseStock> sources) {
        long total = 0;

        for (WarehouseStock source : sources) {
            total += source.available;
        }

        return total;
    }

    private int distribute(RequestInfo request, int target,
                           List<WarehouseStock> sources,
                           List<Allocation> allocations) {

        int left = target;

        for (WarehouseStock source : sources) {
            if (left == 0) {
                break;
            }

            int quantity = Math.min(left, source.available);

            if (quantity == 0) {
                continue;
            }

            allocations.add(new Allocation(
                    request.requestId(),
                    request.storeId(),
                    request.productCode(),
                    source.centreId,
                    quantity
            ));

            source.available -= quantity;
            left -= quantity;
        }

        return target - left;
    }

    private static class WarehouseStock {

        private final String centreId;
        private int available;

        WarehouseStock(String centreId, int available) {
            this.centreId = centreId;
            this.available = available;
        }
    }
}
