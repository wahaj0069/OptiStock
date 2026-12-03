
package com.wahaj.optistock.service;

import com.wahaj.optistock.util.SessionData;
import com.wahaj.optistock.model.ReplenishmentRequest;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Properties;

public class ReplenishmentService {

    public record RequestInfo(String requestId, String storeId,
            String productCode, int requested, int allocated,
            int currentStock, int expectedDemand, int priority,
            LocalDateTime createdAt, LocalDateTime deadline,
            ReplenishmentRequest.Status status) {

        public int remaining() {
            return requested - allocated;
        }
    }

    private final InventoryService inventory;
    private final NetworkService network;
    private final Map<String, ReplenishmentRequest> requests = new HashMap<>();
    private final Map<String, LocalDateTime> submittedAt = new HashMap<>();
    private final PriorityQueue<String> pending =
            new PriorityQueue<>(this::compareRequests);

    private final Path saveFile = SessionData.file("requests.properties");

    public ReplenishmentService(InventoryService inventory,
                                NetworkService network) {

        if (inventory == null || network == null) {
            throw new IllegalArgumentException("Services are required");
        }

        this.inventory = inventory;
        this.network = network;
        loadRequests();
    }

    public boolean submit(ReplenishmentRequest request) {
        if (request == null
                || requests.containsKey(request.getRequestId())
                || request.getStatus() != ReplenishmentRequest.Status.PENDING
                || network.findStore(request.getStoreId()) == null
                || inventory.findProduct(request.getProductCode()) == null) {
            return false;
        }

        ReplenishmentRequest savedRequest = copy(request);

        Map<String, ReplenishmentRequest> updated =
                new HashMap<>(requests);

        Map<String, LocalDateTime> dates =
                new HashMap<>(submittedAt);

        updated.put(request.getRequestId(), savedRequest);
        dates.put(request.getRequestId(), request.getCreatedAt());

        saveRequests(updated, dates);

        requests.put(request.getRequestId(), savedRequest);
        submittedAt.put(request.getRequestId(), request.getCreatedAt());

        rebuildQueue();
        return true;
    }

    public boolean changePriority(String requestId, int priority) {
        ReplenishmentRequest current = requests.get(requestId);

        if (current == null || priority < 1
                || priority > 5 || !isOpen(current)) {
            return false;
        }

        ReplenishmentRequest updated = copy(current);
        updated.setPriority(priority);

        replaceRequest(requestId, updated);
        return true;
    }

    public boolean cancel(String requestId) {
        ReplenishmentRequest current = requests.get(requestId);

        if (current == null || !isOpen(current)) {
            return false;
        }

        ReplenishmentRequest updated = copy(current);
        updated.cancelRequest();

        replaceRequest(requestId, updated);
        return true;
    }

    public boolean recordAllocation(String requestId, int amount) {
        ReplenishmentRequest current = requests.get(requestId);

        if (current == null || !isOpen(current)
                || amount <= 0
                || amount > current.getRemainingQuantity()) {
            return false;
        }

        ReplenishmentRequest updated = copy(current);
        updated.allocateStock(amount);

        replaceRequest(requestId, updated);
        return true;
    }

    public RequestInfo findRequest(String requestId) {
        ReplenishmentRequest request = requests.get(requestId);

        return request == null ? null : info(request);
    }

    public List<RequestInfo> getAllRequests() {
        List<RequestInfo> result = new ArrayList<>();

        for (ReplenishmentRequest request : requests.values()) {
            result.add(info(request));
        }

        result.sort(
                Comparator.comparing(RequestInfo::createdAt)
                        .thenComparing(RequestInfo::requestId)
        );

        return result;
    }

    public List<RequestInfo> getOpenRequestsByPriority() {
        PriorityQueue<String> ordered = new PriorityQueue<>(pending);
        List<RequestInfo> result = new ArrayList<>();

        while (!ordered.isEmpty()) {
            result.add(info(requests.get(ordered.poll())));
        }

        return result;
    }

    public RequestInfo nextRequest() {
        String id = pending.peek();

        return id == null ? null : info(requests.get(id));
    }

    public int getOpenRequestCount() {
        return pending.size();
    }

    private void replaceRequest(String id,
                                ReplenishmentRequest replacement) {

        Map<String, ReplenishmentRequest> updated =
                new HashMap<>(requests);

        updated.put(id, replacement);

        saveRequests(updated, submittedAt);

        requests.put(id, replacement);
        rebuildQueue();
    }

    private boolean isOpen(ReplenishmentRequest request) {
        return request.getStatus() == ReplenishmentRequest.Status.PENDING
                || request.getStatus()
                        == ReplenishmentRequest.Status.PARTIALLY_FULFILLED;
    }

    private void rebuildQueue() {
        pending.clear();

        for (ReplenishmentRequest request : requests.values()) {
            if (isOpen(request)) {
                pending.add(request.getRequestId());
            }
        }
    }

    private int compareRequests(String first, String second) {
        ReplenishmentRequest a = requests.get(first);
        ReplenishmentRequest b = requests.get(second);

        int priority = Integer.compare(
                b.getPriority(), a.getPriority());

        if (priority != 0) {
            return priority;
        }

        int deadline = a.getDeadline().compareTo(b.getDeadline());

        if (deadline != 0) {
            return deadline;
        }

        int date = submittedAt.get(first)
                .compareTo(submittedAt.get(second));

        return date != 0 ? date : first.compareTo(second);
    }

    private RequestInfo info(ReplenishmentRequest request) {
        return new RequestInfo(
                request.getRequestId(),
                request.getStoreId(),
                request.getProductCode(),
                request.getQuantityRequested(),
                request.getQuantityAllocated(),
                request.getCurrentStock(),
                request.getExpectedDemand(),
                request.getPriority(),
                submittedAt.get(request.getRequestId()),
                request.getDeadline(),
                request.getStatus()
        );
    }

    private ReplenishmentRequest copy(ReplenishmentRequest request) {
        ReplenishmentRequest result = new ReplenishmentRequest(
                request.getRequestId(),
                request.getStoreId(),
                request.getProductCode(),
                request.getQuantityRequested(),
                request.getCurrentStock(),
                request.getExpectedDemand(),
                request.getPriority(),
                request.getDeadline()
        );

        if (request.getQuantityAllocated() > 0) {
            result.allocateStock(request.getQuantityAllocated());
        }

        if (request.getStatus()
                == ReplenishmentRequest.Status.CANCELLED) {
            result.cancelRequest();
        }

        return result;
    }

    private void loadRequests() {
        if (!Files.exists(saveFile)) {
            return;
        }

        Properties data = new Properties();

        Map<String, ReplenishmentRequest> loaded = new HashMap<>();
        Map<String, LocalDateTime> dates = new HashMap<>();

        try (Reader reader = Files.newBufferedReader(
                saveFile, StandardCharsets.UTF_8)) {

            data.load(reader);

            int count = Integer.parseInt(
                    data.getProperty("request.count"));

            if (count < 0) {
                throw new IllegalArgumentException("Invalid request count");
            }

            for (int i = 0; i < count; i++) {
                String key = "request." + i + ".";

                ReplenishmentRequest request =
                        new ReplenishmentRequest(
                                data.getProperty(key + "id"),
                                data.getProperty(key + "store"),
                                data.getProperty(key + "product"),
                                Integer.parseInt(
                                        data.getProperty(key + "requested")),
                                Integer.parseInt(
                                        data.getProperty(key + "stock")),
                                Integer.parseInt(
                                        data.getProperty(key + "demand")),
                                Integer.parseInt(
                                        data.getProperty(key + "priority")),
                                LocalDateTime.parse(
                                        data.getProperty(key + "deadline"))
                        );

                int allocated = Integer.parseInt(
                        data.getProperty(key + "allocated"));

                if (allocated > 0) {
                    request.allocateStock(allocated);
                }

                String status = data.getProperty(key + "status");

                if ("CANCELLED".equals(status)) {
                    request.cancelRequest();
                }

                if (!request.getStatus().name().equals(status)) {
                    throw new IllegalArgumentException(
                            "Invalid saved request status");
                }

                if (loaded.putIfAbsent(
                        request.getRequestId(), request) != null) {
                    throw new IllegalArgumentException(
                            "Duplicate saved request");
                }

                dates.put(
                        request.getRequestId(),
                        LocalDateTime.parse(
                                data.getProperty(key + "created"))
                );
            }

        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException(
                    "Could not load requests: " + saveFile, e);
        }

        requests.putAll(loaded);
        submittedAt.putAll(dates);
        rebuildQueue();
    }

    private void saveRequests(
            Map<String, ReplenishmentRequest> updated,
            Map<String, LocalDateTime> dates) {

        Properties data = new Properties();

        List<ReplenishmentRequest> ordered =
                new ArrayList<>(updated.values());

        ordered.sort(
                Comparator.comparing(ReplenishmentRequest::getRequestId));

        data.setProperty(
                "request.count", String.valueOf(ordered.size()));

        for (int i = 0; i < ordered.size(); i++) {
            ReplenishmentRequest request = ordered.get(i);
            String key = "request." + i + ".";

            data.setProperty(key + "id", request.getRequestId());
            data.setProperty(key + "store", request.getStoreId());
            data.setProperty(key + "product", request.getProductCode());

            data.setProperty(key + "requested",
                    String.valueOf(request.getQuantityRequested()));

            data.setProperty(key + "stock",
                    String.valueOf(request.getCurrentStock()));

            data.setProperty(key + "demand",
                    String.valueOf(request.getExpectedDemand()));

            data.setProperty(key + "priority",
                    String.valueOf(request.getPriority()));

            data.setProperty(key + "allocated",
                    String.valueOf(request.getQuantityAllocated()));

            data.setProperty(key + "status",
                    request.getStatus().name());

            data.setProperty(key + "deadline",
                    request.getDeadline().toString());

            data.setProperty(key + "created",
                    dates.get(request.getRequestId()).toString());
        }

        Path temporary = null;

        try {
            Files.createDirectories(saveFile.getParent());

            temporary = Files.createTempFile(
                    saveFile.getParent(), "requests-", ".tmp");

            try (Writer writer = Files.newBufferedWriter(
                    temporary, StandardCharsets.UTF_8)) {

                data.store(writer, "OptiStock replenishment requests");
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
                    "Could not save requests: " + saveFile, e);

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
