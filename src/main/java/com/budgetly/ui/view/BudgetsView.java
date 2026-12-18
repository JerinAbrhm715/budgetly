package com.budgetly.ui.view;

import com.budgetly.AppContext;
import com.budgetly.model.BudgetLevel;
import com.budgetly.model.BudgetStatus;
import com.budgetly.model.Category;
import com.budgetly.model.TxnKind;
import com.budgetly.ui.Dialogs;
import com.budgetly.ui.FormDialog;
import com.budgetly.ui.Forms;
import com.budgetly.util.AnimationUtil;
import com.budgetly.util.FxAsync;
import com.budgetly.util.Money;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import org.kordamp.ikonli.javafx.FontIcon;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** Monthly limits per category with animated progress bars and an overspending banner. */
public final class BudgetsView extends VBox {

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH);

    private final AppContext ctx;
    private final VBox list = new VBox(12);
    private final VBox banner = new VBox(4);
    private final Label monthLabel = new Label();
    private YearMonth month = YearMonth.now();

    public BudgetsView(AppContext ctx) {
        this.ctx = ctx;

        Button prev = nav("fas-chevron-left", -1);
        Button next = nav("fas-chevron-right", +1);
        monthLabel.getStyleClass().add("section-title");
        monthLabel.setMinWidth(150);
        monthLabel.setAlignment(Pos.CENTER);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Button add = new Button("Set budget");
        add.getStyleClass().add("primary-button");
        add.setOnAction(e -> openDialog(null));
        HBox toolbar = new HBox(8, prev, monthLabel, next, spacer, add);
        toolbar.setAlignment(Pos.CENTER_LEFT);

        banner.getStyleClass().add("alert-banner");
        banner.setManaged(false);
        banner.setVisible(false);

        VBox content = new VBox(16, toolbar, banner, list);
        getChildren().add(Forms.scroll(content));
        VBox.setVgrow(getChildren().get(0), Priority.ALWAYS);

        ctx.dataVersionProperty().addListener((o, old, now) -> reload());
        reload();
    }

    private Button nav(String icon, int delta) {
        Button b = new Button();
        b.setGraphic(new FontIcon(icon));
        b.getStyleClass().add("icon-button");
        b.setOnAction(e -> { month = month.plusMonths(delta); reload(); });
        return b;
    }

    private void reload() {
        YearMonth m = month;
        monthLabel.setText(MONTH.format(m));
        FxAsync.run(() -> ctx.budgets.statuses(m), rows -> { if (m.equals(month)) render(rows); });
    }

    private void render(List<BudgetStatus> rows) {
        list.getChildren().clear();

        List<BudgetStatus> problems = rows.stream().filter(r -> r.level() != BudgetLevel.OK).toList();
        banner.getChildren().clear();
        banner.setManaged(!problems.isEmpty());
        banner.setVisible(!problems.isEmpty());
        if (!problems.isEmpty()) {
            Label head = new Label(problems.size() == 1 ? "1 budget needs attention" : problems.size() + " budgets need attention");
            head.getStyleClass().add("section-title");
            banner.getChildren().add(head);
            for (BudgetStatus p : problems) {
                String text = p.level() == BudgetLevel.OVER
                        ? p.categoryName() + ": over by " + Money.format(-p.remainingMinor())
                        : p.categoryName() + ": " + Math.round(p.ratio() * 100) + "% used, " + Money.format(p.remainingMinor()) + " left";
                banner.getChildren().add(new Label(text));
            }
        }

        if (rows.isEmpty()) {
            Label empty = new Label("No budgets yet. Click \"Set budget\" to cap monthly spending for a category.");
            empty.getStyleClass().addAll("muted", "empty-state");
            empty.setWrapText(true);
            list.getChildren().add(empty);
            return;
        }
        for (BudgetStatus s : rows) list.getChildren().add(row(s));
    }

    private HBox row(BudgetStatus s) {
        Circle dot = new Circle(6, Color.web(s.colorHex()));
        Label name = new Label(s.categoryName());
        name.setStyle("-fx-font-weight: bold;");
        String detailText = s.level() == BudgetLevel.OVER
                ? Money.format(s.spentMinor()) + " of " + Money.format(s.limitMinor()) + "  ·  over by " + Money.format(-s.remainingMinor())
                : Money.format(s.spentMinor()) + " of " + Money.format(s.limitMinor()) + "  ·  " + Money.format(s.remainingMinor()) + " left";
        Label detail = new Label(detailText);
        detail.getStyleClass().add(s.level() == BudgetLevel.OVER ? "negative" : "muted");
        VBox text = new VBox(3, new HBox(8, dot, name), detail);
        text.setMinWidth(260);
        text.setPrefWidth(260);

        ProgressBar bar = new ProgressBar(0);
        bar.setMaxWidth(Double.MAX_VALUE);
        bar.setPrefHeight(14);
        bar.getStyleClass().add(switch (s.level()) {
            case OK -> "level-ok";
            case WARNING -> "level-warning";
            case OVER -> "level-over";
        });
        HBox.setHgrow(bar, Priority.ALWAYS);
        AnimationUtil.animateProgress(bar, Math.min(1.0, s.ratio()), 700);   // fills up smoothly

        Label pct = new Label(Math.round(s.ratio() * 100) + "%");
        pct.getStyleClass().addAll("numeric", s.level() == BudgetLevel.OVER ? "negative" : "muted");
        pct.setMinWidth(52);
        pct.setAlignment(Pos.CENTER_RIGHT);

        Button edit = iconButton("fas-pen");
        edit.setOnAction(e -> openDialog(s));
        Button remove = iconButton("fas-trash");
        remove.setOnAction(e -> {
            if (!Dialogs.confirm(this, "Remove the budget for " + s.categoryName() + "?")) return;
            FxAsync.run(() -> { ctx.budgets.remove(s.categoryId()); return Boolean.TRUE; },
                    ok -> ctx.notifyDataChanged(), err -> Dialogs.error(this, err.getMessage()));
        });

        HBox row = new HBox(14, text, bar, pct, edit, remove);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("card");
        return row;
    }

    private Button iconButton(String icon) {
        Button b = new Button();
        b.setGraphic(new FontIcon(icon));
        b.getStyleClass().add("icon-button");
        return b;
    }

    /** existing == null creates a new budget; otherwise edits that category's budget. */
    private void openDialog(BudgetStatus existing) {
        FxAsync.run(() -> ctx.txns.categories(TxnKind.EXPENSE), cats -> {
            ComboBox<Category> category = Forms.categoryCombo(cats);
            if (existing != null) {
                cats.stream().filter(c -> c.id() == existing.categoryId()).findFirst()
                        .ifPresent(c -> category.getSelectionModel().select(c));
                category.setDisable(true);
            } else {
                category.setPromptText("Choose a category");
            }
            TextField limit = Forms.moneyField(existing == null ? null : Forms.plain(existing.limitMinor()));
            TextField alert = new TextField(existing == null ? "80" : Integer.toString(existing.alertAtPct()));

            Label help = new Label("The same monthly limit applies to every month.");
            help.getStyleClass().add("muted");
            VBox form = new VBox(10, help, Forms.field("Category", category), Forms.field("Monthly limit", limit),
                    Forms.field("Warn me at (% of limit)", alert));

            FormDialog.show(this, existing == null ? "Set budget" : "Edit budget", form, "Save", () -> {
                if (category.getValue() == null) throw new IllegalArgumentException("Pick a category");
                int pct;
                try {
                    pct = Integer.parseInt(alert.getText().strip());
                } catch (NumberFormatException ex) {
                    throw new IllegalArgumentException("Warning level must be a whole number between 1 and 100");
                }
                ctx.budgets.set(category.getValue().id(), Money.parse(limit.getText()), pct);
            }, ctx::notifyDataChanged);
        });
    }
}
