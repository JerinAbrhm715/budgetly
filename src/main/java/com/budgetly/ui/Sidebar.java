package com.budgetly.ui;

import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Collapsible navigation. The width is animated; collapsed mode shows icons only. */
public final class Sidebar extends VBox {

    private static final double EXPANDED_WIDTH = 232;
    private static final double COLLAPSED_WIDTH = 72;

    private final DoubleProperty width = new SimpleDoubleProperty(EXPANDED_WIDTH);
    private final ToggleGroup group = new ToggleGroup();
    private final Map<String, ToggleButton> buttonsById = new HashMap<>();
    private final Map<ToggleButton, NavItem> itemsByButton = new HashMap<>();
    private final Label brand = new Label("Budgetly");
    private boolean collapsed;
    private Timeline animation;

    public Sidebar(List<NavItem> items, Consumer<NavItem> onSelect) {
        getStyleClass().add("sidebar");
        setSpacing(6);
        setPadding(new Insets(16, 12, 16, 12));
        applyWidth(EXPANDED_WIDTH);
        width.addListener((obs, old, w) -> applyWidth(w.doubleValue()));

        Button toggle = new Button();
        toggle.setGraphic(new FontIcon("fas-bars"));
        toggle.getStyleClass().add("icon-button");
        toggle.setTooltip(new Tooltip("Collapse sidebar (Ctrl+B)"));
        toggle.setOnAction(e -> toggleCollapsed());
        brand.getStyleClass().add("brand-label");
        HBox brandRow = new HBox(10, toggle, brand);
        brandRow.setAlignment(Pos.CENTER_LEFT);
        brandRow.setPadding(new Insets(0, 0, 14, 0));
        getChildren().add(brandRow);

        for (NavItem item : items) {
            FontIcon icon = new FontIcon(item.icon());
            icon.setIconSize(16);
            ToggleButton b = new ToggleButton(item.title(), icon);
            b.setToggleGroup(group);
            b.getStyleClass().add("nav-button");
            b.setMaxWidth(Double.MAX_VALUE);
            b.setTooltip(new Tooltip(item.title()));
            buttonsById.put(item.id(), b);
            itemsByButton.put(b, item);
            getChildren().add(b);
        }

        // A ToggleGroup lets you un-select the selected button by clicking it; we never want that.
        group.selectedToggleProperty().addListener((obs, old, now) -> {
            if (now == null) {
                if (old != null) old.setSelected(true);
            } else {
                onSelect.accept(itemsByButton.get((ToggleButton) now));
            }
        });
    }

    public void select(String id) {
        ToggleButton b = buttonsById.get(id);
        if (b != null) b.setSelected(true);
    }

    public void toggleCollapsed() {
        setCollapsed(!collapsed);
    }

    public void setCollapsed(boolean collapse) {
        if (collapse == collapsed) return;
        collapsed = collapse;
        if (animation != null) animation.stop();

        if (!collapse) showLabels(true);   // expanding: bring text back immediately, width grows around it

        animation = new Timeline(new KeyFrame(Duration.millis(220),
                new KeyValue(width, collapse ? COLLAPSED_WIDTH : EXPANDED_WIDTH, Interpolator.EASE_BOTH)));
        animation.setOnFinished(e -> {
            if (collapse) showLabels(false);  // collapsing: hide text only once it has shrunk
        });
        animation.play();
    }

    private void showLabels(boolean show) {
        brand.setVisible(show);
        brand.setManaged(show);
        for (ToggleButton b : buttonsById.values()) {
            b.setContentDisplay(show ? ContentDisplay.LEFT : ContentDisplay.GRAPHIC_ONLY);
            b.setAlignment(show ? Pos.CENTER_LEFT : Pos.CENTER);
        }
    }

    private void applyWidth(double w) {
        setMinWidth(w);
        setPrefWidth(w);
        setMaxWidth(w);
    }
}
