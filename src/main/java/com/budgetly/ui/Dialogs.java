package com.budgetly.ui;

import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;

/** Standard alerts that inherit the app's theme (a dialog's root pane matches the .root CSS rule). */
public final class Dialogs {

    private Dialogs() { }

    public static boolean confirm(Node owner, String message) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, message, ButtonType.OK, ButtonType.CANCEL);
        alert.setHeaderText(null);
        style(alert, owner);
        return alert.showAndWait().filter(b -> b == ButtonType.OK).isPresent();
    }

    public static void error(Node owner, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR, message, ButtonType.OK);
        alert.setHeaderText(null);
        style(alert, owner);
        alert.showAndWait();
    }

    private static void style(Alert alert, Node owner) {
        if (owner != null && owner.getScene() != null) {
            alert.initOwner(owner.getScene().getWindow());
            alert.getDialogPane().getStylesheets().addAll(owner.getScene().getStylesheets());
            alert.getDialogPane().setStyle(owner.getScene().getRoot().getStyle());   // custom accent/background
        }
    }
}
