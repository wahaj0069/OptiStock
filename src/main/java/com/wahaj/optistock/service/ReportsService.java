
package com.wahaj.optistock.service;

import com.wahaj.optistock.model.DistributionCentre;
import com.wahaj.optistock.model.Product;
import com.wahaj.optistock.model.ReplenishmentRequest;
import com.wahaj.optistock.model.Stock;
import com.wahaj.optistock.model.Store;
import com.wahaj.optistock.service.DemandAnalyticsService.DemandEntry;
import com.wahaj.optistock.service.DemandAnalyticsService.Source;
import com.wahaj.optistock.service.ReplenishmentService.RequestInfo;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class ReportsService {

    public enum ReportType {
        SUMMARY("Overview Summary", "summary.csv"),
        PRODUCTS("Products", "products.csv"),
        RETAIL_STORES("Retail Stores", "retail-stores.csv"),
        DISTRIBUTION_CENTRES("Distribution Centres", "distribution-centres.csv"),
        STOCK_LEVELS("Stock Levels", "stock-levels.csv"),
        REPLENISHMENT_REQUESTS("Replenishment Requests", "replenishment-requests.csv"),
        MANUAL_DEMAND("Manual Demand History", "manual-demand.csv"),
        SIMULATED_DEMAND("Simulated Demand History", "simulated-demand.csv");

        private final String displayName;
        private final String fileName;

        ReportType(String displayName, String fileName) {
            this.displayName = displayName;
            this.fileName = fileName;
        }

        public String getDisplayName() {
            return displayName;
        }

        public String getFileName() {
            return fileName;
        }

        @Override
        public String toString() {
            return displayName;
        }
    }

    public record ReportSummary(int products, int stores, int centres,
                                int stockRecords, int lowStockRecords,
                                long storeStockUnits, long warehouseStockUnits,
                                int totalRequests, int openRequests,
                                int fulfilledRequests, int cancelledRequests,
                                int manualObservations, int simulatedObservations) {
    }

    public record ExportResult(Path folder, List<Path> files) {
        public ExportResult {
            files = List.copyOf(files);
        }
    }

    private record Snapshot(List<Product> products, List<Store> stores,
                            List<DistributionCentre> centres, List<Stock> stocks,
                            List<RequestInfo> requests, List<DemandEntry> manual,
                            List<DemandEntry> simulated) {
    }

    private final InventoryService inventory;
    private final NetworkService network;
    private final StockService stock;
    private final ReplenishmentService replenishment;
    private final DemandAnalyticsService demand;

    public ReportsService(InventoryService inventory, NetworkService network,
                          StockService stock, ReplenishmentService replenishment,
                          DemandAnalyticsService demand) {
        if (inventory == null || network == null || stock == null
                || replenishment == null || demand == null) {
            throw new IllegalArgumentException("All reporting services are required");
        }

        this.inventory = inventory;
        this.network = network;
        this.stock = stock;
        this.replenishment = replenishment;
        this.demand = demand;
    }

    public ReportSummary getSummary() {
        return summarize(takeSnapshot());
    }

    public Path exportCsv(ReportType type, Path destination) {
        if (type == null || destination == null) {
            throw new IllegalArgumentException("Choose a report and destination");
        }

        Path target = destination.toAbsolutePath().normalize();
        writeReport(type, target, takeSnapshot());

        return target;
    }

    public ExportResult exportAll(Path parentFolder) {
        if (parentFolder == null) {
            throw new IllegalArgumentException("Choose an export folder");
        }

        Path parent = parentFolder.toAbsolutePath().normalize();

        if (!Files.isDirectory(parent)) {
            throw new IllegalArgumentException(
                    "The selected folder does not exist: " + parent);
        }

        Snapshot snapshot = takeSnapshot();
        Path reportFolder;

        try {
            reportFolder = Files.createTempDirectory(
                    parent, "OptiStock-Reports-");

        } catch (IOException e) {
            throw new IllegalStateException(
                    "Cannot create the report folder: " + parent, e);
        }

        List<Path> generated = new ArrayList<>();

        for (ReportType type : ReportType.values()) {
            Path target = reportFolder.resolve(type.getFileName());
            writeReport(type, target, snapshot);
            generated.add(target);
        }

        return new ExportResult(reportFolder, generated);
    }

    private Snapshot takeSnapshot() {
        List<Product> products = new ArrayList<>(inventory.getAllProducts());
        products.sort(Comparator.comparing(Product::getProductCode));

        List<Store> stores = new ArrayList<>(network.getAllStores());
        stores.sort(Comparator.comparing(Store::getStoreId));

        List<DistributionCentre> centres =
                new ArrayList<>(network.getAllCentres());

        centres.sort(Comparator.comparing(
                DistributionCentre::getCentreId));

        List<Stock> stocks = new ArrayList<>(stock.getAllRecords());

        stocks.sort(
                Comparator.comparing(
                        (Stock item) -> item.getLocationType().name())
                        .thenComparing(Stock::getLocationId)
                        .thenComparing(Stock::getProductCode)
        );

        List<RequestInfo> requests =
                new ArrayList<>(replenishment.getAllRequests());

        requests.sort(Comparator.comparing(RequestInfo::requestId));

        List<DemandEntry> manual =
                new ArrayList<>(demand.getHistory(Source.MANUAL));

        List<DemandEntry> simulated =
                new ArrayList<>(demand.getHistory(Source.SIMULATED));

        return new Snapshot(
                products, stores, centres, stocks, requests,
                manual, simulated
        );
    }

    private ReportSummary summarize(Snapshot snapshot) {
        int low = 0;
        long storeUnits = 0;
        long warehouseUnits = 0;

        for (Stock record : snapshot.stocks()) {
            if (record.isLowStock()) {
                low++;
            }

            if (record.getLocationType() == Stock.LocationType.STORE) {
                storeUnits += record.getQuantity();
            } else {
                warehouseUnits += record.getQuantity();
            }
        }

        int open = 0;
        int fulfilled = 0;
        int cancelled = 0;

        for (RequestInfo request : snapshot.requests()) {
            if (request.status() == ReplenishmentRequest.Status.PENDING
                    || request.status()
                    == ReplenishmentRequest.Status.PARTIALLY_FULFILLED) {
                open++;

            } else if (request.status()
                    == ReplenishmentRequest.Status.FULFILLED) {
                fulfilled++;

            } else if (request.status()
                    == ReplenishmentRequest.Status.CANCELLED) {
                cancelled++;
            }
        }

        return new ReportSummary(
                snapshot.products().size(),
                snapshot.stores().size(),
                snapshot.centres().size(),
                snapshot.stocks().size(),
                low,
                storeUnits,
                warehouseUnits,
                snapshot.requests().size(),
                open,
                fulfilled,
                cancelled,
                snapshot.manual().size(),
                snapshot.simulated().size()
        );
    }

    private void writeReport(ReportType type, Path target, Snapshot snapshot) {
        Path parent = target.getParent();
        Path temporary = null;

        try {
            if (Files.exists(target)) {
                throw new IllegalStateException(
                        "The report already exists: " + target);
            }

            Files.createDirectories(parent);

            temporary = Files.createTempFile(
                    parent, "optistock-report-", ".tmp");

            try (BufferedWriter writer = Files.newBufferedWriter(
                    temporary, StandardCharsets.UTF_8)) {

                switch (type) {
                    case SUMMARY ->
                        writeSummary(writer, summarize(snapshot));

                    case PRODUCTS ->
                        writeProducts(writer, snapshot.products());

                    case RETAIL_STORES ->
                        writeStores(writer, snapshot.stores());

                    case DISTRIBUTION_CENTRES ->
                        writeCentres(writer, snapshot.centres());

                    case STOCK_LEVELS ->
                        writeStock(writer, snapshot.stocks());

                    case REPLENISHMENT_REQUESTS ->
                        writeRequests(writer, snapshot.requests());

                    case MANUAL_DEMAND ->
                        writeDemand(writer, snapshot.manual());

                    case SIMULATED_DEMAND ->
                        writeDemand(writer, snapshot.simulated());
                }
            }

            try {
                Files.move(
                        temporary,
                        target,
                        StandardCopyOption.ATOMIC_MOVE
                );

            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, target);
            }

        } catch (IOException e) {
            throw new IllegalStateException(
                    "Unable to export report: " + target, e);

        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                }
            }
        }
    }

    private void writeSummary(BufferedWriter writer,
                              ReportSummary summary) throws IOException {

        row(writer, "Metric", "Value");

        row(writer, "Products", summary.products());
        row(writer, "Retail stores", summary.stores());
        row(writer, "Distribution centres", summary.centres());
        row(writer, "Stock records", summary.stockRecords());
        row(writer, "Low-stock records", summary.lowStockRecords());
        row(writer, "Units at stores", summary.storeStockUnits());
        row(writer, "Units at distribution centres",
                summary.warehouseStockUnits());
        row(writer, "Total replenishment requests",
                summary.totalRequests());
        row(writer, "Open replenishment requests",
                summary.openRequests());
        row(writer, "Fulfilled replenishment requests",
                summary.fulfilledRequests());
        row(writer, "Cancelled replenishment requests",
                summary.cancelledRequests());
        row(writer, "Manual demand observations",
                summary.manualObservations());
        row(writer, "Simulated demand observations",
                summary.simulatedObservations());
    }

    private void writeProducts(BufferedWriter writer,
                               List<Product> products) throws IOException {

        row(writer, "Product Code", "Name", "Category", "Supplier");

        for (Product product : products) {
            row(writer,
                    product.getProductCode(),
                    product.getName(),
                    product.getCategory(),
                    product.getSupplier()
            );
        }
    }

    private void writeStores(BufferedWriter writer,
                             List<Store> stores) throws IOException {

        row(writer, "Store ID", "Store Name", "Location");

        for (Store store : stores) {
            row(writer,
                    store.getStoreId(),
                    store.getName(),
                    store.getLocation()
            );
        }
    }

    private void writeCentres(BufferedWriter writer,
                              List<DistributionCentre> centres) throws IOException {

        row(writer, "Centre ID", "Centre Name", "Location");

        for (DistributionCentre centre : centres) {
            row(writer,
                    centre.getCentreId(),
                    centre.getName(),
                    centre.getLocation()
            );
        }
    }

    private void writeStock(BufferedWriter writer,
                            List<Stock> records) throws IOException {

        row(writer,
                "Product Code",
                "Location ID",
                "Location Type",
                "Quantity",
                "Minimum Stock",
                "Low Stock"
        );

        for (Stock record : records) {
            row(writer,
                    record.getProductCode(),
                    record.getLocationId(),
                    record.getLocationType().name(),
                    record.getQuantity(),
                    record.getMinimumStock(),
                    record.isLowStock()
            );
        }
    }

    private void writeRequests(BufferedWriter writer,
                               List<RequestInfo> requests) throws IOException {

        row(writer,
                "Request ID",
                "Store ID",
                "Product Code",
                "Requested Units",
                "Allocated Units",
                "Remaining Units",
                "Reported Current Stock",
                "Expected Demand",
                "Priority",
                "Created At",
                "Deadline",
                "Status"
        );

        for (RequestInfo request : requests) {
            row(writer,
                    request.requestId(),
                    request.storeId(),
                    request.productCode(),
                    request.requested(),
                    request.allocated(),
                    request.remaining(),
                    request.currentStock(),
                    request.expectedDemand(),
                    request.priority(),
                    request.createdAt(),
                    request.deadline(),
                    request.status().name()
            );
        }
    }

    private void writeDemand(BufferedWriter writer,
                             List<DemandEntry> entries) throws IOException {

        row(writer,
                "Date",
                "Store ID",
                "Product Code",
                "Demand Units",
                "Source"
        );

        for (DemandEntry entry : entries) {
            row(writer,
                    entry.date(),
                    entry.storeId(),
                    entry.productCode(),
                    entry.units(),
                    entry.source().name()
            );
        }
    }

    private void row(BufferedWriter writer,
                     Object... values) throws IOException {

        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                writer.write(',');
            }

            writer.write(csvCell(values[i]));
        }

        writer.newLine();
    }

    private String csvCell(Object value) {
        String text = value == null ? "" : value.toString();

        if (value instanceof String) {
            String leading = text.stripLeading();

            if (!leading.isEmpty()
                    && "=+-@".indexOf(leading.charAt(0)) >= 0) {
                text = "'" + text;
            }
        }

        return "\"" + text.replace("\"", "\"\"") + "\"";
    }
}
