package com.budgetly;

import com.budgetly.ui.MainView;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;

public class App extends Application {

    @Override
    public void start(Stage stage) {
        AppContext ctx = AppContext.create();      // opens/creates the database, builds all services
        MainView root = new MainView(ctx);
        Scene scene = new Scene(root, 1200, 780);
        ctx.theme.attach(scene);                   // loads base.css + the saved theme

        // SHORTCUT = Ctrl on Windows/Linux, Cmd on macOS
        scene.getAccelerators().put(new KeyCodeCombination(KeyCode.N, KeyCombination.SHORTCUT_DOWN), root::openQuickAdd);
        scene.getAccelerators().put(new KeyCodeCombination(KeyCode.B, KeyCombination.SHORTCUT_DOWN), root::toggleSidebar);
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE && root.isQuickAddOpen()) {
                root.closeQuickAdd();
                e.consume();
            }
        });

        try (var icon = App.class.getResourceAsStream("/icons/app.png")) {
            if (icon != null) stage.getIcons().add(new Image(icon));
        } catch (java.io.IOException ignored) {
            // the icon is cosmetic
        }
        stage.setTitle("Budgetly");
        stage.setMinWidth(980);
        stage.setMinHeight(640);
        stage.setScene(scene);
        stage.show();
        ctx.runStartupTasks();                     // recurring transactions that came due
    }

    public static void main(String[] args) {
        launch(args);
    }
}
