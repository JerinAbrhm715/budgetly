package com.budgetly.ui.view;

import com.budgetly.AppContext;
import com.budgetly.model.Txn;
import com.budgetly.model.TxnFilter;
import com.budgetly.model.TxnKind;
import com.budgetly.ui.Dialogs;
import com.budgetly.ui.UiFormat;
import com.budgetly.util.FxAsync;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** All transactions with note search and delete. Full filters (date/category) come in Phase 4. */
public final class TransactionsView extends VBox {

    private final AppContext ctx;
    private final TableView<Txn> table = new TableView<>();
    private final TextField search = new TextField();
    private Map<Long, String> names = new HashMap<>();
    private int latestRequest = 0;

    public TransactionsView(AppContext ctx) {
        this.ctx = ctx;
        setSpacing(14);
        getStyleClass().add("card");

        search.setPromptText("Search notes...");
        search.setPrefWidth(280);
        search.textProperty().addListener((obs, old, now) -> reload());

        Button delete = new Button("Delete selected");
        delete.getStyleClass().add("ghost-button");
        delete.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        delete.setOnAction(e -> deleteSelected());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox toolbar = new HBox(10, search, spacer, delete);
        toolbar.setAlignment(Pos.CENTER_LEFT);

        buildTable();
        VBox.setVgrow(table, Priority.ALWAYS);
        getChildren().addAll(toolbar, table);

        ctx.dataVersionProperty().addListener((obs, old, now) -> reload());
        reload();
    }

    private void buildTable() {
        TableColumn<Txn, String> dateCol = new TableColumn<>("Date");
        dateCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(UiFormat.date(c.getValue().date())));
        dateCol.setPrefWidth(120);

        TableColumn<Txn, String> catCol = new TableColumn<>("Category");
        catCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(names.getOrDefault(c.getValue().categoryId(), "?")));
        catCol.setPrefWidth(190);

        TableColumn<Txn, String> noteCol = new TableColumn<>("Note");
        noteCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().note() == null ? "" : c.getValue().note()));
        noteCol.setPrefWidth(320);

        TableColumn<Txn, Txn> amountCol = new TableColumn<>("Amount");
        amountCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue()));
        amountCol.setPrefWidth(160);
        amountCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(Txn t, boolean empty) {
                super.updateItem(t, empty);
                getStyleClass().removeAll("positive", "negative");
                if (empty || t == null) {
                    setText(null);
                } else {
                    setText(UiFormat.signed(t));
                    getStyleClass().add(t.kind() == TxnKind.INCOME ? "positive" : "negative");
                }
                setAlignment(Pos.CENTER_RIGHT);
            }
        });

        table.getColumns().add(dateCol);
        table.getColumns().add(catCol);
        table.getColumns().add(noteCol);
        table.getColumns().add(amountCol);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("No transactions found"));
    }

    private void reload() {
        int ticket = ++latestRequest;   // ignore slow, outdated responses if the user keeps typing
        TxnFilter filter = new TxnFilter(null, null, null, null, search.getText());
        FxAsync.run(() -> new Object[]{ctx.txns.search(filter), ctx.txns.categoryNames()},
                result -> {
                    if (ticket != latestRequest) return;
                    @SuppressWarnings("unchecked") List<Txn> rows = (List<Txn>) result[0];
                    @SuppressWarnings("unchecked") Map<Long, String> n = (Map<Long, String>) result[1];
                    names = n;
                    table.getItems().setAll(rows);
                });
    }

    private void deleteSelected() {
        Txn selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) return;
        if (!Dialogs.confirm(this, "Delete this transaction? This cannot be undone.")) return;
        FxAsync.run(() -> { ctx.txns.delete(selected.id()); return Boolean.TRUE; },
                ok -> ctx.notifyDataChanged(),
                err -> Dialogs.error(this, err.getMessage() == null ? "Could not delete" : err.getMessage()));
    }
}
