package com.budgetly.ui.view;

import com.budgetly.AppContext;
import com.budgetly.model.LedgerDirection;
import com.budgetly.model.LedgerEntry;
import com.budgetly.model.ReservedExpense;
import com.budgetly.model.Txn;
import com.budgetly.model.TxnFilter;
import com.budgetly.model.TxnKind;
import com.budgetly.ui.UiFormat;
import com.budgetly.util.FxAsync;
import com.budgetly.util.Money;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Phase 3 dashboard: recent activity plus things that need attention. Charts arrive in Phase 4. */
public final class DashboardView extends VBox {

    private record Data(List<Txn> recent, Map<Long, String> names,
                        List<LedgerEntry> overdue, List<ReservedExpense> reserved) { }

    private final AppContext ctx;
    private final VBox recentBox = new VBox(10);
    private final VBox attentionBox = new VBox(10);

    public DashboardView(AppContext ctx) {
        this.ctx = ctx;
        setSpacing(16);

        VBox recentCard = card("Recent transactions", recentBox);
        VBox attentionCard = card("Needs attention", attentionBox);
        recentCard.setMaxWidth(Double.MAX_VALUE);
        attentionCard.setPrefWidth(360);
        attentionCard.setMinWidth(300);
        HBox row = new HBox(16, recentCard, attentionCard);
        HBox.setHgrow(recentCard, Priority.ALWAYS);
        VBox.setVgrow(row, Priority.ALWAYS);
        getChildren().add(row);

        ctx.dataVersionProperty().addListener((obs, old, now) -> reload());
        reload();
    }

    private void reload() {
        FxAsync.run(() -> new Data(
                        ctx.txns.search(TxnFilter.all()).stream().limit(8).toList(),
                        ctx.txns.categoryNames(),
                        ctx.ledger.overdue(LocalDate.now()),
                        ctx.reserved.listActive()),
                this::render);
    }

    private void render(Data d) {
        recentBox.getChildren().clear();
        if (d.recent().isEmpty()) {
            recentBox.getChildren().add(empty("No transactions yet. Press Ctrl+N to add your first one."));
        }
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

        attentionBox.getChildren().clear();
        for (LedgerEntry e : d.overdue()) {
            String text = e.direction() == LedgerDirection.PAYABLE
                    ? "Overdue: you owe " + e.personName() : "Overdue: " + e.personName() + " owes you";
            attentionBox.getChildren().add(item(text, Money.format(e.remainingMinor()) + "  ·  due " + UiFormat.date(e.dueDate())));
        }
        for (ReservedExpense r : d.reserved()) {
            String when = r.plannedDate() == null ? "no date" : UiFormat.date(r.plannedDate());
            attentionBox.getChildren().add(item("Reserved: " + r.title(), Money.format(r.amountMinor()) + "  ·  " + when));
        }
        if (attentionBox.getChildren().isEmpty()) {
            attentionBox.getChildren().add(empty("All clear. Nothing overdue or reserved."));
        }
    }

    private VBox card(String title, Node content) {
        Label t = new Label(title);
        t.getStyleClass().add("section-title");
        VBox box = new VBox(14, t, content);
        box.getStyleClass().add("card");
        box.setPadding(new Insets(18));
        return box;
    }

    private VBox item(String title, String detail) {
        Label t = new Label(title);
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
