package com.budgetly.ui;

import com.budgetly.model.Category;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.math.BigDecimal;
import java.util.List;
import java.util.function.Function;

/** Small builders so every form looks the same. */
public final class Forms {

    private Forms() { }

    public static VBox field(String label, Node input) {
        Label l = new Label(label);
        l.getStyleClass().add("field-label");
        return new VBox(4, l, input);
    }

    public static <T> ComboBox<T> combo(List<T> items, Function<T, String> label) {
        ComboBox<T> box = new ComboBox<>();
        box.getItems().setAll(items);
        box.setMaxWidth(Double.MAX_VALUE);
        box.setConverter(new StringConverter<>() {
            @Override public String toString(T t) { return t == null ? "" : label.apply(t); }
            @Override public T fromString(String s) { return null; }
        });
        return box;
    }

    public static ComboBox<Category> categoryCombo(List<Category> categories) {
        return combo(categories, Category::name);
    }

    public static TextField moneyField(String initial) {
        TextField f = new TextField(initial == null ? "" : initial);
        f.setPromptText("0.00");
        return f;
    }

    /** 12550 -> "125.50": the editable form of an amount. */
    public static String plain(long minor) {
        return BigDecimal.valueOf(minor, 2).toPlainString();
    }

    public static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.strip();
    }

    /** Transparent, theme-friendly scroll container that stretches content to its width. */
    public static ScrollPane scroll(Node content) {
        ScrollPane sp = new ScrollPane(content);
        sp.setFitToWidth(true);
        sp.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        sp.getStyleClass().add("edge-to-edge");
        return sp;
    }
}
