
package com.wahaj.optistock.service;

import com.wahaj.optistock.model.Product;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class InventoryServiceTest {

    @Test
    public void testProductCount() {
        InventoryService inventory = new InventoryService();

        assertEquals(
                inventory.getAllProducts().size(),
                inventory.getProductCount()
        );
    }

    @Test
    public void testProductLookup() {
        InventoryService inventory = new InventoryService();

        for (Product product : inventory.getAllProducts()) {
            assertNotNull(
                    inventory.findProduct(product.getProductCode())
            );
        }
    }

    @Test
    public void testUnknownProduct() {
        InventoryService inventory = new InventoryService();

        String code = "TEST-" + UUID.randomUUID();

        assertNull(inventory.findProduct(code));
        assertFalse(inventory.removeProduct(code));
    }

    @Test
    public void testInvalidProduct() {
        InventoryService inventory = new InventoryService();

        assertFalse(inventory.addProduct(null));

        Product invalid = new Product(
                "TEST-INVALID",
                "",
                "Electronics",
                "Wahaj Co"
        );

        assertFalse(inventory.addProduct(invalid));
    }

    @Test
    public void testProductListIndependence() {
        InventoryService inventory = new InventoryService();

        int originalCount = inventory.getProductCount();

        List<Product> products = inventory.getAllProducts();
        products.clear();

        assertEquals(originalCount, inventory.getProductCount());
    }
}
