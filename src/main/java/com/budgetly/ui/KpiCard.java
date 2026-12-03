package com.budgetly.ui;

import com.budgetly.util.AnimationUtil;
import javafx.animation.Animation;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.javafx.FontIcon;

/** A headline number: icon, title and a money value that counts up when it changes. */
public final class KpiCard extends HBox {

    private final Label value = new Label("-");
    private long shownMinor = 0;
    private Animation running;

    public KpiCard(String title, String iconLiteral) {
        getStyleClass().addAll("card", "kpi-card");
        setSpacing(14);
        setAlignment(Pos.CENTER_LEFT);

        FontIcon icon = new FontIcon(iconLiteral);
        icon.setIconSize(18);
        StackPane iconWrap = new StackPane(icon);
        iconWrap.getStyleClass().add("kpi-icon-wrap");

        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().addAll("muted", "kpi-title");
        value.getStyleClass().addAll("kpi-value", "numeric");

        getChildren().addAll(iconWrap, new VBox(2, titleLabel, value));
        AnimationUtil.hoverLift(this);
    }

    public void setValue(long minor) {
        if (running != null) running.stop();
        running = AnimationUtil.countUp(value, shownMinor, minor, 650);
        shownMinor = minor;
        value.getStyleClass().remove("negative");
        if (minor < 0) value.getStyleClass().add("negative");
    }
}
