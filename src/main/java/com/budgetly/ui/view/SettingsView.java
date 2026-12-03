package com.budgetly.ui.view;

import com.budgetly.AppContext;
import com.budgetly.theme.Theme;
import com.budgetly.theme.ThemeManager;
import com.budgetly.util.FxAsync;
import com.budgetly.util.Money;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.math.BigDecimal;

public final class SettingsView extends VBox {

    private final AppContext ctx;
    private final ThemeManager theme;
    private final ToggleGroup themeGroup = new ToggleGroup();
    private final ColorPicker accentPicker = new ColorPicker();
    private final ColorPicker backgroundPicker = new ColorPicker();
    private boolean updatingPickers = false;

    public SettingsView(AppContext ctx) {
        this.ctx = ctx;
        this.theme = ctx.theme;
        setSpacing(16);
        getChildren().addAll(appearanceCard(), moneyCard());
        syncPickers();
    }

    // ------------------------------------------------------------------ appearance

    private VBox appearanceCard() {
        Label title = new Label("Appearance");
        title.getStyleClass().add("section-title");

        HBox presets = new HBox(8);
        for (Theme t : ThemeManager.PRESETS) {
            ToggleButton b = new ToggleButton(t.displayName());
            b.getStyleClass().add("segment-button");
            b.setToggleGroup(themeGroup);
            b.setUserData(t);
            if (t.id().equals(theme.current().id())) b.setSelected(true);
            presets.getChildren().add(b);
        }
        themeGroup.selectedToggleProperty().addListener((obs, old, now) -> {
            if (now == null) {
                if (old != null) old.setSelected(true);
            } else {
                theme.setTheme((Theme) now.getUserData());
                syncPickers();
            }
        });

        accentPicker.setOnAction(e -> { if (!updatingPickers) theme.setCustomAccent(accentPicker.getValue()); });
        backgroundPicker.setOnAction(e -> { if (!updatingPickers) theme.setCustomBackground(backgroundPicker.getValue()); });

        Button reset = new Button("Reset custom colours");
        reset.getStyleClass().add("ghost-button");
        reset.setOnAction(e -> { theme.clearCustom(); syncPickers(); });

        HBox custom = new HBox(12, labelled("Accent colour", accentPicker),
                labelled("Background colour", backgroundPicker), reset);
        custom.setAlignment(Pos.BOTTOM_LEFT);

        VBox card = new VBox(14, title, fieldLabel("Theme"), presets, fieldLabel("Customize"), custom);
        card.getStyleClass().add("card");
        return card;
    }

    private void syncPickers() {
        updatingPickers = true;
        accentPicker.setValue(Color.web(theme.effectiveAccentHex()));
        backgroundPicker.setValue(Color.web(theme.effectiveBackgroundHex()));
        updatingPickers = false;
    }

    // ------------------------------------------------------------------ money

    private VBox moneyCard() {
        Label title = new Label("Starting balance");
        title.getStyleClass().add("section-title");
        Label help = new Label("The cash you already had when you started using Budgetly. "
                + "It is the base for your Total Balance.");
        help.getStyleClass().add("muted");
        help.setWrapText(true);

        TextField field = new TextField();
        field.setPrefWidth(200);
        field.setPromptText("0.00");
        Label status = new Label();
        status.getStyleClass().add("muted");

        FxAsync.run(ctx.balance::openingBalance,
                minor -> field.setText(BigDecimal.valueOf(minor, 2).toPlainString()));

        Button save = new Button("Save");
        save.getStyleClass().add("primary-button");
        Runnable doSave = () -> {
            status.getStyleClass().remove("error-label");
            long minor;
            try {
                minor = Money.parse(field.getText());
            } catch (IllegalArgumentException ex) {
                status.setText("Enter a valid amount");
                status.getStyleClass().add("error-label");
                return;
            }
            FxAsync.run(() -> { ctx.balance.setOpeningBalance(minor); return Boolean.TRUE; },
                    ok -> { ctx.notifyDataChanged(); status.setText("Saved"); });
        };
        save.setOnAction(e -> doSave.run());
        field.setOnAction(e -> doSave.run());

        HBox row = new HBox(10, field, save, status);
        row.setAlignment(Pos.CENTER_LEFT);

        VBox card = new VBox(12, title, help, row);
        card.getStyleClass().add("card");
        return card;
    }

    // ------------------------------------------------------------------

    private VBox labelled(String text, javafx.scene.Node node) {
        return new VBox(4, fieldLabel(text), node);
    }

    private Label fieldLabel(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("field-label");
        return l;
    }
}
