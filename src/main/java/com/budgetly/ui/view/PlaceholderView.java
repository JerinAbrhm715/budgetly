package com.budgetly.ui.view;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.javafx.FontIcon;

/** Stand-in screen for sections whose UI is built in a later phase. */
public final class PlaceholderView extends VBox {

    public PlaceholderView(String icon, String title, String message) {
        getStyleClass().add("card");
        setAlignment(Pos.CENTER);
        setSpacing(10);

        FontIcon fi = new FontIcon(icon);
        fi.setIconSize(40);
        fi.setStyle("-fx-icon-color: -text-muted;");
        Label t = new Label(title);
        t.getStyleClass().add("section-title");
        Label m = new Label(message);
        m.getStyleClass().add("muted");
        m.setWrapText(true);
        m.setMaxWidth(460);
        m.setStyle("-fx-text-alignment: center;");
        getChildren().addAll(fi, t, m);
    }
}
