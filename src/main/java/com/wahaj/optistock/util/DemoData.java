package com.wahaj.optistock.util;

import com.wahaj.optistock.model.DistributionCentre;
import com.wahaj.optistock.model.Product;
import com.wahaj.optistock.model.ReplenishmentRequest;
import com.wahaj.optistock.model.Stock;
import com.wahaj.optistock.model.Store;
import com.wahaj.optistock.service.DemandAnalyticsService;
import com.wahaj.optistock.service.InventoryService;
import com.wahaj.optistock.service.NetworkService;
import com.wahaj.optistock.service.ReplenishmentService;
import com.wahaj.optistock.service.StockService;
import java.time.LocalDate;
import java.time.LocalDateTime;

public final class DemoData {

    private DemoData() {
    }

    public static void load(InventoryService inventory, NetworkService network,
                            StockService stock, ReplenishmentService requests,
                            DemandAnalyticsService demand) {
        String[][] products = {
            {"P001", "PS5 Pro", "Electronics", "Sony"},
            {"P002", "Controller", "Electronics", "Sony"},
            {"P003", "Fish Can", "Groceries", "Ocean Foods"},
            {"P004", "Milk", "Dairy", "Fresh Farm"},
            {"P005", "Bread", "Bakery", "Daily Bake"},
            {"P006", "Rice", "Groceries", "Wahaj Co"},
            {"P007", "Orange Juice", "Drinks", "Fresh Farm"},
            {"P008", "Chocolate", "Snacks", "Sweet Co"},
            {"P009", "Headphones", "Electronics", "Sound Co"},
            {"P010", "Soap", "Household", "Clean Co"},
            {"P011", "Eggs", "Dairy", "Fresh Farm"},
            {"P012", "Water", "Drinks", "Pure Water"}
        };
        for (String[] p : products) {
            inventory.addProduct(new Product(p[0], p[1], p[2], p[3]));
        }

        network.addStore(new Store("S001", "Wahaj Co Superstore", "Birmingham"));
        network.addStore(new Store("S002", "City Supermarket", "London"));
        network.addStore(new Store("S003", "Corner Shop", "Manchester"));
        network.addStore(new Store("S004", "Fresh Mart", "Bristol"));
        network.addCentre(new DistributionCentre("DC01", "Midlands Warehouse", "Birmingham"));
        network.addCentre(new DistributionCentre("DC02", "North Warehouse", "Manchester"));
        network.addCentre(new DistributionCentre("DC03", "South Warehouse", "London"));

        int[][] warehouse = {
            {18, 40, 80, 120, 60, 90, 0, 55, 25, 60, 100, 130},
            {12, 20, 40, 50, 30, 75, 0, 30, 15, 40, 60, 90},
            {0, 35, 20, 70, 45, 60, 0, 40, 18, 35, 80, 110}
        };
        int[][] stores = {
            {3, 12, 8, 25, 18, 30, 0, 20, 7, 25, 30, 40},
            {2, 8, 6, 30, 22, 35, 5, 15, 8, 20, 35, 45},
            {1, 15, 12, 18, 5, 40, 4, 25, 5, 18, 25, 50},
            {10, 20, 15, 22, 20, 25, 8, 18, 12, 20, 20, 35}
        };
        for (int c = 0; c < warehouse.length; c++) {
            for (int p = 0; p < products.length; p++) {
                stock.addRecord(new Stock(products[p][0], "DC0" + (c + 1),
                        Stock.LocationType.DISTRIBUTION_CENTRE, warehouse[c][p], 10));
            }
        }
        for (int s = 0; s < stores.length; s++) {
            for (int p = 0; p < products.length; p++) {
                stock.addRecord(new Stock(products[p][0], "S00" + (s + 1),
                        Stock.LocationType.STORE, stores[s][p], p == 0 || p == 8 ? 5 : 15));
            }
        }

        int[][] orders = {
            {1, 1, 20, 24, 5, 1}, {2, 1, 18, 20, 4, 2},
            {3, 1, 15, 16, 3, 3}, {1, 3, 50, 65, 5, 1},
            {2, 3, 45, 55, 4, 2}, {3, 5, 35, 38, 4, 1},
            {1, 7, 30, 35, 5, 1}, {2, 2, 25, 30, 3, 3}
        };
        for (int i = 0; i < orders.length; i++) {
            int[] r = orders[i];
            requests.submit(new ReplenishmentRequest("R00" + (i + 1),
                    "S00" + r[0], products[r[1] - 1][0], r[2],
                    stores[r[0] - 1][r[1] - 1], r[3], r[4],
                    LocalDateTime.now().toLocalDate().plusDays(r[5]).atTime(17, 0)));
        }

        int[][] sales = {
            {1, 1, 2, 3, 3, 4, 5, 6, 7},
            {2, 1, 2, 2, 3, 3, 4, 4, 5},
            {1, 3, 12, 10, 14, 16, 18, 20, 22},
            {2, 3, 9, 11, 10, 12, 13, 14, 15},
            {3, 5, 10, 13, 15, 18, 20, 23, 25},
            {1, 7, 8, 9, 12, 14, 17, 20, 24},
            {4, 6, 20, 19, 17, 16, 14, 12, 10}
        };
        for (int[] row : sales) {
            for (int day = 0; day < 7; day++) {
                demand.recordDemand("S00" + row[0], products[row[1] - 1][0],
                        LocalDate.now().minusDays(7 - day), row[day + 2]);
            }
        }
    }
}
