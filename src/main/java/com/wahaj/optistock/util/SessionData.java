package com.wahaj.optistock.util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class SessionData {

    private static final Path folder = createFolder();

    private SessionData() {
    }

    public static Path file(String name) {
        return folder.resolve(name);
    }

    public static boolean hasSavedData() {
        String[] names = {
            "products.properties",
            "network.properties",
            "stock.properties",
            "requests.properties",
            "demand-history.properties",
            "allocation-pending.properties"
        };

        for (String name : names) {
            if (Files.exists(file(name))) {
                return true;
            }
        }
        return false;
    }

    private static Path createFolder() {
        try {
            return Files.createDirectories(Path.of("data").toAbsolutePath().normalize());
        } catch (IOException e) {
            throw new IllegalStateException("Cannot create OptiStock data folder", e);
        }
    }
}
