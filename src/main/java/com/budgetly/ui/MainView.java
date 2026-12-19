package com.budgetly.ui;

import com.budgetly.AppContext;
import com.budgetly.model.BalanceSummary;
import com.budgetly.ui.view.BudgetsView;
import com.budgetly.ui.view.CompareView;
import com.budgetly.ui.view.DashboardView;
import com.budgetly.ui.view.LedgerView;
import com.budgetly.ui.view.PlannedView;
import com.budgetly.ui.view.ReportsView;
import com.budgetly.ui.view.SettingsView;
import com.budgetly.ui.view.TransactionsView;
import com.budgetly.util.AnimationUtil;
import com.budgetly.util.FxAsync;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.javafx.FontIcon;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** The window's root: sidebar + header + KPI cards + switchable content, with the quick-add overlay on top. */
public final class MainView extends StackPane {

    private final AppContext ctx;
    private final ViewRouter router = new ViewRouter();
    private final Sidebar sidebar;
    private final QuickAddPanel quickAdd;
    private final Label titleLabel = new Label("Dashboard");

    private final KpiCard totalCard = new KpiCard("Total Balance", "fas-wallet");
    private final KpiCard safeCard = new KpiCard("Safe to Spend", "fas-shield-alt");
    private final KpiCard oweCard = new KpiCard("I Owe", "fas-arrow-up");
    private final KpiCard owedCard = new KpiCard("Owed to Me", "fas-arrow-down");

    public MainView(AppContext ctx) {
        this.ctx = ctx;
        getStyleClass().add("app-root");

        List<NavItem> items = List.of(
                new NavItem("dashboard", "Dashboard", "fas-th-large"),
                new NavItem("transactions", "Transactions", "fas-exchange-alt"),
                new NavItem("ledger", "Ledger", "fas-handshake"),
                new NavItem("planned", "Planned", "fas-calendar-check"),
                new NavItem("budgets", "Budgets", "fas-chart-pie"),
                new NavItem("compare", "Compare", "fas-chart-bar"),
                new NavItem("reports", "Reports", "fas-file-export"),
                new NavItem("settings", "Settings", "fas-cog"));

        router.register("dashboard", () -> new DashboardView(ctx));
        router.register("transactions", () -> new TransactionsView(ctx));
        router.register("ledger", () -> new LedgerView(ctx));
        router.register("planned", () -> new PlannedView(ctx));
        router.register("budgets", () -> new BudgetsView(ctx));
        router.register("compare", () -> new CompareView(ctx));
        router.register("reports", () -> new ReportsView(ctx));
        router.register("settings", () -> new SettingsView(ctx));

        sidebar = new Sidebar(items, item -> {
            titleLabel.setText(item.title());
            router.show(item.id());
        });

        quickAdd = new QuickAddPanel(ctx);

        BorderPane shell = new BorderPane();
        shell.setLeft(sidebar);
        shell.setTop(new VBox(16, buildHeader(), buildKpiRow()));
        StackPane content = router.host();
        content.setPadding(new Insets(0, 24, 24, 24));
        shell.setCenter(content);
        BorderPane.setMargin(shell.getTop(), new Insets(20, 24, 16, 24));

        getChildren().addAll(shell, quickAdd);

        ctx.dataVersionProperty().addListener((obs, old, now) -> refreshKpis());
        refreshKpis();
        sidebar.select("dashboard");
        AnimationUtil.staggerIn(List.of(totalCard, safeCard, oweCard, owedCard));
    }

    public void openQuickAdd() { quickAdd.open(); }

    public void closeQuickAdd() { quickAdd.close(); }

    public boolean isQuickAddOpen() { return quickAdd.isOpen(); }

    public void toggleSidebar() { sidebar.toggleCollapsed(); }

    // ------------------------------------------------------------------

    private HBox buildHeader() {
        titleLabel.getStyleClass().add("header-title");

        Label date = new Label(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.ENGLISH).format(LocalDate.now()));
        date.getStyleClass().add("muted");
        VBox titles = new VBox(2, titleLabel, date);

        Button add = new Button("Add transaction");
        add.setGraphic(new FontIcon("fas-plus"));
        add.getStyleClass().add("primary-button");
        add.setTooltip(new Tooltip("Ctrl+N"));
        add.setOnAction(e -> openQuickAdd());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox header = new HBox(titles, spacer, add);
        header.setAlignment(Pos.CENTER_LEFT);
        return header;
    }

    private HBox buildKpiRow() {
        HBox row = new HBox(16, totalCard, safeCard, oweCard, owedCard);
        for (KpiCard c : List.of(totalCard, safeCard, oweCard, owedCard)) {
            HBox.setHgrow(c, Priority.ALWAYS);
            c.setMaxWidth(Double.MAX_VALUE);
            c.setPrefWidth(10);   // equal widths: all four share the space evenly
        }
        return row;
    }

    private void refreshKpis() {
        FxAsync.run(ctx.balance::summary, (BalanceSummary s) -> {
            totalCard.setValue(s.totalBalanceMinor());
            safeCard.setValue(s.safeToSpendMinor());
            oweCard.setValue(s.payablesMinor());
            owedCard.setValue(s.receivablesMinor());
        });
    }
}
