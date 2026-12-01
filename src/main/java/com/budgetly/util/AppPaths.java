package com.budgetly.util;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Decides where the app keeps user data. Windows: %APPDATA%\Budgetly. Elsewhere: ~/.budgetly */
public final class AppPaths {

    private static final String APP_DIR_NAME = "Budgetly";

    private AppPaths() { }

    public static Path dataDirectory() {
        String appData = System.getenv("APPDATA");
        Path dir = (appData != null && !appData.isBlank())
                ? Path.of(appData, APP_DIR_NAME)
                : Path.of(System.getProperty("user.home"), "." + APP_DIR_NAME.toLowerCase());
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot create data directory: " + dir, e);
        }
        return dir;
    }

    public static Path databaseFile() {
        return dataDirectory().resolve("budgetly.db");
    }
}
