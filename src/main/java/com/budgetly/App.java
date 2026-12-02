package com.budgetly;

import com.budgetly.db.DatabaseManager;
import com.budgetly.model.BalanceSummary;
import com.budgetly.service.BalanceService;
import com.budgetly.util.Money;
import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/** Temporary window until Phase 3 builds the real UI. */
public class App extends Application {

    @Override
    public void start(Stage stage) {
        DatabaseManager db = DatabaseManager.getInstance();
        db.initialize();
        BalanceSummary s = new BalanceService(db).summary();

        Label title = new Label("Budgetly: Phase 2 OK");
        title.setStyle("-fx-font-size: 22px; -fx-font-weight: bold;");
        VBox root = new VBox(10, title,
                new Label("Database: " + db.getDatabasePath()),
                new Label("Schema version: " + db.schemaVersion()),
                new Label("Total balance: " + Money.format(s.totalBalanceMinor())),
                new Label("Safe to spend: " + Money.format(s.safeToSpendMinor())),
                new Label("Reserved: " + Money.format(s.reservedMinor())
                        + "   |   I owe: " + Money.format(s.payablesMinor())
                        + "   |   Owed to me: " + Money.format(s.receivablesMinor())));
        root.setAlignment(Pos.CENTER_LEFT);
        root.setPadding(new Insets(24));

        stage.setTitle("Budgetly");
        stage.setScene(new Scene(root, 700, 260));
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
