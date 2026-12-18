package com.budgetly.ui.view;

import com.budgetly.AppContext;
import com.budgetly.model.LedgerDirection;
import com.budgetly.model.LedgerEntry;
import com.budgetly.model.LedgerSettlement;
import com.budgetly.model.LedgerStatus;
import com.budgetly.model.Person;
import com.budgetly.ui.Dialogs;
import com.budgetly.ui.FormDialog;
import com.budgetly.ui.Forms;
import com.budgetly.ui.Tables;
import com.budgetly.ui.UiFormat;
import com.budgetly.util.FxAsync;
import com.budgetly.util.Money;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.util.List;

/** Who I owe and who owes me, with partial payments, history and undo. */
public final class LedgerView extends VBox {

    private final AppContext ctx;
    private final TableView<LedgerEntry> table = new TableView<>();
    private final ToggleGroup filterGroup = new ToggleGroup();
    private final CheckBox showClosed = new CheckBox("Show settled & cancelled");
    private final Button payButton = new Button("Record payment");
    private final Button historyButton = new Button("History");
    private final Button cancelButton = new Button("Cancel IOU");

    public LedgerView(AppContext ctx) {
        this.ctx = ctx;
        getStyleClass().add("card");
        setSpacing(14);

        HBox toolbar = new HBox(10, segment("All", null, true),
                segment("I owe", LedgerDirection.PAYABLE, false),
                segment("Owed to me", LedgerDirection.RECEIVABLE, false), showClosed);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Button add = new Button("New IOU");
        add.getStyleClass().add("primary-button");
        add.setOnAction(e -> openNewIou());
        toolbar.getChildren().addAll(spacer, add);

        filterGroup.selectedToggleProperty().addListener((o, old, now) -> {
            if (now == null) { if (old != null) old.setSelected(true); } else reload();
        });
        showClosed.selectedProperty().addListener((o, old, now) -> reload());

        buildTable();
        VBox.setVgrow(table, Priority.ALWAYS);

        for (Button b : List.of(payButton, historyButton, cancelButton)) b.getStyleClass().add("ghost-button");
        payButton.setOnAction(e -> selected(this::openPayment));
        historyButton.setOnAction(e -> selected(this::openHistory));
        cancelButton.setOnAction(e -> selected(this::cancelEntry));
        HBox actions = new HBox(10, payButton, historyButton, cancelButton);
        table.getSelectionModel().selectedItemProperty().addListener((o, old, sel) -> updateButtons(sel));
        updateButtons(null);

        getChildren().addAll(toolbar, table, actions);
        ctx.dataVersionProperty().addListener((o, old, now) -> reload());
        reload();
    }

    // ------------------------------------------------------------------ table

    private void buildTable() {
        TableColumn<LedgerEntry, LedgerEntry> progress = new TableColumn<>("Progress");
        progress.setPrefWidth(120);
        progress.setCellValueFactory(cd -> new ReadOnlyObjectWrapper<>(cd.getValue()));
        progress.setCellFactory(c -> new TableCell<>() {
            private final ProgressBar bar = new ProgressBar();
            { bar.setMaxWidth(Double.MAX_VALUE); bar.setPrefHeight(10); bar.getStyleClass().add("level-ok"); }

            @Override
            protected void updateItem(LedgerEntry e, boolean empty) {
                super.updateItem(e, empty);
                if (empty || e == null) { setGraphic(null); return; }
                bar.setProgress(e.principalMinor() == 0 ? 0 : (double) e.settledMinor() / e.principalMinor());
                setGraphic(bar);
            }
        });

        table.getColumns().add(Tables.column("Person", 160, LedgerEntry::personName));
        table.getColumns().add(Tables.column("Type", 90,
                e -> e.direction() == LedgerDirection.PAYABLE ? "I owe" : "Owes me",
                e -> e.direction() == LedgerDirection.PAYABLE ? "negative" : "positive", Pos.CENTER_LEFT));
        table.getColumns().add(Tables.money("Amount", 110, e -> Money.format(e.principalMinor()), null));
        table.getColumns().add(Tables.money("Paid", 110, e -> Money.format(e.settledMinor()), null));
        table.getColumns().add(Tables.money("Remaining", 120, e -> Money.format(e.remainingMinor()), null));
        table.getColumns().add(progress);
        table.getColumns().add(Tables.column("Due", 110,
                e -> e.dueDate() == null ? "-" : UiFormat.date(e.dueDate()),
                e -> e.isOverdue(LocalDate.now()) ? "negative" : null, Pos.CENTER_LEFT));
        table.getColumns().add(Tables.column("Status", 100, this::statusText, this::statusStyle, Pos.CENTER_LEFT));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("Nothing here yet. Use \"New IOU\" to track money you owe or are owed."));
    }

    private String statusText(LedgerEntry e) {
        if (e.isOverdue(LocalDate.now())) return "Overdue";
        return switch (e.status()) {
            case OPEN -> "Open";
            case PARTIAL -> "Partial";
            case SETTLED -> "Settled";
            case CANCELLED -> "Cancelled";
        };
    }

    private String statusStyle(LedgerEntry e) {
        if (e.isOverdue(LocalDate.now())) return "negative";
        return switch (e.status()) {
            case SETTLED -> "positive";
            case CANCELLED -> "muted";
            default -> null;
        };
    }

    private ToggleButton segment(String text, LedgerDirection direction, boolean selected) {
        ToggleButton b = new ToggleButton(text);
        b.getStyleClass().add("segment-button");
        b.setToggleGroup(filterGroup);
        b.setUserData(direction);
        b.setSelected(selected);
        return b;
    }

    private void updateButtons(LedgerEntry sel) {
        boolean active = sel != null && sel.status().isActive();
        payButton.setDisable(!active);
        cancelButton.setDisable(!active);
        historyButton.setDisable(sel == null);
    }

    private void selected(java.util.function.Consumer<LedgerEntry> action) {
        LedgerEntry e = table.getSelectionModel().getSelectedItem();
        if (e != null) action.accept(e);
    }

    private void reload() {
        LedgerDirection dir = filterGroup.getSelectedToggle() == null
                ? null : (LedgerDirection) filterGroup.getSelectedToggle().getUserData();
        boolean activeOnly = !showClosed.isSelected();
        FxAsync.run(() -> ctx.ledger.list(dir, activeOnly), rows -> table.getItems().setAll(rows));
    }

    // ------------------------------------------------------------------ dialogs

    private void openNewIou() {
        FxAsync.run(ctx.ledger::people, this::showNewIouDialog);
    }

    private void showNewIouDialog(List<Person> people) {
        ComboBox<LedgerDirection> type = Forms.combo(List.of(LedgerDirection.PAYABLE, LedgerDirection.RECEIVABLE),
                d -> d == LedgerDirection.PAYABLE ? "I owe them" : "They owe me");
        type.getSelectionModel().selectFirst();

        ComboBox<String> person = new ComboBox<>();
        person.setEditable(true);
        person.setMaxWidth(Double.MAX_VALUE);
        person.setPromptText("Type or pick a name");
        person.getItems().setAll(people.stream().map(Person::name).toList());

        TextField amount = Forms.moneyField(null);
        DatePicker date = new DatePicker(LocalDate.now());
        DatePicker due = new DatePicker();
        date.setMaxWidth(Double.MAX_VALUE);
        due.setMaxWidth(Double.MAX_VALUE);
        TextField note = new TextField();

        VBox form = new VBox(10, Forms.field("Type", type), Forms.field("Person", person),
                Forms.field("Amount", amount), Forms.field("Date", date),
                Forms.field("Due date (optional)", due), Forms.field("Note (optional)", note));

        FormDialog.show(this, "New IOU", form, "Create", () ->
                ctx.ledger.createEntry(type.getValue(), person.getEditor().getText(), Money.parse(amount.getText()),
                        date.getValue(), due.getValue(), Forms.blankToNull(note.getText())),
                ctx::notifyDataChanged);
    }

    private void openPayment(LedgerEntry e) {
        boolean iPay = e.direction() == LedgerDirection.PAYABLE;
        TextField amount = Forms.moneyField(Forms.plain(e.remainingMinor()));
        DatePicker date = new DatePicker(LocalDate.now());
        date.setMaxWidth(Double.MAX_VALUE);
        TextField note = new TextField();

        Label info = new Label((iPay ? "You owe " : "") + e.personName() + (iPay ? "" : " owes you") + "  ·  "
                + Money.format(e.remainingMinor()) + " remaining");
        info.getStyleClass().add("muted");
        VBox form = new VBox(10, info, Forms.field(iPay ? "Amount you are paying" : "Amount you received", amount),
                Forms.field("Date", date), Forms.field("Note (optional)", note));

        FormDialog.show(this, iPay ? "Record repayment" : "Record collection", form, "Save", () ->
                ctx.ledger.recordSettlement(e.id(), Money.parse(amount.getText()), date.getValue(),
                        Forms.blankToNull(note.getText())),
                ctx::notifyDataChanged);
    }

    private void openHistory(LedgerEntry e) {
        FxAsync.run(() -> ctx.ledger.settlements(e.id()), list -> {
            VBox rows = new VBox(10);
            if (list.isEmpty()) {
                Label none = new Label("No payments recorded yet.");
                none.getStyleClass().add("muted");
                rows.getChildren().add(none);
            }
            for (LedgerSettlement s : list) {
                Label date = new Label(UiFormat.date(s.settledOn()));
                date.getStyleClass().add("muted");
                date.setMinWidth(100);
                Label amount = new Label(Money.format(s.amountMinor()));
                Label note = new Label(s.note() == null ? "" : s.note());
                note.getStyleClass().add("muted");
                Region spacer = new Region();
                HBox.setHgrow(spacer, Priority.ALWAYS);
                Button undo = new Button("Undo");
                undo.getStyleClass().add("ghost-button");
                undo.setOnAction(ev -> FxAsync.run(() -> ctx.ledger.deleteSettlement(s.id()),
                        updated -> { ctx.notifyDataChanged(); undo.getScene().getWindow().hide(); },
                        err -> Dialogs.error(this, err.getMessage())));
                HBox row = new HBox(10, date, amount, note, spacer, undo);
                row.setAlignment(Pos.CENTER_LEFT);
                rows.getChildren().add(row);
            }
            FormDialog.info(this, "Payments: " + e.personName(), rows);
        });
    }

    private void cancelEntry(LedgerEntry e) {
        if (!Dialogs.confirm(this, "Cancel this IOU with " + e.personName() + "? Payments already recorded stay in your history.")) return;
        FxAsync.run(() -> { ctx.ledger.cancelEntry(e.id()); return Boolean.TRUE; },
                ok -> ctx.notifyDataChanged(),
                err -> Dialogs.error(this, err.getMessage()));
    }
}
