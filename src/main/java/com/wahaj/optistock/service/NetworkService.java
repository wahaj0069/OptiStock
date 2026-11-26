
package com.wahaj.optistock.service;

import com.wahaj.optistock.util.SessionData;
import com.wahaj.optistock.model.Store;
import com.wahaj.optistock.model.DistributionCentre;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.AtomicMoveNotSupportedException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

public class NetworkService {

    private final Map<String, Store> stores = new HashMap<>();
    private final Map<String, DistributionCentre> centres = new HashMap<>();
    private final Path saveFile = SessionData.file("network.properties");

    private java.util.function.Predicate<String> storeInUse = id -> false;
    private java.util.function.Predicate<String> centreInUse = id -> false;

    public void setDeletionGuards(java.util.function.Predicate<String> stores,
                                  java.util.function.Predicate<String> centres) {
        storeInUse = java.util.Objects.requireNonNull(stores);
        centreInUse = java.util.Objects.requireNonNull(centres);
    }

    public NetworkService() {
        loadData();
    }

    private String cleanId(String id) {
        return id == null ? "" : id.trim().toUpperCase(Locale.ROOT);
    }

    private boolean valid(String value) {
        return value != null && !value.isBlank();
    }

    public boolean addStore(Store store) {
        if (store == null || !valid(store.getStoreId())
                || !valid(store.getName())
                || !valid(store.getLocation())) {
            return false;
        }

        String id = cleanId(store.getStoreId());

        if (stores.containsKey(id)) {
            return false;
        }

        Store newStore = new Store(
                id,
                store.getName().trim(),
                store.getLocation().trim()
        );

        Map<String, Store> updated = new HashMap<>(stores);
        updated.put(id, newStore);

        saveData(updated, centres);
        stores.put(id, newStore);

        return true;
    }

    public Store findStore(String storeId) {
        Store store = stores.get(cleanId(storeId));

        if (store == null) {
            return null;
        }

        return new Store(
                store.getStoreId(),
                store.getName(),
                store.getLocation()
        );
    }

    public List<Store> getAllStores() {
        List<Store> result = new ArrayList<>();

        for (Store store : stores.values()) {
            result.add(new Store(
                    store.getStoreId(),
                    store.getName(),
                    store.getLocation()
            ));
        }

        return result;
    }

    public int getStoreCount() {
        return stores.size();
    }

    public boolean updateStore(String storeId, String name, String location) {
        String id = cleanId(storeId);

        if (!stores.containsKey(id) || !valid(name)
                || !valid(location)) {
            return false;
        }

        Store updatedStore = new Store(
                id, name.trim(), location.trim()
        );

        Map<String, Store> updated = new HashMap<>(stores);
        updated.put(id, updatedStore);

        saveData(updated, centres);
        stores.put(id, updatedStore);

        return true;
    }

    public boolean removeStore(String storeId) {
        String id = cleanId(storeId);

        if (!stores.containsKey(id)) {
            return false;
        }

        if (storeInUse.test(id)) {
            throw new IllegalStateException("Cannot delete this location while saved records reference it.");
        }

        Map<String, Store> updated = new HashMap<>(stores);
        updated.remove(id);

        saveData(updated, centres);
        stores.remove(id);

        return true;
    }

    public boolean addCentre(DistributionCentre centre) {
        if (centre == null || !valid(centre.getCentreId())
                || !valid(centre.getName())
                || !valid(centre.getLocation())) {
            return false;
        }

        String id = cleanId(centre.getCentreId());

        if (centres.containsKey(id)) {
            return false;
        }

        DistributionCentre newCentre = new DistributionCentre(
                id,
                centre.getName().trim(),
                centre.getLocation().trim()
        );

        Map<String, DistributionCentre> updated = new HashMap<>(centres);
        updated.put(id, newCentre);

        saveData(stores, updated);
        centres.put(id, newCentre);

        return true;
    }

    public DistributionCentre findCentre(String centreId) {
        DistributionCentre centre = centres.get(cleanId(centreId));

        if (centre == null) {
            return null;
        }

        return new DistributionCentre(
                centre.getCentreId(),
                centre.getName(),
                centre.getLocation()
        );
    }

    public List<DistributionCentre> getAllCentres() {
        List<DistributionCentre> result = new ArrayList<>();

        for (DistributionCentre centre : centres.values()) {
            result.add(new DistributionCentre(
                    centre.getCentreId(),
                    centre.getName(),
                    centre.getLocation()
            ));
        }

        return result;
    }

    public int getCentreCount() {
        return centres.size();
    }

    public boolean updateCentre(String centreId, String name, String location) {
        String id = cleanId(centreId);

        if (!centres.containsKey(id) || !valid(name)
                || !valid(location)) {
            return false;
        }

        DistributionCentre updatedCentre = new DistributionCentre(
                id, name.trim(), location.trim()
        );

        Map<String, DistributionCentre> updated = new HashMap<>(centres);
        updated.put(id, updatedCentre);

        saveData(stores, updated);
        centres.put(id, updatedCentre);

        return true;
    }

    public boolean removeCentre(String centreId) {
        String id = cleanId(centreId);

        if (!centres.containsKey(id)) {
            return false;
        }

        if (centreInUse.test(id)) {
            throw new IllegalStateException("Cannot delete this location while saved records reference it.");
        }

        Map<String, DistributionCentre> updated = new HashMap<>(centres);
        updated.remove(id);

        saveData(stores, updated);
        centres.remove(id);

        return true;
    }

    private void loadData() {
        if (!Files.exists(saveFile)) {
            return;
        }

        Properties data = new Properties();

        try (Reader reader = Files.newBufferedReader(
                saveFile, StandardCharsets.UTF_8)) {

            data.load(reader);

            for (String key : data.stringPropertyNames()) {
                if (key.startsWith("store.") && key.endsWith(".name")) {
                    String id = key.substring(6, key.length() - 5);
                    String name = data.getProperty(key);
                    String location = data.getProperty(
                            "store." + id + ".location"
                    );

                    if (valid(id) && valid(name) && valid(location)) {
                        stores.put(id, new Store(id, name, location));
                    }
                }

                if (key.startsWith("centre.") && key.endsWith(".name")) {
                    String id = key.substring(7, key.length() - 5);
                    String name = data.getProperty(key);
                    String location = data.getProperty(
                            "centre." + id + ".location"
                    );

                    if (valid(id) && valid(name) && valid(location)) {
                        centres.put(id, new DistributionCentre(
                                id, name, location
                        ));
                    }
                }
            }

        } catch (IOException e) {
            throw new IllegalStateException(
                    "Unable to load distribution network data", e
            );
        }
    }

    private void saveData(Map<String, Store> updatedStores,
                          Map<String, DistributionCentre> updatedCentres) {

        Properties data = new Properties();

        for (Store store : updatedStores.values()) {
            String key = "store." + store.getStoreId();

            data.setProperty(key + ".name", store.getName());
            data.setProperty(key + ".location", store.getLocation());
        }

        for (DistributionCentre centre : updatedCentres.values()) {
            String key = "centre." + centre.getCentreId();

            data.setProperty(key + ".name", centre.getName());
            data.setProperty(key + ".location", centre.getLocation());
        }

        Path temporary = null;

        try {
            Files.createDirectories(saveFile.toAbsolutePath().getParent());

            temporary = Files.createTempFile(
                    saveFile.toAbsolutePath().getParent(),
                    "network-", ".tmp"
            );

            try (Writer writer = Files.newBufferedWriter(
                    temporary, StandardCharsets.UTF_8)) {
                data.store(writer, "OptiStock distribution network");
            }

            try {
                Files.move(
                        temporary,
                        saveFile,
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE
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
                    "Unable to save distribution network data", e
            );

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
