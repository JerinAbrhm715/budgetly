package com.budgetly.ui.view;

import com.budgetly.AppContext;
import com.budgetly.model.ReportData;
import com.budgetly.report.CsvReportWriter;
import com.budgetly.report.ExcelReportWriter;
import com.budgetly.report.PdfReportWriter;
import com.budgetly.ui.Forms;
import com.budgetly.util.FxAsync;
import com.budgetly.util.Money;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import org.kordamp.ikonli.javafx.FontIcon;

import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.function.Supplier;

/** Pick a period, preview the numbers, export as PDF, Excel or CSV. */
public final class ReportsView extends VBox {

    @FunctionalInterface
    private interface Exporter {
        void write(ReportData data, Path file) throws IOException;
    }

    private record Preset(String label, Supplier<LocalDate[]> range) { }

    private static final String LAST_DIR_KEY = "last_export_dir";

    private final AppContext ctx;
    private final ToggleGroup presetGroup = new ToggleGroup();
    private final ToggleButton customToggle = new ToggleButton("Custom");
    private final DatePicker fromPicker = new DatePicker();
    private final DatePicker toPicker = new DatePicker();
    private final HBox statRow = new HBox(16);
    private final Label summaryLine = new Label();
    private final Label status = new Label();
    private final Button pdfButton = exportButton("PDF report", "fas-file-pdf");
    private final Button excelButton = exportButton("Excel workbook", "fas-file-excel");
    private final Button csvButton = exportButton("CSV transactions", "fas-file-csv");
    private final Button openFileButton = new Button("Open file");
    private final Button openFolderButton = new Button("Show folder");
    private boolean settingDates;
    private int previewTicket;
    private Path lastExport;

    public ReportsView(AppContext ctx) {
        this.ctx = ctx;

        VBox content = new VBox(16, periodCard(), previewCard(), exportCard());
        getChildren().add(Forms.scroll(content));
        VBox.setVgrow(getChildren().get(0), Priority.ALWAYS);

        ctx.dataVersionProperty().addListener((o, old, now) -> loadPreview());
        presetGroup.getToggles().get(0).setSelected(true);      // "This month"
    }

    // ------------------------------------------------------------------ period

    private VBox periodCard() {
        Label title = new Label("Report period");
        title.getStyleClass().add("section-title");

        List<Preset> presets = List.of(
                new Preset("This month", () -> {
                    YearMonth m = YearMonth.now();
                    return new LocalDate[]{m.atDay(1), m.atEndOfMonth()};
                }),
                new Preset("Last month", () -> {
                    YearMonth m = YearMonth.now().minusMonths(1);
                    return new LocalDate[]{m.atDay(1), m.atEndOfMonth()};
                }),
                new Preset("Last 3 months", () -> {
                    YearMonth m = YearMonth.now();
                    return new LocalDate[]{m.minusMonths(2).atDay(1), m.atEndOfMonth()};
                }),
                new Preset("This year", () -> {
                    int y = LocalDate.now().getYear();
                    return new LocalDate[]{LocalDate.of(y, 1, 1), LocalDate.of(y, 12, 31)};
                }));

        HBox toggles = new HBox(8);
        for (Preset p : presets) {
            ToggleButton b = new ToggleButton(p.label());
            b.getStyleClass().add("segment-button");
            b.setToggleGroup(presetGroup);
            b.setUserData(p);
            toggles.getChildren().add(b);
        }
        customToggle.getStyleClass().add("segment-button");
        customToggle.setToggleGroup(presetGroup);
        toggles.getChildren().add(customToggle);

        presetGroup.selectedToggleProperty().addListener((o, old, now) -> {
            if (now == null) {
                if (old != null) old.setSelected(true);
            } else if (now.getUserData() instanceof Preset p) {
                LocalDate[] r = p.range().get();
                settingDates = true;
                fromPicker.setValue(r[0]);
                toPicker.setValue(r[1]);
                settingDates = false;
                loadPreview();
            }
        });

        fromPicker.setMaxWidth(Double.MAX_VALUE);
        toPicker.setMaxWidth(Double.MAX_VALUE);
        fromPicker.valueProperty().addListener((o, old, v) -> dateEdited());
        toPicker.valueProperty().addListener((o, old, v) -> dateEdited());
        HBox dates = new HBox(12, Forms.field("From", fromPicker), Forms.field("To", toPicker));
        dates.setAlignment(Pos.BOTTOM_LEFT);

        VBox card = new VBox(14, title, toggles, dates);
        card.getStyleClass().add("card");
        return card;
    }

    private void dateEdited() {
        if (settingDates) return;
        customToggle.setSelected(true);
        loadPreview();
    }

    // ------------------------------------------------------------------ preview

    private VBox previewCard() {
        Label title = new Label("Preview");
        title.getStyleClass().add("section-title");
        summaryLine.getStyleClass().add("muted");
        summaryLine.setWrapText(true);
        VBox card = new VBox(14, title, statRow, summaryLine);
        card.getStyleClass().add("card");
        return card;
    }

    private void loadPreview() {
        LocalDate from = fromPicker.getValue();
        LocalDate to = toPicker.getValue();
        int ticket = ++previewTicket;
        FxAsync.run(() -> ctx.reports.build(from, to, LocalDate.now()),
                data -> { if (ticket == previewTicket) renderPreview(data); },
                err -> {
                    if (ticket != previewTicket) return;
                    statRow.getChildren().clear();
                    summaryLine.setText(err.getMessage() == null ? "Cannot build this report" : err.getMessage());
                    setExportDisabled(true);
                });
    }

    private void renderPreview(ReportData d) {
        statRow.getChildren().setAll(
                stat("Income", Money.format(d.incomeMinor()), "positive"),
                stat("Spending", Money.format(d.expenseMinor()), "negative"),
                stat("Net savings", Money.format(d.netSavingsMinor()), d.netSavingsMinor() >= 0 ? "positive" : "negative"),
                stat("Closing balance", Money.format(d.closingBalanceMinor()), null));
        for (var n : statRow.getChildren()) {
            HBox.setHgrow(n, Priority.ALWAYS);
            ((VBox) n).setMaxWidth(Double.MAX_VALUE);
            ((VBox) n).setPrefWidth(10);
        }
        summaryLine.setText(d.rows().size() + " transactions  ·  opening balance " + Money.format(d.openingBalanceMinor())
                + (d.debtRepaidMinor() + d.debtCollectedMinor() > 0
                ? "  ·  debt repayments and collections are listed separately, not counted as spending or income" : ""));
        setExportDisabled(false);
    }

    private VBox stat(String title, String value, String valueStyle) {
        Label t = new Label(title);
        t.getStyleClass().addAll("muted", "kpi-title");
        Label v = new Label(value);
        v.getStyleClass().addAll("stat-value", "numeric");
        if (valueStyle != null) v.getStyleClass().add(valueStyle);
        VBox box = new VBox(4, t, v);
        box.getStyleClass().addAll("card", "kpi-card");
        return box;
    }

    // ------------------------------------------------------------------ export

    private VBox exportCard() {
        Label title = new Label("Export");
        title.getStyleClass().add("section-title");
        Label hint = new Label("PDF is a formatted summary for reading and sharing. Excel has a sheet each for summary, "
                + "spending, income and transactions. CSV is the plain transaction list.");
        hint.getStyleClass().add("muted");
        hint.setWrapText(true);

        pdfButton.setOnAction(e -> export("pdf", "PDF document", PdfReportWriter::write));
        excelButton.setOnAction(e -> export("xlsx", "Excel workbook", ExcelReportWriter::write));
        csvButton.setOnAction(e -> export("csv", "CSV file", CsvReportWriter::write));
        HBox buttons = new HBox(10, pdfButton, excelButton, csvButton);

        status.setWrapText(true);
        openFileButton.getStyleClass().add("ghost-button");
        openFolderButton.getStyleClass().add("ghost-button");
        openFileButton.setOnAction(e -> openOnDesktop(lastExport));
        openFolderButton.setOnAction(e -> openOnDesktop(lastExport == null ? null : lastExport.getParent()));
        HBox after = new HBox(10, openFileButton, openFolderButton);
        after.managedProperty().bind(after.visibleProperty());
        after.setVisible(false);
        openFileButton.getProperties().put("row", after);

        VBox card = new VBox(12, title, hint, buttons, status, after);
        card.getStyleClass().add("card");
        return card;
    }

    private Button exportButton(String text, String icon) {
        Button b = new Button(text, new FontIcon(icon));
        b.getStyleClass().add("primary-button");
        b.setDisable(true);
        return b;
    }

    private void setExportDisabled(boolean disabled) {
        pdfButton.setDisable(disabled);
        excelButton.setDisable(disabled);
        csvButton.setDisable(disabled);
    }

    private void export(String extension, String description, Exporter exporter) {
        LocalDate from = fromPicker.getValue();
        LocalDate to = toPicker.getValue();
        if (from == null || to == null) return;

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save report");
        chooser.setInitialFileName(defaultName(from, to) + "." + extension);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(description, "*." + extension));
        File dir = new File(ctx.settings.get(LAST_DIR_KEY, new File(System.getProperty("user.home"), "Documents").getPath()));
        if (!dir.isDirectory()) dir = new File(System.getProperty("user.home"));
        chooser.setInitialDirectory(dir);

        File chosen = chooser.showSaveDialog(getScene().getWindow());
        if (chosen == null) return;
        Path target = chosen.toPath();
        if (!target.getFileName().toString().toLowerCase().endsWith("." + extension)) {
            target = target.resolveSibling(target.getFileName() + "." + extension);
        }
        Path file = target;
        if (file.getParent() != null) ctx.settings.set(LAST_DIR_KEY, file.getParent().toString());

        setExportDisabled(true);
        status.getStyleClass().removeAll("error-label", "positive");
        status.setText("Creating " + file.getFileName() + " ...");
        FxAsync.run(() -> {
                    ReportData fresh = ctx.reports.build(from, to, LocalDate.now());   // always export current data
                    exporter.write(fresh, file);
                    return file;
                },
                saved -> {
                    lastExport = saved;
                    status.getStyleClass().add("positive");
                    status.setText("Saved: " + saved);
                    ((HBox) openFileButton.getProperties().get("row")).setVisible(true);
                    setExportDisabled(false);
                },
                err -> {
                    status.getStyleClass().add("error-label");
                    status.setText("Could not create the report: " + (err.getMessage() == null ? err : err.getMessage()));
                    setExportDisabled(false);
                });
    }

    /** Opens a file or folder with whatever program Windows associates with it. */
    private void openOnDesktop(Path path) {
        if (path == null) return;
        FxAsync.run(() -> {
                    if (!Desktop.isDesktopSupported()) throw new IOException("Opening files is not supported here");
                    Desktop.getDesktop().open(path.toFile());
                    return Boolean.TRUE;
                },
                ok -> { },
                err -> {
                    status.getStyleClass().add("error-label");
                    status.setText("Could not open it: " + err.getMessage());
                });
    }

    private static String defaultName(LocalDate from, LocalDate to) {
        YearMonth m = YearMonth.from(from);
        if (from.equals(m.atDay(1)) && to.equals(m.atEndOfMonth())) return "Budgetly_" + m;     // Budgetly_2026-11
        return "Budgetly_" + from + "_to_" + to;
    }
}
