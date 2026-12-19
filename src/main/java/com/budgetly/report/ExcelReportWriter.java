package com.budgetly.report;

import com.budgetly.model.CategoryTotal;
import com.budgetly.model.ReportData;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormat;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Workbook with four sheets: Summary, Spending, Income, Transactions.
 * Amounts are real numbers (not text), formatted as currency, so the user can filter, sort and add formulas.
 */
public final class ExcelReportWriter {

    private static final DateTimeFormatter LONG_DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    private ExcelReportWriter() { }

    public static void write(ReportData d, Path file) throws IOException {
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            Styles s = new Styles(wb);
            summarySheet(wb, s, d);
            categorySheet(wb, s, "Spending", d.expenseByCategory(), d.expenseMinor());
            categorySheet(wb, s, "Income", d.incomeByCategory(), d.incomeMinor());
            transactionsSheet(wb, s, d);
            try (OutputStream out = Files.newOutputStream(file)) {
                wb.write(out);
            }
        }
    }

    // ------------------------------------------------------------------ sheets

    private static void summarySheet(XSSFWorkbook wb, Styles s, ReportData d) {
        Sheet sh = wb.createSheet("Summary");
        sh.setColumnWidth(0, 38 * 256);
        sh.setColumnWidth(1, 22 * 256);

        text(sh, 0, 0, "Budgetly Financial Report", s.title);
        text(sh, 1, 0, LONG_DATE.format(d.from()) + " to " + LONG_DATE.format(d.to()), null);
        text(sh, 2, 0, "Generated " + LONG_DATE.format(d.generatedOn()), null);

        int r = 4;
        header(sh, r++, s, "Cash flow", "Amount");
        r = line(sh, r, s, "Opening balance", d.openingBalanceMinor(), false);
        r = line(sh, r, s, "Income", d.incomeMinor(), false);
        r = line(sh, r, s, "Spending", -d.expenseMinor(), false);
        r = line(sh, r, s, "Net savings (income - spending)", d.netSavingsMinor(), true);
        r = line(sh, r, s, "Collected from others (debts)", d.debtCollectedMinor(), false);
        r = line(sh, r, s, "Repaid to others (debts)", -d.debtRepaidMinor(), false);
        r = line(sh, r, s, "Closing balance", d.closingBalanceMinor(), true);

        r += 1;
        header(sh, r++, s, "Position on " + LONG_DATE.format(d.generatedOn()), "Amount");
        r = line(sh, r, s, "You owe others", d.payablesMinor(), false);
        r = line(sh, r, s, "Others owe you", d.receivablesMinor(), false);
        line(sh, r, s, "Reserved for planned spending", d.reservedMinor(), false);
    }

    private static void categorySheet(XSSFWorkbook wb, Styles s, String name, List<CategoryTotal> list, long total) {
        Sheet sh = wb.createSheet(name);
        sh.setColumnWidth(0, 30 * 256);
        sh.setColumnWidth(1, 18 * 256);
        sh.setColumnWidth(2, 12 * 256);
        header(sh, 0, s, "Category", "Amount", "Share");

        int r = 1;
        for (CategoryTotal c : list) {
            Row row = sh.createRow(r++);
            row.createCell(0).setCellValue(c.categoryName());
            money(row, 1, c.totalMinor(), s.money);
            Cell share = row.createCell(2);
            share.setCellValue(total == 0 ? 0 : (double) c.totalMinor() / total);
            share.setCellStyle(s.percent);
        }
        Row totalRow = sh.createRow(r);
        Cell label = totalRow.createCell(0);
        label.setCellValue("Total");
        label.setCellStyle(s.bold);
        money(totalRow, 1, total, s.moneyBold);
        sh.createFreezePane(0, 1);
    }

    private static void transactionsSheet(XSSFWorkbook wb, Styles s, ReportData d) {
        Sheet sh = wb.createSheet("Transactions");
        int[] widths = {14, 10, 26, 40, 16, 14};
        for (int i = 0; i < widths.length; i++) sh.setColumnWidth(i, widths[i] * 256);   // fixed widths: autosize needs AWT fonts
        header(sh, 0, s, "Date", "Type", "Category", "Note", "Amount", "Debt movement");

        int r = 1;
        for (ReportData.Row t : d.rows()) {
            Row row = sh.createRow(r++);
            Cell date = row.createCell(0);
            date.setCellValue(Date.from(t.date().atStartOfDay(ZoneId.systemDefault()).toInstant()));
            date.setCellStyle(s.date);
            row.createCell(1).setCellValue(t.kind().name().charAt(0) + t.kind().name().substring(1).toLowerCase());
            row.createCell(2).setCellValue(t.category());
            row.createCell(3).setCellValue(t.note() == null ? "" : t.note());
            money(row, 4, t.signedMinor(), s.money);
            row.createCell(5).setCellValue(t.debtMovement() ? "Yes" : "");
        }
        if (!d.rows().isEmpty()) {
            sh.setAutoFilter(new CellRangeAddress(0, d.rows().size(), 0, 5));
            Row total = sh.createRow(r);
            Cell label = total.createCell(3);
            label.setCellValue("Net cash movement");
            label.setCellStyle(s.bold);
            Cell sum = total.createCell(4);
            sum.setCellFormula("SUM(E2:E" + r + ")");          // a live formula, recalculated if the user edits rows
            sum.setCellStyle(s.moneyBold);
        }
        sh.createFreezePane(0, 1);
    }

    // ------------------------------------------------------------------ cell helpers

    private static int line(Sheet sh, int r, Styles s, String label, long minor, boolean bold) {
        Row row = sh.createRow(r);
        Cell l = row.createCell(0);
        l.setCellValue(label);
        if (bold) l.setCellStyle(s.bold);
        money(row, 1, minor, bold ? s.moneyBold : s.money);
        return r + 1;
    }

    private static void text(Sheet sh, int r, int c, String value, CellStyle style) {
        Cell cell = sh.createRow(r).createCell(c);
        cell.setCellValue(value);
        if (style != null) cell.setCellStyle(style);
    }

    private static void header(Sheet sh, int r, Styles s, String... titles) {
        Row row = sh.createRow(r);
        for (int i = 0; i < titles.length; i++) {
            Cell c = row.createCell(i);
            c.setCellValue(titles[i]);
            c.setCellStyle(s.header);
        }
    }

    private static void money(Row row, int col, long minor, CellStyle style) {
        Cell c = row.createCell(col);
        c.setCellValue(minor / 100.0);
        c.setCellStyle(style);
    }

    private static final class Styles {
        final CellStyle title, header, bold, money, moneyBold, percent, date;

        Styles(XSSFWorkbook wb) {
            DataFormat fmt = wb.createDataFormat();
            String currency = "\"\u20B9\"#,##0.00;[Red]-\"\u20B9\"#,##0.00";

            Font boldFont = wb.createFont();
            boldFont.setBold(true);
            Font titleFont = wb.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 16);
            Font whiteBold = wb.createFont();
            whiteBold.setBold(true);
            whiteBold.setColor(IndexedColors.WHITE.getIndex());

            title = wb.createCellStyle();
            title.setFont(titleFont);

            header = wb.createCellStyle();
            header.setFont(whiteBold);
            header.setFillForegroundColor(IndexedColors.GREY_80_PERCENT.getIndex());
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            bold = wb.createCellStyle();
            bold.setFont(boldFont);

            money = wb.createCellStyle();
            money.setDataFormat(fmt.getFormat(currency));
            moneyBold = wb.createCellStyle();
            moneyBold.setDataFormat(fmt.getFormat(currency));
            moneyBold.setFont(boldFont);

            percent = wb.createCellStyle();
            percent.setDataFormat(fmt.getFormat("0.0%"));
            percent.setAlignment(HorizontalAlignment.RIGHT);

            date = wb.createCellStyle();
            date.setDataFormat(fmt.getFormat("dd mmm yyyy"));
            date.setAlignment(HorizontalAlignment.LEFT);
        }
    }
}
