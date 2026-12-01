package com.budgetly;

/**
 * Plain entry point that does NOT extend Application.
 * Needed so the app also starts from a fat JAR / jpackage when JavaFX is on the classpath.
 */
public final class Launcher {
    private Launcher() { }

    public static void main(String[] args) {
        App.main(args);
    }
}
