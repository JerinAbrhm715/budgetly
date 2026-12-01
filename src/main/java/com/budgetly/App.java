package com.budgetly;

import com.budgetly.db.DatabaseManager;
import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

/** Phase 1 smoke test: proves Maven, JavaFX and SQLite all work together. */
public class App extends Application {

    @Override
    public void start(Stage stage) throws Exception {
        DatabaseManager db = DatabaseManager.getInstance();
        db.initialize();

        int categories;
        try (Connection c = db.getConnection();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM category")) {
            rs.next();
            categories = rs.getInt(1);
        }

        Label title = new Label("Budgetly: Phase 1 OK");
        title.setStyle("-fx-font-size: 22px; -fx-font-weight: bold;");
        VBox root = new VBox(10, title,
                new Label("Database: " + db.getDatabasePath()),
                new Label("Schema version: " + db.schemaVersion()),
                new Label("Seeded categories: " + categories));
        root.setAlignment(Pos.CENTER_LEFT);
        root.setPadding(new Insets(24));

        stage.setTitle("Budgetly");
        stage.setScene(new Scene(root, 640, 220));
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
