package com.budgetly.theme;

import com.budgetly.service.SettingsService;
import javafx.scene.Scene;
import javafx.scene.paint.Color;

import java.util.List;

/**
 * How theming works in JavaFX CSS (there is no var() like in web CSS):
 *
 *   1. css/base.css styles every component using "looked-up colours" such as -bg, -surface, -accent.
 *   2. Each theme file (css/theme-*.css) only DEFINES those colours on .root.
 *   3. Switching theme = swapping which theme file is in scene.getStylesheets().
 *   4. Custom colours = an inline style on the root node ("-accent: #ff00aa;"), which beats
 *      the stylesheet, and everything that references -accent updates instantly.
 */
public final class ThemeManager {

    private static final String BASE_CSS = "/css/base.css";

    public static final List<Theme> PRESETS = List.of(
            new Theme("dark-obsidian", "Dark Obsidian", "/css/theme-dark-obsidian.css", "#6C8EF5", "#0F1115"),
            new Theme("minimal-light", "Minimal Light", "/css/theme-minimal-light.css", "#3B6EF5", "#F6F7F9"),
            new Theme("midnight-emerald", "Midnight Emerald", "/css/theme-midnight-emerald.css", "#2DD4A0", "#0B1512"));

    private static final String KEY_THEME = "theme_id";
    private static final String KEY_ACCENT = "custom_accent_hex";
    private static final String KEY_BG = "custom_background_hex";

    private final SettingsService settings;
    private Scene scene;
    private Theme current;
    private String customAccent;      // null = use the preset's accent
    private String customBackground;  // null = use the preset's background

    public ThemeManager(SettingsService settings) {
        this.settings = settings;
        String id = settings.get(KEY_THEME, PRESETS.get(0).id());
        this.current = PRESETS.stream().filter(t -> t.id().equals(id)).findFirst().orElse(PRESETS.get(0));
        this.customAccent = blankToNull(settings.get(KEY_ACCENT, ""));
        this.customBackground = blankToNull(settings.get(KEY_BG, ""));
    }

    /** Call once, after the Scene exists. */
    public void attach(Scene scene) {
        this.scene = scene;
        apply();
    }

    public Theme current() { return current; }

    public String effectiveAccentHex() { return customAccent != null ? customAccent : current.accentHex(); }

    public String effectiveBackgroundHex() { return customBackground != null ? customBackground : current.backgroundHex(); }

    /** Picking a preset also clears any custom colours, so the preset looks exactly as designed. */
    public void setTheme(Theme theme) {
        this.current = theme;
        this.customAccent = null;
        this.customBackground = null;
        settings.set(KEY_THEME, theme.id());
        settings.set(KEY_ACCENT, "");
        settings.set(KEY_BG, "");
        apply();
    }

    public void setCustomAccent(Color color) {
        customAccent = toHex(color);
        settings.set(KEY_ACCENT, customAccent);
        apply();
    }

    public void setCustomBackground(Color color) {
        customBackground = toHex(color);
        settings.set(KEY_BG, customBackground);
        apply();
    }

    public void clearCustom() {
        customAccent = null;
        customBackground = null;
        settings.set(KEY_ACCENT, "");
        settings.set(KEY_BG, "");
        apply();
    }

    // ------------------------------------------------------------------

    private void apply() {
        if (scene == null) return;
        scene.getStylesheets().setAll(url(BASE_CSS), url(current.stylesheet()));
        scene.getRoot().setStyle(inlineStyle());
    }

    private String inlineStyle() {
        StringBuilder css = new StringBuilder();

        if (customAccent != null) {
            Color accent = Color.web(customAccent);
            css.append("-accent: ").append(customAccent).append(";");
            css.append("-accent-text: ").append(luminance(accent) > 0.6 ? "#111111" : "#FFFFFF").append(";");
        }

        if (customBackground != null) {
            Color bg = Color.web(customBackground);
            boolean light = luminance(bg) > 0.5;
            css.append("-bg: ").append(customBackground).append(";");
            css.append("-surface: ").append(toHex(light ? bg.interpolate(Color.WHITE, 0.55) : bg.interpolate(Color.WHITE, 0.05))).append(";");
            css.append("-surface-alt: ").append(toHex(light ? bg.interpolate(Color.BLACK, 0.05) : bg.interpolate(Color.WHITE, 0.10))).append(";");
            css.append("-border: ").append(toHex(light ? bg.interpolate(Color.BLACK, 0.12) : bg.interpolate(Color.WHITE, 0.16))).append(";");
            // keep text readable whatever background was picked
            css.append("-text: ").append(light ? "#1F2328" : "#E8EAED").append(";");
            css.append("-text-muted: ").append(light ? "#5F6368" : "#9AA0A6").append(";");
        }
        return css.toString();
    }

    private static String url(String resource) {
        var u = ThemeManager.class.getResource(resource);
        if (u == null) throw new IllegalStateException("Missing stylesheet: " + resource);
        return u.toExternalForm();
    }

    private static double luminance(Color c) {
        return 0.2126 * c.getRed() + 0.7152 * c.getGreen() + 0.0722 * c.getBlue();
    }

    private static String toHex(Color c) {
        return String.format("#%02X%02X%02X",
                Math.round(c.getRed() * 255), Math.round(c.getGreen() * 255), Math.round(c.getBlue() * 255));
    }

    private static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s;
    }
}
