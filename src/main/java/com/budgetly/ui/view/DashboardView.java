package com.budgetly.ui.view;

import com.budgetly.AppContext;
import com.budgetly.model.BudgetLevel;
import com.budgetly.model.BudgetStatus;
import com.budgetly.model.CategoryTotal;
import com.budgetly.model.LedgerDirection;
import com.budgetly.model.LedgerEntry;
import com.budgetly.model.MonthSummary;
import com.budgetly.model.ReservedExpense;
import com.budgetly.model.Txn;
import com.budgetly.model.TxnFilter;
import com.budgetly.model.TxnKind;
import com.budgetly.ui.Forms;
import com.budgetly.ui.UiFormat;
import com.budgetly.util.FxAsync;
import com.budgetly.util.Money;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Overview: this month's spending breakdown, a 6-month income vs spending trend, recent activity and alerts. */
public final class DashboardView extends VBox {

    private record Data(MonthSummary current, List<MonthSummary> trend, List<Txn> recent, Map<Long, String> names,
                        List<BudgetStatus> budgetAlerts, List<LedgerEntry> overdue, List<ReservedExpense> reserved) { }

    private static final DateTimeFormatter SHORT_MONTH = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH);
    private static final String OTHER_COLOR = "#9AA0A6";

    private final AppContext ctx;
    private final VBox pieHolder = new VBox();
    private final VBox trendHolder = new VBox();
    private final Label pieSubtitle = new Label();
    private final VBox recentBox = new VBox(10);
    private final VBox attentionBox = new VBox(12);

    public DashboardView(AppContext ctx) {
        this.ctx = ctx;

        VBox pieCard = card("Spending this month", pieSubtitle, pieHolder);
        VBox trendCard = card("Income vs spending", null, trendHolder);
        HBox.setHgrow(pieCard, Priority.ALWAYS);
        HBox.setHgrow(trendCard, Priority.ALWAYS);
        pieCard.setPrefWidth(10);
        trendCard.setPrefWidth(10);
        HBox charts = new HBox(16, pieCard, trendCard);

        VBox recentCard = card("Recent transactions", null, recentBox);
        VBox left = new VBox(16, charts, recentCard);
        HBox.setHgrow(left, Priority.ALWAYS);

        VBox attentionCard = card("Needs attention", null, attentionBox);
        attentionCard.setMinWidth(300);
        attentionCard.setPrefWidth(340);
        attentionCard.setMaxHeight(Region.USE_PREF_SIZE);

        HBox layout = new HBox(16, left, attentionCard);
        layout.setAlignment(Pos.TOP_LEFT);
        getChildren().add(Forms.scroll(layout));
        VBox.setVgrow(getChildren().get(0), Priority.ALWAYS);

        ctx.dataVersionProperty().addListener((o, old, now) -> reload());
        reload();
    }

    private void reload() {
        FxAsync.run(() -> {
            YearMonth now = YearMonth.now();
            List<MonthSummary> trend = ctx.analytics.trend(now, 6);
            return new Data(trend.get(trend.size() - 1), trend,
                    ctx.txns.search(TxnFilter.all()).stream().limit(6).toList(),
                    ctx.txns.categoryNames(),
                    ctx.budgets.alerts(now),
                    ctx.ledger.overdue(LocalDate.now()),
                    ctx.reserved.listActive());
        }, this::render);
    }

    // ------------------------------------------------------------------ rendering

    private void render(Data d) {
        renderPie(d.current());
        renderTrend(d.trend());
        renderRecent(d);
        renderAttention(d);
    }

    private void renderPie(MonthSummary m) {
        pieSubtitle.setText(Money.format(m.expenseMinor()));
        if (m.expenseCategories().isEmpty()) {
            pieHolder.getChildren().setAll(empty("No spending recorded this month yet."));
            return;
        }
        // top 6 categories + everything else grouped
        List<CategoryTotal> top = new ArrayList<>(m.expenseCategories().stream().limit(6).toList());
        long rest = m.expenseCategories().stream().skip(6).mapToLong(CategoryTotal::totalMinor).sum();
        if (rest > 0) top.add(new CategoryTotal(-1, "Everything else", OTHER_COLOR, rest));

        PieChart pie = new PieChart();
        pie.setLabelsVisible(false);
        pie.setLegendVisible(false);
        pie.setAnimated(false);
        pie.setStartAngle(90);
        pie.setPrefSize(210, 210);
        pie.setMinSize(210, 210);
        pie.setMaxSize(210, 210);

        VBox legend = new VBox(8);
        legend.setAlignment(Pos.CENTER_LEFT);
        for (CategoryTotal c : top) {
            PieChart.Data slice = new PieChart.Data(c.categoryName(), c.totalMinor());
            pie.getData().add(slice);
            colorSlice(slice, c.colorHex());

            Label name = new Label(c.categoryName());
            Label amount = new Label(Money.format(c.totalMinor()));
            amount.getStyleClass().addAll("muted", "numeric");
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            HBox row = new HBox(8, new Circle(5, Color.web(c.colorHex())), name, spacer, amount);
            row.setAlignment(Pos.CENTER_LEFT);
            legend.getChildren().add(row);
        }
        HBox.setHgrow(legend, Priority.ALWAYS);
        HBox box = new HBox(18, pie, legend);
        box.setAlignment(Pos.CENTER_LEFT);
        pieHolder.getChildren().setAll(box);
    }

    /** A pie slice's Node only exists after layout, so colour it when it appears. */
    private void colorSlice(PieChart.Data slice, String hex) {
        String css = "-fx-pie-color: " + hex + ";";
        if (slice.getNode() != null) slice.getNode().setStyle(css);
        slice.nodeProperty().addListener((o, old, node) -> { if (node != null) node.setStyle(css); });
    }

    private void renderTrend(List<MonthSummary> months) {
        CategoryAxis x = new CategoryAxis();
        NumberAxis y = new NumberAxis();
        BarChart<String, Number> chart = new BarChart<>(x, y);
        chart.getStyleClass().add("trend-chart");
        chart.setAnimated(false);
        chart.setPrefHeight(230);
        chart.setCategoryGap(18);
        chart.setBarGap(3);

        XYChart.Series<String, Number> income = new XYChart.Series<>();
        income.setName("Income");
        XYChart.Series<String, Number> spending = new XYChart.Series<>();
        spending.setName("Spending");
        for (MonthSummary m : months) {
            String label = SHORT_MONTH.format(m.month());
            income.getData().add(new XYChart.Data<>(label, m.incomeMinor() / 100.0));
            spending.getData().add(new XYChart.Data<>(label, m.expenseMinor() / 100.0));
        }
        chart.getData().add(income);
        chart.getData().add(spending);
        trendHolder.getChildren().setAll(chart);
    }

    private void renderRecent(Data d) {
        recentBox.getChildren().clear();
        if (d.recent().isEmpty()) recentBox.getChildren().add(empty("No transactions yet. Press Ctrl+N to add your first one."));
        for (Txn t : d.recent()) {
            Label date = new Label(UiFormat.date(t.date()));
            date.getStyleClass().add("muted");
            date.setMinWidth(96);
            String name = d.names().getOrDefault(t.categoryId(), "?");
            Label what = new Label(t.note() == null || t.note().isBlank() ? name : name + "  ·  " + t.note());
            Label amount = new Label(UiFormat.signed(t));
            amount.getStyleClass().addAll("numeric", t.kind() == TxnKind.INCOME ? "positive" : "negative");
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            HBox r = new HBox(10, date, what, spacer, amount);
            r.getStyleClass().add("row-separator");
            recentBox.getChildren().add(r);
        }
    }

    private void renderAttention(Data d) {
        attentionBox.getChildren().clear();
        for (BudgetStatus b : d.budgetAlerts()) {
            boolean over = b.level() == BudgetLevel.OVER;
            attentionBox.getChildren().add(item(over ? "negative" : "warning-text",
                    b.categoryName() + (over ? ": over budget" : ": " + Math.round(b.ratio() * 100) + "% of budget used"),
                    Money.format(b.spentMinor()) + " of " + Money.format(b.limitMinor())));
        }
        for (LedgerEntry e : d.overdue()) {
            String text = e.direction() == LedgerDirection.PAYABLE
                    ? "Overdue: you owe " + e.personName() : "Overdue: " + e.personName() + " owes you";
            attentionBox.getChildren().add(item("negative", text,
                    Money.format(e.remainingMinor()) + "  ·  due " + UiFormat.date(e.dueDate())));
        }
        for (ReservedExpense r : d.reserved().stream().limit(4).toList()) {
            String when = r.plannedDate() == null ? "no date" : UiFormat.date(r.plannedDate());
            attentionBox.getChildren().add(item(null, "Reserved: " + r.title(), Money.format(r.amountMinor()) + "  ·  " + when));
        }
        if (attentionBox.getChildren().isEmpty()) attentionBox.getChildren().add(empty("All clear. No budget alerts, overdue IOUs or reservations."));
    }

    // ------------------------------------------------------------------ helpers

    private VBox card(String title, Label subtitle, Node content) {
        Label t = new Label(title);
        t.getStyleClass().add("section-title");
        HBox head = new HBox(10, t);
        head.setAlignment(Pos.CENTER_LEFT);
        if (subtitle != null) {
            subtitle.getStyleClass().addAll("muted", "numeric");
            head.getChildren().add(subtitle);
        }
        VBox box = new VBox(14, head, content);
        box.getStyleClass().add("card");
        box.setPadding(new Insets(18));
        return box;
    }

    private VBox item(String titleStyle, String title, String detail) {
        Label t = new Label(title);
        if (titleStyle != null) t.getStyleClass().add(titleStyle);
        Label d = new Label(detail);
        d.getStyleClass().add("muted");
        return new VBox(2, t, d);
    }

    private Label empty(String text) {
        Label l = new Label(text);
        l.getStyleClass().addAll("muted", "empty-state");
        l.setWrapText(true);
        return l;
    }
}
