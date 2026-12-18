package com.budgetly.ui.view;

import com.budgetly.AppContext;
import com.budgetly.model.Category;
import com.budgetly.model.Frequency;
import com.budgetly.model.RecurringRule;
import com.budgetly.model.ReservedExpense;
import com.budgetly.model.TxnKind;
import com.budgetly.ui.Dialogs;
import com.budgetly.ui.FormDialog;
import com.budgetly.ui.Forms;
import com.budgetly.ui.Tables;
import com.budgetly.ui.UiFormat;
import com.budgetly.util.FxAsync;
import com.budgetly.util.Money;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Reserved (protected) money for planned spending, plus recurring rules that create transactions automatically. */
public final class PlannedView extends VBox {

    private record Data(List<ReservedExpense> reserved, long reservedTotal,
                        List<RecurringRule> rules, Map<Long, String> names) { }

    private final AppContext ctx;
    private final TableView<ReservedExpense> reservedTable = new TableView<>();
    private final TableView<RecurringRule> ruleTable = new TableView<>();
    private final Label reservedTotalLabel = new Label();
    private final Button spentButton = new Button("Mark as spent");
    private final Button cancelReservationButton = new Button("Cancel reservation");
    private final Button pauseButton = new Button("Pause / Resume");
    private final Button deleteRuleButton = new Button("Delete rule");
    private Map<Long, String> names = Map.of();

    public PlannedView(AppContext ctx) {
        this.ctx = ctx;
        VBox content = new VBox(16, reservedCard(), recurringCard());
        VBox.setVgrow(content, Priority.ALWAYS);
        getChildren().add(Forms.scroll(content));
        ctx.dataVersionProperty().addListener((o, old, now) -> reload());
        reload();
    }

    // ------------------------------------------------------------------ reserved

    private VBox reservedCard() {
        Label title = new Label("Reserved for future spending");
        title.getStyleClass().add("section-title");
        reservedTotalLabel.getStyleClass().add("muted");
        Button add = primary("Reserve money", this::openReserve);
        HBox header = header(title, reservedTotalLabel, add);

        reservedTable.getColumns().add(Tables.column("What", 220, ReservedExpense::title));
        reservedTable.getColumns().add(Tables.column("Planned for", 130, r -> r.plannedDate() == null ? "-" : UiFormat.date(r.plannedDate())));
        reservedTable.getColumns().add(Tables.column("Category", 160,
                r -> r.categoryId() == null ? "-" : names.getOrDefault(r.categoryId(), "?")));
        reservedTable.getColumns().add(Tables.money("Amount", 130, r -> Money.format(r.amountMinor()), null));
        sizeTable(reservedTable, "Nothing reserved. Lock money away for bills, trips or purchases so you don't spend it by accident.");

        spentButton.getStyleClass().add("ghost-button");
        cancelReservationButton.getStyleClass().add("ghost-button");
        spentButton.setDisable(true);
        cancelReservationButton.setDisable(true);
        reservedTable.getSelectionModel().selectedItemProperty().addListener((o, old, sel) -> {
            spentButton.setDisable(sel == null);
            cancelReservationButton.setDisable(sel == null);
        });
        spentButton.setOnAction(e -> withSelected(reservedTable, this::openMarkSpent));
        cancelReservationButton.setOnAction(e -> withSelected(reservedTable, this::cancelReservation));

        VBox card = new VBox(14, header, reservedTable, new HBox(10, spentButton, cancelReservationButton));
        card.getStyleClass().add("card");
        return card;
    }

    private void openReserve() {
        FxAsync.run(() -> ctx.txns.categories(TxnKind.EXPENSE), cats -> {
            TextField title = new TextField();
            title.setPromptText("e.g. Goa trip, Laptop, Insurance");
            TextField amount = Forms.moneyField(null);
            DatePicker planned = new DatePicker();
            planned.setMaxWidth(Double.MAX_VALUE);
            ComboBox<Category> category = Forms.categoryCombo(cats);
            category.setPromptText("Optional");
            TextField note = new TextField();

            VBox form = new VBox(10, Forms.field("What is it for?", title), Forms.field("Amount to reserve", amount),
                    Forms.field("Planned date (optional)", planned), Forms.field("Category (optional)", category),
                    Forms.field("Note (optional)", note));
            FormDialog.show(this, "Reserve money", form, "Reserve", () ->
                    ctx.reserved.reserve(title.getText(), Money.parse(amount.getText()), planned.getValue(),
                            category.getValue() == null ? null : category.getValue().id(),
                            Forms.blankToNull(note.getText())),
                    ctx::notifyDataChanged);
        });
    }

    private void openMarkSpent(ReservedExpense r) {
        TextField amount = Forms.moneyField(Forms.plain(r.amountMinor()));
        DatePicker date = new DatePicker(LocalDate.now());
        date.setMaxWidth(Double.MAX_VALUE);
        Label info = new Label("\"" + r.title() + "\" will become a real expense and the reservation is released.");
        info.getStyleClass().add("muted");
        info.setWrapText(true);
        VBox form = new VBox(10, info, Forms.field("Actual amount spent", amount), Forms.field("Date", date));
        FormDialog.show(this, "Mark as spent", form, "Confirm", () ->
                ctx.reserved.markSpent(r.id(), date.getValue(), null, Money.parse(amount.getText())),
                ctx::notifyDataChanged);
    }

    private void cancelReservation(ReservedExpense r) {
        if (!Dialogs.confirm(this, "Cancel the reservation for \"" + r.title() + "\"? The money becomes spendable again.")) return;
        FxAsync.run(() -> { ctx.reserved.cancel(r.id()); return Boolean.TRUE; },
                ok -> ctx.notifyDataChanged(), err -> Dialogs.error(this, err.getMessage()));
    }

    // ------------------------------------------------------------------ recurring

    private VBox recurringCard() {
        Label title = new Label("Recurring transactions");
        title.getStyleClass().add("section-title");
        Label hint = new Label("Created automatically when due, including any missed while the app was closed.");
        hint.getStyleClass().add("muted");
        Button add = primary("New recurring", this::openNewRule);
        HBox header = header(title, hint, add);

        ruleTable.getColumns().add(Tables.column("Type", 90, r -> r.kind() == TxnKind.INCOME ? "Income" : "Expense",
                r -> r.kind() == TxnKind.INCOME ? "positive" : "negative", Pos.CENTER_LEFT));
        ruleTable.getColumns().add(Tables.column("Category", 150, r -> names.getOrDefault(r.categoryId(), "?")));
        ruleTable.getColumns().add(Tables.column("Note", 170, r -> r.note() == null ? "" : r.note()));
        ruleTable.getColumns().add(Tables.money("Amount", 120, r -> Money.format(r.amountMinor()), null));
        ruleTable.getColumns().add(Tables.column("Repeats", 90, r -> r.frequency().label()));
        ruleTable.getColumns().add(Tables.column("Next due", 120, r -> r.active() ? UiFormat.date(r.nextDueDate()) : "-"));
        ruleTable.getColumns().add(Tables.column("Status", 90, this::ruleStatus,
                r -> r.active() ? "positive" : "muted", Pos.CENTER_LEFT));
        sizeTable(ruleTable, "No recurring rules. Add rent, salary or subscriptions once and forget about them.");

        pauseButton.getStyleClass().add("ghost-button");
        deleteRuleButton.getStyleClass().add("ghost-button");
        pauseButton.setDisable(true);
        deleteRuleButton.setDisable(true);
        ruleTable.getSelectionModel().selectedItemProperty().addListener((o, old, sel) -> {
            pauseButton.setDisable(sel == null);
            deleteRuleButton.setDisable(sel == null);
        });
        pauseButton.setOnAction(e -> withSelected(ruleTable, r -> FxAsync.run(
                () -> { ctx.recurring.setActive(r.id(), !r.active()); return Boolean.TRUE; },
                ok -> ctx.notifyDataChanged(), err -> Dialogs.error(this, err.getMessage()))));
        deleteRuleButton.setOnAction(e -> withSelected(ruleTable, this::deleteRule));

        VBox card = new VBox(14, header, ruleTable, new HBox(10, pauseButton, deleteRuleButton));
        card.getStyleClass().add("card");
        return card;
    }

    private String ruleStatus(RecurringRule r) {
        if (r.active()) return "Active";
        return (r.endDate() != null && !r.nextDueDate().isBefore(r.endDate())) ? "Ended" : "Paused";
    }

    private void openNewRule() {
        FxAsync.run(() -> Map.of(TxnKind.EXPENSE, ctx.txns.categories(TxnKind.EXPENSE),
                        TxnKind.INCOME, ctx.txns.categories(TxnKind.INCOME)),
                cats -> {
                    ComboBox<TxnKind> kind = Forms.combo(List.of(TxnKind.EXPENSE, TxnKind.INCOME),
                            k -> k == TxnKind.EXPENSE ? "Expense" : "Income");
                    kind.getSelectionModel().selectFirst();
                    ComboBox<Category> category = Forms.categoryCombo(cats.get(TxnKind.EXPENSE));
                    category.getSelectionModel().selectFirst();
                    kind.valueProperty().addListener((o, old, now) -> {
                        category.getItems().setAll(cats.get(now));
                        category.getSelectionModel().selectFirst();
                    });
                    TextField amount = Forms.moneyField(null);
                    ComboBox<Frequency> frequency = Forms.combo(List.of(Frequency.values()), Frequency::label);
                    frequency.setValue(Frequency.MONTHLY);
                    DatePicker start = new DatePicker(LocalDate.now());
                    DatePicker end = new DatePicker();
                    start.setMaxWidth(Double.MAX_VALUE);
                    end.setMaxWidth(Double.MAX_VALUE);
                    TextField note = new TextField();

                    VBox form = new VBox(10, Forms.field("Type", kind), Forms.field("Category", category),
                            Forms.field("Amount", amount), Forms.field("Repeats", frequency),
                            Forms.field("First date", start), Forms.field("Last date (optional)", end),
                            Forms.field("Note (optional)", note));
                    FormDialog.show(this, "New recurring transaction", form, "Create", () -> {
                        if (category.getValue() == null) throw new IllegalArgumentException("Pick a category");
                        ctx.recurring.add(kind.getValue(), Money.parse(amount.getText()), category.getValue().id(),
                                frequency.getValue(), start.getValue(), end.getValue(), Forms.blankToNull(note.getText()));
                        ctx.recurring.generateDue(LocalDate.now());    // past dates are filled in immediately
                    }, ctx::notifyDataChanged);
                });
    }

    private void deleteRule(RecurringRule r) {
        if (!Dialogs.confirm(this, "Delete this rule? Transactions it already created are kept.")) return;
        FxAsync.run(() -> { ctx.recurring.delete(r.id()); return Boolean.TRUE; },
                ok -> ctx.notifyDataChanged(), err -> Dialogs.error(this, err.getMessage()));
    }

    // ------------------------------------------------------------------ shared

    private void reload() {
        FxAsync.run(() -> new Data(ctx.reserved.listActive(), ctx.reserved.totalActive(),
                        ctx.recurring.list(), ctx.txns.categoryNames()),
                d -> {
                    names = d.names();
                    reservedTable.getItems().setAll(d.reserved());
                    ruleTable.getItems().setAll(d.rules());
                    reservedTotalLabel.setText(Money.format(d.reservedTotal()) + " reserved");
                    reservedTable.refresh();
                    ruleTable.refresh();
                });
    }

    private HBox header(Label title, Label sub, Button action) {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox box = new HBox(14, title, sub, spacer, action);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    private Button primary(String text, Runnable action) {
        Button b = new Button(text);
        b.getStyleClass().add("primary-button");
        b.setOnAction(e -> action.run());
        return b;
    }

    private void sizeTable(TableView<?> table, String placeholder) {
        table.setPrefHeight(210);
        table.setMinHeight(150);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label(placeholder));
    }

    private <T> void withSelected(TableView<T> table, java.util.function.Consumer<T> action) {
        T item = table.getSelectionModel().getSelectedItem();
        if (item != null) action.accept(item);
    }
}
