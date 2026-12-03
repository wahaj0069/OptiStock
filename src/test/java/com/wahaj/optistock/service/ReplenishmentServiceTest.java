
package com.wahaj.optistock.service;

import com.wahaj.optistock.model.ReplenishmentRequest;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class ReplenishmentServiceTest {

    private ReplenishmentRequest createRequest() {
        return new ReplenishmentRequest(
                "REQ-TEST",
                "S001",
                "P001",
                100,
                10,
                80,
                3,
                LocalDateTime.now().plusDays(5)
        );
    }

    @Test
    public void testNewRequestStatus() {
        ReplenishmentRequest request = createRequest();

        assertEquals(ReplenishmentRequest.Status.PENDING,
                request.getStatus());
        assertEquals(100, request.getRemainingQuantity());
        assertEquals(0, request.getQuantityAllocated());
    }

    @Test
    public void testPartialAllocation() {
        ReplenishmentRequest request = createRequest();

        request.allocateStock(40);

        assertEquals(ReplenishmentRequest.Status.PARTIALLY_FULFILLED,
                request.getStatus());
        assertEquals(40, request.getQuantityAllocated());
        assertEquals(60, request.getRemainingQuantity());
    }

    @Test
    public void testFullAllocation() {
        ReplenishmentRequest request = createRequest();

        request.allocateStock(40);
        request.allocateStock(60);

        assertEquals(ReplenishmentRequest.Status.FULFILLED,
                request.getStatus());
        assertEquals(0, request.getRemainingQuantity());

        assertThrows(IllegalStateException.class,
                () -> request.allocateStock(1));
    }

    @Test
    public void testPriorityUpdate() {
        ReplenishmentRequest request = createRequest();

        request.setPriority(5);

        assertEquals(5, request.getPriority());

        assertThrows(IllegalArgumentException.class,
                () -> request.setPriority(6));
    }

    @Test
    public void testRequestCancellation() {
        ReplenishmentRequest request = createRequest();

        request.cancelRequest();

        assertEquals(ReplenishmentRequest.Status.CANCELLED,
                request.getStatus());

        assertThrows(IllegalStateException.class,
                () -> request.allocateStock(10));
    }

    @Test
    public void testServiceRequestOrdering() {
        InventoryService inventory = new InventoryService();
        NetworkService network = new NetworkService();

        ReplenishmentService service =
                new ReplenishmentService(inventory, network);

        List<ReplenishmentService.RequestInfo> requests =
                service.getOpenRequestsByPriority();

        assertEquals(requests.size(), service.getOpenRequestCount());

        for (int i = 1; i < requests.size(); i++) {
            assertTrue(
                    requests.get(i - 1).priority()
                    >= requests.get(i).priority()
            );
        }

        if (requests.isEmpty()) {
            assertNull(service.nextRequest());
        } else {
            assertEquals(
                    requests.get(0).requestId(),
                    service.nextRequest().requestId()
            );
        }
    }
}
