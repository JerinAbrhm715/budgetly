package com.budgetly.ui;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.geometry.Pos;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;

import java.util.function.Function;

/** One-liner table columns: the cell gets the whole row object, so text and colour can depend on any field. */
public final class Tables {

    private Tables() { }

    /**
     * @param text  cell text for a row
     * @param style optional CSS class for a row (e.g. "negative"); may be null or return null
     */
    public static <T> TableColumn<T, T> column(String title, double width, Function<T, String> text,
                                               Function<T, String> style, Pos align) {
        TableColumn<T, T> col = new TableColumn<>(title);
        col.setPrefWidth(width);
        col.setCellValueFactory(cd -> new ReadOnlyObjectWrapper<>(cd.getValue()));
        col.setCellFactory(c -> new TableCell<>() {
            private String appliedStyle;

            @Override
            protected void updateItem(T row, boolean empty) {
                super.updateItem(row, empty);
                if (appliedStyle != null) {
                    getStyleClass().remove(appliedStyle);
                    appliedStyle = null;
                }
                if (empty || row == null) {
                    setText(null);
                    return;
                }
                setText(text.apply(row));
                String s = style == null ? null : style.apply(row);
                if (s != null) {
                    getStyleClass().add(s);
                    appliedStyle = s;
                }
                setAlignment(align);
            }
        });
        return col;
    }

    public static <T> TableColumn<T, T> column(String title, double width, Function<T, String> text) {
        return column(title, width, text, null, Pos.CENTER_LEFT);
    }

    public static <T> TableColumn<T, T> money(String title, double width, Function<T, String> text,
                                              Function<T, String> style) {
        return column(title, width, text, style, Pos.CENTER_RIGHT);
    }
}
