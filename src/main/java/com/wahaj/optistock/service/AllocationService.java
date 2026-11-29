
package com.wahaj.optistock.service;

import com.wahaj.optistock.util.SessionData;
import com.wahaj.optistock.algorithm.StockAllocationAlgorithm;
import com.wahaj.optistock.algorithm.StockAllocationAlgorithm.Allocation;
import com.wahaj.optistock.algorithm.StockAllocationAlgorithm.Plan;
import com.wahaj.optistock.algorithm.StockAllocationAlgorithm.Strategy;
import com.wahaj.optistock.model.ReplenishmentRequest;
import com.wahaj.optistock.model.Stock;
import com.wahaj.optistock.service.ReplenishmentService.RequestInfo;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

public class AllocationService {

    private final InventoryService inventory;
    private final NetworkService network;
    private final StockService stockService;
    private final ReplenishmentService requests;

    private final StockAllocationAlgorithm algorithm =
            new StockAllocationAlgorithm();

    private final Path pendingFile = SessionData.file("allocation-pending.properties");

    private record WarehouseKey(String productCode, String centreId) {
    }

    private record StoreKey(String productCode, String storeId) {
    }

    private record PendingTransfer(
            String requestId,
            String storeId,
            String productCode,
            String centreId,
            int quantity,
            int warehouseBefore,
            int storeBefore,
            int allocatedBefore) {
    }

    public AllocationService(InventoryService inventory,
                             NetworkService network,
                             StockService stockService,
                             ReplenishmentService requests) {

        if (inventory == null || network == null
                || stockService == null || requests == null) {
            throw new IllegalArgumentException(
                    "All allocation services are required");
        }

        this.inventory = inventory;
        this.network = network;
        this.stockService = stockService;
        this.requests = requests;

        recoverPending();
    }

    public synchronized Plan preview(Strategy strategy) {
        recoverPending();

        return algorithm.calculate(
                strategy,
                requests.getOpenRequestsByPriority(),
                stockService.getAllRecords()
        );
    }

    public synchronized Plan apply(Strategy strategy) {
        recoverPending();

        Plan plan = preview(strategy);
        validatePlan(plan);

        for (Allocation allocation : plan.allocations()) {
            PendingTransfer transfer = prepareTransfer(allocation);

            savePending(transfer);
            finishTransfer(transfer);
            clearPending();
        }

        return plan;
    }

    private void validatePlan(Plan plan) {
        Map<String, Long> requestTotals = new HashMap<>();
        Map<WarehouseKey, Long> warehouseTotals = new HashMap<>();
        Map<StoreKey, Long> storeTotals = new HashMap<>();

        for (Allocation allocation : plan.allocations()) {
            if (allocation.quantity() <= 0) {
                throw new IllegalStateException(
                        "Invalid allocation quantity");
            }

            RequestInfo request =
                    requests.findRequest(allocation.requestId());

            if (request == null
                    || !isOpen(request)
                    || !request.storeId().equals(allocation.storeId())
                    || !request.productCode().equals(
                            allocation.productCode())) {
                throw new IllegalStateException(
                        "Invalid request: " + allocation.requestId());
            }

            if (inventory.findProduct(
                    allocation.productCode()) == null) {
                throw new IllegalStateException(
                        "Unknown product: " + allocation.productCode());
            }

            if (network.findStore(allocation.storeId()) == null) {
                throw new IllegalStateException(
                        "Unknown store: " + allocation.storeId());
            }

            if (network.findCentre(allocation.centreId()) == null) {
                throw new IllegalStateException(
                        "Unknown distribution centre: "
                        + allocation.centreId());
            }

            Stock stock = stockService.findStock(
                    allocation.productCode(),
                    allocation.centreId(),
                    Stock.LocationType.DISTRIBUTION_CENTRE
            );

            if (stock == null) {
                throw new IllegalStateException(
                        "Warehouse stock record not found");
            }

            requestTotals.merge(
                    allocation.requestId(),
                    (long) allocation.quantity(),
                    Long::sum
            );

            WarehouseKey key = new WarehouseKey(
                    allocation.productCode(),
                    allocation.centreId()
            );

            storeTotals.merge(new StoreKey(allocation.productCode(), allocation.storeId()),
                    (long) allocation.quantity(), Long::sum);

            warehouseTotals.merge(
                    key,
                    (long) allocation.quantity(),
                    Long::sum
            );
        }

        for (Map.Entry<String, Long> entry
                : requestTotals.entrySet()) {

            RequestInfo request =
                    requests.findRequest(entry.getKey());

            if (request == null
                    || entry.getValue() > request.remaining()) {
                throw new IllegalStateException(
                        "Allocation exceeds outstanding request quantity");
            }
        }

        for (Map.Entry<StoreKey, Long> entry : storeTotals.entrySet()) {
            StoreKey key = entry.getKey();
            Stock destination = stockService.findStock(key.productCode(), key.storeId(), Stock.LocationType.STORE);
            long current = destination == null ? 0 : destination.getQuantity();
            if (current + entry.getValue() > Integer.MAX_VALUE) {
                throw new IllegalStateException("Destination stock exceeds the supported quantity");
            }
        }

        for (Map.Entry<WarehouseKey, Long> entry
                : warehouseTotals.entrySet()) {

            WarehouseKey key = entry.getKey();

            Stock stock = stockService.findStock(
                    key.productCode(),
                    key.centreId(),
                    Stock.LocationType.DISTRIBUTION_CENTRE
            );

            if (stock == null
                    || entry.getValue() > stock.getQuantity()) {
                throw new IllegalStateException(
                        "Insufficient warehouse stock for "
                        + key.productCode());
            }
        }
    }

    private boolean isOpen(RequestInfo request) {
        return request.status() == ReplenishmentRequest.Status.PENDING
                || request.status()
                        == ReplenishmentRequest.Status.PARTIALLY_FULFILLED;
    }

    private PendingTransfer prepareTransfer(Allocation allocation) {
        RequestInfo request =
                requests.findRequest(allocation.requestId());

        Stock warehouse = stockService.findStock(
                allocation.productCode(),
                allocation.centreId(),
                Stock.LocationType.DISTRIBUTION_CENTRE
        );

        if (request == null || warehouse == null
                || !isOpen(request)
                || !request.storeId().equals(allocation.storeId())
                || !request.productCode().equals(allocation.productCode())
                || allocation.quantity() <= 0
                || request.remaining() < allocation.quantity()
                || warehouse.getQuantity() < allocation.quantity()) {
            throw new IllegalStateException(
                    "Stock or request changed during allocation");
        }

        Stock destination = stockService.findStock(allocation.productCode(), allocation.storeId(), Stock.LocationType.STORE);
        return new PendingTransfer(
                allocation.requestId(),
                allocation.storeId(),
                allocation.productCode(),
                allocation.centreId(),
                allocation.quantity(),
                warehouse.getQuantity(),
                destination == null ? -1 : destination.getQuantity(),
                request.allocated()
        );
    }

    private void finishTransfer(PendingTransfer transfer) {
        Stock warehouse = stockService.findStock(transfer.productCode(), transfer.centreId(),
                Stock.LocationType.DISTRIBUTION_CENTRE);
        Stock destination = stockService.findStock(transfer.productCode(), transfer.storeId(),
                Stock.LocationType.STORE);
        RequestInfo request = requests.findRequest(transfer.requestId());

        if (warehouse == null || request == null
                || !request.storeId().equals(transfer.storeId())
                || !request.productCode().equals(transfer.productCode())) {
            throw new IllegalStateException("Cannot recover allocation: missing or changed records");
        }

        int warehouseAfter = transfer.warehouseBefore() - transfer.quantity();
        int storeAfter = Math.addExact(Math.max(0, transfer.storeBefore()), transfer.quantity());
        int allocatedAfter = Math.addExact(transfer.allocatedBefore(), transfer.quantity());
        int storeQuantity = destination == null ? -1 : destination.getQuantity();
        boolean before = warehouse.getQuantity() == transfer.warehouseBefore()
                && storeQuantity == transfer.storeBefore();
        boolean after = warehouse.getQuantity() == warehouseAfter && storeQuantity == storeAfter;
        boolean requestBefore = request.allocated() == transfer.allocatedBefore()
                && isOpen(request) && request.remaining() >= transfer.quantity();
        boolean requestAfter = request.allocated() == allocatedAfter
                && request.status() != ReplenishmentRequest.Status.CANCELLED;

        if ((!before && !after) || (!requestBefore && !requestAfter) || (before && requestAfter)) {
            throw new IllegalStateException("Allocation requires reconciliation: saved records have changed");
        }

        if (before) {
            stockService.transferToStore(transfer.productCode(), transfer.centreId(), transfer.storeId(),
                    transfer.quantity(), transfer.warehouseBefore(), transfer.storeBefore());
        }

        if (requestBefore && !requests.recordAllocation(transfer.requestId(), transfer.quantity())) {
            throw new IllegalStateException("Unable to record request allocation");
        }

        Stock updatedWarehouse = stockService.findStock(transfer.productCode(), transfer.centreId(),
                Stock.LocationType.DISTRIBUTION_CENTRE);
        Stock updatedStore = stockService.findStock(transfer.productCode(), transfer.storeId(), Stock.LocationType.STORE);
        RequestInfo updatedRequest = requests.findRequest(transfer.requestId());
        if (updatedWarehouse == null || updatedStore == null || updatedRequest == null
                || updatedWarehouse.getQuantity() != warehouseAfter || updatedStore.getQuantity() != storeAfter
                || updatedRequest.allocated() != allocatedAfter) {
            throw new IllegalStateException("Allocation results could not be verified");
        }
    }

    public synchronized void recoverPending() {
        if (!Files.exists(pendingFile)) {
            return;
        }

        PendingTransfer transfer = loadPending();

        finishTransfer(transfer);
        clearPending();
    }

    private void savePending(PendingTransfer transfer) {
        if (Files.exists(pendingFile)) {
            throw new IllegalStateException(
                    "A previous allocation must be recovered first");
        }

        Properties data = new Properties();

        data.setProperty("request", transfer.requestId());
        data.setProperty("store", transfer.storeId());
        data.setProperty("product", transfer.productCode());
        data.setProperty("centre", transfer.centreId());

        data.setProperty(
                "quantity", String.valueOf(transfer.quantity()));

        data.setProperty(
                "warehouse.before",
                String.valueOf(transfer.warehouseBefore()));

        data.setProperty("store.before", String.valueOf(transfer.storeBefore()));

        data.setProperty(
                "allocated.before",
                String.valueOf(transfer.allocatedBefore()));

        Path temporary = null;

        try {
            Files.createDirectories(pendingFile.getParent());

            temporary = Files.createTempFile(
                    pendingFile.getParent(), "allocation-", ".tmp");

            try (Writer writer = Files.newBufferedWriter(
                    temporary, StandardCharsets.UTF_8)) {

                data.store(writer, "OptiStock pending allocation");
            }

            try {
                Files.move(
                        temporary,
                        pendingFile,
                        StandardCopyOption.ATOMIC_MOVE
                );

            } catch (AtomicMoveNotSupportedException e) {
                Files.move(
                        temporary,
                        pendingFile
                );
            }

        } catch (IOException e) {
            throw new IllegalStateException(
                    "Unable to create allocation recovery record", e);

        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                }
            }
        }
    }

    private PendingTransfer loadPending() {
        Properties data = new Properties();

        try (Reader reader = Files.newBufferedReader(
                pendingFile, StandardCharsets.UTF_8)) {

            data.load(reader);

            String request = data.getProperty("request");
            String store = data.getProperty("store");
            String product = data.getProperty("product");
            String centre = data.getProperty("centre");

            int quantity = Integer.parseInt(
                    data.getProperty("quantity"));

            int warehouseBefore = Integer.parseInt(
                    data.getProperty("warehouse.before"));

            if (!data.containsKey("store.before")) {
                throw new IllegalStateException("Older unfinished allocation requires manual reconciliation");
            }
            int storeBefore = Integer.parseInt(data.getProperty("store.before"));
            int allocatedBefore = Integer.parseInt(
                    data.getProperty("allocated.before"));

            if (request == null || request.isBlank()
                    || store == null || store.isBlank()
                    || product == null || product.isBlank()
                    || centre == null || centre.isBlank()
                    || quantity <= 0
                    || warehouseBefore < quantity
                    || allocatedBefore < 0 || storeBefore < -1) {
                throw new IllegalArgumentException(
                        "Invalid allocation recovery record");
            }

            return new PendingTransfer(
                    request,
                    store,
                    product,
                    centre,
                    quantity,
                    warehouseBefore,
                    storeBefore,
                    allocatedBefore
            );

        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException(
                    "Unable to read pending allocation", e);
        }
    }

    private void clearPending() {
        try {
            Files.deleteIfExists(pendingFile);

        } catch (IOException e) {
            throw new IllegalStateException(
                    "Unable to clear allocation recovery record", e);
        }
    }
}
