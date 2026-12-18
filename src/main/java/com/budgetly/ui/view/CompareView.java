package com.budgetly.ui.view;

import com.budgetly.AppContext;
import com.budgetly.model.ComparisonRow;
import com.budgetly.model.MonthComparison;
import com.budgetly.ui.Forms;
import com.budgetly.ui.Tables;
import com.budgetly.ui.UiFormat;
import com.budgetly.util.FxAsync;
import com.budgetly.util.Money;
import javafx.geometry.Pos;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Side-by-side month comparison: summary cards with variance %, a grouped bar chart and a category table. */
public final class CompareView extends VBox {

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);

    private final AppContext ctx;
    private final ComboBox<YearMonth> monthA;
    private final ComboBox<YearMonth> monthB;
    private final HBox statRow = new HBox(16);
    private final VBox chartHolder = new VBox();
    private final TableView<ComparisonRow> table = new TableView<>();

    public CompareView(AppContext ctx) {
        this.ctx = ctx;

        YearMonth now = YearMonth.now();
        List<YearMonth> months = new ArrayList<>();
        for (int i = 0; i < 24; i++) months.add(now.minusMonths(i));
        monthA = Forms.combo(months, MONTH::format);
        monthB = Forms.combo(months, MONTH::format);
        monthA.setMaxWidth(160);
        monthB.setMaxWidth(160);
        monthA.setValue(now.minusMonths(1));
        monthB.setValue(now);
        monthA.valueProperty().addListener((o, old, v) -> reload());
        monthB.valueProperty().addListener((o, old, v) -> reload());

        Label with = new Label("compared with");
        with.getStyleClass().add("muted");
        HBox toolbar = new HBox(12, monthA, with, monthB);
        toolbar.setAlignment(Pos.CENTER_LEFT);

        Label chartTitle = new Label("Spending by category");
        chartTitle.getStyleClass().add("section-title");
        chartHolder.setMinHeight(320);
        VBox chartCard = new VBox(12, chartTitle, chartHolder);
        chartCard.getStyleClass().add("card");

        Label tableTitle = new Label("Category breakdown");
        tableTitle.getStyleClass().add("section-title");
        table.setPrefHeight(300);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("No spending in either month"));
        VBox tableCard = new VBox(12, tableTitle, table);
        tableCard.getStyleClass().add("card");

        VBox content = new VBox(16, toolbar, statRow, chartCard, tableCard);
        getChildren().add(Forms.scroll(content));
        VBox.setVgrow(getChildren().get(0), Priority.ALWAYS);

        ctx.dataVersionProperty().addListener((o, old, v) -> reload());
        reload();
    }

    private void reload() {
        YearMonth a = monthA.getValue();
        YearMonth b = monthB.getValue();
        if (a == null || b == null) return;
        YearMonth current = YearMonth.now();
        FxAsync.run(() -> ctx.analytics.compare(a, b, current), cmp -> {
            if (a.equals(monthA.getValue()) && b.equals(monthB.getValue())) render(cmp);
        });
    }

    private void render(MonthComparison c) {
        statRow.getChildren().setAll(
                stat("Income", c.a().incomeMinor(), c.b().incomeMinor(), c.incomeChangePct(), true),
                stat("Spending", c.a().expenseMinor(), c.b().expenseMinor(), c.expenseChangePct(), false),
                stat("Net savings", c.a().netSavingsMinor(), c.b().netSavingsMinor(), c.netChangePct(), true),
                stat("Closing balance", c.a().closingBalanceMinor(), c.b().closingBalanceMinor(), c.closingChangePct(), true));
        for (var n : statRow.getChildren()) { HBox.setHgrow(n, Priority.ALWAYS); ((VBox) n).setMaxWidth(Double.MAX_VALUE); ((VBox) n).setPrefWidth(10); }

        renderChart(c);

        table.getColumns().clear();
        table.getColumns().add(Tables.column("Category", 200, ComparisonRow::categoryName));
        table.getColumns().add(Tables.money(MONTH.format(c.a().month()), 130, r -> Money.format(r.aMinor()), null));
        table.getColumns().add(Tables.money(MONTH.format(c.b().month()), 130, r -> Money.format(r.bMinor()), null));
        table.getColumns().add(Tables.money("Change", 130,
                r -> (r.changeMinor() > 0 ? "+" : r.changeMinor() < 0 ? "-" : "") + Money.format(Math.abs(r.changeMinor())),
                r -> r.changeMinor() == 0 ? null : (r.changeMinor() > 0 ? "negative" : "positive")));
        table.getColumns().add(Tables.money("Change %", 110, r -> UiFormat.percent(r.variancePct()),
                r -> r.variancePct() == null || r.variancePct() == 0 ? "muted" : (r.variancePct() > 0 ? "negative" : "positive")));
        table.getItems().setAll(c.rows());
    }

    private void renderChart(MonthComparison c) {
        if (c.rows().isEmpty()) {
            Label none = new Label("No spending recorded in either month.");
            none.getStyleClass().addAll("muted", "empty-state");
            chartHolder.getChildren().setAll(none);
            return;
        }
        CategoryAxis x = new CategoryAxis();
        NumberAxis y = new NumberAxis();
        y.setLabel("Amount (₹)");
        BarChart<String, Number> chart = new BarChart<>(x, y);
        chart.getStyleClass().add("compare-chart");
        chart.setAnimated(false);
        chart.setCategoryGap(28);
        chart.setBarGap(4);
        chart.setPrefHeight(320);

        XYChart.Series<String, Number> sa = new XYChart.Series<>();
        sa.setName(MONTH.format(c.a().month()));
        XYChart.Series<String, Number> sb = new XYChart.Series<>();
        sb.setName(MONTH.format(c.b().month()));
        for (ComparisonRow r : c.rows().stream().limit(8).toList()) {
            sa.getData().add(new XYChart.Data<>(r.categoryName(), r.aMinor() / 100.0));
            sb.getData().add(new XYChart.Data<>(r.categoryName(), r.bMinor() / 100.0));
        }
        chart.getData().add(sa);
        chart.getData().add(sb);
        chartHolder.getChildren().setAll(chart);
    }

    /** upIsGood: more income is good, more spending is bad. */
    private VBox stat(String title, long a, long b, Double pct, boolean upIsGood) {
        Label t = new Label(title);
        t.getStyleClass().addAll("muted", "kpi-title");
        Label value = new Label(Money.format(b));
        value.getStyleClass().addAll("stat-value", "numeric");
        Label was = new Label("was " + Money.format(a));
        was.getStyleClass().add("muted");

        Label change = new Label(UiFormat.percent(pct));
        change.getStyleClass().add("numeric");
        if (pct == null || pct == 0) change.getStyleClass().add("muted");
        else change.getStyleClass().add((pct > 0) == upIsGood ? "positive" : "negative");
        change.setStyle("-fx-font-weight: bold;");

        VBox box = new VBox(4, t, value, new HBox(10, change, was));
        box.getStyleClass().addAll("card", "kpi-card");
        return box;
    }
}
