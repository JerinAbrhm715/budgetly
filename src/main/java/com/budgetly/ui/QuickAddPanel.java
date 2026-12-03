package com.budgetly.ui;

import com.budgetly.AppContext;
import com.budgetly.model.Category;
import com.budgetly.model.TxnKind;
import com.budgetly.util.AnimationUtil;
import com.budgetly.util.FxAsync;
import com.budgetly.util.Money;
import javafx.animation.FadeTransition;
import javafx.animation.ScaleTransition;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import javafx.util.StringConverter;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Modal "add transaction" form drawn as an overlay inside the main window (not a separate OS window),
 * so it shares the theme and can be animated. This StackPane is the dark scrim; the card sits in the middle.
 */
public final class QuickAddPanel extends StackPane {

    private final AppContext ctx;

    private final ToggleButton expenseBtn = new ToggleButton("Expense");
    private final ToggleButton incomeBtn = new ToggleButton("Income");
    private final TextField amountField = new TextField();
    private final ComboBox<Category> categoryBox = new ComboBox<>();
    private final DatePicker datePicker = new DatePicker();
    private final TextField noteField = new TextField();
    private final Label errorLabel = new Label();
    private final Button saveButton = new Button("Save");
    private final VBox card = new VBox(14);

    private Map<TxnKind, List<Category>> categories = Map.of();

    public QuickAddPanel(AppContext ctx) {
        this.ctx = ctx;
        getStyleClass().add("scrim");
        setVisible(false);
        setAlignment(Pos.CENTER);

        buildCard();
        getChildren().add(card);

        setOnMouseClicked(e -> close());        // click on the dark area closes it
        card.setOnMouseClicked(e -> e.consume()); // ...but clicking the card itself doesn't
    }

    public boolean isOpen() {
        return isVisible();
    }

    public void open() {
        amountField.clear();
        noteField.clear();
        errorLabel.setText("");
        datePicker.setValue(LocalDate.now());
        expenseBtn.setSelected(true);
        saveButton.setDisable(false);

        setVisible(true);
        setOpacity(0);
        FadeTransition fade = new FadeTransition(Duration.millis(150), this);
        fade.setToValue(1);
        fade.play();
        card.setScaleX(0.96);
        card.setScaleY(0.96);
        ScaleTransition grow = new ScaleTransition(Duration.millis(180), card);
        grow.setToX(1);
        grow.setToY(1);
        grow.play();

        FxAsync.run(() -> Map.of(
                        TxnKind.EXPENSE, ctx.txns.categories(TxnKind.EXPENSE),
                        TxnKind.INCOME, ctx.txns.categories(TxnKind.INCOME)),
                loaded -> {
                    categories = loaded;
                    populateCategories();
                });
        Platform.runLater(amountField::requestFocus);
    }

    public void close() {
        if (!isVisible()) return;
        FadeTransition fade = new FadeTransition(Duration.millis(120), this);
        fade.setToValue(0);
        fade.setOnFinished(e -> setVisible(false));
        fade.play();
    }

    // ------------------------------------------------------------------

    private void buildCard() {
        card.getStyleClass().add("dialog-card");
        card.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        card.setPrefWidth(420);

        Label title = new Label("Add transaction");
        title.getStyleClass().add("section-title");

        ToggleGroup kindGroup = new ToggleGroup();
        expenseBtn.setToggleGroup(kindGroup);
        incomeBtn.setToggleGroup(kindGroup);
        expenseBtn.getStyleClass().add("segment-button");
        incomeBtn.getStyleClass().add("segment-button");
        kindGroup.selectedToggleProperty().addListener((obs, old, now) -> {
            if (now == null) { if (old != null) old.setSelected(true); } else populateCategories();
        });
        expenseBtn.setSelected(true);
        HBox kindRow = new HBox(8, expenseBtn, incomeBtn);

        amountField.setPromptText("0.00");
        amountField.setOnAction(e -> save());

        categoryBox.setMaxWidth(Double.MAX_VALUE);
        categoryBox.setPromptText("Choose a category");
        categoryBox.setConverter(new StringConverter<>() {
            @Override public String toString(Category c) { return c == null ? "" : c.name(); }
            @Override public Category fromString(String s) { return null; }
        });

        datePicker.setMaxWidth(Double.MAX_VALUE);
        noteField.setPromptText("Optional note");
        noteField.setOnAction(e -> save());

        errorLabel.getStyleClass().add("error-label");
        errorLabel.setWrapText(true);

        Button cancel = new Button("Cancel");
        cancel.getStyleClass().add("ghost-button");
        cancel.setOnAction(e -> close());
        saveButton.getStyleClass().add("primary-button");
        saveButton.setDefaultButton(false);
        saveButton.setOnAction(e -> save());
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox buttons = new HBox(10, spacer, cancel, saveButton);

        card.getChildren().addAll(title, kindRow,
                field("Amount", amountField), field("Category", categoryBox),
                field("Date", datePicker), field("Note", noteField),
                errorLabel, buttons);
    }

    private VBox field(String label, javafx.scene.Node input) {
        Label l = new Label(label);
        l.getStyleClass().add("field-label");
        return new VBox(4, l, input);
    }

    private void populateCategories() {
        TxnKind kind = incomeBtn.isSelected() ? TxnKind.INCOME : TxnKind.EXPENSE;
        List<Category> list = categories.getOrDefault(kind, List.of());
        categoryBox.getItems().setAll(list);
        if (!list.isEmpty()) categoryBox.getSelectionModel().selectFirst();
    }

    private void save() {
        errorLabel.setText("");
        long amountMinor;
        try {
            amountMinor = Money.parse(amountField.getText());
        } catch (IllegalArgumentException ex) {
            errorLabel.setText("Enter a valid amount, e.g. 250 or 99.50");
            return;
        }
        Category category = categoryBox.getValue();
        if (category == null) { errorLabel.setText("Pick a category"); return; }
        LocalDate date = datePicker.getValue();
        if (date == null) { errorLabel.setText("Pick a date"); return; }

        TxnKind kind = incomeBtn.isSelected() ? TxnKind.INCOME : TxnKind.EXPENSE;
        String note = noteField.getText().isBlank() ? null : noteField.getText().strip();

        saveButton.setDisable(true);
        FxAsync.run(() -> ctx.txns.add(kind, amountMinor, category.id(), null, date, note),
                saved -> {
                    ctx.notifyDataChanged();
                    close();
                },
                err -> {
                    saveButton.setDisable(false);
                    errorLabel.setText(err.getMessage() == null ? "Could not save" : err.getMessage());
                });
    }
}
