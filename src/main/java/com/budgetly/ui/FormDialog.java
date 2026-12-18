package com.budgetly.ui;

import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/**
 * Themed modal form. The action runs when OK is pressed; if it throws, the message appears inside the
 * dialog and the dialog stays open so the user can fix the input. (These are single-row writes that
 * finish in milliseconds, so they run directly; anything heavier should go through FxAsync.)
 */
public final class FormDialog {

    @FunctionalInterface
    public interface Action {
        void run() throws Exception;
    }

    private FormDialog() { }

    public static void show(Node owner, String title, Node content, String okText,
                            Action action, Runnable afterSuccess) {
        Dialog<ButtonType> dialog = new Dialog<>();
        prepare(dialog, owner, title);

        ButtonType ok = new ButtonType(okText, ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(ok, ButtonType.CANCEL);

        Label error = new Label();
        error.getStyleClass().add("error-label");
        error.setWrapText(true);
        VBox box = new VBox(12, content, error);
        box.setPrefWidth(400);
        box.setPadding(new Insets(8));
        dialog.getDialogPane().setContent(box);

        Button okButton = (Button) dialog.getDialogPane().lookupButton(ok);
        okButton.getStyleClass().add("primary-button");
        okButton.addEventFilter(ActionEvent.ACTION, e -> {
            try {
                action.run();
            } catch (Exception ex) {
                error.setText(ex.getMessage() == null ? "Something went wrong" : ex.getMessage());
                e.consume();                      // keep the dialog open
            }
        });

        boolean saved = dialog.showAndWait().filter(b -> b == ok).isPresent();
        if (saved && afterSuccess != null) afterSuccess.run();
    }

    /** Read-only dialog with a single Close button. */
    public static void info(Node owner, String title, Node content) {
        Dialog<ButtonType> dialog = new Dialog<>();
        prepare(dialog, owner, title);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        VBox box = new VBox(content);
        box.setPrefWidth(460);
        box.setPadding(new Insets(8));
        dialog.getDialogPane().setContent(box);
        dialog.showAndWait();
    }

    private static void prepare(Dialog<?> dialog, Node owner, String title) {
        dialog.setTitle(title);
        dialog.setHeaderText(null);
        if (owner != null && owner.getScene() != null) {
            dialog.initOwner(owner.getScene().getWindow());
            dialog.getDialogPane().getStylesheets().addAll(owner.getScene().getStylesheets());
            dialog.getDialogPane().setStyle(owner.getScene().getRoot().getStyle());   // custom accent/background
        }
    }
}
