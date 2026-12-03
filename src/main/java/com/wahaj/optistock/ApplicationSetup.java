
package com.wahaj.optistock;

import com.wahaj.optistock.analytics.PerformanceTestingEngine;
import com.wahaj.optistock.util.DemoData;
import com.wahaj.optistock.util.SessionData;
import com.wahaj.optistock.model.Stock;
import com.wahaj.optistock.service.AllocationService;
import com.wahaj.optistock.service.DemandAnalyticsService;
import com.wahaj.optistock.service.InventoryService;
import com.wahaj.optistock.service.NetworkService;
import com.wahaj.optistock.service.ReplenishmentService;
import com.wahaj.optistock.service.ReportsService;
import com.wahaj.optistock.service.StockService;
import com.wahaj.optistock.simulation.LiveSimulationEngine;
import com.wahaj.optistock.ui.DataReportsPage;
import com.wahaj.optistock.ui.DemandAnalyticsPage;
import com.wahaj.optistock.ui.DistributionCentresPage;
import com.wahaj.optistock.ui.LiveSimulationPage;
import com.wahaj.optistock.ui.MainWindow;
import com.wahaj.optistock.ui.PerformanceTestingPage;
import com.wahaj.optistock.ui.ProductsInventoryPage;
import com.wahaj.optistock.ui.ReplenishmentRequestsPage;
import com.wahaj.optistock.ui.RetailStoresPage;
import com.wahaj.optistock.ui.SearchRankingPage;
import com.wahaj.optistock.ui.StockAllocationPage;
import com.wahaj.optistock.ui.StockLevelsPage;
import java.awt.event.HierarchyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.JComponent;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

public final class ApplicationSetup {

    private ApplicationSetup() {
    }

    public static MainWindow createMainWindow() {
        boolean firstRun = !SessionData.hasSavedData();
        InventoryService inventory = new InventoryService();
        NetworkService network = new NetworkService();
        StockService stock = new StockService(inventory, network);
        ReplenishmentService requests = new ReplenishmentService(inventory, network);
        DemandAnalyticsService demand = new DemandAnalyticsService(inventory, network);
        if (firstRun) {
            DemoData.load(inventory, network, stock, requests, demand);
        }
        AllocationService allocation = new AllocationService(
                inventory, network, stock, requests);
        network.setDeletionGuards(
                id -> storeInUse(id, stock, requests, demand),
                id -> hasStock(id, Stock.LocationType.DISTRIBUTION_CENTRE, stock));
        LiveSimulationEngine simulation = new LiveSimulationEngine(
                inventory, network, stock);
        PerformanceTestingEngine testing = new PerformanceTestingEngine();
        ReportsService reports = new ReportsService(
                inventory, network, stock, requests, demand);

        MainWindow window = new MainWindow();

        ProductsInventoryPage productsPage = new ProductsInventoryPage(
                inventory, stock, requests, demand);
        RetailStoresPage storesPage = new RetailStoresPage(network);
        DistributionCentresPage centresPage = new DistributionCentresPage(network);
        StockLevelsPage stockPage = new StockLevelsPage(inventory, network, stock);
        ReplenishmentRequestsPage requestsPage = new ReplenishmentRequestsPage(
                requests, inventory, network);
        StockAllocationPage allocationPage = new StockAllocationPage(allocation);
        SearchRankingPage searchPage = new SearchRankingPage(
                inventory, network, stock, requests);
        DemandAnalyticsPage demandPage = new DemandAnalyticsPage(
                demand, inventory, network);
        LiveSimulationPage simulationPage = new LiveSimulationPage(simulation, demand);
        PerformanceTestingPage performancePage = new PerformanceTestingPage(testing);
        DataReportsPage reportsPage = new DataReportsPage(reports);

        window.registerPage("Overview", "Products & Inventory", productsPage);

        window.registerPage("Distribution Network", "Retail Stores", storesPage);
        window.registerPage("Distribution Network", "Distribution Centres", centresPage);
        window.registerPage("Distribution Network", "Stock Levels", stockPage);

        window.registerPage("Optimisation", "Replenishment Requests", requestsPage);
        window.registerPage("Optimisation", "Stock Allocation", allocationPage);
        window.registerPage("Optimisation", "Search & Ranking", searchPage);

        window.registerPage("Intelligence", "Demand Analytics", demandPage);
        window.registerPage("Intelligence", "Live Simulation", simulationPage);
        window.registerPage("Intelligence", "Performance Testing", performancePage);

        window.registerPage("System", "Data & Reports", reportsPage);

        refreshWhenShown(productsPage, productsPage::refreshTable);
        refreshWhenShown(storesPage, storesPage::refreshTable);
        refreshWhenShown(centresPage, centresPage::refreshTable);
        refreshWhenShown(stockPage, stockPage::refreshTable);
        refreshWhenShown(requestsPage, requestsPage::refreshTable);
        refreshWhenShown(allocationPage, allocationPage::refreshOnEntry);
        refreshWhenShown(searchPage, searchPage::refreshCurrentView);
        refreshWhenShown(demandPage, demandPage::refreshData);
        refreshWhenShown(simulationPage, simulationPage::refreshResults);
        refreshWhenShown(reportsPage, reportsPage::refreshSummary);

        Runnable updateDashboard = () -> {
            window.setDashboardCount("products", inventory.getProductCount());
            window.setDashboardCount("stores", network.getStoreCount());
            window.setDashboardCount("centres", network.getCentreCount());
            window.setDashboardCount("requests", requests.getOpenRequestCount());
            window.updateDashboardDetails(inventory, network, stock, requests);
        };

        updateDashboard.run();

        Timer dashboardTimer = new Timer(1500, e -> updateDashboard.run());

        window.addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                updateDashboard.run();
                dashboardTimer.start();
            }

            @Override
            public void windowClosed(WindowEvent e) {
                dashboardTimer.stop();
            }
        });

        return window;
    }

    private static boolean hasStock(String id, Stock.LocationType type,
                                    StockService stock) {
        for (Stock record : stock.getAllRecords()) {
            if (record.getLocationType() == type && record.getLocationId().equals(id)) {
                return true;
            }
        }
        return false;
    }

    private static boolean storeInUse(String id, StockService stock,
                                      ReplenishmentService requests,
                                      DemandAnalyticsService demand) {
        if (hasStock(id, Stock.LocationType.STORE, stock)) {
            return true;
        }
        for (var request : requests.getAllRequests()) {
            if (request.storeId().equals(id)) {
                return true;
            }
        }
        for (var source : DemandAnalyticsService.Source.values()) {
            for (var entry : demand.getHistory(source)) {
                if (entry.storeId().equals(id)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void refreshWhenShown(JComponent page, Runnable refresh) {
        page.addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0
                    && page.isShowing()) {
                refresh.run();
            }
        });
    }

    public static void openMainWindow() {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(ApplicationSetup::openMainWindow);
            return;
        }

        try {
            MainWindow window = createMainWindow();
            window.setVisible(true);
        } catch (RuntimeException e) {
            JOptionPane.showMessageDialog(null,
                    "OptiStock could not start.\n\n" + e.getMessage(),
                    "Application Startup Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(ApplicationSetup::openMainWindow);
    }
}
